;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.life
  "Asteroids, creatures and what falls out of them. Creatures come from five
  body plans with different proportions, without a stored picture."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [PI T gold white clamp]]
            [umbra.belt :refer [belt]]
            [umbra.canvas :refer [stones flare arc ellipse box diamond fill! stroke! glitter] :refer-macros [saved at path]]
            [umbra.lang :refer [min max abs cos sin exp sqrt each each-back *!]]
            [umbra.space :refer [each-world near sx sy edge zone]]
            [umbra.state :refer [c W H wisp stage age less-motion view-scale map-mix cx cy drops sparks beam]]))

(defn- rock [q x y z h]
  (when (pos? (.-hp q))
    (let [r (max 4 (* (.-r q) z))
          k (/ (.-hp q) (.-cap q))
          home-square (= (.-n q) 1)
          color (cond (< k 0.5) "#ff8058" home-square "#ffce97" :else (.-col h))
          w (* r 1.29)
          s (* r 0.14)
          l (* (sin (+ (.-i q) (.-shift h))) 1.7)]
      (at [x y (+ (.-angle q) (if less-motion 0 (* age (.-spin q) 0.28)))]
          (.drawImage c (aget stones (js-mod (.-i q) 12)) (- w) (- w) (* 2 w) (* 2 w))
          ;; A warm fissure follows the facets as the rock tumbles.
          (.scale c s s)
          (path [-4 (+ -2 l), -2 -3, -1 (+ -1 l), 1 -2, 1 1, 4 (- 2 l)] nil (str color "ce") 0.33)
          (when (and (not home-square) (> r 11))
            (let [lobes (.-lobes h) ink (str (.-ink h) "ad")]
              (dotimes [i lobes]
                (let [a (+ (/ (* i T) lobes) (.-a h))]
                  (arc (* (cos a) 5) (* (sin a) 5) 0.28 ink)))))
          (path [1 1, 0 2, 1 3] nil color 0.26)
          (when (> (.-flash q) age) (flare 0 0 14 "#ff9658" 0.9)))
      (when (not= (.-hp q) (.-cap q))
        (let [bar (clamp (* r 1.1) 24 52) top (+ y r 6)]
          (box (- x (/ bar 2) 1) (- top 1) (+ bar 2) 5 2 "#151923" "#343742")
          (box (- x (/ bar 2)) top (* bar k) 3 1.5 (cond (<= k 0.33) "#ff6c51" home-square "#ffb775" :else (.-col h)) nil)
          (loop [i 1]
            (when (< i (.-cap q))
              (let [a (+ x (* bar (- (/ i (.-cap q)) 0.5)))]
                (path [a top, a (+ top 3)] nil "#100f11" 1))
              (recur (inc i)))))))))

;; ---------- five body plans ----------
;; Each draws around 0,0 at a size of about 20. f limbs, and fine only when the
;; body is large enough to see its beads.
(defn- jellyfish [f fine color h phase]
  (let [ink (.-ink h) thread (str color "99")]
    (dotimes [j f]
      (let [u (* (- (/ j (dec f)) 0.5) 26)
            l (* (+ 23 (* 6 (cos (+ j (.-shift h))))) (.-stretch h))
            tip (+ u (* 6 (sin (+ phase (* u 0.1)))))]
        (doto c
          (.beginPath)
          (.moveTo u 0)
          (.bezierCurveTo (+ u (* 7 (sin phase))) 8 (- u (* 6 (cos phase))) (* l 0.67) tip l))
        (stroke! thread 1)
        (when (and fine (even? j)) (arc tip l 1.1 ink))))
    (arc 0 0 17 (str color "48") color 1.35 PI T)
    (when fine (arc 0 0 12 nil (str color "8e") 0.9 PI T))
    (arc 0 -4 4 (str ink "b5"))))

(defn- flower [f fine color h phase]
  (let [skin (str color "38") w (* 9 (.-stretch h))]
    (dotimes [i f]
      (.rotate c (/ T f))
      (let [l (+ 20 (* 4 (cos (+ phase (* i 0.8)))))]
        (doto c
          (.beginPath)
          (.moveTo 0 0)
          (.bezierCurveTo (- w) 9 (- w) l 0 (+ l 2))
          (.bezierCurveTo w l w 9 0 0))
        (fill! skin)
        (stroke! color 0.9)
        (when fine (arc 0 (* l 0.7) 1 (.-ink h)))))
    (when fine (glitter c 0 0 6 (.-ink h)))))

(defn- fern [f fine color h phase]
  (let [skin (str color "34") w (* 6 (.-stretch h))]
    (dotimes [j f]
      (at [0 0 (+ (* j 2.4) (* (sin (+ phase j)) 0.12)) (- 1 (* (/ j (inc f)) 0.6))]
          (path [0 0, (- w) -10, 0 -26, w -13] skin color 0.9)
          (when fine
            (path [0 0, 0 -23] nil (.-ink h) 0.85)
            (arc 0 -26 1.35 (.-ink h)))))))

(defn- atom-like [f fine color h phase]
  (let [n (+ 2 (js-mod f 5)) ry (* 7 (.-stretch h)) ring (str color "cb")]
    (dotimes [i n]
      (.rotate c (/ PI n))
      (ellipse 0 0 24 ry nil ring 1.3)
      (when fine (arc (* 24 (cos (+ phase i))) (* ry (sin (+ phase i))) 2 (.-ink h))))
    (flare 0 0 13 (.-ink h) 1)))

(defn- creature [q x y z kind h]
  (let [color (if (pos? (js-mod (.-i q) 4)) (.-col h) (.-ink h))
        r (clamp (* (.-r q) z 0.59) 3 56)
        t (if less-motion 0 (* age (.-wind h)))
        fine (> r 8)
        f (if fine (.-lobes h) (min 5 (.-lobes h))) ; small bodies drop their beads
        phase (+ (.-angle q) t)
        awake (pos? (.-hp q))]
    (at [(+ x (* z 12 (cos phase))) (+ y (* z 15 (sin phase))) (+ (.-angle q) (* t (.-spin q) 0.25)) (/ r 20)]
        (when awake (*! (.-globalAlpha c) 0.76))
        (flare 0 0 (if (> (.-flash q) age) 100 41) color (if awake 0.39 0.9))
        (case kind
          1 (jellyfish f fine color h phase)
          2 (flower f fine color h phase)
          3 (fern f fine color h phase)
          (atom-like f fine color h phase))
        (when-not awake (glitter c 0 0 13 color)))))

;; ---------- a square of them ----------
(defn- mineral-dust "Sparse, curved veins of dust wind between rock formations." [n h u v veins]
  (saved
   (*! (.-globalAlpha c) veins)
   (set! (.-fillStyle c) (str (.-ink h) "52"))
   (dotimes [j 4]
     (dotimes [l 62]
       (let [t (/ (+ l (* (sin (+ n l)) 0.72)) 62)
             angle (+ (.-a h) (* t (.-stretch h) 3.6) (* j 1.57))
             r (+ 275 (* 1540 t) (* 55 (sin (+ (* l 0.78) n))) (* 23 (cos (+ j (* l 3)))))]
         (.fillRect c (sx (+ u (* r (cos angle)))) (sy (+ v (* r (sin angle)))) 1.45 1.45))))))

(defn- draw-square [n u v all]
  (let [z view-scale
        dx (/ (+ (* W 0.5) 96) z) dy (/ (+ (* H 0.6) 96) z)
        veins (near 520 1300) thin (near 230 520)
        ;; A body keeps its shape until it is a few pixels wide, then turns into a
        ;; light. A wide screen shows more bodies, so it lets go of the shapes sooner.
        least (* 5.5 (clamp (sqrt (/ (* W H) 3e5)) 1 1.7))
        kind (zone n) rocks (zero? kind)
        list (belt n) h (.-h list)]
    (when (and rocks (not= n 1) (pos? veins)) (mineral-dust n h u v veins))
    (each [q list]
      (when-not (or (= (.-reset q) js/Infinity)
                    (> (abs (- (+ (.-x q) u) cx)) dx) (> (abs (- (+ (.-y q) v) cy)) dy))
        (let [x (sx (+ (.-x q) u)) y (sy (+ (.-y q) v))
              size (* (.-r q) z)
              far (clamp (/ (- (+ least 3) size) 3) 0 1)
              third (zero? (js-mod (.-i q) 3))
              k (if third 1 thin)]         ; two in three lights fade before squares become sprites
          (when (and (pos? far) (pos? k) (or (not rocks) (pos? (.-hp q))))
            (let [color (cond rocks gold (pos? (js-mod (.-i q) 4)) (.-col h) :else (.-ink h))
                  w (max 4 (* size (if rocks 0.9 1.5)))
                  s (max 1.6 (* w 0.24))]
              (when third (flare x y w color (* far k (if rocks 0.8 0.95))))
              (set! (.-globalAlpha c) (* all far k))
              (set! (.-fillStyle c) color)
              (.fillRect c (- x (/ s 2)) (- y (/ s 2)) s s)
              (set! (.-globalAlpha c) all)))
          (when (< far 1)
            (saved
             (*! (.-globalAlpha c) (- 1 far))
             (if rocks (rock q x y z h) (creature q x y z kind h)))))))))

(defn- draw-beam "From the familiar to what it works on." []
  (let [seen (near 420 900)]
    (when (and (pos? seen) beam (= (.-n beam) stage) (< (- age (.-t beam)) 0.15))
      (let [a (sx (.-x wisp)) b (sy (.-y wisp)) x (sx (.. beam -p -x)) y (sy (.. beam -p -y)) t (/ (- age (.-t beam)) 0.15)]
        (saved
         (set! (.-globalAlpha c) (* seen (- 1 t)))
         (path [a b, x y] nil "#ffa34255" 6)
         (path [a b, x y] nil "#ffe7aa" 1.6)
         (glitter c x y 24 gold))))))

(defn draw-belt []
  (saved
   (set! (.-globalAlpha c) (near 150 270))
   (let [all (.-globalAlpha c)]
     (each-world 55 (fn [n u v] (draw-square n u v all))))
   (draw-beam)
   (each-back [q sparks i]
     (let [t (- age (.-start q))]
       (cond
         (> t 1.2) (.splice sparks i 1)
         (= (.-n q) stage)
         (let [f (* (- 1 (exp (* t -2))) 0.5)]
           (at [(sx (+ (.-x q) (* f (.-vx q)))) (sy (+ (.-y q) (* f (.-vy q)))) (+ (.-f q) (* t 4)) (* (- 1.2 t) view-scale)]
               (path [-7 -5, 5 -4, 8 2, 0 7, -6 3] "#554a4a" "#fcb179" 1))))))
   (each [q drops]
     (when (= (.-n q) stage)
       (let [x (sx (.-x q)) y (sy (.-y q))]
         (when-not (edge x y -14)
           (at [x y (+ (* age 1.8) (.-x q)) (- 0.95 (* 0.58 map-mix))]
               (flare 0 0 18 "#53eabd" 0.86)
               (diamond 0 0 5 "#80ffd5" true)
               (path [-3 0, 0 -4, 0 4] white))))))))
