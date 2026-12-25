;; SPDX-License-Identifier: MPL-2.0
(ns umbra.eye
  "Finds a code of version 9 in a picture from the camera and reads it. Not every
  browser can do that by itself, and the game must work the same on all of them."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.lang :refer [min max abs floor round hypot sqrt]]
            [umbra.qr :refer [big-code powers mul over]]))

;; ---------- light and dark ----------
(defn- shades "Dark is 1: darker than the average of its surroundings." [pixels w h]
  (let [sums (js/Uint32Array. (* (inc w) (inc h))) grey (js/Uint8Array. (* w h)) out (js/Uint8Array. (* w h)) row (inc w) r (max 8 (bit-shift-right w 4))]
    (loop [y 0]
      (when (< y h)
        (loop [x 0 line 0]
          (when (< x w)
            (let [i (+ x (* y w)) p (* 4 i) v (bit-shift-right (+ (* 77 (aget pixels p)) (* 150 (aget pixels (+ p 1))) (* 29 (aget pixels (+ p 2)))) 8) line (+ line v)]
              (aset grey i v)
              (aset sums (+ x 1 (* (inc y) row)) (+ (aget sums (+ x 1 (* y row))) line))
              (recur (inc x) line))))
        (recur (inc y))))
    (loop [y 0]
      (when (< y h)
        (let [a (max 0 (- y r)) b (min h (+ y r 1))]
          (loop [x 0]
            (when (< x w)
              (let [l (max 0 (- x r)) m (min w (+ x r 1)) i (+ x (* y w))
                    sum (- (+ (aget sums (+ m (* b row))) (aget sums (+ l (* a row)))) (aget sums (+ l (* b row))) (aget sums (+ m (* a row))))]
                (when (< (* (aget grey i) (* (- m l) (- b a)) 1.06) sum) (aset out i 1)))
              (recur (inc x)))))
        (recur (inc y))))
    out))

;; ---------- the three corners ----------
(defn- like-corner? "Are five runs as long as 1 1 3 1 1?" [a b c d e]
  (let [all (+ a b c d e) one (/ all 7) off (* one 0.7)]
    (and (>= all 7) (< (abs (- a one)) off) (< (abs (- b one)) off) (< (abs (- c (* 3 one))) (* 2.1 one)) (< (abs (- d one)) off) (< (abs (- e one)) off))))
(defn- run "How far the same shade goes from here, and where it ends." [dark w h x y dx dy]
  (let [v (aget dark (+ (floor x) (* w (floor y))))]
    (loop [n 0 x x y y]
      (if (and (< -1 x w) (< -1 y h) (= v (aget dark (+ x (* w y))))) (recur (inc n) (+ x dx) (+ y dy)) n))))
(defn- across "The middle of a corner along a line through it, and its size, or nil." [dark w h x y dx dy]
  (let [ahead (fn [s] (loop [i 0 x x y y runs []]
                        (if (or (= i 3) (not (< -1 x w)) (not (< -1 y h)))
                          runs
                          (let [n (run dark w h x y (* s dx) (* s dy))] (recur (inc i) (+ x (* s dx n)) (+ y (* s dy n)) (conj runs n))))))
        f (ahead 1) b (ahead -1)]
    (when (and (= 3 (count f)) (= 3 (count b)) (= 1 (aget dark (+ x (* w y)))) )
      (let [c (dec (+ (f 0) (b 0)))]
        (when (like-corner? (b 2) (b 1) c (f 1) (f 2))
          [(/ (- (f 0) (b 0)) 2) (+ (b 2) (b 1) c (f 1) (f 2))])))))

(defn- corners "Middles of what looks like a corner: [x y size how-often]." [dark w h]
  (let [found #js [] step (max 1 (floor (/ h 300)))]
    (loop [y 2]
      (when (< y h)
        (loop [x 0 a 0 b 0 c 0 d 0 v 0]
          (when (< x w)
            (let [v (aget dark (+ x (* y w))) n (run dark w h x y 1 0) end (+ x n)]
              ;; a b c d were the last four runs. A dark one closes the pattern.
              (when (and (= v 1) (like-corner? a b c d n))
                (let [mx (floor (- end n d (/ c 2)))]
                  (when-let [[dy sy] (across dark w h mx y 0 1)]
                    (let [my (round (+ y dy))]
                      (when-let [[dx sx] (across dark w h mx my 1 0)]
                        (let [cx (+ mx dx 0.5) cy (+ y dy 0.5) size (/ (+ sx sy) 2)
                              old (.find found (fn [f] (and (< (hypot (- (aget f 0) cx) (- (aget f 1) cy)) (/ size 3)) (< 0.6 (/ size (aget f 2)) 1.6))))]
                          (if old
                            (let [k (aget old 3)]
                              (aset old 0 (/ (+ (* k (aget old 0)) cx) (inc k)))
                              (aset old 1 (/ (+ (* k (aget old 1)) cy) (inc k)))
                              (aset old 2 (/ (+ (* k (aget old 2)) size) (inc k)))
                              (aset old 3 (inc k)))
                            (.push found #js [cx cy size 1]))))))))
              (recur end b c d n v))))
        (recur (+ y step))))
    (.slice (.sort found #(- (aget %2 3) (aget %1 3))) 0 8)))

(defn- gap [a b] (hypot (- (aget a 0) (aget b 0)) (- (aget a 1) (aget b 1))))
(defn- threes "The best guesses which three belong together, as [top-left top-right bottom-left]." [found]
  (let [n (.-length found) out #js []]
    (dotimes [i n]
      (dotimes [j n]
        (dotimes [k n]
          (when (and (not= i j) (not= i k) (< j k))
            (let [a (aget found i) b (aget found j) c (aget found k) ab (gap a b) ac (gap a c) bc (gap b c)
                  sizes #js [(aget a 2) (aget b 2) (aget c 2)] big (.apply js/Math.max nil sizes) small (.apply js/Math.min nil sizes)
                  bend (abs (- (/ bc (sqrt (+ (* ab ab) (* ac ac)))) 1)) lean (abs (js/Math.log (/ ab ac)))
                  ;; The middles are 46 modules apart, a corner is 7 wide.
                  far (abs (js/Math.log (/ (* (+ ab ac) 3.5) (* 46 (/ (+ (aget a 2) (aget b 2) (aget c 2)) 3)))))
                  turn (- (* (- (aget b 0) (aget a 0)) (- (aget c 1) (aget a 1))) (* (- (aget b 1) (aget a 1)) (- (aget c 0) (aget a 0))))]
              (when (and (< big (* 1.7 small)) (< bend 0.3) (< lean 0.5) (< far 0.5))
                (.push out #js [(+ bend lean far (* 0.3 (js/Math.log (/ big small)))) a (if (pos? turn) b c) (if (pos? turn) c b)])))))))
    (.slice (.sort out #(- (aget %1 0) (aget %2 0))) 0 3)))

;; ---------- from the flat code to the leaning picture ----------
(defn- lean-to
  "The view that takes four points of the code to four points of the picture, as a
  function of x and y. Eight unknowns, eight equations."
  [from to]
  (let [rows (js/Array.from #js {:length 8}
                            (fn [_ i]
                              (let [k (bit-shift-right i 1) [x y] (aget from k) [u v] (aget to k)]
                                (if (even? i) #js [x y 1 0 0 0 (- (* u x)) (- (* u y)) u] #js [0 0 0 x y 1 (- (* v x)) (- (* v y)) v]))))]
    (dotimes [i 8]
      (let [p (loop [p i r (inc i)] (if (= r 8) p (recur (if (> (abs (aget rows r i)) (abs (aget rows p i))) r p) (inc r)))) t (aget rows i)]
        (aset rows i (aget rows p))
        (aset rows p t)
        (dotimes [r 8]
          (when (not= r i)
            (let [f (/ (aget rows r i) (aget rows i i))]
              (loop [c i] (when (< c 9) (aset rows r c (- (aget rows r c) (* f (aget rows i c)))) (recur (inc c)))))))))
    (let [[a b c d e f g h] (.map rows (fn [r i] (/ (aget r 8) (aget r i))))]
      (fn [x y] (let [z (+ (* g x) (* h y) 1)] #js [(/ (+ (* a x) (* b y) c) z) (/ (+ (* d x) (* e y) f) z)])))))

(defn- shade-at [dark w h x y]
  (let [x (floor x) y (floor y)] (if (and (<= 0 x) (< x w) (<= 0 y) (< y h)) (aget dark (+ x (* w y))) 2)))
(def ^:private anchors #js [#js [3.5 3.5] #js [49.5 3.5] #js [3.5 49.5]])
(defn- ringed "How many of 25 points around here look like the small square: dark, light, dark." [dark w h x y ux uy vx vy]
  (loop [v -2 u -2 sum 0]
    (cond (> v 2) sum
          (> u 2) (recur (inc v) -2 sum)
          :else (let [want (if (== 1 (max (abs u) (abs v))) 0 1)]
                  (recur v (inc u) (if (== want (shade-at dark w h (+ x (* u ux) (* v vx)) (+ y (* u uy) (* v vy)))) (inc sum) sum))))))
(defn- fourth-points
  "Where the small square near the last corner may be, the best first. A corner
  that looks smaller is further away, and that tells how the code leans."
  [dark w h a b c one]
  (let [za 1 zb (/ (aget a 2) (aget b 2)) zc (/ (aget a 2) (aget c 2))
        place (fn [i] (fn [f] (let [z (+ za (* f (- zb za)) (* f (- zc za)))]
                                (/ (+ (* za (aget a i)) (* f (- (* zb (aget b i)) (* za (aget a i)))) (* f (- (* zc (aget c i)) (* za (aget a i))))) z))))
        f (/ 43 46) mx ((place 0) f) my ((place 1) f)
        ;; One module there: between what the far sides say and what the near ones do.
        k (/ 1 (max 0.5 (+ zb zc -1)))
        ux (* k (/ (- (aget b 0) (aget a 0)) 46)) uy (* k (/ (- (aget b 1) (aget a 1)) 46)) vx (* k (/ (- (aget c 0) (aget a 0)) 46)) vy (* k (/ (- (aget c 1) (aget a 1)) 46))
        reach (* 5 one) step (max 1 (* one 0.4)) found #js []]
    (loop [dy (- reach)]
      (when (<= dy reach)
        (loop [dx (- reach)]
          (when (<= dx reach)
            (let [x (+ mx dx) y (+ my dy) s (ringed dark w h x y ux uy vx vy)]
              (when (>= s 20)
                (if-let [old (.find found (fn [o] (< (hypot (- (aget o 1) x) (- (aget o 2) y)) (* 1.6 one))))]
                  (cond (> s (aget old 0)) (do (aset old 0 s) (aset old 1 x) (aset old 2 y) (aset old 3 x) (aset old 4 y) (aset old 5 1))
                        (== s (aget old 0)) (do (aset old 3 (+ (aget old 3) x)) (aset old 4 (+ (aget old 4) y)) (aset old 5 (inc (aget old 5)))))
                  (.push found #js [s x y x y 1]))))
            (recur (+ dx step))))
        (recur (+ dy step))))
    (.map (.slice (.sort found #(- (aget %2 0) (aget %1 0))) 0 3)
          (fn [o] #js [(/ (aget o 3) (aget o 5)) (/ (aget o 4) (aget o 5))]))))

;; ---------- repairing what was misread ----------
(defn- value-at "A polynomial, lowest power first." [p x] (loop [i (dec (.-length p)) v 0] (if (neg? i) v (recur (dec i) (bit-xor (mul v x) (aget p i))))))
(defn mend-block "Reed-Solomon: up to half as many wrong bytes as there are repair bytes. Nil if there were more." [bytes more]
  (let [n (.-length bytes)
        S (js/Array.from #js {:length more} (fn [_ i] (let [x (aget powers i)] (.reduce bytes (fn [v b] (bit-xor (mul v x) b)) 0))))]
    (if (.every S zero?)
      bytes
      ;; Berlekamp and Massey: the shortest rule that gives this row of numbers.
      (let [[rule len]
            (loop [i 0 rule #js [1] old #js [1] len 0 m 1 b 1]
              (if (= i more)
                [rule len]
                (let [d (loop [j 0 d 0] (if (> j len) d (recur (inc j) (bit-xor d (mul (or (aget rule j) 0) (or (aget S (- i j)) 0))))))]
                  (if (zero? d)
                    (recur (inc i) rule old len (inc m) b)
                    (let [f (mul d (over b)) size (max (.-length rule) (+ m (.-length old)))
                          next (js/Array.from #js {:length size} (fn [_ j] (bit-xor (or (aget rule j) 0) (mul f (or (aget old (- j m)) 0)))))]
                      (if (<= (* 2 len) i) (recur (inc i) next rule (- (inc i) len) 1 d) (recur (inc i) next old len (inc m) b)))))))
            wrong (.filter (js/Array.from #js {:length n} (fn [_ i] i)) #(zero? (value-at rule (aget powers (- 255 (- n 1 %))))))
            omega (js/Array.from #js {:length more} (fn [_ i] (loop [j 0 v 0] (if (> j i) v (recur (inc j) (bit-xor v (mul (or (aget rule j) 0) (aget S (- i j)))))))))
            slope (.map rule (fn [v i] (if (odd? i) v 0)))
            out (.slice bytes)]
        (when (and (= (.-length wrong) len) (<= (* 2 len) more))
          (doseq [i wrong]
            (let [p (- n 1 i) x (aget powers p) back (aget powers (- 255 p))
                  ;; The odd part of the rule over x is its derivative.
                  down (mul (value-at slope back) x)]
              (when-not (zero? down) (aset out i (bit-xor (aget out i) (mul x (mul (value-at omega back) (over down))))))))
          (when (loop [i 0] (or (= i more) (let [x (aget powers i)] (and (zero? (.reduce out (fn [v b] (bit-xor (mul v x) b)) 0)) (recur (inc i))))))
            out))))))

(defn- unpack-code "From modules to bytes, or nil." [bit-at]
  (let [kind @big-code n (.-n kind) blocks (.-blocks kind) part (/ (.-size kind) blocks) more (.-more kind) words (js/Uint8Array. (* blocks (+ part more)))]
    (.forEach (.-path kind)
              (fn [at i]
                (let [x (js-mod at n) y (floor (/ at n)) k (bit-shift-right i 3)
                      bit (if (even? (+ x y)) (- 1 (bit-at x y)) (bit-at x y))]
                  (when (< k (.-length words)) (aset words k (bit-or (aget words k) (bit-shift-left bit (- 7 (bit-and i 7)))))))))
    (let [size (.-size kind)
          parts (js/Array.from #js {:length blocks}
                               (fn [_ b] (mend-block (js/Uint8Array.from #js {:length (+ part more)} (fn [_ i] (if (< i part) (aget words (+ b (* i blocks))) (aget words (+ size b (* (- i part) blocks)))))) more)))]
      (when (.every parts some?)
        (let [data (js/Uint8Array. size)]
          (.forEach parts (fn [p b] (.set data (.subarray p 0 part) (* b part))))
          (let [len (bit-or (bit-shift-left (bit-and (aget data 0) 15) 4) (bit-shift-right (aget data 1) 4))]
            (when (and (= 4 (bit-shift-right (aget data 0) 4)) (<= len (- size 2)))
              (js/Uint8Array.from #js {:length len} (fn [_ i] (bit-or (bit-shift-left (bit-and (aget data (+ i 1)) 15) 4) (bit-shift-right (aget data (+ i 2)) 4)))))))))))

(defn read-picture "The bytes of the code in a picture of w by h pixels, four bytes each, or nil." [pixels w h]
  (let [dark (shades pixels w h)]
    (.reduce (threes (corners dark w h))
             (fn [done [_ a b c]]
               (or done
                   (let [one (/ (+ (gap a b) (gap a c)) 92)]
                     (.reduce (fourth-points dark w h a b c one)
                              (fn [done d]
                                (or done
                                    (let [view (lean-to (.concat anchors #js [#js [46.5 46.5]]) #js [a b c d])]
                                      (unpack-code (fn [x y] (let [p (view (+ x 0.5) (+ y 0.5))] (bit-and 1 (shade-at dark w h (aget p 0) (aget p 1)))))))))
                              nil))))
             nil)))
