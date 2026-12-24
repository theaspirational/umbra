;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.sun
  "The sun, its light, its heat, and the lines around it on the map."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [T clamp rng]]
            [umbra.canvas :refer [flare arc label fill! halo glitter] :refer-macros [saved path]]
            [umbra.lang :refer [min max cos sin sqrt hypot each]]
            [umbra.rules :refer [limits ring-start rings]]
            [umbra.space :refer [span rim sun-r gx gy near sx sy edge]]
            [umbra.state :refer [c W H home stage age less-motion view-scale map-mix rays warm vital]]))

(def tone ["#b8c9e0" "#ff9aa4" "#ffb25e"]) ; the three rings, from the rim inwards

(defn- flames "Loops of fire along the limb." [X Y r]
  (let [t (if less-motion 0 (* age 0.05))]
    (set! (.-strokeStyle c) "#ff9a4a")
    (dotimes [i 9]
      (let [a (+ (* i 0.698) (* (sin (* i 5)) 0.2) (* t 0.3))
            w (+ 0.06 (* 0.03 (sin (* i 3))))
            h (* r (+ 1.05 (* 0.03 (sin (+ (* age 0.3) (* i 2))))))
            left (- a w) right (+ a w)]
        (when-not (edge (+ X (* r (cos a))) (+ Y (* r (sin a))) (* r -0.3))
          (set! (.-globalAlpha c) 0.5)
          (set! (.-lineWidth c) (clamp (* r 0.003) 1 3))
          (doto c
            (.beginPath)
            (.moveTo (+ X (* r (cos left))) (+ Y (* r (sin left))))
            (.bezierCurveTo (+ X (* h (cos left))) (+ Y (* h (sin left))) (+ X (* h (cos right))) (+ Y (* h (sin right)))
                            (+ X (* r (cos right))) (+ Y (* r (sin right))))
            (.stroke)))))))

(defn- spots "Slow grains of brighter and darker fire." [X Y r]
  (let [q (rng 77)]
    (dotimes [i 46]
      (let [a (+ (* (q) T) (* age 0.004))
            d (* (sqrt (q)) r)
            w (* r (+ 0.05 (* 0.08 (q))))
            u (+ X (* d (cos a))) v (+ Y (* d (sin a)))]
        (when-not (edge u v (- w)) (flare u v w (if (pos? (js-mod i 3)) "#fff6d8" "#d9480f") 0.32))))))

(defn draw-sun "size is a square in pixels." [size]
  (let [X (sx (* (- (gx stage)) span)) Y (sy (* (- (gy stage)) span))
        r (* sun-r view-scale) k (max r (+ 3.5 (* size 0.12)))]
    (when-not (edge X Y (* k -4.2))
      (saved
       (set! (.-globalCompositeOperation c) "lighter")
       (let [close (clamp (/ (- r 20) 200) 0 1)]
         (flare X Y (* k (- 4 (* 1.6 close))) "#ff7a2e" (- 0.5 (* 0.2 close)))
         (flare X Y (* k (- 2.1 (* 0.75 close))) "#ffb25e" (- 0.75 (* 0.1 close))))
       (when (> r 40) (flames X Y r)))
      (when (>= r 2)
        (.beginPath c)
        (.arc c X Y r 0 T)
        (fill! (halo X Y (* r 0.2) X Y r [[0 "#fff3cf"] [0.62 "#ffd58a"] [0.9 "#ff9a3d"] [1 "#e8571c"]]))
        (when (> r 90) (saved (.clip c) (spots X Y r)))))))

(defn draw-rays []
  (let [seen (near 180 480)]
    (when (pos? seen)
      (each [p rays]
        (let [x (sx (.-x p)) y (sy (.-y p))
              a (clamp (min (* (.-t p) 2) (* (- 15 (.-t p)) 0.7)) 0 1)
              z (max 0.7 (min 1.3 (* view-scale 1.6)))]
          (when-not (edge x y -40)
            (saved
             (set! (.-globalAlpha c) (* a seen))
             (path [x y, (- x (* (.-vx p) 0.16 z)) (- y (* (.-vy p) 0.16 z))] nil "#ffcf7a88" 2.4)
             (flare x y (* 30 z) "#ffb347" 0.95)
             (glitter c x y (* (+ 13 (* 3 (sin (+ (* age 6) (.-i p))))) z) "#ffe9b0"))))))))

(defn glare "Heat creeps in from the edges of the screen." []
  (when (and (>= warm 0.02) (< map-mix 1))
    (let [a (+ (* warm (+ 0.55 (* 0.45 (- 1 vital)))) (if (< vital 0.4) (* 0.12 (sin (* age 9))) 0))]
      (saved
       (set! (.-globalAlpha c) (* (clamp (* a 0.55) 0 0.75) (- 1 map-mix)))
       (set! (.-fillStyle c) (halo (/ W 2) (/ H 2) (* (min W H) 0.45) (/ W 2) (/ H 2) (* (hypot W H) 0.56)
                                   [[0 "#ff5a1400"] [1 "#ff5a14"]]))
       (.fillRect c 0 0 W H)))))

;; ---------- on the map ----------
(defn draw-rings "Where the galaxy grows rich, and where it bites." [x y size]
  (let [u (* rim size) a (* (clamp (/ (- u 70) 60) 0 1) (clamp (/ (- 90 size) 40) 0 1))]
    (when (pos? a)
      (saved
       (set! (.-globalAlpha c) a)
       (.setLineDash c #js [2 7])
       (dotimes [i (count ring-start)]
         (let [k (- 1 (ring-start i)) color (tone (js-mod i 3))]
           (arc x y (* u k) nil (str color "8a") 1.2)
           (when (> u 120)
             (label (rings i) x (+ (- y (* u k)) (if (pos? i) -10 -12)) (if (= i 2) 12 11) color "center" 600))))))))

(defn heat-line "How close this armour lets you go." [x y size]
  (let [u (* rim size) a (clamp (/ (- u 70) 60) 0 1)]
    (when (pos? a)
      (let [r (* u (aget limits (.-arm home)))]
        (saved
         (set! (.-globalAlpha c) a)
         (arc x y r nil (str "#ff7a3c" (if (< (js-mod age 2) 1) "e0" "c0")) 1.7)
         (.beginPath c)
         (.arc c x y r 0 T)
         (fill! (halo x y 0 x y r [[0 "#ff6a2600"] [0.8 "#ff6a2614"] [1 "#ff6a263c"]])))))))
