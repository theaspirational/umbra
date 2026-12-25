;; SPDX-License-Identifier: MPL-2.0
(ns umbra.letters
  "Private messages as they are kept: one row for each planet that yours writes
  with. How they get there is in post.cljs, the page is in mail.cljs.

  Every planet of yours has a drawer of its own, as with promises: a friend of
  one must not hear anything of the other. A row can be joined with a copy of it
  from a linked device in any order and as often as one likes, and nothing gets
  lost or doubled by it. It never goes into the file with your planet, because
  that file is made to be handed on."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [arr check-sum encode-text random-bytes read-json save-local tidy]]
            [umbra.chain :as chain :refer [token]]
            [umbra.keys :refer [own-keys spell unspell four]]
            [umbra.lang :refer [min max attempt put!]]
            [umbra.lattice :refer [sha3]]
            [umbra.met :refer [planets]]
            [umbra.sky :refer [base64 from-base64]]
            [umbra.state :refer [home others gone]]))

(def KEEP "Messages that stay in one conversation. Older ones go." 100)
(def LONGEST "Characters of a message." 400)
(def QUEUE "Messages that may wait for one planet." 40)
(def UNASKED "What a planet that you never wrote to may send before you answer." 3)
(def ^:private PEOPLE 200)
(def ^:private ROOM "Characters that all letters may take. The browser gives five million for the whole game." 800000)
(def ^:private IDS 64)

;; A row: a their address; m messages [id, time, 1 if mine, state, text], where the state
;; of mine is 0 waits, 1 they have it, and of theirs 0 new, 1 read; g the last ids that came
;; from them [id, time]; q 0, 1 muted, 2 blocked, and qt when; z messages up to this time
;; were deleted; k 1 once I answered; p epochs that they can read, and pt when they said so;
;; e epochs.
;; An epoch is what two planets keep of a talk, so that one can leave something for the
;; other at a node: i its name, t when, v and w the versions of their and my keys, b where
;; its boxes are, u what lets me replace my copy, o the number of my next copy and the key
;; for it, s what my copy there says, c how often these two changed, r the number and key of
;; their next copy, y the ids in the last one that I read, x how often these two changed.
(defn new-row-of [a] #js {:a a :m #js [] :g #js [] :q 0 :qt 0 :z 0 :k 0 :p #js [] :pt 0 :e #js []})

(defn- whole [v top] (let [n (js/Number v)] (if (int? n) (min top (max 0 n)) 0)))
(defn letter-id? [s] (and (string? s) (.test (js/RegExp. "^[0-9a-z]{10}$") s)))
(defn- some-of [v f most] (.filter (.map (if (array? v) (.slice v 0 most) #js []) #(attempt (f %))) some?))
(defn- by-time [a b] (let [d (- (aget a 1) (aget b 1))] (if (zero? d) (compare (.join a) (.join b)) d)))
(defn waits? "One of mine that they do not have yet." [l] (and (= (aget l 2) 1) (zero? (aget l 3))))

(defn- read-end [v] (when (= (.-length (from-base64 (aget v 1))) 32) #js [(whole (aget v 0) 4294967295) (aget v 1)]))
(defn- read-epoch [e]
  (when (and (letter-id? (.-i e)) (unspell (.-b e)) (read-end (.-o e)) (read-end (.-r e)))
    #js {:i (.-i e) :t (whole (.-t e) 1e14) :v (whole (.-v e) 4294967295) :w (whole (.-w e) 4294967295) :b (.-b e)
         :u (if (string? (.-u e)) (.slice (.-u e) 0 44) "") :c (whole (.-c e) 1e9) :x (whole (.-x e) 1e9)
         :o (read-end (.-o e)) :r (read-end (.-r e)) :s (if (string? (.-s e)) (.slice (.-s e) 0 3000) "")
         :y (some-of (.-y e) #(when (letter-id? %) %) QUEUE)}))
(defn- in-order "The newest messages, and all that still wait." [m z]
  (let [all (.sort (.filter m #(> (aget % 1) z)) by-time) from (- (.-length all) KEEP)]
    (.filter all (fn [l i] (or (>= i from) (waits? l))))))
(defn- few-epochs "The three newest, and those that left something at a node." [e]
  (.slice (.filter (.sort (.slice e) #(let [d (- (.-t %2) (.-t %1))] (if (zero? d) (compare (.-i %1) (.-i %2)) d))) (fn [e i] (or (< i 3) (not= (.-s e) "")))) 0 8))
(defn- read-row-of "A row from this browser or a linked device, or nil." [r]
  (attempt
   (when (unspell (.-a r))
     (let [z (whole (.-z r) 1e14)]
       #js {:a (.-a r)
            :m (in-order (some-of (.-m r) (fn [[id t mine state text]]
                                            (when (and (letter-id? id) (string? text)) #js [id (whole t 1e14) (if (= mine 1) 1 0) (if (= state 1) 1 0) (tidy text LONGEST)])) 400) z)
            :g (some-of (.-g r) (fn [[id t]] (when (letter-id? id) #js [id (whole t 1e14)])) IDS)
            :q (whole (.-q r) 2) :qt (whole (.-qt r) 1e14) :z z :k (whole (.-k r) 1)
            :p (some-of (.-p r) #(when (letter-id? %) %) 8) :pt (whole (.-pt r) 1e14)
            :e (few-epochs (some-of (.-e r) read-epoch 16))}))))

;; ---------- two copies of a row ----------
(defn- some-gap "The difference, or nil if there is none." [a b] (let [d (- a b)] (when-not (zero? d) d)))
(defn- united "Everything from both lists, by name. Of two with one name f makes one." [a b name-of f]
  (let [all (js/Map.)]
    (doseq [x (.concat a b)] (let [id (name-of x) old (.get all id)] (.set all id (if old (f old x) x))))
    (arr (.values all))))
;; Whatever ties has to be decided the same way on both devices, or they send for ever.
(defn- by-text [a b] (compare (js/JSON.stringify a) (js/JSON.stringify b)))
(defn- one-line [a b]
  (let [l (.slice (if (neg? (or (some-gap (aget a 1) (aget b 1)) (compare (aget a 4) (aget b 4)))) b a))]
    (aset l 3 (max (aget a 3) (aget b 3)))
    l))
(defn- one-epoch [a b]
  (let [mine (fn [e] #js {:o (.-o e) :s (.-s e) :c (.-c e)}) theirs (fn [e] #js {:r (.-r e) :y (.-y e) :x (.-x e)})
        later (fn [n part] (if (neg? (or (some-gap (n a) (n b)) (by-text (part a) (part b)))) (part b) (part a)))
        base (if (neg? (or (some-gap (.-t b) (.-t a)) (by-text (.-u a) (.-u b)))) b a)]
    (js/Object.assign #js {} base (later #(.-c %) mine) (later #(.-x %) theirs))))
(defn- last-ids [g] (.slice (.sort g #(by-time %2 %1)) 0 IDS))
(defn join-letters "What two devices know of one conversation. The order of the two does not matter." [a b]
  (let [z (max (.-z a) (.-z b))
        rule (if (neg? (or (some-gap (.-qt a) (.-qt b)) (- (.-q a) (.-q b)))) b a)
        told (if (neg? (or (some-gap (.-pt a) (.-pt b)) (compare (.join (.-p a)) (.join (.-p b))))) b a)]
    #js {:a (.-a a) :m (in-order (united (.-m a) (.-m b) #(str (aget % 0) (aget % 2)) one-line) z) :g (last-ids (united (.-g a) (.-g b) #(aget % 0) #(if (pos? (by-time %1 %2)) %1 %2)))
         :q (.-q rule) :qt (.-qt rule) :z z :k (max (.-k a) (.-k b)) :p (.-p told) :pt (.-pt told)
         :e (few-epochs (united (.-e a) (.-e b) #(.-i %) one-epoch))}))

;; ---------- the drawers ----------
(defonce ^:private drawers nil)          ; id of a planet to its rows by address, and whether anybody may write to it
(defn- read-drawer [o]
  (let [rows (js/Map.)]
    (doseq [r (some-of (some-> o .-rows) read-row-of PEOPLE)] (.set rows (.-a r) r))
    #js {:rows rows :on (if (= (some-> o .-on) 0) 0 1) :ot (whole (some-> o .-ot) 1e14)}))
(defn- drawer-of [id]
  (when (nil? drawers)
    (set! drawers (js/Map.))
    (let [all (attempt (read-json "letters"))]
      (when (and all (object? all)) (doseq [[id o] (js/Object.entries all)] (.set drawers id (read-drawer o))))))
  (when-not (.has drawers id) (.set drawers id (read-drawer nil)))
  (.get drawers id))
(defn- share-drawer [id] (let [d (drawer-of id)] #js {:on (.-on d) :ot (.-ot d) :rows (.sort (arr (.values (.-rows d))) #(compare (.-a %1) (.-a %2)))}))
(defn- all-drawers "Everything as text." []
  (let [all #js {}]
    (doseq [id (arr (.keys drawers))] (let [d (share-drawer id)] (when (or (pos? (.-length (.-rows d))) (pos? (.-ot d))) (aset all id d))))
    (js/JSON.stringify all)))
(defn- save-drawers "False if this browser has no room." [] (and (not gone) (save-local "letters" (all-drawers))))
(defn- make-room "Too much was written: the longest conversation loses its older half. Linked devices do the same when they hear of it." []
  (loop [tries 40]
    (when (and (pos? tries) (> (count (all-drawers)) ROOM))
      (let [rows (.flatMap (arr (.values drawers)) (fn [d] (.map (arr (.values (.-rows d))) (fn [r] #js [d r (count (js/JSON.stringify (.-m r)))]))))
            [d r] (.reduce rows #(if (> (aget %2 2) (aget %1 2)) %2 %1))
            old (.filter (.-m r) #(not (waits? %))) first-waiting (.reduce (.filter (.-m r) waits?) #(min %1 (aget %2 1)) js/Infinity)
            z (when (> (.-length old) 1) (min (dec first-waiting) (aget (aget old (bit-shift-right (.-length old) 1)) 1)))]
        (when (and z (some #(<= (aget % 1) z) (.-m r)))
          (.set (.-rows d) (.-a r) (js/Object.assign #js {} r #js {:z z :m (.filter (.-m r) #(or (waits? %) (> (aget % 1) z)))}))
          (recur (dec tries)))))))

;; Every change makes a new row, so the number of one can be kept.
(defonce ^:private marks (js/WeakMap.))
(defn letter-mark "One number for a row." [r]
  (or (.get marks r)
      (let [n (check-sum (encode-text (js/JSON.stringify #js [(.-a r) (.-m r) (.map (.-g r) #(aget % 0)) (.-q r) (.-qt r) (.-z r) (.-k r) (.-p r) (.-pt r) (.-e r)])))]
        (.set marks r n)
        n)))
(defonce letters-changed (fn []))        ; the page listens here
(defonce letters-told (fn [_ _]))        ; and the linked devices: id of the planet, a row with what is new
(defn letters-of "The row of a planet, an empty one if there is none." [a] (or (.get (.-rows (drawer-of (.-id home))) a) (new-row-of a)))
(defn letter-rows [] (arr (.values (.-rows (drawer-of (.-id home))))))
(defonce ^:private counted nil)          ; new messages of a planet [id number], so that no frame has to count them
(defn- put-row "Files a row in place of the one before. False if there was no room, and then nothing has changed." [id r]
  (set! counted nil)
  (let [rows (.-rows (drawer-of id)) old (.get rows (.-a r))]
    (when (and (nil? old) (>= (.-size rows) PEOPLE)) ; an empty one makes room
      (when-let [idle (.find (arr (.values rows)) #(and (zero? (.-length (.-m %))) (zero? (.-q %))))] (.delete rows (.-a idle))))
    (if (and (nil? old) (>= (.-size rows) PEOPLE))
      false
      (do (.set rows (.-a r) r)
          (make-room)
          (or (save-drawers)
              (do (if old (.set rows (.-a r) old) (.delete rows (.-a r))) false))))))
(defn- news-in "The part of a row that the one before did not have, for the other devices." [old r]
  (let [had (js/Set. (.map (.-m old) #(.join (.slice % 0 4)))) ids (js/Set. (.map (.-g old) #(aget % 0)))
        eras (js/Set. (.map (.-e old) #(js/JSON.stringify %)))]
    (js/Object.assign #js {} r #js {:m (.filter (.-m r) #(not (.has had (.join (.slice % 0 4))))) :g (.filter (.-g r) #(not (.has ids (aget % 0))))
                                    :e (.filter (.-e r) #(not (.has eras (js/JSON.stringify %))))})))
(defn change-letters "Files what f makes of the row of this planet, and tells the others. The new row, or nil." [a f]
  (let [old (letters-of a) r (f (js/Object.assign #js {} old))]
    (when r
      (put! r m (in-order (.-m r) (.-z r)) e (few-epochs (.-e r)) g (last-ids (.slice (.-g r))))
      (cond
        (= (letter-mark r) (letter-mark old)) old
        (put-row (.-id home) r) (do (letters-told (.-id home) (news-in old r)) (letters-changed) r)))))

;; ---------- writing and reading ----------
(defn known-friend "Its row among the planets we know, unless we forgot it." [a]
  (let [r (.get planets a)] (when (and r (zero? (.-x r))) r)))
(defn letters-on? "May the planets we know write to the one at home?" [] (= (.-on (drawer-of (.-id home))) 1))
(defn waiting-for "My messages that they do not have yet, the oldest first." [r] (.filter (.-m r) waits?))
(defn- last-time [r] (.reduce (.-m r) #(max %1 (aget %2 1)) (.-z r)))
(defn write-letter "Files a message of mine. True if it is there now." [a text]
  (let [text (tidy text LONGEST) r (letters-of a)]
    (boolean
     (when (and (not= text "") (known-friend a) (not= (.-q r) 2) (< (.-length (waiting-for r)) QUEUE))
       (change-letters a (fn [r] (put! r k 1 m (.concat (.-m r) #js [#js [(token 10) (max (js/Date.now) (inc (last-time r))) 1 0 text]]))))))))
(defn- filing-time "Their clock may be wrong. Nothing comes from the future, from before it was deleted, or from so long ago that it would be dropped at once." [r t now]
  (let [n (.-length (.-m r)) oldest (when (>= n KEEP) (aget (aget (.sort (.slice (.-m r)) by-time) (- n KEEP)) 1))]
    (max (inc (.-z r)) (min t now) (if oldest (inc oldest) 0))))
(defn- has-letter? [r id] (or (.some (.-g r) #(= (aget % 0) id)) (.some (.-m r) #(and (= (aget % 0) id) (zero? (aget % 2))))))
(defn take-letters
  "What came from a planet that proved itself: its messages [id time text], the
  ids of mine that it has, and the epochs that it can read. more changes the row
  in the same step. Gives how many messages were new, which of these are here now,
  and whether some of mine arrived, or nil if nothing could be kept. The other side
  forgets a message only after it heard that it is here."
  [a letters got eras more]
  (let [was (.-length (waiting-for (letters-of a)))
        open (letters-on?) list (some-of letters (fn [[id t text]] (when (and (letter-id? id) (string? text)) #js [id (whole t 1e14) (tidy text LONGEST)])) QUEUE)
        got (js/Set. (some-of got #(when (letter-id? %) %) 100)) new (atom 0) now (js/Date.now)
        r (change-letters
           a
           (fn [r]
             (doseq [[id t text] list]
               (when (and open (not= (.-q r) 2) (not (has-letter? r id))
                          (or (= (.-k r) 1) (< (.-length (.-g r)) UNASKED)))
                 (put! r g (.concat #js [#js [id now]] (.-g r)))
                 (when (not= text "")
                   (swap! new inc)
                   (put! r m (.concat (.-m r) #js [#js [id (filing-time r t now) 0 0 text]])))))
             (put! r m (.map (.-m r) #(if (and (waits? %) (.has got (aget % 0))) #js [(aget % 0) (aget % 1) 1 1 (aget % 4)] %)))
             (let [p (some-of eras #(when (letter-id? %) %) 8)]
               (when (and (array? eras) (not= (.join p) (.join (.-p r)))) (put! r p p pt (max now (inc (.-pt r))))))
             (if more (more r) r)))]
    (when r #js {:row r :new @new :here (.filter (.map list #(aget % 0)) #(has-letter? r %)) :sent (- was (.-length (waiting-for r)))})))
(defn unread-in [r] (.-length (.filter (.-m r) #(and (zero? (aget % 2)) (zero? (aget % 3))))))
(defn unread "New messages from planets that are not muted." []
  (when-not (and counted (= (aget counted 0) (.-id home)))
    (set! counted #js [(.-id home) (.reduce (letter-rows) #(if (and (zero? (.-q %2)) (known-friend (.-a %2))) (+ %1 (unread-in %2)) %1) 0)
                       (.some (letter-rows) #(pos? (.-length (.-m %))))]))
  (aget counted 1))
(defn any-letters? "Did anybody write anything?" [] (unread) (aget counted 2))
(defn mark-read [a]
  (when (pos? (unread-in (letters-of a)))
    (change-letters a (fn [r] (put! r m (.map (.-m r) #(if (zero? (aget % 2)) #js [(aget % 0) (aget % 1) 0 1 (aget % 4)] %)))))))
(defn let-write "I want to hear more of them." [a] (change-letters a #(put! % k 1)))
(defn quiet-planet "0 for all, 1 without a sound, 2 not at all." [a level] (change-letters a #(put! % q level qt (max (js/Date.now) (inc (.-qt %))))))
(defn wipe-letters "Deletes the conversation here and on linked devices, and takes back what still waits. Nil if that could not be kept." [a]
  (if (zero? (.-length (.-m (letters-of a))))
    true
    (change-letters a #(put! % z (max (js/Date.now) (last-time %))))))
(defn allow-letters [on]
  (let [d (drawer-of (.-id home))]
    (put! d on (if on 1 0) ot (max (js/Date.now) (inc (.-ot d))))
    (save-drawers)
    (letters-told (.-id home) nil)))
(defn blocked? [a] (= (.-q (letters-of a)) 2))

;; ---------- epochs ----------
(defn- label [s] (encode-text (str "umbra/m1/" s)))
(defn- later "The key after this one. There is no way back." [key] (sha3 (label "next") key))
(defn letter-key "The key for one copy." [key n] (sha3 (label "copy") key (four n)))
(defn step-on "The key n steps on." [key n] (loop [k key n n] (if (pos? n) (recur (later k) (dec n)) k)))
(defn new-epoch "What two planets keep of a talk with this hash. root itself is never written down." [hash caller answerer mine their-version]
  (let [root (sha3 (label "keep") hash (unspell caller) (unspell answerer)) first-key #(sha3 (label "first") root (unspell %))
        theirs (if (= mine caller) answerer caller)]
    #js {:i (.slice (spell (sha3 (label "name") root)) 0 10) :t (js/Date.now) :v their-version :w (.-v (.-k (own-keys)))
         :b (spell (sha3 (label "box") root)) :o #js [0 (base64 (first-key mine))] :r #js [0 (base64 (first-key theirs))] :s "" :y #js [] :c 0 :x 0 :u (base64 (random-bytes 16))}))
(defn good-epoch? "Neither side has new keys since then. Whoever stole a device had the old ones." [a e]
  (let [r (.get planets a)] (and r (>= (.-v e) (.-v r)) (= (.-w e) (.-v (.-k (own-keys)))))))

;; ---------- linked devices and files ----------
(defn- drawer-mark [id]
  (let [d (drawer-of id)]
    (.reduce (arr (.values (.-rows d))) #(bit-xor %1 (letter-mark %2)) (if (zero? (.-ot d)) 0 (check-sum (encode-text (str id (.-on d) (.-ot d))))))))
(defn- own-ids-here [] (.concat #js [(.-id home)] (arr (.keys others))))
(defn all-letters-mark "One number for the letters of all your planets." [] (.reduce (own-ids-here) #(bit-xor %1 (drawer-mark %2)) 0))
(set! chain/letters-mark #(all-letters-mark))
(defn letter-lists "Notes that say which rows are here." []
  (.flatMap (own-ids-here)
            (fn [id]
              (let [d (drawer-of id) rows (.map (arr (.values (.-rows d))) (fn [r] #js [(.slice (.-a r) 0 10) (letter-mark r)])) n (max 1 (js/Math.ceil (/ (.-length rows) 35)))]
                (js/Array.from #js {:length n} (fn [_ i] #js {:gl #js [id i n (.slice rows (* i 35) (+ (* i 35) 35)) (.-on d) (.-ot d)]}))))))
(defn rows-unlike "The rows of a planet that another device lacks or has otherwise, after its list." [id theirs]
  (.filter (arr (.values (.-rows (drawer-of id)))) #(not= (.get theirs (.slice (.-a %) 0 10)) (letter-mark %))))
(defn letter-count [id] (.. (drawer-of id) -rows -size))
(defn adopt-allowed [id on ot]
  (let [d (drawer-of id)] (when (> (whole ot 1e14) (.-ot d)) (put! d on (if (= on 0) 0 1) ot (whole ot 1e14)) (save-drawers) (letters-changed))))
(defn adopt-letters "A row, or a part of one, from a linked device." [id r]
  (when-let [r (and (or (= id (.-id home)) (.has others id)) (read-row-of r))]
    (let [old (.get (.-rows (drawer-of id)) (.-a r)) all (if old (join-letters old r) r)]
      (when (or (nil? old) (not= (letter-mark old) (letter-mark all)))
        (when (put-row id all) (when (= id (.-id home)) (letters-changed)) true)))))
(defn share-letters "All of a planet, for a shelf at a node." [id] (share-drawer id))
(defn some-letters? "Is there anything in this drawer?" [id] (let [d (drawer-of id)] (or (pos? (.. d -rows -size)) (pos? (.-ot d)))))
(defn adopt-drawer [id o] (when o (adopt-allowed id (.-on o) (.-ot o)) (doseq [r (if (array? (.-rows o)) (.-rows o) #js [])] (adopt-letters id r))))
(defn share-rules "Who is muted or blocked, for the file with the planet. No message goes in there." [id]
  (let [d (share-drawer id)]
    #js {:on (.-on d) :ot (.-ot d) :rows (.map (.filter (.-rows d) #(pos? (.-q %))) (fn [r] #js {:a (.-a r) :q (.-q r) :qt (.-qt r)}))}))
