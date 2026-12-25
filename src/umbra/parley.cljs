;; SPDX-License-Identifier: MPL-2.0
(ns umbra.parley
  "A private talk between two planets, about what they owe each other.

  Everyone who knows a planet can listen at its door, so a talk starts there and
  goes on somewhere else. The caller shows a key made for this one call and no
  name. The answer is signed with the day key of the house. Both now hold a
  secret that nobody else at the door can work out, and meet on a sealed topic
  that follows from it. Only there the caller says who they are, and proves it.

  Then each side says what it holds, and sends what the other one lacks. The
  sheets are signed one by one, see ledger.cljs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [arr encode-text joined now plain random-bytes tidy]]
            [umbra.chain :refer [open-door close-lane lanes seal]]
            [umbra.kem :refer [kem-pair enclose disclose]]
            [umbra.keys :refer [own-keys spell unspell four four-at head same? who key-hash day-key mark-shown SIGNATURE KEY]]
            [umbra.lang :refer [min max attempt put! sets!]]
            [umbra.lattice :refer [sha3 sign valid?]]
            [umbra.ledger :refer [SHEET row-of keep-row rows-kept totals latest my-sheets read-sheet take-sheets world-mark
                                  write-reference keep-word weigh-word]]
            [umbra.met :refer [planets file-planet]]
            [umbra.passport :as passport :refer [flying? shown? papers]]
            [umbra.sky :refer [from-base64]]
            [umbra.state :refer [home pilots]]))

(def PAGE (+ SHEET SIGNATURE))           ; bytes of one sheet
(def ^:private space "umbra/c1/")
(def ^:private topic-mark (encode-text space))
(def ^:private word-mark (encode-text "umbra/ref/"))

(defonce talks (js/Map.))                ; address to the talk with that planet
(defonce ^:private halls (js/Set.))      ; every open talk, also those with a caller who has no name yet
(defonce ^:private calls (js/Map.))      ; address to our call there
(defonce ^:private era 0)                ; counts the planets we spoke for
(defonce ^:private patience-left 4)      ; an answer costs a signature, and anyone at the door may call
(defonce ^:private patience-at 0)
(defonce ^:private checks 24)            ; sheets to look at, for all talks together
(defonce ^:private checks-at 0)
(defonce wished nil)                     ; the planet whose page is open
(defonce heard-sheets (fn [_ _]))        ; the page shows what came in, see deal.cljs
(defonce heard-words (fn [_ _]))

;; ---------- proofs ----------
(defn- oath "What is signed: this planet takes part in the talk with this secret." [kind address ver hash]
  (joined (head kind 0) world-mark (unspell address) (four ver) hash))
(defn- swear [kind hash]
  (let [mine (own-keys) pair (day-key)]
    (joined (sign pair (oath kind (.-address mine) (.-v (.-k mine)) hash)) (.-pk pair) (papers))))
(defn proven
  "The key and its version, if the lists behind it lead from the address to that
  key. Older keys than the ones we know of prove nothing."
  [address pk lists]
  (let [is (who (.slice lists 0 110) (.slice lists 110)) row (.get planets address)]
    (when (and is (= (.-address is) address) (.some (.-days is) #(same? % (key-hash pk))) (>= (.-ver is) (if row (.-v row) 0)))
      #js {:pk pk :v (.-ver is)})))
(defn- sworn? [kind address hash b]
  (let [lists-at (+ SIGNATURE KEY)]
    (when (>= (.-length b) (+ lists-at 110))
      (when-let [is (proven address (.slice b SIGNATURE lists-at) (.slice b lists-at))]
        (when (valid? (.-pk is) (oath kind address (.-v is) hash) (.slice b 0 SIGNATURE)) is)))))
(defn acquainted "Its row among the planets we know, unless we forgot it." [address]
  (let [r (.get planets address)] (when (and r (zero? (.-x r))) r)))

;; ---------- what is said ----------
(defn- say-to "One message at a time, because a busy connection drops what comes on top." [talk & parts]
  (.push (.-out talk) (apply joined parts)))
(defn- introduce [talk]
  (put! talk told (now))
  (say-to talk #js [1] (unspell (.-address (own-keys))) (swear 5 (.-hash talk))))
(defn- six [m o] (apply joined (.map #js [(.-p m) (.-s m) (.-f m) (.-p o) (.-s o) (.-f o)] #(four %))))
(defn- tell-sheets "What I hold of both sides, and these sheets, four to a message." [talk sheets]
  (let [r (row-of (.-address talk)) sums (six (totals (.-m r)) (totals (.-o r)))]
    (put! talk told (now))
    (loop [rest sheets]
      (say-to talk #js [2] sums (apply joined (.map (.slice rest 0 4) #(.-b %))))
      (when (> (.-length rest) 4) (recur (.slice rest 4))))))
(defn- agreed? "Does their last sheet know all that I signed?" [r]
  (let [l (latest (.-o r)) m (totals (.-m r))] (and l (>= (.-P l) (.-p m)) (>= (.-S l) (.-s m)) (>= (.-F l) (.-f m)))))
(defn waiting? "Did I sign something for them that they have not heard?" [r]
  (let [m (totals (.-m r))] (and (pos? (+ (.-p m) (.-s m) (.-f m))) (not (agreed? r)))))

(defn deliver-sheets "Called after I signed something. True if they are here to hear it." [address]
  (when-let [talk (.get talks address)]
    (put! talk tries 0)
    (when-let [mine (my-sheets address)] (tell-sheets talk mine))
    true))

(defn- pages-in "The sheets in a message, from this byte on." [b at]
  (.filter (js/Array.from #js {:length (/ (- (.-length b) at) PAGE)} (fn [_ i] (read-sheet (.slice b (+ at (* i PAGE)) (+ at (* (inc i) PAGE))))))
           some?))
(defn- lacks? "Do they know less than these sums? They told their own numbers first, then ours." [b sums from]
  (.some #js [(.-p sums) (.-s sums) (.-f sums)] (fn [v i] (< (four-at b (+ 1 (* 4 (+ from i)))) (min 4294967295 v)))))
(defn- hear-sheets [talk b]
  (when (and (>= (.-length b) 25) (zero? (js-mod (- (.-length b) 25) PAGE)))
    (let [address (.-address talk)
          list (pages-in b 25)
          was (row-of address)
          news (take-sheets address (.-v talk) (.-pk talk) list)]
      (when news
        (let [r (.-row news)
              theirs (if (lacks? b (totals (.-o r)) 0) (.-o r) #js [])
              mine (when (or (.-theirs news) (lacks? b (totals (.-m r)) 3)) (my-sheets address))
              pile (.concat theirs (or mine #js []))]
          (when (or (.-theirs news) (.-mine news)) (heard-sheets address news))
          ;; A few answers, so that two books which can not agree do not go on for ever.
          (when (and (pos? (.-length pile)) (< (.-answers talk) 40))
            (put! talk answers (inc (.-answers talk)))
            (tell-sheets talk pile)))
        (let [r (row-of address)]
          (when (and (pos? (.-e r)) (not= (.-e r) (.-g r)))
            (when (keep-row (js/Object.assign #js {} r #js {:g (.-e r)}))
              (say-to talk #js [7] (write-reference r)))))))))

;; ---------- side by side ----------
;; The same without a talk: one message from a screen to a camera, or as a file.
(defonce behind (js/Set.))               ; planets that lack a sheet of their own which we hold
(defn card-note "Who I am, for somebody who does not know my planet yet." []
  (mark-shown)
  (joined #js [1] (unspell (.-address (own-keys))) (encode-text (.-name home))))
(defn note-for "All they need to believe me. Nil if there was no room to keep it here." [address]
  (when-let [mine (my-sheets address)]
    (mark-shown)
    (let [r (row-of address) lists (papers) name (encode-text (.-name home)) n (.-length lists)]
      (apply joined #js [2] (six (totals (.-m r)) (totals (.-o r))) (unspell (.-address (own-keys)))
             #js [(.-length name)] name (.-pk (day-key)) #js [(bit-shift-right n 8) (bit-and n 255)] lists
             (.map (.concat (.slice mine -3) (if (.has behind address) (.slice (.-o r) -2) #js [])) #(.-b %))))))
(defn- tidy-name [b] (.slice (tidy (or (attempt (.decode plain b)) "")) 0 16))
(defn take-note
  "What another device showed. Gives whose it was and what changed, or nil if
  that was no such message. Somebody held it out to us, so we know them now."
  [b]
  (case (aget b 0)
    1 (when (> (.-length b) 32)
        (let [address (spell (.slice b 1 33)) name (tidy-name (.slice b 33 97))]
          (if (= address (.-address (own-keys)))
            #js {:own true}
            (do (when-not (acquainted address) (file-planet address name 0)) #js {:address address}))))
    2 (when (> (.-length b) 58)
        (let [address (spell (.slice b 25 57)) pk-at (+ 58 (aget b 57)) lists-at (+ pk-at KEY 2)
              sheets-at (+ lists-at (* 256 (or (aget b (- lists-at 2)) 0)) (or (aget b (- lists-at 1)) 0))]
          (cond
            (= address (.-address (own-keys))) #js {:own true}
            (or (> sheets-at (.-length b)) (not (zero? (js-mod (- (.-length b) sheets-at) PAGE)))) nil
            :else
            (let [is (proven address (.slice b pk-at (- lists-at 2)) (.slice b lists-at sheets-at))
                  list (pages-in b sheets-at)]
              (cond
                (nil? is) #js {:false true}
                (not (.some list #(= (.-to %) (.-address (own-keys))))) #js {:other true}
                :else
                (do (file-planet address (tidy-name (.slice b 58 pk-at)) (.-v is))
                    (when-let [news (take-sheets address (.-v is) (.-pk is) list)]
                      (if (lacks? b (totals (.-o (row-of address))) 0) (.add behind address) (.delete behind address))
                      #js {:address address :news news})))))))
    nil))

;; ---------- words about somebody ----------
(defn- blurred "A planet's address as only this talk can read it." [talk address] (.slice (sha3 word-mark (.-hash talk) (unspell address)) 0 8))
(defn- eights [b] (js/Array.from #js {:length (/ (- (.-length b) 1) 8)} (fn [_ i] (.slice b (+ 1 (* i 8)) (+ 9 (* i 8))))))
(defn show-standing
  "Lets them see what planets say about me that they dealt with too. Of all
  others they learn how many there are."
  [address]
  (when-let [talk (.get talks address)]
    (let [marks (.map (.slice (.filter (rows-kept) #(and (not= (.-w %) "") (not= (.-a %) address))) 0 100) #(blurred talk (.-a %)))]
      (say-to talk #js [4] (apply joined marks))
      (.-length marks))))
(defn- hear-marks [talk b]
  (let [known (.filter (rows-kept) #(pos? (.-e %)))
        both (.filter (eights b) (fn [m] (.some known #(same? (blurred talk (.-a %)) m))))]
    (if (pos? (.-length both))
      (say-to talk #js [5] (apply joined (.slice both 0 12)))
      (heard-words (.-address talk) false))))
(defn- hear-wish [talk b]
  (doseq [m (.slice (eights b) 0 12)]
    (when-let [r (.find (rows-kept) #(and (not= (.-w %) "") (same? (blurred talk (.-a %)) m)))]
      (say-to talk #js [6] (from-base64 (.-w r))))))

(defn- hear-body [talk b]
  (if (nil? (.-address talk))
    ;; The caller says who they are.
    (when (and (= (aget b 0) 1) (> (.-length b) 33) (not (.-caller talk)))
      (let [address (spell (.slice b 1 33)) is (sworn? 5 address (.-hash talk) (.slice b 33)) row (acquainted address)]
        (cond
          (nil? is) nil
          (nil? row) (say-to talk #js [9])
          :else (do (file-planet address (.-n row) (.-v is))
                    (put! talk address address, pk (.-pk is), v (.-v is))
                    (.set talks address talk)
                    (when-let [mine (my-sheets address)] (tell-sheets talk mine))))))
    (case (aget b 0)
      2 (hear-sheets talk b)
      4 (when (zero? (js-mod (- (.-length b) 1) 8)) (hear-marks talk b))
      5 (when (zero? (js-mod (- (.-length b) 1) 8)) (hear-wish talk b))
      6 (when (weigh-word (.-address talk) (.slice b 1)) (heard-words (.-address talk) true))
      7 (keep-word (.-address talk) (.-pk talk) (.slice b 1))
      9 (put! talk unknown true)
      nil)))
(defn- in-time? "Two or three messages a second at most: every one of them has signatures to check." [talk]
  (let [t (now) left (min 12 (+ (.-left talk) (/ (- t (.-used talk)) 400)))]
    (put! talk used t left (if (>= left 1) (dec left) left))
    (>= left 1)))
(defn- still-good? "Has neither side new keys since this talk began? Whoever stole a device may still be in it." [talk]
  (and (= (.-w talk) (.-v (.-k (own-keys))))
       (or (nil? (.-address talk)) (>= (.-v talk) (or (some-> (acquainted (.-address talk)) .-v) 0)))))
(defn- enough? "Many talks at once must not take all the time there is." []
  (let [t (now) left (min 24 (+ checks (/ (- t checks-at) 125)))]
    (sets! checks-at t, checks (if (>= left 1) (dec left) left))
    (>= left 1)))
(defn- hear-talk [talk b]
  (when (and (.has halls talk) (still-good? talk))
    (let [fine (and (in-time? talk) (enough?))]
      (put! talk heard true)
      (when fine (hear-body talk b)))))

(defn ^:async begin "Opens the sealed topic of a talk." [secret ek box more]
  (let [hash (sha3 topic-mark ek box secret)
        talk (js/Object.assign #js {:hash hash :code (spell hash) :used (now) :w (.-v (.-k (own-keys))) :told 0 :tries 0 :answers 0 :left 12 :out #js []} more)]
    (.add halls talk)
    (await (open-door (.-code talk) #(hear-talk talk %) space))
    talk))
(defn- end-talk [talk]
  (.delete halls talk)
  (when (identical? (.get talks (.-address talk)) talk) (.delete talks (.-address talk)))
  (close-lane (.-code talk)))

;; ---------- at the door ----------
(defn- patient? []
  (let [t (now)]
    (sets! patience-left (min 4 (+ patience-left (/ (- t patience-at) 2500))), patience-at t)
    (when (and (>= patience-left 1) (< (.-size halls) 24)) (set! patience-left (dec patience-left)) true)))

(defn- call-planet [address]
  (let [c (or (.get calls address) #js {:n 0})]
    (put! c pair (kem-pair (random-bytes 64)), at (now), n (inc (.-n c)))
    (.set calls address c)
    (seal address (joined #js [6] (.-ek (.-pair c))))))

(defn- ^:async answer-call "Somebody wants to talk to us." [ek]
  (when-let [e (enclose ek)]
    (let [mine era talk (await (begin (.-secret e) ek (.-box e) #js {}))]
      (if (= mine era)
        (seal (.-address (own-keys)) (joined #js [7] (.slice (sha3 ek) 0 16) (.-box e) (swear 4 (.-hash talk))))
        (end-talk talk)))))

(defn- ^:async take-answer "The planet we called has answered." [address b]
  (let [c (.get calls address) k (when c (.-pair c))]
    (when (and k (same? (.slice b 1 17) (.slice (sha3 (.-ek k)) 0 16)))
      (let [box (.slice b 17 1105) secret (disclose k box) hash (sha3 topic-mark (.-ek k) box secret)
            is (sworn? 4 address hash (.slice b 1105)) row (acquainted address)]
        (when (and is row)
          (put! c pair nil)
          (file-planet address (.-n row) (.-v is))
          (let [mine era talk (await (begin secret (.-ek k) box #js {:caller true :address address :pk (.-pk is) :v (.-v is)}))]
            (if (= mine era)
              (do (.set talks address talk)
                  (introduce talk)
                  (when-let [mine (my-sheets address)] (tell-sheets talk mine)))
              (end-talk talk))))))))

(defn- at-the-door [address b]
  (case (aget b 0)
    6 (when (and (= (.-length b) 1185) (= address (.-address (own-keys))) (flying?) (patient?)) (answer-call (.slice b 1)))
    7 (when (> (.-length b) 6300) (take-answer address (.slice b)))
    nil))
(set! passport/hear-call #(at-the-door %1 %2))

;; Another planet of ours is home. A talk that goes on would tell the other side that both are ours.
(set! passport/hang-up
      (fn []
        (doseq [talk (arr halls)] (end-talk talk))
        (.clear calls)
        (.clear behind)
        (sets! era (inc era), wished nil)))

;; ---------- all the time ----------
(defn present? "Is that planet here, with a proof?" [address]
  (.some (arr (.values pilots)) #(and (.-planet %) (not (.-twin %)) (= (.-card %) address))))

(defn calls-to "How often we called there without an answer." [address] (let [c (.get calls address)] (if c (.-n c) 0)))
(defn converse "Called about ten times a second." []
  (let [t (now) flying (and (flying?) (shown?))]
    (doseq [talk (arr halls)]
      (when (and (.-address talk) (present? (.-address talk))) (put! talk seen true))
      (cond
        (or (not flying) (not (still-good? talk)) (> (- t (.-used talk)) (if (.-address talk) 120000 15000))
            (and (.-address talk) (not (acquainted (.-address talk))))
            ;; They left. A caller may be here before we have seen a proof of theirs.
            (and (.-seen talk) (not (present? (.-address talk))))) (end-talk talk)
        (pos? (.-length (.-out talk))) (seal (.-code talk) (.shift (.-out talk)))
        ;; Our name got lost on the way, or the whole call did.
        (and (.-caller talk) (not (.-heard talk)) (> (- t (.-told talk)) 3000))
        (if (< (.-tries talk) 2) (do (put! talk tries (inc (.-tries talk))) (introduce talk)) (end-talk talk))
        ;; What they have not heard is said again.
        (and (.-address talk) (not (.-unknown talk)) (> (- t (.-told talk)) 3000) (< (.-tries talk) 5) (waiting? (row-of (.-address talk))))
        (do (put! talk tries (inc (.-tries talk)))
            (when-let [mine (my-sheets (.-address talk))] (tell-sheets talk mine)))))
    (when flying
      (doseq [p (arr (.values pilots))]
        (let [a (.-card p)]
          (when (and a (.-planet p) (not (.-twin p)) (not (.has talks a)) (.has lanes a)
                     (or (= a wished) (and (.has (js/Set. (.map (rows-kept) #(.-a %))) a) (waiting? (row-of a)))))
            (let [c (.get calls a)]
              (when (or (nil? c) (> (- t (.-at c)) (min 60000 (* 5000 (max 1 (.-n c)))))) (call-planet a)))))))
    (doseq [[a c] (arr calls)] (when (and (.has talks a) (pos? (.-n c))) (put! c n 0)))))
