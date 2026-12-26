;; SPDX-License-Identifier: MPL-2.0
(ns umbra.copy
  "A planet travels as one text file: JSON with a checksum against damage, not
  against cheating. Phones share .txt and refuse endings they do not know.
  Version 1 holds one planet, version 2 several. The fields are in PROTOCOL.md.
  Editions before 4.5 pass over the keys and the planets you know, and those before
  4.8 ask for an update when they see version 2. The field stars is empty, and those
  before 4.18 do not open a file without it."
  (:require [umbra.base :refer [encode-text check-sum read-json save-local]]
            [umbra.chain :refer [planet-now untouched? tally]]
            [umbra.growth :refer [share-growth]]
            [umbra.home :refer [planet-of save-home]]
            [umbra.keys :refer [own-keys keys-of]]
            [umbra.ledger :refer [share-book]]
            [umbra.letters :refer [share-rules]]
            [umbra.met :refer [rows-now]]
            [umbra.names :refer [share-names]]
            [umbra.sky :refer [archive moons]]
            [umbra.state :refer [home others]]
            [umbra.lang :refer [attempt]]))

(defn sum-of [o] (check-sum (encode-text (js/JSON.stringify o))))

(defn- file-of "A text with these fields and a checksum, which covers their order too." [version note fields]
  (let [o #js {:umbra version :note note}]
    (doseq [[k v] fields] (aset o k v))
    (aset o "sum" (sum-of o))
    (js/JSON.stringify o)))

(defn pack-one "One planet as text. Editions since 4.2 open it."
  [planet {:keys [k friends promises quiet names relics growth]}]
  (file-of 1 "A copy of a planet and its keys. Anyone who has this file holds the planet."
           [["world" js/WORLD] ["saved" (js/Date.now)] ["planets" #js [planet]] ["keys" k]
            ["friends" (or friends #js [])] ["promises" (or promises nil)] ["quiet" (or quiet nil)] ["names" (or names nil)] ["relics" (or relics #js [])] ["stars" #js []] ["growth" (or growth nil)]]))

(defn pack "A copy of the present planet that stays on this device, and so do the planets it knows and its promises." []
  (save-home)
  (pack-one (planet-now) {:k (.-k (own-keys)) :relics (js/Array.from archive) :growth (share-growth)}))
(defn pack-all "All your planets as text, the one at home first." []
  (save-home)
  (let [mine {:k (.-k (own-keys)) :friends (rows-now) :promises (share-book (.-id home)) :quiet (share-rules (.-id home)) :names (share-names (.-id home)) :relics (js/Array.from archive) :growth (share-growth)}
        rest (js/Array.from (.values others))]
    (if (zero? (.-length rest))
      (pack-one (planet-now) mine)
      (file-of 2 "A copy of several planets and their keys. Anyone who has this file holds them all and sees that they belong together."
               [["world" js/WORLD] ["saved" (js/Date.now)]
                ["planets" (.concat #js [(planet-now)] (.map rest #(.-p %)))]
                ["keys" (.concat #js [(:k mine)] (.map rest #(or (keys-of (.. % -p -id)) 0)))]
                ["friends" (.concat #js [(rows-now)] (.map rest #(.-f %)))]
                ["promises" (.concat #js [(:promises mine)] (.map rest #(or (share-book (.. % -p -id)) 0)))]
                ["quiet" (.concat #js [(:quiet mine)] (.map rest #(share-rules (.. % -p -id))))]
                ["names" (.concat #js [(or (:names mine) 0)] (.map rest #(or (share-names (.. % -p -id)) 0)))]
                ["counts" (.map (.concat #js [tally] rest) (fn [t] #js {:v (.-v t) :u (.-u t) :w (.-w t)}))]
                ["relics" (:relics mine)] ["stars" #js []] ["growth" (:growth mine)]]))))
(defn pack-home "The present planet alone, for somebody else: no relics but its moons, no experience, nothing of your other planets, and not your name or your friends." []
  (save-home)
  (pack-one (js/Object.assign (planet-now) #js {:moons (moons)}) {:k (.-k (own-keys)) :friends (rows-now) :promises (share-book (.-id home)) :relics (moons)}))

(defn unpack "The planet in a text, or an Error. More of them, if there are, wait in the field more." [text]
  (let [o (js/JSON.parse text) sum (.-sum o) many (= (.-umbra o) 2) bad #(throw (js/Error. "Not a planet"))]
    (js-delete o "sum")
    (when (> (.-umbra o) 2)
      (throw (ex-info "This file comes from a newer Umbra. Update the game, then open it again." {:for-people true})))
    (when-not (and (or many (= (.-umbra o) 1)) (= (.-world o) js/WORLD) (= sum (sum-of o))
                   (if many (<= 2 (.-length (.-planets o)) 64) (= (.-length (.-planets o)) 1)))
      (bad))
    (let [found (.map (.-planets o)
                      (fn [p i]
                        (let [t (when many (aget (.-counts o) i))]
                          #js {:p (planet-of p)
                               :k (if many (aget (.-keys o) i) (.-keys o))
                               :f (if many (aget (.-friends o) i) (.-friends o))
                               :b (if many (some-> (.-promises o) (aget i)) (.-promises o))
                               :l (if many (some-> (.-quiet o) (aget i)) (.-quiet o))
                               :m (if many (some-> (.-names o) (aget i)) (.-names o))
                               :v (some-> t .-v) :u (some-> t .-u) :w (some-> t .-w)})))
          one (aget found 0)]
      (when (not= (count (set (.map found #(.. % -p -id)))) (.-length found)) (bad))
      #js {:text text
           :saved (.-saved o)
           :planet (.-p one)
           :keys (.-k one)
           :friends (.-f one)
           :promises (.-b one)
           :quiet (.-l one)
           :names (.-m one)
           :counts (when many one)
           :more (.slice found 1)
           :relics (.slice (.-relics o))
           :growth (.-growth o)})))

(defn shelf "Older copies and planets replaced on this device wait here, the latest first." []
  (let [a (attempt (read-json "shelf"))] (if (array? a) a #js [])))
(defn shelve "Puts packed planets on the shelf. False if there is no room."
  ([text] (shelve text (shelf)))
  ([text list] (save-local "shelf" (js/JSON.stringify (.slice (.concat #js [text] list) 0 12)))))
(defn shelved
  "Puts the present planet on the shelf. False if there is no room for it."
  ([list] (shelved list (untouched?)))
  ([list bare] (or bare (shelve (pack) list))))

;; The spare key goes into a file of its own, to be kept away from the devices.
(defn pack-spare [name k]
  (let [o #js {:spare 1
               :note "The spare key of a planet. It replaces the day key after a device was lost. Keep it where the planet is not."
               :world js/WORLD :name name :g (.-g k) :s (.-s k)}]
    (aset o "sum" (sum-of o))
    (js/JSON.stringify o)))
(defn unpack-spare "The spare key in a text, or nil." [text]
  (attempt (let [o (js/JSON.parse text) sum (.-sum o)]
             (js-delete o "sum")
             (when (and (= (.-spare o) 1) (= (.-world o) js/WORLD) (= sum (sum-of o))) o))))
