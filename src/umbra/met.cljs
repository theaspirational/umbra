;; SPDX-License-Identifier: MPL-2.0
(ns umbra.met
  "The planets that your present planet knows. Each of yours has a list of its own:
  whoever knows a planet knocks at its door, and two of yours that knock at the
  same doors would give away that they belong together. Names are not unique, addresses are: a stranger may call
  a planet Solanum too, but not become the one you met."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [read-json save-local check-sum encode-text tidy some-text? arr check2 checked]]
            [umbra.keys :refer [unspell guest-code?]]
            [umbra.lang :refer [min max attempt put!]]
            [umbra.state :refer [gone]]))

(def ^:private MOST 200)
(defonce dear? (fn [_] false))           ; did you ever write to that planet or deal with it? See post.cljs
(defonce met-turn 0)                     ; grows with every change
;; Address to a row: a address, n name, t when last met, v version of its keys, x 1 if forgotten,
;; w the key it gave to its guests, or "".
(defonce planets (js/Map.))

(defn- read-row "A row from this browser, a file or a linked device, or nil." [r]
  (attempt
   (let [number (fn [v top] (let [n (js/Number v)] (if (and (int? n) (<= 0 n top)) n 0)))]
     (when (unspell (.-a r))
       #js {:a (.-a r) :n (tidy (.slice (js/String (or (.-n r) "")) 0 16)) :t (min (number (.-t r) 1e14) (js/Date.now))
            :v (number (.-v r) 4294967295) :x (if (= (.-x r) 1) 1 0) :w (if (and (not= (.-x r) 1) (guest-code? (.-w r))) (.-w r) "")}))))

(defn- file-row "Adds a row to those known. The later meeting counts, and the higher version of keys." [planets r]
  (let [old (.get planets (.-a r))
        later (or (nil? old) (> (.-t r) (.-t old)) (and (= (.-t r) (.-t old)) (> (.-w r) (.-w old))))
        now (if later r old) other (if later old r)
        was (js/JSON.stringify old)]
    (when old
      (put! now v (max (.-v r) (.-v old)))
      (when (and (= (.-w now) "") (zero? (.-x now))) (set! (.-w now) (.-w other))))
    (.set planets (.-a r) now)
    (when (> (.-size planets) MOST)
      ;; Strangers can show up with as many planets as they like. They must not push out a friend.
      (let [worth (fn [r] (+ (.-t r) (if (dear? (.-a r)) 1e15 0)))]
        (.delete planets (.-a (reduce #(if (< (worth %2) (worth %1)) %2 %1) (arr (.values planets)))))))
    (not= was (js/JSON.stringify now))))

(defn- save-met [] (set! met-turn (inc met-turn)) (when-not gone (save-local "planets" (js/JSON.stringify (arr (.values planets))))))
(defn- add-rows [planets rows]
  (pos? (.-length (.filter (.map (if (array? rows) (.slice rows 0 MOST) #js []) #(when-let [r (read-row %)] (file-row planets r))) boolean))))
(defn file-rows "Rows from elsewhere. True if they brought news." [rows]
  (when (add-rows planets rows) (save-met) true))
(defn join-rows "The rows of two lists in one. Neither list changes." [a b]
  (let [all (js/Map.)] (add-rows all a) (add-rows all b) (arr (.values all))))
(defn rows-now [] (arr (.values planets)))
(defn know-only "Another planet is home, and it has a list of its own." [rows]
  (.clear planets)
  (add-rows planets rows)
  (save-met))
(attempt (file-rows (read-json "planets")))

(defn file-planet "Met just now, or its card was opened. Gives the row." [address name ver]
  (let [old (.get planets address)]
    (when-not (and old (= (.-n old) name) (= (.-v old) ver) (zero? (.-x old)) (< (- (js/Date.now) (.-t old)) 36e5))
      (file-row planets #js {:a address :n name :t (js/Date.now) :v ver :x 0 :w (if old (.-w old) "")})
      (save-met))
    (.get planets address)))
(defn forget-planet [address]
  (when-let [r (.get planets address)]
    (.set planets address #js {:a address :n (.-n r) :t (js/Date.now) :v (.-v r) :x 1 :w ""})
    (save-met)))
(defn keep-guest-key "Its owner lets us visit. True if that is news." [address w]
  (when-let [r (.get planets address)]
    (when (not= (.-w r) w)
      (file-row planets (js/Object.assign #js {} r #js {:w w :t (max (js/Date.now) (inc (.-t r)))}))
      (save-met)
      true)))

(defn familiar-planets "Everyone who is not forgotten, the last met first." []
  (.sort (.filter (arr (.values planets)) #(zero? (.-x %))) #(- (.-t %2) (.-t %1))))
(defn met-mark "One number for all rows, whatever their order."
  ([] (met-mark (rows-now)))
  ([rows] (reduce (fn [h r] (bit-xor h (check-sum (encode-text (js/JSON.stringify #js [(.-a r) (.-n r) (.-t r) (.-v r) (.-x r)]))))) 0 rows)))

(defn guest-mark "The same for the guest keys alone. Editions before them know nothing of it."
  ([] (guest-mark (rows-now)))
  ([rows] (reduce (fn [h r] (if (= (.-w r) "") h (bit-xor h (check-sum (encode-text (str (.-a r) (.-w r))))))) 0 rows)))

(defonce person-of (fn [_] ""))          ; what the player there wants to be called by us, see names.cljs
(defn- planet-title [r]
  (let [n (.trim (.replace (.-n r) (js/RegExp. "⌂" "g") "")) n (if (some-text? n) n "A planet")] ; the house is our mark, not theirs
    (if (.some (familiar-planets) #(and (not= (.-a %) (.-a r)) (= (.toLowerCase (.-n %)) (.toLowerCase n))))
      (str n " " (.slice (.-a r) 0 4))
      n)))
(defn title-for "The name of a planet, with the start of its address if you know another of that name. Before it the player's own name, if we were given it." [r]
  (let [who (person-of (.-a r))] (str who (when (some-text? who) " ⌂ ") (planet-title r))))

;; A card is the address and a check. It fits after the # of a link. An invitation
;; has the guest key between the two.
(defn card-of
  ([address] (card-of address ""))
  ([address w] (str address w (check2 (str address w)))))
(defn read-card "The address on a card or an invitation, or \"\"." [text]
  (let [a (.slice (or (not-empty (checked text 52)) (checked text 78)) 0 52)] (if (unspell a) a "")))
(defn read-invitation "The guest key on an invitation, or \"\"." [text]
  (let [w (.slice (checked text 78) 52 78)] (if (guest-code? w) w "")))
