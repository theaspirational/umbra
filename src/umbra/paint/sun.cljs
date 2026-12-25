;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.sun
  "The suns, their light, their heat, and the lines around them."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [PI T clamp rng]]
            [umbra.canvas :refer [flare arc label fill! halo glitter] :refer-macros [saved at path]]
            [umbra.lang :refer [min max abs cos sin sqrt hypot each]]
            [umbra.rules :refer [rim suns limits ring-start rings flight-law]]
            [umbra.space :refer [span gx gy near sx sy edge sun-here from-sun turn-of]]
            [umbra.state :refer [c W H me home stage age less-motion scale view-scale map-mix rays warm vital weather]]))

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

(defn- first-sun [X Y k r]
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
    (when (> r 90) (saved (.clip c) (spots X Y r)))))

(defn- dim-sun "Old and nearly cold: a dark red ball with glowing cracks." [X Y k r tint]
  (saved
   (set! (.-globalCompositeOperation c) "lighter")
   (flare X Y (* k 2.6) tint 0.34)
   (flare X Y (* k 1.5) tint 0.5))
  (.beginPath c)
  (.arc c X Y k 0 T)
  (fill! (halo (- X (* k 0.25)) (- Y (* k 0.3)) (* k 0.1) X Y k [[0 "#8a2c1c"] [0.6 "#4c140f"] [0.94 "#200807"] [1 tint]]))
  (when (> r 60)
    (saved
     (.clip c)
     (let [q (rng 41) glow (+ 0.5 (* 0.2 (sin (* age 0.7))))]
       (dotimes [_ 14]
         (let [a (* (q) T) d (* r (sqrt (q)) 0.9) x (+ X (* d (cos a))) y (+ Y (* d (sin a))) w (* r (+ 0.1 (* 0.22 (q)))) b (* T (q))]
           (set! (.-globalAlpha c) glow)
           (path [x y, (+ x (* w (cos b))) (+ y (* w (sin b))), (+ x (* w 1.5 (cos (+ b 0.5)))) (+ y (* w 1.5 (sin (+ b 0.5))))
                  (+ x (* w 2.1 (cos (+ b 0.2)))) (+ y (* w 2.1 (sin (+ b 0.2))))]
                 nil tint (clamp (* r 0.008) 1 5))))))))

(defn- breath "How far a flare has swollen: 0 in the quiet, 1 at its height." [s]
  (let [{:keys [beat rest]} (.-law s)]
    (if (pos? beat) (max 0 (- 1 (/ (abs (- (turn-of s) (/ (+ 1 rest) 2))) (/ (- 1 rest) 2)))) 0)))

(defn- flaring-sun "Small, white and never still." [X Y k r s]
  (let [b (breath s) k (* k (+ 1 (* 0.35 b) (* 0.03 (sin (* age 5))))) tint (.-tint s)]
    (saved
     (set! (.-globalCompositeOperation c) "lighter")
     (flare X Y (* k (+ 5 (* 6 b))) tint (+ 0.45 (* 0.45 b)))
     (flare X Y (* k (+ 2.4 (* 2 b))) "#dcebff" 0.8)
     (when (> r 20)
       (dotimes [i 12]                   ; rays that grow with the flare
         (let [a (+ (* i (/ T 12)) (* age 0.06)) l (* k (+ 1.5 (* 1.6 b) (* 0.3 (sin (+ (* age 2) (* i 2.3))))))]
           (set! (.-globalAlpha c) 0.5)
           (path [(+ X (* k (cos a))) (+ Y (* k (sin a))), (+ X (* l (cos a))) (+ Y (* l (sin a)))] nil tint (clamp (* r 0.02) 1 5))))))
    (.beginPath c)
    (.arc c X Y (max 1.5 (* k (if (> r 3) 1 0.6))) 0 T)
    (fill! "#f6faff")))

(defn- hollow-sun "A hole. All one sees of it is the light that falls in." [X Y k r tint]
  (saved
   (set! (.-globalCompositeOperation c) "lighter")
   (flare X Y (* k 5) tint 0.4)
   (flare X Y (* k 2.8) "#ffd9b0" 0.32))
  (let [turn (if less-motion 0 (* age 0.5)) thin (clamp (* k 0.06) 0.8 7)]
    (at [X Y -0.38]
        (saved
         (.scale c 1 0.3)
         (dotimes [i 5]                  ; the far half of the disc
           (arc 0 0 (* k (+ 1.6 (* i 0.36))) nil (str (["#fff0d8" "#ffc98f" "#e79bd0" "#b48cff" "#7f6bd0"] i) "c0") (* thin (- 2.4 (* i 0.3))) PI T)))
        (arc 0 0 k "#000")
        (arc 0 0 (* k 1.06) nil "#ffe9d0" (* thin 0.8)) ; light bent all the way around
        (saved
         (.scale c 1 0.3)
         (dotimes [i 5]
           (arc 0 0 (* k (+ 1.6 (* i 0.36))) nil (str (["#fff0d8" "#ffc98f" "#e79bd0" "#b48cff" "#7f6bd0"] i) "e0") (* thin (- 2.4 (* i 0.3))) 0 PI)
           (when (> r 14)
             (let [a (+ (* i 1.9) (/ turn (+ 1 (* i 0.4)))) d (* k (+ 1.6 (* i 0.36)))]
               (flare (* d (cos a)) (* d (sin a)) (* thin 5) "#fff4e0" 0.9 (* thin 12)))))))))

(defn draw-suns "size is a square in pixels." [size]
  (each [s suns]
    (let [X (sx (* (- (.-x s) (gx stage)) span)) Y (sy (* (- (.-y s) (gy stage)) span))
          r (* (.-r s) view-scale) k (max r (+ 3.5 (* size 0.12))) {:keys [heat beat pull]} (.-law s)]
      (when-not (edge X Y (* k -11))
        (cond (zero? (.-k s)) (first-sun X Y k r)
              (pos? pull) (hollow-sun X Y (max r (+ 3 (* size 0.1))) r (.-tint s))
              (pos? beat) (flaring-sun X Y (max r (+ 2.6 (* size 0.09))) r s)
              (pos? heat) (first-sun X Y k r)
              :else (dim-sun X Y k r (.-tint s)))))))

(defn- worst-line "Where this sun can hurt the spirit now, as a share of its reach." [s]
  (let [{:keys [heat swell]} (.-law s)]
    (max (+ (* heat (aget limits (.-arm home))) (* swell (breath s)))
         (if (identical? s (sun-here)) (.-burden weather) 0))))

(defn draw-borders "In flight: where the dark begins, the edge of a flare, and how deep a load can be lifted out of a sun that pulls." []
  (let [seen (near 150 330) s (sun-here) reach (* (.-reach s) span view-scale)
        X (sx (* (- (.-x s) (gx stage)) span)) Y (sy (* (- (.-y s) (gy stage)) span))
        {:keys [swell pull]} (.-law s)
        ring (fn [r color width]
               (let [d (hypot (- X (/ W 2)) (- Y (/ H 2)))]
                 (when (< (abs (- d r)) (hypot W H)) (arc X Y r nil color width))))]
    (when (pos? seen)
      (saved
       (set! (.-globalAlpha c) seen)
       (.setLineDash c #js [1 12])
       (ring reach (str (.-tint s) "90") 2.6)
       (.setLineDash c #js [])
       (when (or (pos? swell) (pos? pull))
         (let [r (* reach (worst-line s))]
           (ring r (str (.-tint s) "c0") 2)
           (ring (- r 7) (str (.-tint s) "50") 9)))))))

(defn draw-gauge "A ring around the spirit where time or weight decides: how much of the quiet is left, or how
  near the load is to what the spirit can lift." []
  (let [s (sun-here) {:keys [beat rest swell heat pull]} (.-law s) at (from-sun s (.-x me) (.-y me)) seen (near 330 600)
        turn (turn-of s) quiet (pos? (- rest turn))
        full (cond (>= at 1) nil
                   (and (pos? beat) (< at (+ (* heat (aget limits (.-arm home))) swell 0.04))) (if quiet (/ (- rest turn) rest) 0)
                   (and (pos? pull) (pos? (.-pull weather))) (min 1 (/ (.-pull weather) (:cruise flight-law))))
        color (cond (nil? full) nil
                    (pos? beat) (if (and quiet (> full 0.2)) (.-tint s) "#ff7a4a")
                    :else (if (< full 0.8) (.-tint s) "#ff7a4a"))]
    (when (and full (pos? seen))
      (let [x (sx (.-x me)) y (sy (.-y me)) r (* 46 (clamp scale 0.77 1.34)) top (/ PI -2)]
        (saved
         (set! (.-globalAlpha c) seen)
         (arc x y r nil (str color "30") 2)
         (when (pos? full) (arc x y r nil color 2.4 top (+ top (* T full)))))))))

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
(defn draw-rings "Where the first sun grows rich, and where it bites." [x y size]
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

(defn danger-line "How close you may go to a sun right now." [s x y size]
  (let [u (* (.-reach s) size) share (worst-line s)
        a (* (clamp (/ (- u (if (zero? (.-k s)) 70 16)) (if (zero? (.-k s)) 60 20)) 0 1) (clamp (/ (- 260 size) 90) 0 1))
        [line rest] (if (zero? (.-k s)) ["#ff7a3c" "#ff6a26"] [(.-tint s) (.-tint s)])]
    (when (and (pos? a) (pos? share))
      (let [r (* u share)]
        (saved
         (set! (.-globalAlpha c) a)
         (arc x y r nil (str line (if (< (js-mod age 2) 1) "e0" "c0")) 1.7)
         (.beginPath c)
         (.arc c x y r 0 T)
         (fill! (halo x y 0 x y r [[0 (str rest "00")] [0.8 (str rest "14")] [1 (str rest "3c")]])))))))
