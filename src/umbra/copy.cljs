;; SPDX-License-Identifier: MPL-2.0
(ns umbra.copy
  "A planet travels as one text file: JSON with a checksum against damage, not
  against cheating. Phones share .txt and refuse endings they do not know.
  Version 1 lists exactly one planet. The fields are in PROTOCOL.md. Editions
  before 4.5 pass over the keys and the planets you know."
  (:require [umbra.base :refer [encode-text check-sum read-json save-local arr]]
            [umbra.chain :refer [planet-now untouched?]]
            [umbra.home :refer [planet-of save-home]]
            [umbra.keys :refer [own-keys]]
            [umbra.ledger :refer [share-book]]
            [umbra.met :refer [planets]]
            [umbra.sky :refer [archive base64 from-base64]]
            [umbra.lang :refer [attempt]]))

(defn sum-of [o] (check-sum (encode-text (js/JSON.stringify o))))

(defn pack "The planet as text, with these [square bytes] pairs of stars. A
  copy without them stays on this device, and so do the planets you know and your promises."
  ([] (pack nil))
  ([stars]
   (save-home)
   (let [o #js {:umbra 1
                :note "A copy of a planet and its keys. Anyone who has this file holds the planet."}]
     ;; The checksum covers the order of the fields too.
     (doseq [[k v] [["world" js/WORLD]
                    ["saved" (js/Date.now)]
                    ["planets" #js [(planet-now)]]
                    ["keys" (.-k (own-keys))]
                    ["friends" (if stars (arr (.values planets)) #js [])]
                    ["promises" (when stars (share-book))]
                    ["relics" (js/Array.from archive)]
                    ["stars" (.map (or stars #js []) (fn [[n bytes]] #js [n (base64 bytes)]))]]]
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
         :keys (.-keys o)
         :friends (.-friends o)
         :promises (.-promises o)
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
