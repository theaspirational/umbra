;; SPDX-License-Identifier: MPL-2.0
(ns umbra.familiar
  "The small golden companion. It wakes stars, breaks asteroids, tends creatures
  and turns on raiders, all by itself."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [clamp rng]]
            [umbra.belt :refer [belt handfuls left-by load-up cheer chip]]
            [umbra.lang :refer [min cos sin hypot exp floor round imul each each-back +! put! sets!]]
            [umbra.rules :refer [familiar-law pull-law decide]]
            [umbra.sky :refer [skies lit? lit-count absorb stir]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance zone in-dark? square-rule place-fact]]
            [umbra.state :refer [me wisp stage age moved visible less-motion cargo hunters drops sparks shots
                                 beam next-fire port novice? fighting]]))

;; ---------- the stars of a square ----------
;; One star in each cell of a 64 by 64 grid. The number of a cell never changes.
(def cell (/ 4200 64))
(defonce field #js [])
(defonce spark nil)                      ; the star that was woken last
(defonce spark-time 0)

(defn prepare-field []
  (let [r (rng (bit-xor 0x56ca124 (imul stage 7607)))]
    (set! field (js/Array.from
                 #js {:length 4096}
                 (fn [_ i]
                   (let [x (- (* (+ (bit-and i 63) 0.16 (* (r) 0.68)) cell) 2100)]
                     #js {:i i :x x :y (- (* (+ (bit-shift-right i 6) 0.16 (* (r) 0.68)) cell) 2100)})))))
  (when (zero? (.-sector wisp)) (put! wisp dx 36, dy -24, vx 0, vy 0))
  (put! wisp sector stage, x (+ (.-x me) (.-dx wisp)), y (+ (.-y me) (.-dy wisp)), star nil, next age)
  (set! spark nil))

(defn cells-around "Visits the stars in a rectangle." [x y rx ry visit]
  (let [index #(clamp (floor (/ (+ % 2100) cell)) 0 63)
        left (index (- x rx)) right (index (+ x rx)) bottom (index (+ y ry))]
    (loop [row (index (- y ry))]
      (when (<= row bottom)
        (loop [col left]
          (when (<= col right)
            (visit (aget field (+ (bit-shift-left row 6) col)))
            (recur (inc col))))
        (recur (inc row))))))

(defn- find-star "The nearest dark star ahead." [sky]
  (let [reach (:reach (:wake familiar-law))
        x (+ (.-x me) (* (.-vx me) 0.21))
        y (+ (.-y me) (* (.-vy me) 0.21))
        best (volatile! nil)
        gap (volatile! reach)]
    (cells-around (.-x me) (.-y me) reach reach
                  (fn [s]
                    (let [d (hypot (- x (.-x s)) (- y (.-y s)))]
                      (when (and (< d @gap) (not (lit? sky (.-i s))))
                        (vreset! gap d)
                        (vreset! best s)))))
    @best))

(defn swing
  "One step of the companion w around its spirit p: a damped spring that a star
  only nudges. A soft thread reaches the rest of the way."
  [w p q star dt]
  (let [k (if star 0.25 0)
        dx (+ (- (* 49 (cos q)) (* (.-vx p) 0.076)) (* (if star (- (.-x star) (.-x p)) 0) k))
        dy (+ (- (* 39 (sin q)) (* (.-vy p) 0.076)) (* (if star (- (.-y star) (.-y p)) 0) k))]
    (+! (.-vx w) (* (- (* (- dx (.-dx w)) 19) (* 8.4 (.-vx w))) dt))
    (+! (.-vy w) (* (- (* (- dy (.-dy w)) 19) (* 8.4 (.-vy w))) dt))
    (+! (.-dx w) (* (.-vx w) dt))
    (+! (.-dy w) (* (.-vy w) dt))
    (set! (.-x w) (+ (.-x p) (.-dx w)))
    (set! (.-y w) (+ (.-y p) (.-dy w)))))

(defn wander "Flies along and wakes a star now and then." [dt]
  (when (not= (.-sector wisp) stage) (prepare-field))
  (let [sky (.get skies stage) star (.-star wisp)]
    (when (and star (or (lit? sky (.-i star)) (> (distance star me) 205))) (set! (.-star wisp) nil))
    (when (and moved (not fighting) (= visible "") (not (in-dark? stage)) (nil? (.-star wisp)) (>= age (.-next wisp)))
      (set! (.-star wisp) (find-star sky))
      (set! (.-next wisp) (+ age 0.24))))
  (let [star (.-star wisp)]
    (swing wisp me (* age 0.61) star dt)
    (when (and star (>= age (+ (.-next wisp) 0.09)) (= visible ""))
      (let [i (.-i star) bit (js/Uint8Array. 512)]
        (aset bit (bit-shift-right i 3) (bit-shift-left 1 (bit-and i 7)))
        (when (pos? (absorb stage bit))
          (stir stage)
          (sets! spark star, spark-time age)
          (bell ([330 392 440 494 659 784 880] (js-mod i 7)) 1.3)
          (let [n (.get lit-count stage)]
            (when (zero? (js-mod n 64)) (say-line (str "✦ " n " stars awake"))))))
      (put! wisp star nil, next (+ age (:pause (:wake familiar-law)))))))

;; ---------- work ----------
(defn strike "One hit on a raider, from the companion or from a guard at home." [q]
  (if-let [won (first (:beaten (decide [:struck {:strength (.-hp q) :loot (.-loot q)}] (place-fact))))]
    (let [gain (round (:light won)) k (min (round (:pieces won)) gain)]
      (.splice hunters (.indexOf hunters q) 1)
      (dotimes [i k]
        (.push drops #js {:n stage :x (.-x q) :y (.-y q) :vx (* 150 (cos (* i 2.4))) :vy (* 150 (sin (* i 2.4))) :start age
                          :v (+ (floor (/ gain k)) (if (< i (js-mod gain k)) 1 0))}))
      (dotimes [i 13]
        (.push sparks #js {:n stage :x (.-x q) :y (.-y q) :vx (* 220 (cos (* i 2.4))) :vy (* 220 (sin (* i 2.4))) :start age :f i}))
      (.push shots #js {:x (.-x q) :y (.-y q) :r 150 :max 0.8 :life 0.8 :col (.-col q)})
      (say-line (if (pos? (.-loot q)) "You took your light back" "Raider driven off") 2)
      (bell 330 0.8)
      (bell 494 1 0.1))
    (set! (.-hp q) (dec (.-hp q)))))

(defn fight-back "The familiar turns on a raider before it goes on mining." []
  (let [{:keys [reach pause]} (:fight familiar-law)
        q (let [near (volatile! nil) gap (volatile! reach)]
            (each [h hunters] (let [d (distance h me)] (when (< d @gap) (vreset! gap d) (vreset! near h))))
            @near)]
    (when q
      (sets! next-fire (+ age pause)
             beam #js {:n stage :x (.-x wisp) :y (.-y wisp) :p q :t age})
      (bell (+ 220 (* (.-hp q) 14)) 0.18)
      (strike q)
      true)))

(defn- nearest-prey [list reach]
  (let [near (volatile! nil) gap (volatile! reach)]
    (each [q list]
      (when (and (zero? (.-hp q)) (>= age (.-reset q))) (set! (.-hp q) (.-cap q)))
      (when (pos? (.-hp q))
        (let [d (distance me q)] (when (< d @gap) (vreset! gap d) (vreset! near q)))))
    @near))

(defn- work "Hits a rock, or tends a creature." [p kind]
  (set! beam #js {:n stage :x (.-x wisp) :y (.-y wisp) :p p :t age})
  (if (zero? kind)
    (do (chip p) (bell (+ 138 (* 18 (.-hp p))) 0.22))
    (let [{:keys [pieces energy]} (left-by "creature" 1 p)]
      (put! p hp 0, reset (+ age (:back (square-rule (.-n p)))), flash (+ age 1.2))
      (bell (+ 440 (* kind 110)) 1.1)
      (cheer energy)
      (doseq [[i v] (map-indexed vector (handfuls pieces))]
        (.push drops #js {:n (.-n p) :x (.-x p) :y (.-y p) :vx (* 70 (cos (* i 2.1))) :vy (* 70 (sin (* i 2.1))) :start age :v v})))))

(defn- gather "Pieces drift, come closer and are caught. Gives the light picked up." [dt]
  (let [picked (volatile! 0)]
    (each-back [q drops i]
      (let [life (- age (.-start q))]
        (cond
          (> life 38) (.splice drops i 1)
          (.-loose q) nil                ; knocked off the planet in a wave: it goes back there, see defence.cljs
          (= (.-n q) stage)
          (let [d (distance q me)
                reach (:reach (if (pos? (.-v q)) (:stolen pull-law) (:light pull-law)))
                take (and (> life 0.24) (< d reach))
                k (exp (* (- dt) (if take 8 3.1)))]
            (set! (.-vx q) (* (.-vx q) k))
            (set! (.-vy q) (* (.-vy q) k))
            (when take
              (+! (.-vx q) (* (- (.-x me) (.-x q)) dt 108))
              (+! (.-vy q) (* (- (.-y me) (.-y q)) dt 108)))
            (if (and take (< d 26))
              (do (.splice drops i 1) (vreset! picked (+ @picked (if (pos? (.-v q)) (.-v q) 1))))
              (do (+! (.-x q) (* (.-vx q) dt)) (+! (.-y q) (* (.-vy q) dt))))))))
    @picked))

(defn mining [dt]
  ;; The very first light is one that the player flew to.
  (when (and (or moved less-motion (>= age 2.1)) (not (and (pos? port) (novice?))))
    (let [list (belt stage) kind (zone stage)]
      (when (and (>= age next-fire) (not (fight-back)))
        (let [{:keys [reach pause]} (if (zero? kind) (:mine familiar-law) (:tend familiar-law))
              p (nearest-prey list reach)]
          (set! next-fire (+ age (if p pause 0.12)))
          (when p (work p kind))))
      (let [picked (gather dt)]
        (when (pos? picked)
          (load-up "light" picked)
          (bell ([660 784 880 988 1175] (js-mod cargo 5)) 0.34))))))
