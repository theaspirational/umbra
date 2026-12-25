;; SPDX-License-Identifier: MPL-2.0
(ns umbra.base
  "Small tools that know nothing of the game."
  (:refer-clojure :exclude [min max])
  (:require [clojure.string :as str]
            [umbra.lang :refer [min max]]))

(def PI js/Math.PI)
(def T (* 2 PI))

(def gold "#ffbe71")
(def ice "#72f3ff")
(def white "#f3f8ff")
(def sub "#a4b4cb")
(def dark "rgba(6,13,25,.81)")

(defn $ [id] (js/document.getElementById id))
(defn now [] (js/performance.now))
(defn clamp [a low high] (min high (max low a)))
(defn arr "An array of whatever can be walked through." [xs] (js/Array.from xs))
(defn few "The start of a list that somebody sent. Whatever only looks like a list is none:
  it could claim to have a thousand million entries." [v most] (if (array? v) (.slice v 0 most) #js []))
(defn some-text? [s] (and (string? s) (not= s "")))

(defn rng "Random numbers that are the same for the same seed, everywhere." [seed]
  (let [state #js [seed]]
    (fn []
      (let [a (aget state 0)
            a (bit-xor a (bit-shift-left a 13))
            a (bit-xor a (unsigned-bit-shift-right a 17))
            a (bit-xor a (bit-shift-left a 5))]
        (aset state 0 a)
        (/ (unsigned-bit-shift-right a 0) 4294967296)))))

(defn digits16 "Two hexadecimal digits, such as the alpha of a colour." [v]
  (.slice (.toString (+ 256 (js/Math.floor v)) 16) 1))
(defn meters [v] (let [d (js/Math.abs v)] (if (< d 1000) (str (js/Math.round d) " m") (str (.toFixed (/ d 1000) 1) " km"))))

(def encoder (js/TextEncoder.))
(defn encode-text [s] (.encode encoder s))
;; Throws at anything that is not text.
(def plain (js/TextDecoder. "utf-8" #js {:fatal true}))

(defn joined "One byte array out of several." [& parts]
  (let [a (js/Uint8Array. (reduce + (map alength parts)))]
    (reduce (fn [i p] (.set a p i) (+ i (alength p))) 0 parts)
    a))

(defn random-bytes [n] (js/crypto.getRandomValues (js/Uint8Array. n)))
(defn random-number "32 random bits, but never 0." [] (max 1 (aget (js/crypto.getRandomValues (js/Uint32Array. 1)) 0)))

(defn check-sum "FNV-1a. It detects damage, not a forger." [bytes]
  (let [n (alength bytes)]
    (loop [h 2166136261 i 0]
      (if (< i n)
        (recur (js/Math.imul (bit-xor h (aget bytes i)) 16777619) (inc i))
        (unsigned-bit-shift-right h 0)))))

(defn tidy "Plain text on one line: what people write to each other and call their planets."
  ([s] (tidy s 80))
  ([s most]
   (-> (.normalize s "NFC")
       (.replace (js/RegExp. "[\\p{C}\\p{Zl}\\p{Zp}]" "gu") " ")
       (.replace (js/RegExp. "(\\p{M}{2})\\p{M}+" "gu") "$1")
       (.replace (js/RegExp. "\\s+" "g") " ")
       str/trim
       arr
       (.slice 0 most)
       (.join "")
       str/trim)))

;; ---------- codes that people see ----------
(def marks "0123456789abcdefghjkmnpqrstvwxyz")   ; no i, l, o or u to misread
(defn check2 "Two marks that give away a typing mistake." [s]
  (let [h (check-sum (encode-text s))]
    (str (.charAt marks (bit-and h 31)) (.charAt marks (bit-and (bit-shift-right h 5) 31)))))
(defn checked "The code in a text that was typed, pasted or came as the whole address: so many
  marks before the check, or \"\" if it is none." [text size]
  (let [s (-> (js/String text) (.split "#") .pop .toLowerCase
              (.replace (js/RegExp. "[^a-z0-9]" "g") "")
              (.replace (js/RegExp. "o" "g") "0")
              (.replace (js/RegExp. "[il]" "g") "1"))]
    (if (and (= (count s) (+ size 2)) (= (check2 (.slice s 0 size)) (.slice s size))) s "")))

;; Listeners go through a name, so that loading this code again replaces them.
(defonce ^:private listeners (js/Map.))
(defn on
  ([target event id f] (on target event id f nil))
  ([target event id f options]
   (let [key (str event " " id) known (.has listeners key)]
     (.set listeners key f)
     (when-not known
       (.addEventListener target event #((.get listeners key) %) options)))))

;; Everything a player owns stays in this browser, filed under the world's name.
(def root (str "umbra/p3/" js/WORLD "/"))
(defn read-local [key] (try (js/localStorage.getItem (str root key)) (catch :default _ nil)))
(defn save-local [key v] (try (js/localStorage.setItem (str root key) v) true (catch :default _ false)))
(defn read-json "Throws if somebody else wrote there." [key]
  (let [s (read-local key)] (when (some-text? s) (js/JSON.parse s))))
