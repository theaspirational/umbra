;; SPDX-License-Identifier: MPL-2.0
(ns umbra.post
  "How a private message gets from one planet to another.

  It waits on the device that wrote it until the other side says that it has
  kept it. While both are in the game, wherever they fly, the one with something
  to say calls at the other one's door with a key made for this one call and no
  name. The answer is signed with the day key of the house. Both now hold a
  secret (wing.cljs) and go on at a sealed topic that follows from it, where the
  caller proves who they are. Both forget the secret when the talk ends.

  From the talk both keep an epoch (letters.cljs), out of which follow two boxes
  at a node, one for each direction. Whoever has something to say leaves it there
  too, sealed with a key that is used once and then replaced by its own hash. So
  neither an old copy nor a device that somebody finds later opens what was read."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [arr encode-text joined now plain random-bytes]]
            [umbra.chain :refer [open-door close-lane lanes seal]]
            [umbra.friends :refer [mutes]]
            [umbra.keys :refer [own-keys day-key four four-at head same? spell unspell SIGNATURE KEY]]
            [umbra.lang :refer [min max attempt put! sets!]]
            [umbra.lattice :refer [sha3 sign valid?]]
            [umbra.ledger :refer [world-mark row-of]]
            [umbra.letters :refer [letters-of letter-rows change-letters take-letters known-friend waiting-for blocked? letters-on?
                                   new-epoch good-epoch? letter-key step-on]]
            [umbra.met :as met :refer [file-planet]]
            [umbra.names :as names :refer [friend? hear-words names-owed words-for]]
            [umbra.parley :refer [proven present?]]
            [umbra.passport :as passport :refer [afford? flying? shown? papers]]
            [umbra.radio :as radio]
            [umbra.sky :refer [base64 from-base64]]
            [umbra.state :refer [pilots]]
            [umbra.vault :as vault :refer [open-box close-box put-in-box node LARGE]]
            [umbra.wing :refer [wing-pair wing-enclose wing-disclose wing?]]))

(def ^:private space "umbra/m1/")
(def ^:private mark (encode-text space))
(def ^:private nobody (js/Uint8Array. 32))

(defonce posts (js/Map.))                ; address to the talk with that planet
(defonce ^:private rooms (js/Set.))      ; every open talk, also those with a caller who has no name yet
(defonce ^:private rings (js/Map.))      ; address to our call there: pair, at, n how often
(defonce ^:private turn 0)               ; counts the planets we spoke for
(defonce ^:private patience 6)           ; an answer costs a signature, and anyone at the door may call
(defonce ^:private patience-at 0)
(defonce can-write true)                 ; false in a browser without X25519
(defonce letter-came (fn [_ _]))         ; address, how many are new: see mail.cljs
(defonce strangers (js/Map.))            ; address to when it said that it does not know our planet
(defonce behind-us (js/Map.))            ; address to when we heard that its game is older than names

;; ---------- what is said ----------
;; 2, side, number, length, JSON, zeros. m are messages, a the ids of theirs that are here,
;; e the epochs that can be read here, h and i are about names (names.cljs). A copy for a
;; node has only the first three.
(def ^:private SIZES #js [1024 4096 LARGE])
(def ^:private MOST-TEXT (- LARGE 40))
(defn- readable "Epochs of a row that are good for something, the latest first." [r] (.filter (.-e r) #(good-epoch? (.-a r) %)))
(defn- write-epoch "The latest one that they can read too." [r] (.find (readable r) #(.includes (.-p r) (.-i %))))
(defn- eras-of [r] (.slice (.map (readable r) #(.-i %)) 0 3))
(defn- letter-text "As many of the waiting messages as fit, with these ids to confirm. more goes along with them." [r ids more]
  (let [lines (.map (waiting-for r) (fn [l] #js [(aget l 0) (aget l 1) (aget l 4)])) eras (eras-of r)]
    (loop [n (.-length lines)]
      (let [m (.slice lines 0 n) b (encode-text (js/JSON.stringify (js/Object.assign #js {:m m :a ids :e eras} more)))]
        (if (and (> (.-length b) MOST-TEXT) (pos? n))
          (recur (dec n))
          #js {:bytes b :ids (.map m #(aget % 0)) :eras eras})))))
(defn- padded "Its size tells only whether it is small, middle or large." [body sizes]
  (let [out (js/Uint8Array. (or (.find sizes #(<= (.-length body) %)) LARGE))] (.set out body) out))
(defn- sized [b] #js [(bit-shift-right (.-length b) 8) (bit-and (.-length b) 255)])
(defn- read-text [b at]
  (let [n (+ (* 256 (aget b at)) (aget b (inc at)))] (js/JSON.parse (.decode plain (.slice b (+ at 2) (+ at 2 n))))))

;; ---------- proofs ----------
(defn- oath "What is signed: this planet takes part in the talk with this secret. The caller also says with whom." [kind address other ver hash]
  (joined (head kind 0) world-mark (unspell address) (if other (unspell other) nobody) (four ver) hash))
(defn- swear [kind other hash]
  (let [mine (own-keys) pair (day-key)]
    (joined (sign pair (oath kind (.-address mine) other (.-v (.-k mine)) hash)) (.-pk pair) (papers))))
(defn- sworn? "The key and its version, if that planet signed this." [kind address other hash b]
  (let [lists-at (+ SIGNATURE KEY)]
    (when (>= (.-length b) (+ lists-at 110))
      (when-let [is (proven address (.slice b SIGNATURE lists-at) (.slice b lists-at))]
        (when (valid? (.-pk is) (oath kind address other (.-v is) hash) (.slice b 0 SIGNATURE)) is)))))

;; ---------- a talk ----------
(defn- say-in "One message at a time, because a busy connection drops what comes on top." [talk & parts] (.push (.-out talk) (apply joined parts)))
(defn- introduce-post [talk]
  (put! talk told (now))
  (say-in talk #js [1] (unspell (.-address (own-keys))) (swear 9 (.-address talk) (.-hash talk))))
(defn- say-letters [talk]
  (let [t (letter-text (letters-of (.-address talk)) (.-got talk) (words-for (.-address talk))) n (inc (.-n talk))]
    (put! talk n n told (now) eras (.join (.-eras t)))
    (say-in talk (padded (joined #js [2 (if (.-caller talk) 1 0)] (four n) (sized (.-bytes t)) (.-bytes t)) SIZES))))
(defn- keep-epoch "For the node, unless the last one is still young and both sides have it." [talk]
  (let [a (.-address talk) mine (.-address (own-keys)) r (letters-of a) e (aget (readable r) 0)]
    (when-not (and e (< (- (js/Date.now) (.-t e)) 6e5) (.includes (.-p r) (.-i e)))
      (let [e (if (.-caller talk) (new-epoch (.-hash talk) mine a mine (.-v talk)) (new-epoch (.-hash talk) a mine mine (.-v talk)))]
        (change-letters a (fn [r] (put! r e (.concat (.-e r) #js [e]))))))))
(defn- hear-letters [talk b]
  (when (and (> (.-length b) 8) (= (aget b 1) (if (.-caller talk) 0 1)) (> (four-at b 2) (.-heard talk)))
    (let [first-one (zero? (.-heard talk)) o (read-text b 6) a (.-address talk)]
      (put! talk heard (four-at b 2))
      ;; Both know now that the other one holds the secret.
      (when first-one (keep-epoch talk))
      (let [owed (some? (names/owed-to a)) word (hear-words a (.-h o) (.-i o))]
        (if (= word :old) (.set behind-us a (now)) (.delete behind-us a))
        (when (and owed (nil? (names/owed-to a))) (set! (.-tries talk) 0)) ; my name is there
        (put! talk owes (= word :answer)))
      (when-let [news (take-letters a (.-m o) (.-a o) (.-e o) nil)]
        (put! talk got (.-here news))
        (when (or first-one (pos? (.-sent news))) (set! (.-tries talk) 0))
        (when (pos? (.-sent news)) (.delete rings a))
        (when (pos? (.-new news)) (letter-came a (.-new news)))
        ;; They wait for a word that it is here. Each side says at least one, so that both know of the epoch.
        (when (or first-one (.-owes talk) (pos? (.-length (or (.-m o) #js [])))) (say-letters talk))))))
(defn- in-force? "Has neither side new keys since this talk began? Whoever stole a device may still be in it." [talk]
  (and (= (.-w talk) (.-v (.-k (own-keys))))
       (or (nil? (.-address talk)) (>= (.-v talk) (or (some-> (known-friend (.-address talk)) .-v) 0)))))
(defn- hear-caller [talk b]
  (let [address (spell (.slice b 1 33)) is (sworn? 9 address (.-address (own-keys)) (.-hash talk) (.slice b 33)) row (known-friend address)]
    (cond
      (or (nil? is) (= address (.-address (own-keys)))) nil
      (nil? row) (say-in talk #js [9])
      (blocked? address) (put! talk used -1e9)      ; without a word
      :else (do (file-planet address (.-n row) (.-v is))
                (put! talk address address v (.-v is) tries 0)
                (.set posts address talk)
                (say-letters talk)))))
(defn- in-bounds? "A few messages a second at most." [talk]
  (let [t (now) left (min 12 (+ (.-left talk) (/ (- t (.-used talk)) 300)))]
    (put! talk used t left (if (>= left 1) (dec left) left))
    (>= left 1)))
(defn- hear-post [talk b]
  (when (and (.has rooms talk) (in-bounds? talk) (in-force? talk))
    (case (aget b 0)
      ;; Checking a name takes time, so a caller has three tries.
      1 (when (and (nil? (.-address talk)) (> (.-length b) 33) (< (.-tries talk) 3) (afford?))
          (put! talk tries (inc (.-tries talk)))
          (hear-caller talk b))
      2 (when (.-address talk) (.delete strangers (.-address talk)) (hear-letters talk b))
      9 (when (.-caller talk) (.set strangers (.-address talk) (now)) (put! talk used -1e9))
      nil)))
(defn- ^:async begin-post "Opens the sealed topic of a talk." [secret pk box more]
  (let [hash (sha3 mark pk box secret)
        talk (js/Object.assign #js {:hash hash :code (spell hash) :born (now) :w (.-v (.-k (own-keys))) :eras "" :used (now) :told 0 :tries 0 :n 0 :heard 0 :got #js [] :left 12 :out #js []} more)]
    (.add rooms talk)
    (await (open-door (.-code talk) #(attempt (hear-post talk %)) space))
    talk))
(defn- end-post [talk]
  (.delete rooms talk)
  (when (identical? (.get posts (.-address talk)) talk) (.delete posts (.-address talk)))
  (close-lane (.-code talk)))

;; ---------- at the door ----------
(defn- patient-now? []
  (let [t (now)]
    (sets! patience (min 6 (+ patience (/ (- t patience-at) 1500))), patience-at t)
    (when (and (>= patience 1) (< (.-size rooms) 40)) (set! patience (dec patience)) true)))
;; Whoever knows our planet may call, also a crowd without names. Friends of an earlier talk
;; add a word that only the two of us can make, so they do not have to wait in that crowd.
(defn- ring-word [e pk-hash] (.slice (sha3 (encode-text "umbra/m1/ring") (unspell (.-b e)) pk-hash) 0 16))
(defonce ^:private rung (js/Set.))       ; the last calls: nobody needs the same one answered twice
(defn- new-ring? [b]
  (let [key (.join (.slice b 1 33))]
    (when-not (.has rung key)
      (.add rung key)
      (when (> (.-size rung) 500) (.delete rung (.. rung values next -value)))
      true)))
(defn- old-friend? [pk word]
  (let [h (sha3 pk)] (.some (letter-rows) (fn [r] (and (not= (.-q r) 2) (.some (readable r) #(same? word (ring-word % h))))))))
(defn- ^:async ring "Calls at a door." [address]
  (let [c (or (.get rings address) #js {:n 0})]
    (put! c at (now) n (inc (.-n c)))
    (.set rings address c)
    (let [pair (await (wing-pair))]
      (put! c pair pair checked 0)
      (let [r (letters-of address) e (or (write-epoch r) (aget (readable r) 0))]
        (seal address (joined #js [10] (.-pk pair) (if e (ring-word e (sha3 (.-pk pair))) (random-bytes 16))))))))
(defn- ^:async answer-ring "Somebody wants to write to us, and has not said who." [pk]
  (let [mine turn e (await (wing-enclose pk))]
    (let [talk (when (and e (= mine turn)) (await (begin-post (.-secret e) pk (.-box e) #js {})))]
      (when talk
        (if (= mine turn)
          (seal (.-address (own-keys)) (joined #js [11] (.slice (sha3 pk) 0 16) (.-box e) (swear 8 nil (.-hash talk))))
          (end-post talk))))))
(defn- ^:async take-ring-answer [address b]
  (let [c (.get rings address) pair (when c (.-pair c)) box-at 17 oath-at (+ box-at 1120)]
    ;; Whoever hears the call can answer nonsense, and checking that takes time.
    (when (and pair (same? (.slice b 1 box-at) (.slice (sha3 (.-pk pair)) 0 16)) (< (.-checked c) 5) (afford?))
      (put! c checked (inc (.-checked c)))
      (let [mine turn box (.slice b box-at oath-at) secret (await (wing-disclose pair box)) hash (sha3 mark (.-pk pair) box secret)
            is (sworn? 8 address nil hash (.slice b oath-at)) row (known-friend address)]
        (when (and is row (= mine turn) (identical? (.-pair c) pair))
          (put! c pair nil at (now))
          (file-planet address (.-n row) (.-v is))
          (let [talk (await (begin-post secret (.-pk pair) box #js {:caller true :address address :v (.-v is)}))]
            (if (= mine turn)
              (do (.set posts address talk) (introduce-post talk))
              (end-post talk))))))))
(defn- soon "They are here: call again in a moment. Not all at once, or the door is too busy." [address]
  (when-let [c (.get rings address)]
    (when (> (- (now) (.-at c)) 3000) (put! c n 1 at (- (now) (* 4500 (js/Math.random)))))))
(set! passport/hear-post-call
      (fn [address b]
        (let [own (= address (.-address (own-keys)))]
          (case (aget b 0)
            10 (when (and own (= (.-length b) 1233) can-write (letters-on?) (flying?) (new-ring? b) (or (patient-now?) (and (< (.-size rooms) 60) (old-friend? (.slice b 1 1217) (.slice b 1217)))))
                 (.catch (answer-ring (.slice b 1 1217)) (fn [])))
            11 (when (> (.-length b) 6500) (.catch (take-ring-answer address (.slice b)) (fn [])))
            12 (when-not own (soon address))
            nil))))

;; ---------- what waits at a node ----------
;; 21, number, twelve random bytes, then AES-GCM over length, JSON and zeros.
(defonce ^:private busy-with nil)        ; the box that is open: code and since when
(defonce ^:private stops #js [])         ; boxes to look into, [address epoch]
(defonce ^:private round-at -1e6)
(defonce ^:private stop-at 0)
(defonce ^:private hurry-at -1e6)
(defonce ^:private reading false)        ; writing and reading take turns
(defonce ^:private tired (js/Map.))      ; boxes that could not be written: until when to leave them alone, and n
(defonce ^:private checked-boxes (js/Map.)) ; when we last saw that our copy is still there
(defonce ^:private spoilt (js/Map.))     ; copies that did not open, so that nobody makes us try them for ever
(defonce ^:private hurried nil)          ; the planet whose page is open is asked more often
(defn follow-post [address] (set! hurried address))

(defn- box-of [e writer] (str "letters/" (.-b e) "/" (.slice writer 0 10)))
(defn- note-of [code n] (encode-text (str code "/" n)))
(defn- ^:async copy-key [raw] (await (.importKey js/crypto.subtle "raw" raw "AES-GCM" false #js ["encrypt" "decrypt"])))
(defn- done-with [code] (close-box code) (when (and busy-with (= (.-code busy-with) code)) (set! busy-with nil)))
(defn- epoch-in [a i] (.find (.-e (letters-of a)) #(= (.-i %) i)))
(defn- with-epoch "A change of one epoch in a row." [r i f] (put! r e (.map (.-e r) #(if (= (.-i %) i) (f (js/Object.assign #js {} %)) %))))
(defn- give-up-on "The node does not take it: it is full, or somebody else has put a lock there. Later perhaps." [a i code]
  (done-with code)
  (let [n (inc (or (some-> (.get tired code) .-n) 0)) e (epoch-in a i)]
    (.set tired code #js {:n n :until (+ (now) (min 36e5 (* 6e4 (bit-shift-left 1 (min n 10)))))})
    ;; A box of old keys that can not be emptied is given up.
    (when (and e (> n 3) (not (good-epoch? a e))) (change-letters a (fn [r] (with-epoch r i #(put! % s "" c (inc (.-c %)))))))))
(defn- here-of "Ids to confirm at the node, whichever epoch they came in." [r] (.slice (arr (js/Set. (.flatMap (.-e r) #(.-y %)))) 0 80))
(defn- wish-of "What our copy in this epoch should say, as text. Empty: nothing at all." [r e]
  (if (or (not (identical? e (write-epoch r))) (= (.-q r) 2))
    ""
    (let [ids (here-of r) t (letter-text r ids nil)]
      (if (and (= (.-s e) "") (zero? (.-length (.-ids t))) (zero? (.-length ids))) "" (js/JSON.stringify #js [(.-ids t) ids (.-eras t) node])))))

(defn left-at-node? "Is everything that waits for this planet also there?" [a]
  (let [r (letters-of a) e (write-epoch r)] (boolean (and e (not= node "") (.endsWith (.-s e) (str (js/JSON.stringify node) "]")) (.every (waiting-for r) #(.includes (.-s e) (aget % 0)))))))

(defn- ^:async open-copy "Reads what they left." [a i code b]
  (let [e (epoch-in a i) n (four-at b 1) at (when e (aget (.-r e) 0))]
    (when (and e (<= at n (+ at 2000)) (not= (.get spoilt code) (.join (.slice b 5 17))))
      (.set spoilt code (.join (.slice b 5 17))) ; until it did open
      (let [key (step-on (from-base64 (aget (.-r e) 1)) (- n at))
            text (js/Uint8Array. (await (.decrypt js/crypto.subtle #js {:name "AES-GCM" :iv (.slice b 5 17) :additionalData (note-of code n)}
                                                  (await (copy-key (letter-key key n))) (.slice b 17))))
            o (read-text text 0) offered (js/Set. (.map (or (.-m o) #js []) #(aget % 0))) next (base64 (step-on key 1))
            now-e (epoch-in a i)]
        (.delete spoilt code)
        ;; Another copy may have come in meanwhile, and the planet may be another one.
        (when (and now-e (<= (aget (.-r now-e) 0) n))
          (let [news (take-letters a (.-m o) (.-a o) (.-e o)
                                   (fn [r] (with-epoch r i (fn [e]
                                                             (let [here (.filter (arr offered) (fn [id] (.some (.-g r) (fn [g] (= (aget g 0) id)))))
                                                                   ;; What was refused is still in there, so the key for it stays.
                                                                   r (if (= (.-length here) (.-size offered)) #js [(inc n) next] #js [n (base64 key)])]
                                                               (if (and (= (.join r) (.join (.-r e))) (= (.join here) (.join (.-y e)))) e (put! e r r y here x (inc (.-x e)))))))))]
            (when (and news (pos? (.-new news))) (letter-came a (.-new news)))))))))
(defn- ^:async leave-copy "Puts our letters into our box, sealed with the next key. old is what is in there now." [a i code old]
  (let [r (letters-of a) e (epoch-in a i) text (when e (wish-of r e))]
    (cond
      (nil? e) (done-with code)
      (= text "") (if old
                    (do (set! (.-text busy-with) "") (put-in-box code (js/Uint8Array. 0)))
                    (do (change-letters a (fn [r] (with-epoch r i #(put! % s "" c (inc (.-c %)))))) (done-with code)))
      ;; Only a look whether it is still there.
      (and old (= text (.-s e)) (>= (inc (four-at old 1)) (aget (.-o e) 0))) (do (.set checked-boxes code (now)) (done-with code))
      :else
      (let [at (aget (.-o e) 0)
            ;; A linked device, or this one before it lost its last seconds, may have used some keys already.
            n (if old (max at (inc (four-at old 1))) at)]
        (if (> (- n at) 2000)
          (give-up-on a i code)
          (let [key (step-on (from-base64 (aget (.-o e) 1)) (- n at)) iv (random-bytes 12) t (.-bytes (letter-text r (here-of r) nil))
                body (js/Uint8Array. (- LARGE 33))]
            (.set body (joined (sized t) t))
            (let [box (js/Uint8Array. (await (.encrypt js/crypto.subtle #js {:name "AES-GCM" :iv iv :additionalData (note-of code n)}
                                                       (await (copy-key (letter-key key n))) body)))]
              (when (and busy-with (= (.-code busy-with) code))
                (put! busy-with text text next #js [(inc n) (base64 (step-on key 1))])
                (put-in-box code (joined #js [21] (four n) iv box))))))))))
(defn- box-left "The node has it." [a i code]
  (let [text (.-text busy-with) next (.-next busy-with)]
    (done-with code)
    (.delete tired code)
    (.set checked-boxes code (now))
    (change-letters a (fn [r] (with-epoch r i #(do (when next (set! (.-o %) next)) (put! % s text c (inc (.-c %)))))))))

(defn- visit-box [a e writing]
  (let [mine (.-address (own-keys)) code (box-of e (if writing mine a)) i (.-i e) t turn here? #(and (= t turn) busy-with (= (.-code busy-with) code))]
    (set! busy-with #js {:code code :at (now)})
    (if writing
      (open-box code (.-u e)
                (fn [b kept] (when (and kept (here?) (not (.-text busy-with))) (.catch (leave-copy a i code (when (and b (= (aget b 0) 21)) b)) #(done-with code))))
                #js {:done #(when (here?) (box-left a i code)) :lost #(when (here?) (give-up-on a i code))})
      (open-box code ""
                (fn [b kept]
                  (when (and kept (here?))
                    (done-with code)
                    (cond
                      (and b (= (aget b 0) 21) (= (.-length b) LARGE)) (.catch (open-copy a i code b) (fn []))
                      ;; They took their copy away, so nothing in it waits for a word from us.
                      (and (nil? b) (epoch-in a i) (pos? (.-length (.-y (epoch-in a i)))))
                      (change-letters a (fn [r] (with-epoch r i #(put! % y #js [] x (inc (.-x %)))))))))
                nil))))
(defn- keep-copies "One box at a time, about every second." []
  (let [t (now)]
    (when (and busy-with (> (- t (.-at busy-with)) 30000)) (done-with (.-code busy-with)))
    (when (and (nil? busy-with) (not= node "") (> (- t stop-at) 900))
      (set! stop-at t)
      (let [rows (.filter (letter-rows) #(pos? (.-length (.-e %))))
            _ (set! radio/linger (if (pos? (.-length rows)) 35000 0)) ; the next round comes sooner than that
            mine (.-address (own-keys))
            due? (fn [r e]
                   (let [code (box-of e mine) rest (.get tired code)]
                     (and (not (and rest (< t (.-until rest))))
                          (or (not= (wish-of r e) (.-s e))
                              ;; A node may lose a copy. While something waits there, look now and then.
                              (and (not= (.-s e) "") (pos? (.-length (waiting-for r))) (> (- t (or (.get checked-boxes code) -1e9)) 6e5))))))
            due (some (fn [r] (some (fn [e] (when (due? r e) [r e])) (.-e r))) rows)
            stops-at (fn [rows] (.flatMap (.filter rows #(and (known-friend (.-a %)) (not= (.-q %) 2))) (fn [r] (.map (.slice (readable r) 0 3) (fn [e] #js [(.-a r) (.-i e)])))))]
        (when (letters-on?)
          (when (and (zero? (.-length stops)) (> (- t round-at) 30000)) (sets! round-at t, stops (stops-at rows)))
          (when (and hurried (> (- t hurry-at) 5000)) (sets! hurry-at t, stops (.concat (stops-at (.filter rows #(= (.-a %) hurried))) stops))))
        (set! reading (not reading))
        (if (and due (or reading (zero? (.-length stops))))
          (visit-box (.-a (first due)) (second due) true)
          (when-let [[a i] (.shift stops)] (when-let [e (epoch-in a i)] (visit-box a e false))))))))

;; ---------- all the time ----------
(defonce ^:private hello-at -1e6)        ; when we last said at our own door that we are here
(defonce ^:private hellos 0)
(defn- in-turns "Not more than 24 doors at a time. Who is close by goes first, the others change every few minutes." [all]
  (let [n (.-length all) from (if (> n 24) (js-mod (* 24 (js/Math.floor (/ (now) 24e4))) n) 0)]
    (.slice (if (> n 24) (arr (js/Set. (.concat (.filter all present?) (.slice all from) all))) all) 0 24)))
(defn- name-waits? "Has my name, or that it is taken back, still to go there? An older game is asked again after an hour." [a]
  (and (known-friend a) (not (blocked? a)) (> (- (now) (or (.get behind-us a) -1e9)) 36e5)))
(defn- to-call "Planets that something waits for, the latest message first, and then names." []
  (if (and can-write (flying?) (shown?))
    (let [letters (.map (.sort (.filter (letter-rows) #(and (not= (.-q %) 2) (known-friend (.-a %)) (pos? (.-length (waiting-for %)))))
                               (fn [a b] (- (aget (.at (.-m b) -1) 1) (aget (.at (.-m a) -1) 1))))
                        #(.-a %))]
      (in-turns (arr (js/Set. (.concat letters (.filter (names-owed) name-waits?))))))
    #js []))
(defonce ^:private wanted #js [])
(set! passport/more-doors (fn [] wanted))
(defn- pause-of "How long to wait before the next call at a door where nobody answers." [n] (case n 0 0, 1 5000, 2 20000, 180000))
(defonce ^:private hushed (js/Set.))    ; pilots whose bubbles are off because their planet is blocked
(defn- hush-blocked []
  (.forEach pilots (fn [p]
                     (let [id (.-id p) off (boolean (and (.-planet p) (not (.-twin p)) (blocked? (.-card p))))]
                       (when (not= off (.has hushed id))
                         (if off (do (.add hushed id) (.add mutes id)) (do (.delete hushed id) (.delete mutes id))))))))
(defn carry-letters "Called about ten times a second." []
  (let [t (now) flying (and (flying?) (shown?))]
    (hush-blocked)
    (set! wanted (to-call))
    (doseq [talk (arr rooms)]
      (cond
        (or (not flying) (not (in-force? talk)) (if (.-address talk) (> (- t (.-used talk)) 90000) (> (- t (.-born talk)) 15000))
            (and (.-address talk) (or (not (known-friend (.-address talk))) (blocked? (.-address talk))))) (end-post talk)
        (pos? (.-length (.-out talk))) (seal (.-code talk) (.shift (.-out talk)))
        (nil? (.-address talk)) nil
        ;; Our name got lost on the way, or the whole call did.
        (and (.-caller talk) (zero? (.-heard talk)) (> (- t (.-told talk)) 3000))
        (if (< (.-tries talk) 2) (do (put! talk tries (inc (.-tries talk))) (introduce-post talk)) (end-post talk))
        ;; Another talk brought an epoch, and they have to know that it is here.
        (and (pos? (.-heard talk)) (> (- t (.-told talk)) 1000) (not= (.-eras talk) (.join (eras-of (letters-of (.-address talk)))))) (say-letters talk)
        ;; What they do not have yet is said again. If they fell silent, a new call has to find them.
        (and (pos? (.-heard talk)) (.includes wanted (.-address talk)) (> (- t (.-told talk)) (if (.-fresh talk) 0 3000)))
        (if (< (.-tries talk) 4) (do (put! talk tries (inc (.-tries talk)) fresh false) (say-letters talk))
              ;; They hear us and do not take it, or they are gone.
              (do (end-post talk) (when-let [c (.get rings (.-address talk))] (set! (.-at c) (now)))))))
    (when flying
      (when (and (.has lanes (.-address (own-keys))) (> (- t hello-at) (if (< hellos 2) 4000 150000)))
        (sets! hello-at t, hellos (inc hellos))
        (seal (.-address (own-keys)) (joined #js [12])))
      (doseq [a wanted]
        (when (and (not (.has posts a)) (.has lanes a))
          (let [c (.get rings a)]
            (when (or (nil? c) (> (- t (.-at c)) (if (and (present? a) (< (.-n c) 4)) 5000 (pause-of (.-n c)))))
              (.catch (ring a) (fn []))))))
      (keep-copies))
    (doseq [a (arr (.keys rings))] (when-not (.includes wanted a) (.delete rings a)))))
(defn unanswered? "They are close by and do not answer." [a] (let [c (.get rings a)] (and c (> (.-n c) 2) (present? a))))
(defn post-now "Something new was written: say it at once." [address]
  (when-let [talk (.get posts address)] (put! talk tries 0 fresh true))
  (when-let [c (.get rings address)] (when (> (- (now) (.-at c)) 3000) (put! c n 0)))
  (set! round-at -1e6))

;; Whom we wrote to, muted, trust or owe is not pushed out of the planets we know.
(set! met/dear?
      (fn [a] (let [l (letters-of a) r (row-of a)]
                (or (friend? a) (= (.-k l) 1) (pos? (.-q l)) (pos? (.-c r)) (pos? (.-length (.-m r)))))))

;; Another planet of ours is home. A talk that goes on would tell the other side that both are ours.
(set! passport/put-down
      (fn []
        (doseq [talk (arr rooms)] (end-post talk))
        (doseq [m [rings strangers behind-us tired checked-boxes spoilt]] (.clear m))
        (when busy-with (done-with (.-code busy-with)))
        (sets! turn (inc turn), hello-at -1e6, hellos 0, wanted #js [], stops #js [], round-at -1e6, hurried nil)))
(.then (wing?) #(set! can-write %))
