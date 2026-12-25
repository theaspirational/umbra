;; SPDX-License-Identifier: MPL-2.0
(ns umbra.qr
  "One size of QR code: version 5, level L, mask 0, up to 106 bytes. A phone
  camera reads it by itself, so the game needs no scanner."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [encode-text]]
            [umbra.lang :refer [min max abs put!]]))

(def ^:private N 37)

;; Powers and logarithms in GF(256), for the bytes that repair a damaged code.
(def ^:private powers
  (vec (take 255 (iterate #(bit-xor (bit-shift-left % 1) (* (bit-shift-right % 7) 285)) 1))))
(def ^:private logs (zipmap powers (range)))
(defn- mul [a b] (if (or (zero? a) (zero? b)) 0 (powers (mod (+ (logs a) (logs b)) 255))))

(defn- repair "The remainder of the data: 26 bytes for 108." [data]
  (let [generator (reduce (fn [g i] (mapv bit-xor (conj g 0) (into [0] (map #(mul % (powers i)) g)))) [1] (range 26))]
    (reduce (fn [rest byte]
              (let [lead (bit-xor (first rest) byte)]
                (mapv bit-xor (conj (subvec rest 1) 0) (map #(mul % lead) (subvec generator 1)))))
            (vec (repeat 26 0)) data)))

(defn- bits [value n] (map #(bit-and (bit-shift-right value %) 1) (range (dec n) -1 -1)))

(defn- codewords "Mode, length and text, filled up to 108 bytes, then the repair bytes." [bytes]
  (let [body (concat (bits 4 4) (bits (count bytes) 8) (mapcat #(bits % 8) bytes))
        body (concat body (repeat (min 4 (- 864 (count body))) 0))
        body (concat body (repeat (mod (- (count body)) 8) 0))
        data (map (fn [byte] (reduce #(+ (* 2 %1) %2) byte)) (partition 8 body))
        data (vec (take 108 (concat data (cycle [236 17]))))]
    (concat (mapcat #(bits % 8) data) (mapcat #(bits % 8) (repair data)) (repeat 7 0))))

(defn- frame "Everything that is not data: {[x y] dark?}." []
  (let [square (fn [x y dark size]
                 (for [v (range (- size) (inc size)) u (range (- size) (inc size))
                       :let [a (+ x u) b (+ y v)] :when (and (< -1 a N) (< -1 b N))]
                   [[a b] (contains? dark (max (abs u) (abs v)))]))
        level [1 1 1 0 1 1 1 1 1 0 0 0 1 0 0]] ; level L, mask 0
    (into {}
          (concat
           (for [i (range N) p [[i 6] [6 i]]] [p (even? i)])
           (square 3 3 #{0 1 3} 4) (square (- N 4) 3 #{0 1 3} 4) (square 3 (- N 4) #{0 1 3} 4) (square 30 30 #{0 2} 2)
           (mapcat (fn [i b]
                     (let [dark (= b 1)]
                       [[[(cond (< i 6) i (< i 8) (inc i) :else (+ N -15 i)) 8] dark]
                        [[8 (cond (< i 7) (- N 1 i) (< i 9) (- 15 i) :else (- 14 i))] dark]]))
                   (range) level)
           [[[(- N 8) 8] (= 1 (level 7))] [[8 (- N 8)] true]]))))

(def ^:private route "The order in which data fills the code: up and down in pairs of columns."
  (for [[x up] (map vector (concat (range (dec N) 6 -2) (range 5 0 -2)) (cycle [true false]))
        i (range N) u [0 1]]
    [(- x u) (if up (- N 1 i) i)]))

(defn qr-code "Rows of dark modules, or nil if the text is too long." [text]
  (let [bytes (vec (js/Array.from (encode-text text)))]
    (when (<= (count bytes) 106)
      (let [fixed (frame)
            data (zipmap (remove #(contains? fixed %) route) (codewords bytes))]
        (to-array (for [y (range N)]
                    (to-array (for [x (range N)]
                                (if (contains? fixed [x y])
                                  (fixed [x y])
                                  (not= (= 1 (data [x y])) (even? (+ x y))))))))))))

(defn draw-code [text canvas]
  (let [rows (qr-code text) s 8 size (* (+ N 8) s)]
    (set! (.-hidden canvas) (nil? rows))
    (when rows
      (put! canvas width size, height size)
      (let [g (.getContext canvas "2d")]
        (set! (.-fillStyle g) "#fff")
        (.fillRect g 0 0 size size)
        (set! (.-fillStyle g) "#000")
        (doseq [y (range N) x (range N) :when (aget rows y x)]
          (.fillRect g (* (+ x 4) s) (* (+ y 4) s) s s))))))
