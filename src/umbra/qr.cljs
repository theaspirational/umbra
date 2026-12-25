;; SPDX-License-Identifier: MPL-2.0
(ns umbra.qr
  "QR codes in two sizes, level L, mask 0. Version 5 holds up to 106 bytes, a link
  that any phone camera opens. Version 9 holds 230, one picture of the many that
  carry a promise from screen to camera, see flicker.cljs and eye.cljs."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [encode-text]]
            [umbra.lang :refer [min max abs floor put!]]))

;; Powers and logarithms in GF(256), for the bytes that repair a damaged code.
(def powers (js/Uint8Array. 512))
(def ^:private logs (js/Uint8Array. 256))
(loop [i 0 v 1]
  (when (< i 255)
    (aset powers i v)
    (aset powers (+ i 255) v)
    (aset logs v i)
    (recur (inc i) (bit-xor (bit-shift-left v 1) (* (bit-shift-right v 7) 285)))))
(defn mul [a b] (if (or (zero? a) (zero? b)) 0 (aget powers (+ (aget logs a) (aget logs b)))))
(defn over "One divided by b." [b] (aget powers (- 255 (aget logs b))))

(defn- repair "The remainder of the data, n bytes." [data n]
  (let [generator (reduce (fn [g i] (mapv bit-xor (conj g 0) (into [0] (map #(mul % (aget powers i)) g)))) [1] (range n))
        g (to-array (rest generator)) out (js/Uint8Array. n)]
    (.forEach data
              (fn [byte]
                (let [lead (bit-xor (aget out 0) byte)]
                  (.copyWithin out 0 1)
                  (aset out (dec n) 0)
                  (dotimes [i n] (aset out i (bit-xor (aget out i) (mul (aget g i) lead)))))))
    out))

(defn- frame "Everything that is not data: {[x y] dark?}." [n rows info]
  (let [square (fn [x y dark size]
                 (for [v (range (- size) (inc size)) u (range (- size) (inc size))
                       :let [a (+ x u) b (+ y v)] :when (and (< -1 a n) (< -1 b n))]
                   [[a b] (contains? dark (max (abs u) (abs v)))]))
        end (- n 7)
        level [1 1 1 0 1 1 1 1 1 0 0 0 1 0 0]] ; level L, mask 0
    (into {}
          (concat
           (for [i (range n) p [[i 6] [6 i]]] [p (even? i)])
           (mapcat (fn [[x y]] (square x y #{0 2} 2))
                   (for [y rows x rows :when (not (#{[6 6] [6 end] [end 6]} [x y]))] [x y]))
           (square 3 3 #{0 1 3} 4) (square (- n 4) 3 #{0 1 3} 4) (square 3 (- n 4) #{0 1 3} 4)
           (mapcat (fn [i b]
                     (let [dark (= b 1)]
                       [[[(cond (< i 6) i (< i 8) (inc i) :else (+ n -15 i)) 8] dark]
                        [[8 (cond (< i 7) (- n 1 i) (< i 9) (- 15 i) :else (- 14 i))] dark]]))
                   (range) level)
           (when info
             (for [i (range 18) flip [false true]
                   :let [a (+ (- n 11) (mod i 3)) b (floor (/ i 3))]]
               [(if flip [b a] [a b]) (odd? (bit-shift-right info i))]))
           [[[(- n 8) 8] (= 1 (level 7))] [[8 (- n 8)] true]]))))

(defn- route "The order in which data fills the code: up and down in pairs of columns." [n fixed]
  (to-array (for [[x up] (map vector (concat (range (dec n) 6 -2) (range 5 0 -2)) (cycle [true false]))
                  i (range n) u [0 1]
                  :let [p [(- x u) (if up (- n 1 i) i)]] :when (not (contains? fixed p))]
              (+ (p 0) (* n (p 1))))))

(defn- kind-of "One size: modules, data bytes, repair bytes and blocks." [n size more blocks rows info]
  (let [fixed (frame n rows info) dark (js/Uint8Array. (* n n))]
    (doseq [[[x y] d] fixed] (aset dark (+ x (* n y)) (if d 1 0)))
    #js {:n n :size size :more more :blocks blocks :dark dark :path (route n fixed)}))
(def ^:private small-code (delay (kind-of 37 108 26 1 [6 30] nil)))
(def big-code (delay (kind-of 53 232 30 2 [6 26 46] 0x9a99)))
(def BIG 230)                            ; bytes in one of those

(defn- codewords "Mode, length and text, filled up, then the repair bytes, the blocks taken in turn." [kind bytes]
  (let [size (.-size kind) data (js/Uint8Array. size) n (alength bytes) blocks (.-blocks kind) part (/ size blocks) more (.-more kind)
        half (fn [i v] (when (< i (* 2 size)) (aset data (bit-shift-right i 1) (bit-or (aget data (bit-shift-right i 1)) (if (odd? i) v (bit-shift-left v 4))))))]
    ;; The mode takes four bits, so every byte sits across two.
    (half 0 4)
    (half 1 (bit-shift-right n 4))
    (half 2 (bit-and n 15))
    (dotimes [i n] (half (+ 3 (* 2 i)) (bit-shift-right (aget bytes i) 4)) (half (+ 4 (* 2 i)) (bit-and (aget bytes i) 15)))
    (loop [i (+ n 2) fill 236] (when (< i size) (aset data i fill) (recur (inc i) (if (= fill 236) 17 236))))
    (let [parts (js/Array.from #js {:length blocks} (fn [_ b] (.subarray data (* b part) (* (inc b) part))))
          tails (.map parts #(repair % more)) out (js/Uint8Array. (+ size (* more blocks)))]
      (dotimes [i part] (dotimes [b blocks] (aset out (+ b (* i blocks)) (aget parts b i))))
      (dotimes [i more] (dotimes [b blocks] (aset out (+ size b (* i blocks)) (aget tails b i))))
      out)))

(defn modules "The squares of a code, 1 is dark, row by row." [kind bytes]
  (let [out (.slice (.-dark kind)) words (codewords kind bytes) n (.-n kind)]
    (.forEach (.-path kind)
              (fn [at i]
                (let [bit (bit-and (bit-shift-right (or (aget words (bit-shift-right i 3)) 0) (- 7 (bit-and i 7))) 1)]
                  (aset out at (if (even? (+ (js-mod at n) (floor (/ at n)))) (- 1 bit) bit)))))
    out))

(defn- paint-code [kind bytes canvas]
  (let [n (.-n kind) dark (modules kind bytes) s 8 size (* (+ n 8) s) g (.getContext canvas "2d")]
    (when (not= (.-width canvas) size) (put! canvas width size, height size))
    (set! (.-fillStyle g) "#fff")
    (.fillRect g 0 0 size size)
    (set! (.-fillStyle g) "#000")
    (dotimes [i (* n n)]
      (when (= 1 (aget dark i)) (.fillRect g (* (+ (js-mod i n) 4) s) (* (+ (floor (/ i n)) 4) s) s s)))))
(defn draw-code "A link as a code, if it is short enough." [text canvas]
  (let [bytes (encode-text text)]
    (set! (.-hidden canvas) (> (.-length bytes) 106))
    (when-not (.-hidden canvas) (paint-code @small-code bytes canvas))))
(defn draw-big [bytes canvas] (paint-code @big-code bytes canvas))
(defn qr-code "Rows of dark modules, or nil if the text is too long." [text]
  (let [bytes (encode-text text) kind @small-code n (.-n kind)]
    (when (<= (.-length bytes) 106)
      (let [dark (modules kind bytes)]
        (js/Array.from #js {:length n} (fn [_ y] (js/Array.from #js {:length n} (fn [_ x] (= 1 (aget dark (+ x (* n y))))))))))))
