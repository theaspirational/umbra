;; SPDX-License-Identifier: MPL-2.0
(ns umbra.kem
  "How two strangers come to one secret while everybody listens: ML-KEM-768 of
  FIPS 203. One side shows a key of 1,184 bytes, the other answers with 1,088,
  and both hold the same 32 bytes. A quantum computer is not known to help a
  listener, today or with a recording later. tests/kem.cjs holds it against
  another implementation. The names in the comments are those of the standard."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [joined random-bytes]]
            [umbra.lang :refer [floor]]
            [umbra.lattice :refer [sha3 sponge pull pull-byte shake squeeze unsqueeze]]))

(def ^:private Q 3329)
(def ^:private K 3)

(defn- wrap [v] (let [r (js-mod v Q)] (if (neg? r) (+ r Q) r)))
(defn- turned "Seven bits read backwards." [i]
  (loop [bit 0 r 0] (if (= bit 7) r (recur (inc bit) (bit-or (bit-shift-left r 1) (bit-and (bit-shift-right i bit) 1))))))
(defn- power [n] (loop [n n v 1] (if (zero? n) v (recur (dec n) (js-mod (* v 17) Q)))))
(def ^:private zetas (js/Int32Array.from #js {:length 128} (fn [_ i] (power (turned i)))))
(def ^:private gammas (js/Int32Array.from #js {:length 128} (fn [_ i] (power (inc (* 2 (turned i)))))))

(defn- made "256 numbers from a function of the place." [f]
  (let [p (js/Int32Array. 256)] (loop [i 0] (when (< i 256) (aset p i (f i)) (recur (inc i)))) p))
(defn- three [f] (js/Array.from #js {:length K} (fn [_ i] (f i))))
(defn- sum [a b] (made #(js-mod (+ (aget a %) (aget b %)) Q)))

(defn- layer "One step of the transform: f takes the place, its partner and the power." [p len m step f]
  (loop [start 0 m m]
    (when (< start 256)
      (loop [j start] (when (< j (+ start len)) (f p j (+ j len) (aget zetas m)) (recur (inc j))))
      (recur (+ start (* 2 len)) (+ m step)))))
(defn- ntt [p]
  (loop [len 128 m 1]
    (when (> len 1)
      (layer p len m 1 (fn [p i j z] (let [t (js-mod (* z (aget p j)) Q) u (aget p i)]
                                       (aset p j (wrap (- u t)))
                                       (aset p i (js-mod (+ u t) Q)))))
      (recur (bit-shift-right len 1) (* 2 m))))
  p)
(defn- back "The way back, NTT^-1." [p]
  (loop [len 2 m 127]
    (when (< len 256)
      (layer p len m -1 (fn [p i j z] (let [u (aget p i) v (aget p j)]
                                        (aset p i (js-mod (+ u v) Q))
                                        (aset p j (js-mod (* z (wrap (- v u))) Q)))))
      (recur (* 2 len) (bit-shift-right m 1))))
  (made #(js-mod (* (aget p %) 3303) Q)))
(defn- product "MultiplyNTTs." [a b]
  (made (fn [i]
          (let [e (bit-and i -2) a0 (aget a e) a1 (aget a (inc e)) b0 (aget b e) b1 (aget b (inc e))]
            (js-mod (if (= i e)
                      (+ (* a0 b0) (* (js-mod (* a1 b1) Q) (aget gammas (bit-shift-right i 1))))
                      (+ (* a0 b1) (* a1 b0)))
                    Q)))))
(defn- along "The sum of the products of two vectors." [a b] (.reduce (three #(product (aget a %) (aget b %))) sum))

(defn- matrix-at "SampleNTT." [rho i j]
  (let [p (sponge 168 31 rho #js [j i]) out (js/Int32Array. 256)]
    (loop [n 0]
      (when (< n 256)
        (let [a (pull-byte p) b (pull-byte p) c (pull-byte p)
              d1 (bit-or a (bit-shift-left (bit-and b 15) 8)) d2 (bit-or (bit-shift-right b 4) (bit-shift-left c 4))
              n (if (< d1 Q) (do (aset out n d1) (inc n)) n)]
          (recur (if (and (< d2 Q) (< n 256)) (do (aset out n d2) (inc n)) n)))))
    out))
(defn- noise "SamplePolyCBD: numbers from -2 to 2." [seed n]
  (let [bytes (shake 128 seed #js [n])
        bit #(bit-and (bit-shift-right (aget bytes (bit-shift-right % 3)) (bit-and % 7)) 1)]
    (made (fn [i] (let [i (* 4 i)] (wrap (- (+ (bit i) (bit (+ i 1))) (bit (+ i 2)) (bit (+ i 3)))))))))
(defn- narrow "Compress." [p bits] (made #(bit-and (floor (/ (+ (* (aget p %) (bit-shift-left 1 bits)) 1664) Q)) (dec (bit-shift-left 1 bits)))))
(defn- widen "Decompress." [p bits] (made #(bit-shift-right (+ (* (aget p %) Q) (bit-shift-left 1 (dec bits))) bits)))

(defn- split "SHA3-512, as two halves." [& parts] (let [b (pull (apply sponge 72 6 parts) 64)] [(.slice b 0 32) (.slice b 32)]))
(defn- part [b i size] (.subarray b (* i size) (* (inc i) size)))

(defn- lock "K-PKE.Encrypt." [ek m r]
  (let [t (three #(unsqueeze (part ek % 384) 12)) rho (.slice ek 1152)
        y (three #(ntt (noise r %)))
        u (three (fn [i] (sum (back (along (three #(matrix-at rho % i)) y)) (noise r (+ K i)))))
        v (sum (sum (back (along t y)) (noise r 6)) (widen (unsqueeze m 1) 1))]
    (apply joined (.concat (.map u #(squeeze (narrow % 10) 10)) #js [(squeeze (narrow v 4) 4)]))))

(defn kem-pair "What to show, ek, and what to keep, from 64 random bytes." [seed]
  (let [[rho sigma] (split (.slice seed 0 32) #js [K])
        s (three #(ntt (noise sigma %)))
        t (three (fn [i] (sum (along (three #(matrix-at rho i %)) s) (ntt (noise sigma (+ K i))))))
        ek (apply joined (.concat (.map t #(squeeze % 12)) #js [rho]))]
    #js {:ek ek :s s :h (sha3 ek) :z (.slice seed 32)}))

(defn enclose "The answer to a shown key and the secret it carries, or nil if that is no key."
  ([ek] (enclose ek (random-bytes 32)))
  ([ek m]
   (when (and (= (.-length ek) 1184) (.every (three #(unsqueeze (part ek % 384) 12)) (fn [p] (.every p #(< % Q)))))
     (let [[secret r] (split m (sha3 ek))]
       #js {:box (lock ek m r) :secret secret}))))

(defn disclose "The secret in an answer. A damaged answer gives another secret and no sign of it." [k box]
  (when (= (.-length box) 1088)
    (let [u (three #(widen (unsqueeze (part box % 320) 10) 10)) v (widen (unsqueeze (.subarray box 960) 4) 4)
          w (back (along (.-s k) (.map u #(ntt %))))
          m (squeeze (narrow (made #(wrap (- (aget v %) (aget w %)))) 1) 1)
          [secret r] (split m (.-h k))]
      (if (.every (lock (.-ek k) m r) (fn [b i] (= b (aget box i)))) secret (shake 32 (.-z k) box)))))
