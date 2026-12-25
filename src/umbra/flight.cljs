;; SPDX-License-Identifier: MPL-2.0
(ns umbra.flight
  "One step of the flight: where the keys, the finger or the target lead."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [now]]
            [umbra.chores :refer [chores]]
            [umbra.defence :refer [defend]]
            [umbra.familiar :refer [wander mining]]
            [umbra.gatherers :refer [compete]]
            [umbra.gravity :refer [bodies stand-off slip-by outside skirt lure]]
            [umbra.helm :refer [sector arrive]]
            [umbra.home :refer [tend]]
            [umbra.lang :refer [min max cos sin atan2 hypot exp floor round pow each each-back +! -! sets! put!]]
            [umbra.lens :refer [camera home-view]]
            [umbra.neighbours :refer [call-on]]
            [umbra.road :refer [hunt sunshine whereabouts]]
            [umbra.rules :refer [flight-law dark-law]]
            [umbra.sky :refer [salvage]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance span gx gy adjacent free near sun-here in-dark? centre? title-of axis waygate at-gate]]
            [umbra.state :refer [me wisp stage age clock stamp light notice shots target moved pending-gate rejoin held boost-finger
                                 visible touches tapped map-open cx cy pan-x pan-y view-scale scale
                                 track rays hunters gatherers ring-now pilot-id weather resting?]]
            [umbra.voyage :refer [sun-spot]]))

(defn record "Keeps the last half second of a flight, for the trail behind it." [p]
  (let [trail (.-trail p)]
    (if (< (hypot (.-vx p) (.-vy p)) 15)
      (set! (.-length trail) 0)
      (let [back (/ (* 22 (max 0.77 (min 1.4 scale))) view-scale)]
        (.push trail #js {:x (- (.-x p) (* (cos (.-a p)) back)) :y (- (.-y p) (* (sin (.-a p)) back)) :t age})
        (while (and (> (.-length trail) 2)
                    (or (< (.-t (aget trail 0)) (- age 0.43)) (> (.-length trail) 37)))
          (.shift trail))))))

(defn late-tap
  "A tap that opens or grows something waits, because a second touch in the same
  place would make it a zoom."
  []
  (when (and tapped (.-act tapped) (zero? (.-size touches)) (> (- (now) (.-t tapped)) 300))
    (let [act (.-act tapped)]
      (set! tapped nil)
      (act))))

(defn cross-tile "Into the next square: everything near comes along." []
  (let [dx (floor (/ (+ (.-x me) 2100) span)) dy (floor (/ (+ (.-y me) 2100) span))]
    (when-not (and (zero? dx) (zero? dy))
      (let [n (adjacent dx dy)
            u (* dx span) v (* dy span)
            shift (fn [p] (-! (.-x p) u) (-! (.-y p) v))
            [cu cv] (if (free)
                      [(* (- (gx n) (gx stage)) span) (* (- (gy n) (gy stage)) span)]
                      [u v])
            wide map-open]
        (doseq [list [#js [me wisp] (.-trail me) shots track rays hunters]] (each [p list] (shift p)))
        (doseq [list [hunters gatherers]] (each [h list] (each [p (.-trail h)] (shift p))))
        (each [g gatherers] (shift g) (each [p (.-track g)] (shift p)))
        (when target (shift target))
        (-! cx cu) (-! cy cv) (-! pan-x cu) (-! pan-y cv)
        (sector n)
        (sets! map-open wide, pending-gate 0)
        (when-not (in-dark? n)
          (when (and (= (whereabouts) ring-now) (zero? (.-length hunters))) (say-line (title-of n) 2))
          (bell 293 0.95)
          (bell 440 1.2 0.19))))))

(defn jump "Through a gate to another one." [n]
  (when-not (or (= n stage) (centre? n))
    (let [p (waygate n) angle (* pilot-id 2.399963)]
      (arrive n (+ (.-x p) (round (* 65 (cos angle)))) (+ (.-y p) (round (* 65 (sin angle)))))
      (put! me a -0.58, energy 1)
      (sets! shots #js [], moved true)
      (home-view true)
      (set! light 0.71)
      (say-line (str (title-of n) "  ·  " (axis n)) 3)
      (dotimes [i 5] (bell (* 196 (pow 2 (/ i 4))) 1.2 (* i 0.12))))))

(defn- key-axis [plus plus2 minus minus2]
  (- (if (or (.has held plus) (.has held plus2)) 1 0)
     (if (or (.has held minus) (.has held minus2)) 1 0)))

(defn- climb "What is left of a wanted speed at a sun that pulls. The spirit holds its place there
  as long as its own strength is enough, and past that it slides." [u v strength]
  (let [pull (.-pull weather)]
    (if (zero? pull)
      #js [u v]
      (let [at (sun-spot (sun-here)) d (max 1 (distance me at))
            px (* pull (/ (- (.-x at) (.-x me)) d)) py (* pull (/ (- (.-y at) (.-y me)) d))
            a (- u px) b (- v py) k (min 1 (/ strength (max 1 (hypot a b))))]
        #js [(+ (* a k) px) (+ (* b k) py)]))))

(defn- steer "Turns and moves the spirit." [dt]
  (let [{:keys [cruise boost drain recover]} flight-law
        extra (* (.-wind weather) (:speed dark-law)) ; nothing slows it down between the suns
        cruise (+ cruise extra)
        boost (+ boost extra)
        x (key-axis "KeyD" "ArrowRight" "KeyA" "ArrowLeft")
        y (key-axis "KeyS" "ArrowDown" "KeyW" "ArrowUp")]
    (when-not (and (zero? x) (zero? y)) (sets! pending-gate 0, target nil, rejoin true))
    (when (and target (< (distance me target) 2))
      (put! me x (.-x target), y (.-y target), vx 0, vy 0)
      (set! target nil))
    (let [near (bodies)
          _ (when target (each [b near] (outside target b)))
          gap (when target (distance me target))
          aim (when target (skirt near target)) ; the way leads around a planet, not through it
          x (if target (- (.-x aim) (.-x me)) x)
          y (if target (- (.-y aim) (.-y me)) y)
          speed (if target (min cruise (* gap 5)) cruise)
          l (hypot x y)
          going (> l 0.05)
          x (if going (/ x l) x)
          y (if going (/ y l) y)
          push (or (some? boost-finger) (.has held "ShiftLeft") (.has held "ShiftRight"))
          boosted (and push (> (.-energy me) 0.01))]
      (when going (set! moved true))
      (set! (.-boost me) boosted)
      (cond
        boosted (set! (.-energy me) (max 0 (- (.-energy me) (* dt drain))))
        (or (> (.-energy me) 0.01) (not push)) (set! (.-energy me) (min 1 (+ (.-energy me) (* dt recover)))))
      (let [speed (cond (not (and boosted (= speed cruise))) speed
                        target (min boost (* gap 5))
                        :else boost)
            brake (cond target (if (< gap 125) 17 7.8) (zero? l) 7 :else 6.1)
            blend (- 1 (exp (* (- dt) brake)))
            [u v] (climb (* x speed) (* y speed) (if boosted boost cruise))
            ;; Whoever slows down to stop somewhere is strong enough to stay there.
            [p q] (if (and going (>= speed cruise)) (lure near) [0 0])
            u (+ u p) v (+ v q)]
        (when-not (and (zero? x) (zero? y))
          (let [a (- (atan2 y x) (.-a me))]
            (+! (.-a me) (* (atan2 (sin a) (cos a)) (- 1 (exp (* (- dt) 13)))))))
        (+! (.-vx me) (* (- u (.-vx me)) blend))
        (+! (.-vy me) (* (- v (.-vy me)) blend))
        (+! (.-x me) (* dt (.-vx me)))
        (+! (.-y me) (* dt (.-vy me)))
        (each [b near] (stand-off me b 18))))))

(defn flight [dt]
  (+! age dt)
  (-! notice dt)
  (set! light (max 0 (- light (* 2.3 dt))))
  (if (or (not= visible "") (resting?))
    (put! me vx 0, vy 0, boost false)
    (do
      (late-tap)
      (steer dt)
      (cross-tile)
      (hunt dt)
      (compete dt)
      (each [b (bodies)]                 ; nobody flies through a planet
        (each [h hunters] (slip-by h b 12))
        (each [g gatherers] (slip-by g b 12)))
      (sunshine dt)
      (if (and (pos? pending-gate) (at-gate))
        (jump pending-gate)
        (do
          (when (< (hypot (.-vx me) (.-vy me)) 0.35) (put! me vx 0, vy 0))
          (salvage)
          (wander dt)
          (defend dt)
          (mining dt)
          (tend dt)
          (call-on dt)
          (chores dt)
          (camera dt)
          (when (not= stamp clock)       ; once in a frame
            (set! stamp clock)
            (if (pos? (near 300 301)) (record me) (set! (.. me -trail -length) 0)))
          (each-back [s shots i]
            (-! (.-life s) dt)
            (when (<= (.-life s) 0) (.splice shots i 1))))))))
