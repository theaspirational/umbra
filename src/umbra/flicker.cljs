;; SPDX-License-Identifier: MPL-2.0
(ns umbra.flicker
  "A message as a row of pictures on the screen, for the camera of another device.
  Nothing else is needed: no internet, no cable, no radio.

  The message is cut into blocks. The first pictures show one block each. All
  later ones show several blocks laid over each other, always another choice. So
  the camera may start anywhere and miss any picture. It needs about two more
  than there are blocks."
  (:refer-clojure :exclude [max])
  (:require [umbra.base :refer [check-sum joined rng]]
            [umbra.keys :refer [four four-at]]
            [umbra.lang :refer [max ceil put! random]]
            [umbra.qr :refer [BIG]]))

(def ^:private HEAD 9)                   ; a mark, the check of the message, its length, the number of the picture
(def BLOCK (- BIG HEAD))
(def ^:private MOST 20000)

(defn- blocks-in "Which blocks lie over each other in this picture." [id seed k]
  (let [out (js/Uint8Array. k)]
    (if (< seed k)
      (aset out seed 1)
      (let [r (rng (bit-or 1 (js/Math.imul (bit-xor id seed) 2654435761)))]
        (dotimes [_ 3] (r))
        (dotimes [i k] (aset out i (if (< (r) 0.5) 1 0)))
        (aset out (js-mod seed k) 1)))
    out))
(defn- lay-over [a b] (dotimes [i (alength a)] (aset a i (bit-xor (aget a i) (aget b i)))) a)

(defn picture "The bytes of one picture of a message." [message seed]
  (let [n (.-length message) k (ceil (/ n BLOCK)) id (check-sum message) choice (blocks-in id seed k) body (js/Uint8Array. BLOCK)]
    (dotimes [i k]
      (when (= 1 (aget choice i))
        (let [part (.subarray message (* i BLOCK) (* (inc i) BLOCK))] (dotimes [j (alength part)] (aset body j (bit-xor (aget body j) (aget part j)))))))
    (joined #js [197] (four id) #js [(bit-shift-right n 8) (bit-and n 255) (bit-shift-right seed 8) (bit-and seed 255)] body)))

(defn collector "Takes pictures in any order. It gives how much is there, from 0 to 1, and the message when it is whole." []
  #js {:id nil :k 1 :rows #js [] :got 0})
(defn collect-picture [c b]
  (when (and (= (.-length b) BIG) (= (aget b 0) 197))
    (let [id (four-at b 1) n (+ (* 256 (aget b 5)) (aget b 6)) seed (+ (* 256 (aget b 7)) (aget b 8)) k (ceil (/ n BLOCK))]
      (when (<= 1 n MOST)
        (when-not (and (= id (.-id c)) (= n (.-n c))) (put! c id id, n n, k k, rows (js/Array. k), got 0))
        (let [choice (blocks-in id seed k) body (.slice b HEAD)]
          ;; One row for every block, each without the blocks before it.
          (loop [i 0]
            (when (< i k)
              (if (zero? (aget choice i))
                (recur (inc i))
                (if-let [[c2 b2] (aget (.-rows c) i)]
                  (do (lay-over choice c2) (lay-over body b2) (recur (inc i)))
                  (do (aset (.-rows c) i #js [choice body]) (put! c got (inc (.-got c))))))))
          (when (= (.-got c) k)
            (loop [i (dec k)]
              (when (>= i 0)
                (let [[c1 b1] (aget (.-rows c) i)]
                  (loop [j (inc i)] (when (< j k) (when (= 1 (aget c1 j)) (lay-over b1 (aget (.-rows c) j 1))) (recur (inc j)))))
                (recur (dec i))))
            (let [message (.slice (apply joined (.map (.-rows c) #(aget % 1))) 0 n)]
              (set! (.-id c) nil)
              (when (= (check-sum message) id) message))))))))
