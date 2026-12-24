;; SPDX-License-Identifier: MPL-2.0
(ns umbra.copy
  "A planet travels as one text file: JSON with a checksum against damage, not
  against cheating. Phones share .txt and refuse endings they do not know.
  Version 1 lists exactly one planet. The fields are in PROTOCOL.md."
  (:require [umbra.base :refer [encode-text check-sum read-json save-local]]
            [umbra.chain :refer [planet-now untouched?]]
            [umbra.home :refer [planet-of save-home]]
            [umbra.sky :refer [archive base64 from-base64]]
            [umbra.lang :refer [attempt]]))

(defn sum-of [o] (check-sum (encode-text (js/JSON.stringify o))))

(defn pack "The planet as text, with these [square bytes] pairs of stars."
  ([] (pack #js []))
  ([stars]
   (save-home)
   (let [o #js {:umbra 1
                :note "A copy of a planet. Anyone who has this file can use it."}]
     ;; The checksum covers the order of the fields too.
     (doseq [[k v] [["world" js/WORLD]
                    ["saved" (js/Date.now)]
                    ["planets" #js [(planet-now)]]
                    ["relics" (js/Array.from archive)]
                    ["stars" (.map stars (fn [[n bytes]] #js [n (base64 bytes)]))]]]
       (aset o k v))
     (aset o "sum" (sum-of o))
     (js/JSON.stringify o))))

(defn unpack "The planet in a text, or an Error." [text]
  (let [o (js/JSON.parse text) sum (.-sum o) bad #(throw (js/Error. "Not a planet"))]
    (js-delete o "sum")
    (when (> (.-umbra o) 1)
      (throw (ex-info "This file comes from a newer Umbra. Update the game, then open it again." {:for-people true})))
    (when-not (and (= (.-umbra o) 1) (= (.-world o) js/WORLD) (= sum (sum-of o)) (= (.-length (.-planets o)) 1)) (bad))
    #js {:text text
         :saved (.-saved o)
         :planet (planet-of (aget (.-planets o) 0))
         :relics (.slice (.-relics o))
         :stars (.map (.-stars o)
                      (fn [[n s]]
                        (let [bytes (from-base64 s)]
                          (when (not= (.-length bytes) 512) (bad))
                          #js [n bytes])))}))

(defn shelf "Planets replaced on this device wait here, the latest first." []
  (let [a (attempt (read-json "shelf"))] (if (array? a) a #js [])))
(defn shelved
  "Puts the present planet on the shelf. False if there is no room for it."
  ([list] (shelved list (untouched?)))
  ([list bare] (or bare (save-local "shelf" (js/JSON.stringify (.slice (.concat #js [(pack)] list) 0 12))))))
