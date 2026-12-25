;; SPDX-License-Identifier: MPL-2.0
(ns umbra.lattice
  "Signatures that a quantum computer is not known to forge: ML-DSA-65 of FIPS
  204, and SHA-3 of FIPS 202 under it. A key is 1,952 bytes, a signature 3,309.
  tests/keys.cjs holds it against the vectors of NIST and another implementation.
  The names in the comments are those of the standard."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [encode-text joined random-bytes]]
            [umbra.lang :refer [abs floor each]]))

;; ---------- SHA-3 ----------
;; 25 lanes of 64 bits, each as two numbers of 32, the lower one first.
(def ^:private turns #js [1 3 6 10 15 21 28 36 45 55 2 14 27 41 56 8 25 43 62 18 39 61 20 44])
(def ^:private paths #js [20 14 22 34 36 6 10 32 16 42 48 8 30 46 38 26 24 4 40 28 44 18 12 2])
(def ^:private iota
  (let [out (js/Int32Array. 48)]
    (loop [n 0 r 1]
      (when (< n 168)                    ; 24 rounds, seven bits each
        (when (odd? r)
          (let [bit (dec (bit-shift-left 1 (js-mod n 7))) i (+ (* 2 (floor (/ n 7))) (if (> bit 31) 1 0))]
            (aset out i (bit-or (aget out i) (bit-shift-left 1 (bit-and bit 31))))))
        (recur (inc n) (bit-xor (bit-shift-left r 1) (* 0x171 (bit-shift-right r 7))))))
    out))

(defn- turn-left "The first half of a lane [a b] turned left by n bits." [a b n]
  (if (< n 32)
    (bit-or (bit-shift-left a n) (unsigned-bit-shift-right b (- 32 n)))
    (bit-or (bit-shift-left b (- n 32)) (unsigned-bit-shift-right a (- 64 n)))))

(def ^:private column (js/Int32Array. 10))
(defn- stir-lanes "Keccak-f[1600]." [s]
  (loop [round 0]
    (when (< round 24)
      (loop [x 0]
        (when (< x 10)
          (aset column x (bit-xor (aget s x) (aget s (+ x 10)) (aget s (+ x 20)) (aget s (+ x 30)) (aget s (+ x 40))))
          (recur (inc x))))
      (loop [x 0]
        (when (< x 10)
          (let [before (if (< x 2) (+ x 8) (- x 2)) after (if (> x 7) (- x 8) (+ x 2))
                a (aget column after) b (aget column (inc after))
                low (bit-xor (aget column before) (turn-left a b 1))
                high (bit-xor (aget column (inc before)) (turn-left b a 1))]
            (loop [y x]
              (when (< y 50)
                (aset s y (bit-xor (aget s y) low))
                (aset s (inc y) (bit-xor (aget s (inc y)) high))
                (recur (+ y 10)))))
          (recur (+ x 2))))
      (loop [i 0 a (aget s 2) b (aget s 3)]
        (when (< i 24)
          (let [to (aget paths i) n (aget turns i) next-a (aget s to) next-b (aget s (inc to))]
            (aset s to (turn-left a b n))
            (aset s (inc to) (turn-left b a n))
            (recur (inc i) next-a next-b))))
      (loop [y 0]                        ; five lanes in a row, first the lower halves, then the upper ones
        (when (< y 50)
          (let [a (aget s y) b (aget s (+ y 2)) c (aget s (+ y 4)) d (aget s (+ y 6)) e (aget s (+ y 8))]
            (aset s y (bit-xor a (bit-and (bit-not b) c)))
            (aset s (+ y 2) (bit-xor b (bit-and (bit-not c) d)))
            (aset s (+ y 4) (bit-xor c (bit-and (bit-not d) e)))
            (aset s (+ y 6) (bit-xor d (bit-and (bit-not e) a)))
            (aset s (+ y 8) (bit-xor e (bit-and (bit-not a) b))))
          (recur (if (zero? (bit-and y 1)) (inc y) (+ y 9)))))
      (aset s 0 (bit-xor (aget s 0) (aget iota (* 2 round))))
      (aset s 1 (bit-xor (aget s 1) (aget iota (inc (* 2 round)))))
      (recur (inc round)))))

(defn- sponge "Takes in all parts. pull then gives as many bytes as one asks for." [rate suffix & parts]
  (let [lanes (js/Int32Array. 50) bytes (js/Uint8Array. (.-buffer lanes))
        end (reduce (fn [i part]
                      (loop [k 0 i i]
                        (if (== k (alength part))
                          i
                          (do (aset bytes i (bit-xor (aget bytes i) (aget part k)))
                              (if (== (inc i) rate) (do (stir-lanes lanes) (recur (inc k) 0)) (recur (inc k) (inc i)))))))
                    0 parts)]
    (aset bytes end (bit-xor (aget bytes end) suffix))
    (aset bytes (dec rate) (bit-xor (aget bytes (dec rate)) 128))
    (stir-lanes lanes)
    #js {:lanes lanes :bytes bytes :rate rate :i 0}))
(defn- pull-byte [p]
  (when (== (.-i p) (.-rate p)) (stir-lanes (.-lanes p)) (set! (.-i p) 0))
  (let [v (aget (.-bytes p) (.-i p))] (set! (.-i p) (inc (.-i p))) v))
(defn- pull [p n]
  (let [out (js/Uint8Array. n)]
    (loop [k 0] (when (< k n) (aset out k (pull-byte p)) (recur (inc k))))
    out))

(defn sha3 "SHA3-256 of all parts, 32 bytes." [& parts] (pull (apply sponge 136 6 parts) 32))
(defn- shake [n & parts] (pull (apply sponge 136 31 parts) n)) ; H of the standard

;; ---------- polynomials ----------
;; 256 whole numbers from 0 to Q-1.
(def ^:private Q 8380417)
(def ^:private invert (/ 1 Q))
(def ^:private K 6)
(def ^:private L 5)
(def ^:private GAMMA1 524288)
(def ^:private GAMMA2 261888)
(def ^:private BETA 196)
(def ^:private OMEGA 55)

(defn- times "Products stay under 2^46, so they are exact, and the quotient under 2^23." [a b]
  (let [x (* a b) r (- x (* (bit-or (* x invert) 0) Q))]
    (cond (neg? r) (+ r Q) (>= r Q) (- r Q) :else r)))
(defn- plus [a b] (let [r (+ a b)] (if (>= r Q) (- r Q) r)))
(defn- minus [a b] (let [r (- a b)] (if (neg? r) (+ r Q) r)))
(defn- size-of "How far from zero, either way." [v] (if (> v 4190208) (- Q v) v))

(def ^:private zetas
  (let [out (js/Int32Array. 256)]
    (dotimes [i 256]
      (let [e (loop [bit 0 r 0] (if (= bit 8) r (recur (inc bit) (bit-or (bit-shift-left r 1) (bit-and (bit-shift-right i bit) 1)))))]
        (aset out i (loop [n e v 1] (if (zero? n) v (recur (dec n) (times v 1753)))))))
    out))

(defn- poly [] (js/Int32Array. 256))
(defn- made "A polynomial from a function of the place." [f]
  (let [p (poly)] (loop [i 0] (when (< i 256) (aset p i (f i)) (recur (inc i)))) p))

(defn- ntt "To the side where a product is taken place by place. Changes p." [p]
  (loop [len 128 m 1]
    (when (pos? len)
      (recur (bit-shift-right len 1)
             (loop [start 0 m m]
               (if (== start 256)
                 m
                 (let [z (aget zetas m) end (+ start len)]
                   (loop [j start]
                     (when (< j end)
                       (let [t (times z (aget p (+ j len))) u (aget p j)]
                         (aset p (+ j len) (minus u t))
                         (aset p j (plus u t)))
                       (recur (inc j))))
                   (recur (+ end len) (inc m))))))))
  p)
(defn- back "The way back. Changes p." [p]
  (loop [len 1 m 255]
    (when (< len 256)
      (recur (* len 2)
             (loop [start 0 m m]
               (if (== start 256)
                 m
                 (let [z (- Q (aget zetas m)) end (+ start len)]
                   (loop [j start]
                     (when (< j end)
                       (let [u (aget p j) v (aget p (+ j len))]
                         (aset p j (plus u v))
                         (aset p (+ j len) (times z (minus u v))))
                       (recur (inc j))))
                   (recur (+ end len) (dec m))))))))
  (loop [i 0] (when (< i 256) (aset p i (times (aget p i) 8347681)) (recur (inc i))))
  p)

(defn- product [a b] (made #(times (aget a %) (aget b %))))
(defn- sum-up "Adds b to a." [a b] (loop [i 0] (when (< i 256) (aset a i (plus (aget a i) (aget b i))) (recur (inc i)))) a)
(defn- each-of "An array of what f gives for 0 to n-1." [n f] (js/Array.from #js {:length n} (fn [_ i] (f i))))
(defn- through "The matrix A times a vector, both on the far side." [A v]
  (each-of K (fn [r] (let [sum (poly)] (each [p v s] (sum-up sum (product (aget A r s) p))) sum))))
(defn- within? "Is every number of every polynomial closer to zero than this?" [polys limit]
  (.every polys (fn [p] (.every p #(< (size-of %) limit)))))

(defn- high "The upper part of a number, 0 to 15." [v]
  (let [h (bit-or (/ (+ v (dec GAMMA2)) (* 2 GAMMA2)) 0)] (if (= h 16) 0 h)))
(defn- low "What is left, around zero." [v]
  (let [r (- v (* (high v) 2 GAMMA2))] (if (> r 4190208) (- r Q) r)))

;; ---------- bytes ----------
(defn- squeeze "Numbers as so many bits each, the lowest first." [p bits]
  (let [out (js/Uint8Array. (* 32 bits))]
    (loop [i 0 at 0]
      (when (< i 256)
        (loop [v (aget p i) at at left bits]
          (when (pos? left)
            (let [k (bit-shift-right at 3) shift (bit-and at 7) room (- 8 shift)]
              (aset out k (bit-or (aget out k) (bit-shift-left v shift))) ; what is over 8 bits falls off
              (recur (bit-shift-right v room) (+ at room) (- left room)))))
        (recur (inc i) (+ at bits))))
    out))
(defn- unsqueeze "The same the other way." [bytes bits]
  (made (fn [i]
          (loop [at (* i bits) got 0 v 0]
            (if (< got bits)
              (let [shift (bit-and at 7) room (- 8 shift)]
                (recur (+ at room) (+ got room)
                       (bit-or v (bit-shift-left (bit-shift-right (aget bytes (bit-shift-right at 3)) shift) got))))
              (bit-and v (dec (bit-shift-left 1 bits))))))))

(defn- matrix "ExpandA: 30 polynomials that follow from 32 bytes." [rho]
  (each-of K (fn [r]
    (each-of L (fn [s]
      (let [p (sponge 168 31 rho #js [s r]) out (poly)]
        (loop [i 0]
          (when (< i 256)
            (let [a (pull-byte p) b (pull-byte p) c (pull-byte p)
                  v (bit-or a (bit-shift-left b 8) (bit-shift-left (bit-and c 127) 16))]
              (if (< v Q) (do (aset out i v) (recur (inc i))) (recur i)))))
        out))))))
(defn- small-poly "RejBoundedPoly: numbers from -4 to 4." [seed n]
  (let [p (sponge 136 31 seed #js [n 0]) out (poly)]
    (loop [i 0]
      (when (< i 256)
        (let [v (pull-byte p) a (bit-and v 15) b (bit-shift-right v 4)
              i (if (< a 9) (do (aset out i (minus 4 a)) (inc i)) i)]
          (if (and (< b 9) (< i 256)) (do (aset out i (minus 4 b)) (recur (inc i))) (recur i)))))
    out))
(defn- mask "ExpandMask." [seed n]
  (let [p (unsqueeze (shake 640 seed #js [(bit-and n 255) (bit-shift-right n 8)]) 20)]
    (made #(minus GAMMA1 (aget p %)))))
(defn- ball "SampleInBall: 49 numbers are 1 or -1, the rest is zero." [seed]
  (let [p (sponge 136 31 seed) signs (pull p 8) out (poly)]
    (loop [i 207]
      (when (< i 256)
        (let [j (loop [j (pull-byte p)] (if (> j i) (recur (pull-byte p)) j)) n (- i 207)]
          (aset out i (aget out j))
          (aset out j (if (odd? (bit-shift-right (aget signs (bit-shift-right n 3)) (bit-and n 7))) (dec Q) 1))
          (recur (inc i)))))
    out))

;; ---------- keys and signatures ----------
(defn key-pair "Everything that follows from a secret of 32 bytes. Its pk may be shown." [seed]
  (let [all (shake 128 seed #js [K L]) rho (.slice all 0 32) hidden (.slice all 32 96)
        A (matrix rho)
        s1 (each-of L #(ntt (small-poly hidden %)))
        s2 (each-of K #(small-poly hidden (+ L %)))
        t (.map (through A s1) (fn [p i] (sum-up (back p) (aget s2 i))))
        t1 (.map t (fn [p] (made #(bit-shift-right (+ (aget p %) 4095) 13))))
        t0 (.map t (fn [p i] (made #(minus (aget p %) (* 8192 (aget t1 i %))))))
        pk (apply joined rho (.map t1 #(squeeze % 10)))]
    #js {:pk pk :A A :s1 s1 :s2 (.map s2 #(ntt %)) :t0 (.map t0 #(ntt %)) :hidden (.slice all 96) :tr (shake 64 pk)}))

(defn- hints "HintBitPack, or nil if there are too many." [rows]
  (let [out (js/Uint8Array. (+ OMEGA K))]
    (loop [r 0 n 0]
      (if (= r K)
        out
        (let [n (loop [i 0 n n]
                  (cond (= i 256) n
                        (zero? (aget rows r i)) (recur (inc i) n)
                        :else (do (when (< n OMEGA) (aset out n i)) (recur (inc i) (inc n)))))]
          (when (<= n OMEGA)
            (aset out (+ OMEGA r) n)
            (recur (inc r) n)))))))
(defn- read-hints "HintBitUnpack, or nil if the same hints could be written another way." [bytes]
  (let [rows (each-of K #(poly))]
    (loop [r 0 n 0]
      (if (= r K)
        (when (.every (.subarray bytes n OMEGA) zero?) rows)
        (let [end (aget bytes (+ OMEGA r))]
          (when (and (<= n end OMEGA)
                     (loop [i n]
                       (or (= i end)
                           (when (or (= i n) (> (aget bytes i) (aget bytes (dec i))))
                             (aset rows r (aget bytes i) 1)
                             (recur (inc i))))))
            (recur (inc r) end)))))))

(defn- challenge [mu w1] (apply shake 48 mu (.map w1 #(squeeze % 4))))

(defn sign-raw "ML-DSA.Sign_internal." [k message rnd]
  (let [mu (shake 64 (.-tr k) message) seed (shake 64 (.-hidden k) rnd mu)]
    (loop [n 0]
      (let [y (each-of L #(mask seed (+ n %)))
            w (.map (through (.-A k) (.map y #(ntt (.slice %)))) #(back %))
            c (challenge mu (.map w (fn [p] (made #(high (aget p %))))))
            far (ntt (ball c))
            z (.map (.-s1 k) (fn [s i] (sum-up (back (product far s)) (aget y i))))
            rest (.map (.-s2 k) (fn [s i] (let [v (back (product far s))] (made #(minus (aget w i %) (aget v %))))))
            good (and (within? z (- GAMMA1 BETA))
                      (.every rest (fn [p] (.every p #(< (abs (low %)) (- GAMMA2 BETA))))))
            ct0 (when good (.map (.-t0 k) #(back (product far %))))
            hint (when (and good (within? ct0 GAMMA2))
                   (hints (.map rest (fn [p i] (made #(if (== (high (aget p %)) (high (plus (aget p %) (aget ct0 i %)))) 0 1))))))]
        (if hint
          (apply joined c (.concat (.map z (fn [p] (squeeze (made #(minus GAMMA1 (aget p %))) 20))) #js [hint]))
          (recur (+ n L)))))))

(defn valid-raw? "ML-DSA.Verify_internal." [pk message sig]
  (and (= (.-length pk) 1952) (= (.-length sig) 3309)
       (let [c (.slice sig 0 48)
             z (each-of L (fn [i] (let [p (unsqueeze (.subarray sig (+ 48 (* 640 i)) (+ 688 (* 640 i))) 20)] (made #(minus GAMMA1 (aget p %))))))
             hint (read-hints (.subarray sig 3248))]
         (and hint (within? z (- GAMMA1 BETA))
              (let [mu (shake 64 (shake 64 pk) message)
                    far (ntt (ball c))
                    az (through (matrix (.subarray pk 0 32)) (.map z #(ntt %)))
                    w1 (.map az
                             (fn [p i]
                               (let [t1 (unsqueeze (.subarray pk (+ 32 (* 320 i)) (+ 352 (* 320 i))) 10)
                                     ct1 (product far (ntt (made #(* 8192 (aget t1 %)))))
                                     w (back (made #(minus (aget p %) (aget ct1 %))))]
                                 (made (fn [j]
                                         (let [v (aget w j) h (high v)]
                                           (cond (zero? (aget hint i j)) h
                                                 (pos? (low v)) (bit-and (inc h) 15)
                                                 :else (bit-and (dec h) 15))))))))
                    want (challenge mu w1)]
                (.every want (fn [v i] (= v (aget c i)))))))))

;; A signature made for Umbra is good for nothing else.
(def ^:private purpose (let [name (encode-text "umbra")] (joined #js [0 (alength name)] name)))
(defn sign [k message] (sign-raw k (joined purpose message) (random-bytes 32)))
(defn valid? [pk message sig] (valid-raw? pk (joined purpose message) sig))
