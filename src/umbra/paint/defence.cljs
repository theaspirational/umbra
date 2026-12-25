;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.defence
  "A wave on the planet, to be read at a glance: where it comes from and when,
  how far the guards reach, what is left of the veil, every rock and every moth."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [PI T gold white clamp]]
            [umbra.canvas :refer [stones sans flare arc ellipse box label text-width diamond] :refer-macros [saved at path]]
            [umbra.crew :refer [crew-size skill]]
            [umbra.defence :refer [stand wave-line]]
            [umbra.lang :refer [min max abs cos sin round each *!]]
            [umbra.rules :refer [law]]
            [umbra.space :refer [sx sy edge near away radius lights]]
            [umbra.state :refer [c W H age compact less-motion view-scale wave invaders veil fetches]]))

(def ember "#ff9658")
(def ^:private cream "#efe6cf")
(let [[_ A P _ V] lights]
  (def ^:private aqua A) (def ^:private pink P) (def ^:private violet V))

(defn- struck "A flash on one that was just hit." [q u v s]
  (when (< (- age (.-hit q)) 0.12) (flare u v (* s 2.6) white 0.9)))

(defn- draw-rock
  "A stone with a tail of fire that points back the way it came, and a glowing
  bow on the side of the planet. A tougher one is bigger."
  [q u v z t]
  (let [s (max 6 (* z (+ 15 (* 1.2 (.-cap q))))) a (.-a q) l (max 26 (* z 150))
        x (* l (cos a)) y (* l (sin a))]
    (path [u v, (+ u x) (+ v y)] nil (str ember "4d") (* s 1.1))
    (path [u v, (+ u (* 0.55 x)) (+ v (* 0.55 y))] nil (str ember "99") (* s 0.6))
    (path [u v, (+ u (* 0.3 x)) (+ v (* 0.3 y))] nil "#ffe9cf" (max 1.5 (* s 0.28)))
    (flare u v (* s 3) ember 0.9)
    (at [u v (* t (.-spin q) 3)]
        (.drawImage c (aget stones (js-mod (.-i q) 12)) (- s) (- s) (* 2 s) (* 2 s)))
    (arc u v s nil "#ffd9b0" (max 1.3 (* s 0.16)) (+ a PI -1.1) (+ a PI 1.1))
    (when (pos? (.-slow q)) (arc u v (+ s 4) nil (str violet "aa") 1.2))
    (struck q u v s)))

(defn- draw-moth "Two pairs of pale wings. On the ground they are folded, and what it drank glows on it." [q u v z t]
  (let [s (clamp (* z 1.3) 0.42 1.5)
        drinks (= (.-state q) 1)
        flap (if drinks 0.3 (abs (sin (+ (* t 13) (.-t q)))))
        heading (+ (.-a q) (if (= (.-state q) 2) (/ PI 2) (/ PI -2)))]
    (flare u v (max 9 (* 17 s)) cream 0.5)
    (if (< z 0.09)
      (do (arc u v 2.3 cream)
          (path [(- u 4) (- v (* 3 flap)), u v, (+ u 4) (- v (* 3 flap))] nil (str cream "aa") 1))
      (at [u v heading s]
          (doseq [side [-1 1]]
            (saved
             (.scale c (* side (+ 0.3 (* 0.7 flap))) 1)
             (path [1 -2, 13 -12, 16 -2, 9 3, 1 1] (str cream "55") cream 1)
             (path [1 1, 9 4, 10 11, 4 9, 1 3] (str cream "30") (str cream "cc") 0.9)))
          (ellipse 0 0 2.2 6.5 "#2a2430" cream 0.9)
          (path [-1 -6, -4 -11] nil cream 0.8)
          (path [1 -6, 4 -11] nil cream 0.8)))
    (dotimes [i (min 6 (.-loot q))]
      (let [a (+ (* i 1.05) (* t 3)) d (max 6 (* 10 s))]
        (diamond (+ u (* d (cos a))) (+ v (* d (sin a))) 2.2 "#9dffe2" true)))
    (when (pos? (.-slow q)) (arc u v (max 6 (* 13 s)) nil (str violet "99") 1))
    (struck q u v (max 4 (* 9 s)))))

(defn- draw-veil "One arc for each hit it takes. Those that are spent are only dotted." [x y z r t]
  (let [n (.-whole wave)]
    (when (pos? n)
      (let [far (* z (+ r 22)) step (/ T n) gap (min 0.1 (* step 0.18))]
        (when (pos? veil) (flare x y (* far 1.3) pink 0.12))
        (dotimes [i n]
          (let [a (+ (* i step) (* t 0.12) gap) b (- (+ (* (inc i) step) (* t 0.12)) gap)]
            (if (< i veil)
              (do (arc x y far nil (str pink "d8") (max 1.5 (* z 4.5)) a b)
                  (arc x y (+ far 3) nil (str pink "50") 1 a b))
              (do (.setLineDash c #js [2 6])
                  (arc x y far nil (str pink "48") 1 a b)
                  (.setLineDash c #js [])))))))))

(defn- draw-warning "Before they are in reach: from where, and in how many seconds." [x y]
  (let [wait (- (.-at wave) age)]
    (when (pos? wait)
      (let [a (.-from wave) i (cos a) j (sin a)
            ;; On the rim of the free part of the screen, on their side of the planet.
            far (max 70 (min (cond (pos? i) (/ (- W 34 x) i) (neg? i) (/ (- 34 x) i) :else 1e9)
                             (cond (pos? j) (/ (- H 176 y) j) (neg? j) (/ (- 124 y) j) :else 1e9)))
            u (+ x (* far i)) v (+ y (* far j))
            beat (if less-motion 0 (mod (* age 1.6) 1))]
        (flare u v 30 ember 0.35)
        (at [u v (+ a PI)]               ; they point at the planet
            (dotimes [i 3]
              (let [o (+ (* (- i 1) 9) (* beat 9))]
                (saved
                 (*! (.-globalAlpha c) (clamp (- 1.2 (/ (abs (- o 4)) 13)) 0.15 1))
                 (path [(- o 5) -7, (+ o 2) 0, (- o 5) 7] nil ember 2.3)))))
        (label (str (max 1 (round wait)) " s") u (+ v (if (> (sin a) 0.5) -22 22)) 12 ember "center" 700 true)))))

(defn draw-siege "The wave around the planet. The bolts of the guards come over it." []
  (when wave
    (let [seen (near 150 230)]
      (when (pos? seen)
        (let [p (away) x (sx (.-x p)) y (sy (.-y p)) z view-scale r (radius) t (if less-motion 0 age)]
          (saved
           (*! (.-globalAlpha c) seen)
           (when-not (edge x y (* z -2200))
             (when (pos? (crew-size "guard")) (arc x y (* z (+ r (skill "guard"))) nil (str gold "3c") 1.2))
             (when (pos? (stand "lamplighter"))
               (.setLineDash c #js [3 8])
               (arc x y (* z (+ r (:lamps (first (:siege law))))) nil (str violet "66") 1.1)
               (.setLineDash c #js []))
             (draw-veil x y z r t))
           (when-not (edge x y 0) (draw-warning x y))
           (each [f fetches]
             (saved
              (*! (.-globalAlpha c) (clamp (- 1 (/ (- age (.-t f)) 0.3)) 0 1))
              (path [x y, (sx (+ (.-x p) (.-x f))) (sy (+ (.-y p) (.-y f)))] nil aqua 1.6)))
           (each [q invaders]
             (let [u (sx (+ (.-x p) (.-x q))) v (sy (+ (.-y p) (.-y q)))]
               (when-not (edge u v -40)
                 (if (= (.-kind q) "rock") (draw-rock q u v z t) (draw-moth q u v z t)))))))))))

(defn draw-wave-line "One line about the wave, under the top of the screen, wherever the spirit is." []
  (when-let [s (wave-line)]
    (set! (.-font c) (str "600 12px " sans))
    (let [w (+ (text-width s) 42) x (/ W 2) y (cond (< H 500) 100 compact 112 :else 130) left (- x (/ w 2))]
      (box left (- y 13) w 26 13 "#1c0f0aeb" (str ember "a0"))
      (at [(+ left 15) y (* 0.4 (if less-motion 0 age))]
          (path [-5 -1, -1 -5, 4 -3, 5 2, 0 5, -4 3] (str ember "55") ember 1.3))
      (label s (+ x 9) (+ y 0.5) 12 "#ffe6d2" "center" 600))))
