;; SPDX-License-Identifier: MPL-2.0
(ns umbra.names
  "The name of the player, and the friends who may see it.

  Nothing in the open sky says it. It goes to one friend at a time, inside the
  talk that carries private messages (post.cljs): sealed, and only after the
  other side has proved that it is the planet the player added. Knowing a planet
  is not enough, somebody has to be added by hand.

  A name belongs to a planet, as its keys do. Every planet of yours has a name and
  friends of its own, so none of this joins two of them. Every word has a time,
  and the later one counts, on both sides and between linked devices."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [arr check-sum encode-text read-json save-local tidy]]
            [umbra.chain :as chain]
            [umbra.keys :refer [unspell]]
            [umbra.lang :refer [min max attempt put!]]
            [umbra.met :as met :refer [planets]]
            [umbra.state :refer [home others gone]]))

(def ^:private CROWD 300)
;; A row: a their address, f 1 if I added them, ft when that changed, n the name they
;; gave me, nt its time, k the time of the last word of mine that they have. k is
;; what this device knows, and linked ones do not hear of it.
(defonce ^:private books nil)            ; id of a planet to its name n, the time t of it, and the rows r by address

(defn- time-in [v] (let [n (js/Number v)] (if (and (int? n) (<= 0 n 1e14)) n 0)))
(defn plain-name "What may stand as the name of a person. The house is the mark of a proven planet and of nothing else." [s]
  (.slice (tidy (.replace (if (string? s) s "") (js/RegExp. "⌂" "g") "") 16) 0 32))
(defn- read-person [[a f ft n nt k]]
  (when (and (string? a) (unspell a)) #js {:a a :f (if (= f 1) 1 0) :ft (time-in ft) :n (plain-name n) :nt (time-in nt) :k (time-in k)}))
(defn- read-book [o]
  (let [r (js/Map.)]
    (doseq [v (if (array? (some-> o .-r)) (.slice (.-r o) 0 CROWD) #js [])] (when-let [p (attempt (read-person v))] (.set r (.-a p) p)))
    #js {:n (plain-name (some-> o .-n)) :t (time-in (some-> o .-t)) :r r}))
(defn- book-of-names [id]
  (when (nil? books)
    (set! books (js/Map.))
    (let [all (attempt (read-json "names"))]
      (when (and all (object? all)) (doseq [[id o] (js/Object.entries all)] (.set books id (read-book o))))))
  (when-not (.has books id) (.set books id (read-book nil)))
  (.get books id))
(defn- as-list [p] #js [(.-a p) (.-f p) (.-ft p) (.-n p) (.-nt p)])
(defn- people "The rows of a planet, in one order everywhere." [id] (.sort (arr (.values (.-r (book-of-names id)))) #(compare (.-a %1) (.-a %2))))
(defn- some-word? [id] (let [o (book-of-names id)] (or (pos? (.-t o)) (pos? (.. o -r -size)))))
(defn- save-names []
  (let [all #js {}]
    (doseq [id (arr (.keys books))]
      (when (some-word? id)
        (let [o (.get books id)] (aset all id #js {:n (.-n o) :t (.-t o) :r (.map (people id) #(.concat (as-list %) #js [(.-k %)]))}))))
    (and (not gone) (save-local "names" (js/JSON.stringify all)))))

(defonce names-changed (fn []))          ; the page listens here
(defonce names-told (fn [_id]))          ; and the linked devices
(defonce name-heard (fn [_address]))     ; and whatever shows the name of a planet
(defn- worth "Friends stay longest, then the planets we know." [p]
  (+ (if (= (.-f p) 1) 2e15 0) (if (some-> (.get planets (.-a p)) .-x zero?) 1e15 0) (max (.-ft p) (.-nt p))))
(defn- set-person [id p]
  (let [r (.-r (book-of-names id))]
    (.set r (.-a p) p)
    (when (> (.-size r) CROWD) (.delete r (.-a (reduce #(if (< (worth %2) (worth %1)) %2 %1) (arr (.values r))))))))
(defn- put-person "Files a row. False if there was no room, and then nothing has changed." [id p]
  (let [r (.-r (book-of-names id)) old (.get r (.-a p))]
    (set-person id p)
    (or (save-names) (do (if old (.set r (.-a p) old) (.delete r (.-a p))) false))))

;; ---------- mine ----------
(defn my-name "What friends of the planet at home call me, or \"\"." [] (.-n (book-of-names (.-id home))))
(defn- person [a] (or (.get (.-r (book-of-names (.-id home))) a) #js {:a a :f 0 :ft 0 :n "" :nt 0 :k 0}))
(defn friend? "Did I add this planet to my friends?" [a] (= (.-f (person a)) 1))
(defn friends-here "The addresses of all of them." [] (.map (.filter (people (.-id home)) #(= (.-f %) 1)) #(.-a %)))
(defn call-myself "Another name from now on, or none. True if it changed." [text]
  (let [o (book-of-names (.-id home)) s (plain-name text) n (.-n o) t (.-t o)]
    (when (not= s n)
      ;; Our clock may have been wrong when somebody heard the last one.
      (put! o n s t (reduce #(max %1 (inc (.-k %2))) (max (js/Date.now) (inc t)) (arr (.values (.-r o)))))
      (if (save-names)
        (do (names-told (.-id home)) (names-changed) true)
        (do (put! o n n t t) false)))))
(defn befriend "Adds a planet to my friends, or takes it off. False if there was no room." [a on]
  (let [p (person a)]
    (or (= on (= (.-f p) 1))
        (let [done (put-person (.-id home) (js/Object.assign #js {} p #js {:f (if on 1 0) :ft (max (js/Date.now) (inc (.-ft p)) (inc (.-k p)))}))]
          (when done (names-told (.-id home)) (names-changed))
          done))))

;; ---------- between two planets ----------
(defn owed-to
  "What that planet has to hear from me: [name, time], or nil. The time tells
  which word is the later one. Whoever is no friend any more hears that there is
  no name, but only if there was one."
  [a]
  (let [o (book-of-names (.-id home)) p (person a) on (= (.-f p) 1)
        t (if on (max (.-t o) (.-ft p)) (.-ft p)) n (if on (.-n o) "")]
    (when (and (> t (.-k p)) (or (not= n "") (pos? (.-k p)))) #js [n t])))
(defn names-owed "Every planet that has something of this kind to hear." [] (.filter (.map (people (.-id home)) #(.-a %)) owed-to))
(defn words-for "What each message of a talk says of names: h the time of their name that I have, i mine, if they lack it." [a]
  (let [p (person a) mine (owed-to a) o #js {:h (if (= (.-n p) "") 0 (.-nt p))}]
    (when mine (set! (.-i o) mine))
    o))
(defn hear-words
  "The same from a planet that has proved itself. Gives :old if its game knows
  nothing of names, :answer if it waits to hear that its name is here, else nil."
  [a h i]
  (if-not (int? h)
    :old
    (let [p (person a) k (time-in h) [n t] (if (array? i) i #js []) t (time-in t) said (pos? t)
          news (and said (or (> t (.-nt p)) (and (= t (.-nt p)) (= (.-n p) ""))))
          n (if news (plain-name n) (.-n p))]
      (when (or news (not= k (.-k p)))
        (when (put-person (.-id home) (js/Object.assign #js {} p #js {:k k :n n :nt (if news t (.-nt p))}))
          (when news (names-told (.-id home)) (name-heard a))
          (names-changed)))
      (when said :answer))))
(defn drop-person "I forget the planet, so its name goes too, and mine is taken back if they ever hear of me again." [a]
  (befriend a false)
  (let [p (person a)] (when (not= (.-n p) "") (put-person (.-id home) (js/Object.assign #js {} p #js {:n ""})) (names-told (.-id home)))))
(set! met/person-of (fn [a] (.-n (person a))))

;; ---------- linked devices, a node and files ----------
(defn- own-planets [] (.concat #js [(.-id home)] (arr (.keys others))))
(defn share-names "All that is known of one planet, as a list: name, time, rows." [id]
  (let [o (book-of-names id)] (when (some-word? id) #js [(.-n o) (.-t o) (.map (people id) as-list)])))
(set! chain/names-mark
      (fn [] (reduce (fn [h id] (let [o (share-names id)] (if o (bit-xor h (check-sum (encode-text (js/JSON.stringify #js [id o])))) h))) 0 (own-planets))))
(defn name-notes "The same as notes, eight rows in each. Without an id for all planets." [id]
  (.flatMap (if id #js [id] (own-planets))
            (fn [id]
              (let [[n t rows] (or (share-names id) #js ["" 0 #js []])]
                (js/Array.from #js {:length (max 1 (js/Math.ceil (/ (.-length rows) 8)))} (fn [_ i] #js {:nm #js [id n t (.slice rows (* i 8) (+ (* i 8) 8))]}))))))
(defn- one-person "Two copies of a row. Both devices come to the same, whichever is asked first." [a b]
  (let [side (fn [x y tx ty] (cond (> tx ty) x (< tx ty) y :else nil))
        f (or (side a b (.-ft a) (.-ft b)) (if (< (.-f a) (.-f b)) a b)) n (or (side a b (.-nt a) (.-nt b)) (if (neg? (compare (.-n a) (.-n b))) a b))]
    #js {:a (.-a a) :f (.-f f) :ft (.-ft f) :n (.-n n) :nt (.-nt n) :k (.-k a)}))
(defn adopt-names "What another device or a file knows of a planet of mine. True if that was news." [id v]
  (when (and (array? v) (or (= id (.-id home)) (.has others id)))
    (let [o (book-of-names id) was (js/JSON.stringify (share-names id)) [n t rows] v n (plain-name n) t (time-in t)
          they (read-book #js {:r rows}) heard #js []]
      (when (or (> t (.-t o)) (and (= t (.-t o)) (pos? (compare n (.-n o))))) (put! o n n t t))
      (doseq [p (arr (.values (.-r they)))]
        (let [mine (.get (.-r o) (.-a p)) all (if mine (one-person mine p) (put! p k 0))]
          (when (not= (.-n all) (some-> mine .-n)) (.push heard (.-a p)))
          (set-person id all)))
      (when (not= was (js/JSON.stringify (share-names id)))
        (save-names)
        (when (= id (.-id home)) (doseq [a heard] (name-heard a)) (names-changed))
        true))))
