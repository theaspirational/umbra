;; SPDX-License-Identifier: MPL-2.0
(ns umbra.passport
  "Which planet a pilot is from, and the proof of it.

  Nobody learns your planet until you show it. From then on whoever saw it finds
  you in the crowd under any callsign: every few seconds the game says a word
  that only follows from the address and its number for this launch. Strangers see random
  bytes. The address also opens a door, a sealed topic. A friend's game knocks
  there with random bytes of its own, and the answer is signed with the day key.
  An old answer, or one made for another pilot, opens nothing."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ now arr encode-text joined random-bytes plain tidy]]
            [umbra.chain :refer [open-door close-lane lanes seal tell whisper]]
            [umbra.friends :as friends :refer [apart header mutes utter EAR]]
            [umbra.keys :refer [own-keys keys-of address-of spell unspell four four-at head starts? same? who key-hash day-key mark-shown unproven? welcoming? KEY SIGNATURE]]
            [umbra.lang :refer [min max put! sets!]]
            [umbra.lattice :refer [sha3 sign valid?]]
            [umbra.ledger :refer [owes row-of]]
            [umbra.letters :refer [wipe-letters]]
            [umbra.met :refer [planets met-turn file-planet familiar-planets forget-planet title-for card-of]]
            [umbra.names :as names :refer [drop-person]]
            [umbra.panels :as panels :refer [text!]]
            [umbra.radio :refer [connected?]]
            [umbra.sky :refer [from-base64]]
            [umbra.sound :refer [bell say-line]]
            [umbra.state :refer [home others pilots pilot-id left-id online gone visible resting?]]))

(def place "The first bytes of the hash of this world's name." (.slice (sha3 (encode-text (str "umbra/world/" js/WORLD))) 0 8))
(def ^:private word-name (encode-text "umbra/word/"))
(def ASK 60000)                          ; a proof is asked for again after this time
(def FADE 150000)                        ; and without a new one it is worth nothing
(def FIRST 60)                           ; bytes of an answer before the knocks

(defonce doors (js/Map.))                ; address to what we asked there and when
(defonce ^:private knocks #js [])        ; random bytes of those who want to see our proof
(defonce ^:private answered-at -1e5)
(defonce ^:private word-at -1e5)
(defonce ^:private cards 0)              ; how often our card is still to be shown
(defonce ^:private card-at -1e5)
(defonce ^:private answers 8)             ; a signature takes time too, and its answer has five thousand bytes
(defonce ^:private quota 8)              ; checking takes time, and anyone at the door may ask for it
(defonce ^:private quota-at 0)
(defonce shown-at -1e6)                  ; when we last showed the planet in flight
(defonce shown-to (js/Set.))             ; the pilots who were near
(defonce door-more (fn [_ _]))           ; what is said at a door about visits, see visit.cljs
(defonce hear-card (fn [_ _]))           ; a pilot nearby shows us a planet
(defonce before-showing (fn []))
(defonce row-buttons (fn [_] #js []))    ; more buttons beside a planet you know
(defonce hear-call (fn [_ _]))            ; what else is said there, see parley.cljs
(defonce hear-post-call (fn [_ _]))       ; and there, see post.cljs
(defonce more-doors (fn [] #js []))       ; planets that a message waits for

(defn shown? "Has anybody seen this planet?" [] (pos? (.-t (.-k (own-keys)))))
(defn flying? "May this device speak for the planet?" [] (and online (connected?) (not gone) (not (resting?)) (not (friends/unseen?)) (some? js/crypto.subtle)))
(defonce hang-up (fn []))                ; ends all private talks, see parley.cljs
(defonce shut-door (fn []))              ; forgets who asked for a visit, see visit.cljs
(defonce put-down (fn []))               ; ends what is said about messages, see post.cljs
(defn start-over "Another planet is home. It owes nobody an answer." []
  (hang-up)
  (shut-door)
  (put-down)
  (.splice knocks 0)
  (sets! cards 0, word-at -1e5))
(defn- word "What a pilot from this planet says." [address id]
  (.slice (sha3 word-name (unspell address) (four id)) 0 16))

;; ---------- our side of the door ----------
(defn say-kind [kind body]
  (let [h (js/Uint8Array. 10)]
    (header h kind 0)
    (utter (joined h body))))

(defn- statement
  "I fly under this number at this sun, and you asked just now. The sun stands
  behind the name as two marks that nobody can see, so older games pass over it."
  []
  (let [mine (own-keys) asked (.splice knocks 0 16) name (joined (encode-text (.-name home)) #js [0 (inc friends/speaks-at)])]
    (apply joined (head 3 (.-length asked)) place (unspell (.-address mine)) (four (.-v (.-k mine))) (four pilot-id) (four left-id)
           (.concat asked #js [#js [(.-length name)] name]))))
(defn papers "The lists that lead from the address to the day key." []
  (let [k (.-k (own-keys))] (joined (from-base64 (.-g k)) (from-base64 (.-u k)))))

(defn- answer-knocks []
  (set! answers (dec (min 8 (+ answers (/ (- (now) answered-at) 5000)))))
  (set! answered-at (now))
  (let [s (statement) pair (day-key) n (.-length s)]
    (seal (.-address (own-keys)) (joined #js [4 (bit-shift-right n 8) (bit-and n 255)] s (sign pair s) (.-pk pair) (papers)))))

(defn announce-change "Friends who are here now hear of new keys at once." []
  (when (.has lanes (.-address (own-keys)))
    (seal (.-address (own-keys)) (joined #js [5] (papers)))))

(defn mark-as-shown "Somebody hears our address in private." [] (when (mark-shown) (tell)))
(defn show-planet "Gives our card to the pilots nearby. Whoever listens to the open servers may keep it too." []
  (if-not js/crypto.subtle
    (say-line "This needs a secure https address" 3)
    (do
      (before-showing)
      (mark-shown)
      (tell)
      (sets! cards 3, card-at -1e5, word-at -1e5, shown-at (now))
      (.clear shown-to)
      (doseq [p (arr (.values pilots))] (when (<= (apart p) EAR) (.add shown-to (.-id p))))
      (let [n (.-size shown-to)]
        (say-line (str (.-name home) " shown · " (cond (zero? n) "but nobody is near" (= n 1) "one pilot nearby knows you from now on" :else (str n " pilots nearby know you from now on"))
                       (when (and (pos? n) (welcoming?)) ", and may visit")) 4)))))

;; ---------- the other side ----------
(defn- unmark [p] (put! p planet nil, title nil, proof 0))
(defn- recognise "This pilot may be from that planet. Ask them to prove it." [p address]
  (when (not= (.-card p) address)
    (unmark p)
    (put! p card address, ask 0, tries 0, told false)))

(defonce ^:private hashes 2000)          ; how many we take right now, one more every millisecond
(defonce ^:private hashes-at 0)
(defn- words-of "What this pilot would say from each planet that we know. Nil while strangers give us too much to reckon." [p]
  (let [key (str met-turn (.-address (own-keys)))]
    (when-not (and (.-words p) (= (.-known p) key))
      (let [all (.concat #js [(.-address (own-keys))] (.map (familiar-planets) #(.-a %))) t (now) left (min 2000 (+ hashes (- t hashes-at)))]
        (sets! hashes-at t, hashes left)
        (set! (.-words p) nil)
        (when (>= left (.-length all))
          (set! hashes (- left (.-length all)))
          (put! p known key words (js/Map. (.map all (fn [a] #js [(.join (word a (.-id p))) a])))))))
    (.-words p)))
(defn- hear-word [p body]
  (when-let [address (some-> (words-of p) (.get (.join body)))] (recognise p address)))

(defn afford? "A few checks a second, whoever asks." []
  (let [t (now)]
    (set! quota (min 8 (+ quota (/ (- t quota-at) 250))))
    (set! quota-at t)
    (when (>= quota 1) (set! quota (dec quota)) true)))

(defonce ^:private meetings 12)
(defonce ^:private met-at 0)
(defn- one-more? "Making up planets costs a stranger nothing. So we remember twelve new ones at once, and then one in three minutes." []
  (let [t (now) left (min 12 (+ meetings (/ (- t met-at) 180000)))]
    (sets! met-at t, meetings (if (>= left 1) (dec left) left))
    (>= left 1)))
(defn- believe "The proof holds: this pilot is from that planet." [p address name ver]
  (let [mine (= address (.-address (own-keys)))
        row (.get planets address)
        first-time (and (not mine) (or (nil? row) (= (.-x row) 1) (= (.-n row) "")))
        was row
        row (if mine #js {:a address :n (.-name home) :v ver} (file-planet address name ver))]
    (when-not (or mine (identical? row was)) (whisper #js {:f #js [row] :i (.-id home)}))
    (put! p planet row, title (if mine (.-n row) (title-for row)), proof (now), ask (+ (now) ASK), tries 0, first (or (.-first p) first-time), twin mine)
    (when-not (.-told p)
      (set! (.-told p) true)
      (bell 523 0.6)
      (bell 784 0.8 0.12)
      (say-line (cond mine (str (.-call p) " flies with a copy of your planet")
                      first-time (str (.-call p) " is from " (title-for row) " · a new acquaintance")
                      :else (str (title-for row) " is here · " (.-call p)))
                4.5))))

(defn- distrust "These keys were replaced, so whoever holds them is not the owner any more." [p row]
  (unmark p)
  (put! p ask (+ (now) ASK))
  (when-not (.-told p)
    (set! (.-told p) true)
    (say-line (str (.-call p) " shows old keys of " (title-for row) " · do not trust them") 5)))

(defn- hear-answer [address b]
  (let [n (+ (* 256 (aget b 1)) (aget b 2)) end (+ 3 n) s (.slice b 3 end) count (aget s 7)
        pk-at (+ end SIGNATURE) papers-at (+ pk-at KEY) door (.get doors address) names-at (+ FIRST (* 16 count))
        ;; Before 4.14 nobody said at which sun.
        sky (when (and (> n (+ names-at 2)) (zero? (aget s (- n 2)))) (dec (aget s (- n 1))))]
    (when (and door (> n names-at) (> (.-length b) (+ papers-at 109)) (<= 1 count 16)
               (starts? s (head 3 count)) (same? (.slice s 8 16) place) (= (- n names-at 1) (aget s names-at))
               ;; One of the last two knocks has to be ours.
               (loop [i 0] (when (< i count)
                             (let [k (.slice s (+ FIRST (* 16 i)) (+ FIRST 16 (* 16 i)))]
                               (or (and (.-knock door) (same? k (.-knock door))) (and (.-before door) (same? k (.-before door))) (recur (inc i))))))
               (afford?))
      (let [pk (.slice b pk-at papers-at)
            is (who (.slice b papers-at (+ papers-at 110)) (.slice b (+ papers-at 110)))]
        (when (and is (= (.-address is) address) (same? (.slice s 16 48) (unspell address)) (= (four-at s 48) (.-ver is))
                   (.some (.-days is) #(same? % (key-hash pk)))
                   (valid? pk s (.slice b end pk-at)))
          (let [p (.get pilots (four-at s 52)) left (.get pilots (four-at s 56))
                k (.-k (own-keys))
                row (if (= address (.-address (own-keys))) #js {:n (.-name home) :v (.-v k)} (.get planets address))
                name (.slice (tidy (.decode plain (.slice s (inc names-at)))) 0 16)]
            (when (and left (= (.-card left) address)) (unmark left))
            ;; Its owner hears a thief of the number only at the sun where they fly.
            (when (and p (or (nil? sky) (= sky (.-sky p))))
              (recognise p address)
              (cond (and row (< (.-ver is) (.-v row))) (distrust p row)
                    (or row (one-more?)) (believe p address name (.-ver is))
                    :else (put! p ask (+ (now) ASK))))))))))

(defn- hear-change "The owner replaced the day key." [address b]
  (let [row (.get planets address)]
    (when (and row (afford?))
      (let [is (who (.slice b 1 111) (.slice b 111))]
        (when (and is (= (.-address is) address) (> (.-ver is) (.-v row)))
          (file-planet address (.-n row) (.-ver is))
          (.forEach pilots (fn [p] (when (= (.-card p) address) (unmark p) (put! p ask 0 tries 0)))))))))

(defn- at-door [address b]
  (case (aget b 0)
    3 (when (and (= (.-length b) 17) (= address (.-address (own-keys))) (< (.-length knocks) 48)) (.push knocks (.slice b 1)))
    4 (when (> (.-length b) 5400) (hear-answer address b))
    5 (when (> (.-length b) 111) (hear-change address b))
     (do (door-more address b) (hear-call address b) (hear-post-call address b))))

(defn- hear-more "Packets that editions before 4.5 pass over: 9 is the word, 10 a card, and 11 a vow, see visit.cljs." [p kind body]
  (cond
    (.has mutes (.-id p)) nil
    (and (= kind 9) (= (.-length body) 16)) (hear-word p (.slice body))
    (and (= kind 10) (= (.-length body) 32) (<= (apart p) EAR)) (let [address (spell (.slice body))] (recognise p address) (hear-card p address))
    (and (= kind 11) (= (.-length body) 16)) (let [vows (or (.-vows p) (js/Map.)) key (.join body)]
                                               (set! (.-vows p) vows)
                                               (when (and (< (.-size vows) 40) (not (.has vows key))) (.set vows key (now))))))
(set! friends/hear-more #(hear-more %1 %2 %3))

;; ---------- all the time ----------
(defn- knock "Asks at a door, once for all who may answer there." [address]
  (let [door (.get doors address) t (now)]
    (when (and door (.has lanes address) (> (- t (.-asked door)) 1500))
      (put! door asked t, before (.-knock door), knock (random-bytes 16))
      (seal address (joined #js [3] (.-knock door)))
      true)))

(defn- keep-doors "Opens the doors that somebody may answer at, and closes the others." [wanted]
  (doseq [a (arr wanted)]
    (when-not (.has doors a)
      (.set doors a #js {:asked -1e5})
      (.then (open-door a #(at-door a %)) (fn [] (when-not (.has doors a) (close-lane a))))))
  (doseq [a (arr (.keys doors))]
    (when-not (.has wanted a) (.delete doors a) (close-lane a))))

(defn- speak-up "Our word, our card and our proof." [address]
  (let [t (now) others (arr (.values pilots)) since (- t word-at)]
    (when (and (pos? cards) (> (- t card-at) 1200))
      (sets! cards (dec cards), card-at t)
      (say-kind 10 (unspell address)))
    (when (and (pos? (.-length others))
               (or (> since (* 10000 (max 1 (/ (.-length others) 12))))
                   (and (> since 1500) (.some others #(not (.-greeted %))))))
      (set! word-at t)
      (doseq [p others] (set! (.-greeted p) true))
      (say-kind 9 (word address pilot-id)))
    (when (and (pos? (.-length knocks)) (> (- t answered-at) (if (< answers 1) 5000 700))) (answer-knocks))))

(defn vouch "Called about ten times a second." []
  (let [t (now) flying (flying?) mine (when (and flying (shown?) (not (unproven?))) (.-address (own-keys)))
        wanted (js/Set.)]
    (when mine (.add wanted mine))
    (when flying
      (.forEach pilots
                (fn [p]
                  (when (.-card p)
                    (.add wanted (.-card p))
                    (when (and (.-planet p) (> (- t (.-proof p)) FADE)) (unmark p))
                    (when (and (>= t (.-ask p)) (knock (.-card p)))
                      (put! p ask (+ t (if (< (.-tries p) 6) 4000 30000)), tries (inc (.-tries p)))))))
      (doseq [a (more-doors)] (.add wanted a)))
    (keep-doors wanted)
    (when mine (speak-up mine))))

;; ---------- the page ----------
(defn- since-when [t]
  (let [days (js/Math.floor (/ (- (js/Date.now) t) 864e5))]
    (cond (< days 1) "today" (= days 1) "yesterday" :else (str days " days ago"))))

(defn show-met "The planets you know, on the page Journey." []
  (when (= visible "journey")
    (let [rows (familiar-planets)]
      (text! "metCount" (str "Planets you know · " (.-length rows)))
      (.apply (.-replaceChildren ($ "metList")) ($ "metList")
              (.map rows
                    (fn [r]
                      (let [row (js/document.createElement "div") name (js/document.createElement "b")
                            met (js/document.createElement "span") b (js/document.createElement "button") open (js/document.createElement "button")
                            owed (owes (row-of (.-a r)))]
                        (set! (.-textContent open) (cond (pos? owed) (str "Owes you " owed) (neg? owed) (str "You owe " (- owed)) :else "Promises"))
                        (set! (.-onclick open) #(panels/open-planet (.-a r)))
                        (set! (.-textContent name) (title-for r))
                        (set! (.-textContent met) (if (= (.-n r) "") "card opened, not met yet" (str "met " (since-when (.-t r)))))
                        (set! (.-textContent b) "Forget")
                        (set! (.-onclick b)
                              (fn []
                                (if-not (zero? (owes (row-of (.-a r))))
                                  (panels/open-planet (.-a r)) ; a debt has to be settled or crossed out first
                                  (do (wipe-letters (.-a r))
                                      (drop-person (.-a r))
                                      (forget-planet (.-a r))
                                      (whisper #js {:f #js [(.get planets (.-a r))]})
                                      (.forEach pilots #(when (= (.-card %) (.-a r)) (unmark %) (set! (.-card %) nil)))
                                      (show-met)))))
                        (.append row name met)
                        (doseq [more (row-buttons r)] (.append row more))
                        (let [write (js/document.createElement "button")]
                          (set! (.-textContent write) "Write")
                          (set! (.-onclick write) #(panels/open-letters (.-a r)))
                          (.append row write))
                        (.append row open b)
                        row)))))))

(defonce hear-invitation (fn [_ _]))     ; the guest key of a planet you know
(defn open-card "A card came as a link, and perhaps the guest key with it." [address w]
  (let [old (.get planets address) known (and old (zero? (.-x old)))
        ours (some #(= address (some-> (keys-of %) address-of)) (cons (.-id home) (.keys others)))]
    (cond
      ours (say-line "This is the card of your own planet" 3)
      known (say-line (str "You know " (title-for old) " already") 3)
      :else (do (whisper #js {:f #js [(file-planet address "" 0)]})
                (bell 659 0.8)
                (say-line "Card kept · you will recognise this planet when you meet" 5)))
    (when (and (not= w "") (not ours)) (hear-invitation address w))))

(set! panels/show-planets #(show-met))
(set! names/name-heard
      (fn [address]
        (.forEach pilots (fn [p] (when (and (.-planet p) (not (.-twin p)) (= (.-card p) address)) (set! (.-title p) (title-for (.-planet p))))))
        (show-met)))
(set! (.-onclick ($ "showPlanet")) #(show-planet))
