;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.world
  "One picture of the world, from the back to the front."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [T ice white clamp]]
            [umbra.canvas :refer [flare arc label diamond stroke! glitter] :refer-macros [saved at path]]
            [umbra.lang :refer [min max cos sin floor each]]
            [umbra.paint.crew :refer [draw-guards draw-escort draw-courier draw-lamplight]]
            [umbra.paint.defence :refer [draw-siege]]
            [umbra.paint.estate :refer [draw-estate]]
            [umbra.paint.gatherers :refer [draw-bounty draw-gatherers]]
            [umbra.paint.life :refer [draw-belt]]
            [umbra.paint.map :refer [universe-map markers beacons draw-others]]
            [umbra.paint.planet :refer [draw-home draw-light draw-neighbours map-home map-neighbours way-home]]
            [umbra.paint.pour :refer [draw-pours]]
            [umbra.paint.spirit :refer [spirit draw-tail draw-hunters constellations]]
            [umbra.paint.sun :refer [draw-suns draw-borders draw-gauge draw-rays glare]]
            [umbra.sky :refer [artifact findable tint]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance span gx gy near sx sy edge waygate in-dark? each-world]]
            [umbra.state :refer [c W H me stage age less-motion view-scale map-mix cx cy shots light taps weather fighting]]
            [umbra.travel :refer [gate-size]]))

(defn- draw-space "A few still specks, so that the dark has depth." []
  (set! (.-fillStyle c) "#000")
  (.fillRect c 0 0 W H)
  (when (< map-mix 0.8)
    (saved
     (set! (.-fillStyle c) "#738398")
     (set! (.-globalAlpha c) (- 0.36 (* 0.45 map-mix)))
     (let [x0 (* (+ (* (gx stage) span) cx) view-scale) y0 (* (+ (* (gy stage) span) cy) view-scale)]
       (if (< (.-wind weather) 0.02)
         (dotimes [i 66]
           (.fillRect c (mod (- (* i 987.73) x0) W) (mod (- (* i i 13.73) y0) H) 1 1))
         ;; In the dark there is nothing else to tell the speed by: near stars run ahead of far ones.
         (let [u (* (.-vx me) (.-wind weather) view-scale 0.07) v (* (.-vy me) (.-wind weather) view-scale 0.07)]
           (.beginPath c)
           (dotimes [i 96]
             (let [f (+ 0.35 (* 0.65 (/ (js-mod i 8) 7)))
                   x (- (mod (- (* i 987.73) (* x0 f)) (+ W 80)) 40) y (- (mod (- (* i i 13.73) (* y0 f)) (+ H 80)) 40)]
               (.moveTo c x y)
               (.lineTo c (+ x (* u f) 1) (+ y (* v f)))))
           (stroke! "#c3d5f2" 1.3)))))))

(defn- draw-gate "The rotating, lacy rim is the fingerprint of a gate's address." [n ox oy]
  (let [far (not= n stage) seen (if far (near 260 620) (near 112 170))]
    (when (pos? seen)
      (let [p (waygate n) x (sx (+ (.-x p) ox)) y (sy (+ (.-y p) oy)) z (gate-size)
            t (if less-motion 0 (* age 0.15))]
        (when-not (edge x y -115)
          (saved
           (set! (.-globalAlpha c) seen)
           (at [x y 0 z]
               (flare 0 0 108 ice 0.62)
               (arc 0 0 41 "#030e19" (str ice "8a") 1.5)
               (let [f (+ 4 (js-mod n 9)) m (+ 7 (js-mod (floor (/ n 9)) 13)) steps (if (< z 0.46) 116 232)]
                 (.beginPath c)
                 (dotimes [j (inc steps)]
                   (let [a (/ (* j T) steps)
                         r (+ 50 (* 7 (cos (+ (* f a) t))) (* 4 (cos (+ (- (* m a) t) n))))]
                     (.lineTo c (* r (cos (+ a t))) (* r (sin (+ a t))))))
                 (stroke! ice 1.55))
               (dotimes [j (if far 2 5)]
                 (let [a (+ (* j 2.4) (* t (if (odd? j) 1 -1)))]
                   (arc 0 0 (+ 24 (* j 3)) nil (if (odd? j) ice white) 1.7 a (+ a 1.55))))
               (when (or (not far) (> z 0.4))
                 (dotimes [j 32]
                   (let [a (+ (* j 61.3) (* t 2)) r (+ 57 (* 21 (sin (+ (* j n) (* t 3)))))]
                     (arc (* r (cos a)) (* r (sin a)) 1.5 ice))))
               (when-not far (glitter c 0 0 18 ice)))
           (when (< z 0.46) (arc x y 15 nil (str ice "96") 1.3))
           (label "GATE" x (+ y (max 25 (* z 81))) 11 ice "center" 600 true)))))))

;; ---------- places people added, in locations/*.json ----------
(def atlas js/ATLAS)
(defonce ^:private visited "")
(defn- draw-places []
  (when-let [all (aget atlas stage)]
    (each [p all]
      (let [x (sx (.-x p)) y (sy (.-y p)) d (distance p me) color (.-tint p) title (.-title p) author (.-author p)]
        (when-not (edge x y -70)
          (saved
           (set! (.-globalAlpha c) (near 170 330))
           (at [x y (* age 0.36) (- 0.81 (* 0.43 map-mix))]
               (flare 0 0 47 color 0.93)
               (dotimes [j 3]
                 (arc 0 0 20 nil color 2 (/ (* j T) 3) (+ (/ (* j T) 3) 1.55))
                 (.rotate c 0.36))
               (diamond 0 0 8 color true))
           (let [seen (near 700 1300)]
             (set! (.-globalAlpha c) seen)
             (when (and (pos? seen) (> d 66) (not (edge x y 12)) (< y (- H 60)))
               (let [margin (min (/ W 2) (+ 10 (* (max (count title) (count author)) 4.7)))
                     tx (clamp x margin (- W margin))]
                 (label title tx (+ y 32) 12 white "center" 600)
                 (label author tx (+ y 47) 11 color "center")))))
          (when (and (< d 66) (not= visited (.-id p)))
            (set! visited (.-id p))
            (bell 882 1)
            (say-line (str title " · " author) 3)))))))

(defn- draw-relic []
  (when (findable)
    (let [x (sx (.-x artifact)) y (sy (.-y artifact)) color (tint (.-grade artifact))]
      (when-not (edge x y -22)
        (saved
         (set! (.-globalAlpha c) (near 150 330))
         (at [x y (if less-motion 0 (* age 0.75)) (- 1 (* 0.48 map-mix))]
             (flare 0 0 72 color 0.88)
             (dotimes [i 6]
               (path [0 -22, 19 -11] nil color 1.7)
               (path [0 -17, 8 -6, 0 0] (if (odd? i) color white))
               (.rotate c (/ T 6)))))))))

(defn- draw-shots "Circles that run outward from whatever just happened." []
  (each [v shots]
    (let [f (- 1 (/ (.-life v) (.-max v))) r (* (.-r v) f view-scale) color (.-col v)]
      (when (<= 0 f 1)
        (at [(sx (.-x v)) (sy (.-y v))]
            (set! (.-globalAlpha c) (- 1 f))
            (arc 0 0 r nil color 1.4)
            (arc 0 0 (* r 0.92) nil (str color "88") 1)
            (arc 0 0 (* r 0.82) nil (str color "55") 1)
            (when (.-burst v)
              (dotimes [j 52]
                (let [a (* j 8.27) l (* r (+ (* (sin (* j 1.8)) 0.3) 0.68)) m (+ l 9)]
                  (path [(* (cos a) l) (* (sin a) l), (* (cos a) m) (* (sin a) m)] nil color 1.55)))))))))

(defn world []
  (let [size (* view-scale span)]        ; a square in pixels
    (draw-space)
    (set! (.-length taps) 0)
    (when (>= size 60) (draw-suns size))
    (when (< size 260) (universe-map size))
    (draw-borders)
    (draw-bounty)
    (when (> size 150) (draw-belt))
    (when (and (> size 200) (not fighting) (not (in-dark? stage))) (constellations))
    (when (>= size 112) (each-world 115 draw-gate))
    (draw-estate (- 1 (near 190 480)))
    (when (>= size 150) (draw-neighbours) (draw-home))
    (draw-lamplight)
    (when (< size 260) (map-neighbours) (map-home))
    (draw-pours)
    (draw-light)
    (draw-tail)
    (draw-rays)
    (when (>= size 150) (draw-siege))
    (draw-guards)
    (draw-gatherers)
    (draw-hunters)
    (draw-courier)
    (way-home)
    (draw-others)
    (when (> size 170) (draw-places))
    (markers (- 1 (near 190 480)))
    (beacons)
    (when (>= size 150)
      (draw-relic)
      (draw-escort)
      (spirit me true)
      (draw-gauge)
      (draw-shots)
      (glare)
      (when (> light 0.01)
        (set! (.-fillStyle c) (str "rgba(136,235,255," (* light 0.31) ")"))
        (.fillRect c 0 0 W H)))))
