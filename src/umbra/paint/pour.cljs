;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.pour
  "A tail that passes over to a planet: the lights stream in, crumble on their
  way around it, touch the ground and melt into its glow."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [clamp ice]]
            [umbra.canvas :refer [flare arc diamond stroke!] :refer-macros [saved]]
            [umbra.lang :refer [min max cos sin atan2 ceil each put! *!]]
            [umbra.pour :refer [SINK flowed wind! trace!]]
            [umbra.space :refer [near sx sy edge span gx gy]]
            [umbra.state :refer [c stage age low less-motion view-scale pours]]))

(def ^:private spot #js {:x 0 :y 0})     ; one for all of them: nothing is made anew in a frame

(defn- melt
  "One light in the ground. f runs from 0 to 1. A bow of light runs along the
  rim to both sides, a glow sinks toward the core, and a few last sparks go with it."
  [x y z r a f i golden small]
  (let [g (- 1 f) deep (- 1 (* g g)) soft (if golden "#ffb347" "#53eabd") core (if golden "#ffe2a0" "#9dffe2")
        u (cos a) v (sin a) alpha (.-globalAlpha c)
        d (* z r (- 1 (* 0.62 deep)))]
    (flare (+ x (* d u)) (+ y (* d v)) (* z r (+ 0.3 (* 0.5 deep))) soft (* 0.62 g))
    (when (< f 0.14) (flare (+ x (* z r u)) (+ y (* z r v)) (max 6 (* z 34 (- 1 (/ f 0.14)))) core 0.9))
    (when (and (> (* z r) 9) (not small))
      (let [wide (+ 0.05 (* 0.62 deep))]
        (set! (.-globalAlpha c) (* alpha g g 0.85))
        (arc x y (* z (+ r 1)) nil core (max 0.8 (* z 3.4 g)) (- a wide) (+ a wide)))
      (when (and (not low) (not less-motion))
        (set! (.-fillStyle c) core)
        (dotimes [j 5]
          (let [k (- j 2) b (+ a (* k (+ 0.03 (* 0.11 deep)) (+ 1 (* 0.3 (sin (+ i j))))))
                ;; They leap up a little and fall in.
                e (* z (+ r (* (- 17 (* 4 (max k (- k)))) (sin (* 3.1416 (min 1 (* 1.7 f))))) (* -0.4 r f f)))
                s (max 1 (* z 3.6 g))]
            (set! (.-globalAlpha c) (* alpha g))
            (.fillRect c (+ x (* e (cos b)) (/ s -2)) (+ y (* e (sin b)) (/ s -2)) s s))))
      (set! (.-globalAlpha c) alpha))))

(defn- light "One light under way. On its way around the planet it trails a thread and crumbles into dust." [p w i x y z r gone golden n]
  (let [ahead (- (.-wait w) gone) size (* (max 1 (* z (- 4.6 (/ (* 2.4 i) n)))) (min 1 (- (.-flow p) i)))
        size (max size 1)
        soft (if golden "#ffb347" "#53eabd") core (if golden "#ffe2a0" "#9dffe2")
        q (/ (- ahead) (.-way w))
        a (+ (* i 2.4) (* age 1.4)) o (* (+ 5 (* 3 (sin (* i 1.7)))) (- 1 (clamp q 0 1)))]
    (if (neg? q)
      (trace! p (min (.-s w) ahead) spot)
      (wind! p w q r spot))
    (let [u (+ x (* z (+ (.-x spot) (* (cos a) o)))) v (+ y (* z (+ (.-y spot) (* (sin a) o))))]
      (when (and (pos? q) (> z 0.06))
        ;; A handful crumbles into as much dust as a long tail does.
        (let [alpha (.-globalAlpha c) grains (cond low 2 (< n 12) 8 :else 5) fade (min 1 (* 6 q))]
          ;; Three strokes, each shorter than the one before: the thread thins out behind the light.
          (doseq [long (if low [4] [7 4 2])]
            (.beginPath c)
            (.moveTo c u v)
            (dotimes [j long]
              (wind! p w (max 0 (- q (* 0.026 (inc j)))) r spot)
              (.lineTo c (+ x (* z (.-x spot))) (+ y (* z (.-y spot)))))
            (set! (.-globalAlpha c) (* alpha 0.26 fade))
            (stroke! core (max 0.7 (* z (- 3.4 (* 0.3 long))))))
          (set! (.-fillStyle c) core)
          (dotimes [j grains]            ; dust, more of it the closer the ground
            (let [b (- q 0.02 (* (if (> grains 5) 0.03 0.045) j))]
              (when (pos? b)
                (wind! p w b r spot)
                (let [k (+ (* i 7.3) (* j 2.1)) off (* (+ 3 (* 13 q)) (+ 0.4 (* 0.2 (js-mod j 5)))) s (max 1 (* z 3.2 (- 1 (* 0.09 j))))]
                  (set! (.-globalAlpha c) (* alpha fade (- 0.9 (* 0.1 j))))
                  (.fillRect c (+ x (* z (+ (.-x spot) (* off (cos (+ k (* 2.3 age)))))) (/ s -2))
                             (+ y (* z (+ (.-y spot) (* off (sin (+ k (* 2.3 age)))))) (/ s -2)) s s)))))
          (set! (.-globalAlpha c) alpha)))
      (flare u v (* size (+ 4.5 (* 2 (clamp q 0 1)))) soft 0.75)
      (diamond u v (* size (if golden 1.25 1)) core true))))

(defn- thread "What is still on the flown path hangs together, as the tail did." [p x y z gone]
  (let [first (.find (.-lights p) #(> (- (.-wait %) gone) 0)) all (.-lights p) end (aget all (dec (alength all)))]
    (when (and first (> (- (.-wait end) gone) 0))
      (let [to (min (.-s end) (- (.-wait end) gone)) steps (max 2 (ceil (/ to 28)))]
        (.beginPath c)
        (dotimes [i (inc steps)]
          (trace! p (* to (/ i steps)) spot)
          (.lineTo c (+ x (* z (.-x spot))) (+ y (* z (.-y spot)))))
        (when (> z 0.2) (stroke! "#53eabd1c" (max 1.5 (* z 9))))
        (stroke! "#9dffe238" (max 0.7 (* z 1.6)))))))

(defn- draw-pour [p seen]
  (let [to (.-to p) n (.-n to) z view-scale r ((.-radius to)) t (- age (.-t p))
        x (sx (+ (* (- (gx n) (gx stage)) span) (.-x to))) y (sy (+ (* (- (gy n) (gy stage)) span) (.-y to)))
        lights (.-lights p) all (alength lights) gone (if less-motion 0 (flowed p t))
        hop (ceil (/ 4 (max 0.1 (* 56 z)))) small (< (* z r) 14)
        pulse (volatile! 0)]
    (when-not (edge x y (* z -2300))
      (saved
       (*! (.-globalAlpha c) seen)
       (each [w lights i]
         (let [f (/ (- t (.-at w)) SINK)]
           (when (< 0 f 1) (vreset! pulse (+ @pulse (* (- 1 f) (- 1 f)))))
           (when (and (< 0 f 1) (zero? (js-mod i (if low (* 2 hop) hop))))
             (wind! p w 1 r spot)
             (melt x y z r (atan2 (.-y spot) (.-x spot)) f i (< i (.-gold p)) small))))
       ;; The whole planet lights up with what it takes in, with each single light of a small load too.
       (when (pos? @pulse)
         (let [much (* @pulse (+ 1 (/ 8 all)))]
           (flare x y (max 15 (* z r 1.75)) "#80ffd5" (min 0.55 (* 0.085 much)))
           (flare x y (max 9 (* z r 0.8)) ice (min 0.35 (* 0.05 much)))))
       ;; After the last one it breathes out.
       (let [f (/ (- t (.-end p) 0.12) (- SINK 0.12))]
         (when (and (< 0 f 1) (> all 2) (not small) (not less-motion))
           (let [g (- 1 f)]
             (*! (.-globalAlpha c) (* g g))
             (arc x y (* z (+ r (* 64 (- 1 (* g g))))) nil "#80ffd5" (max 1 (* z 3 g)))
             (set! (.-globalAlpha c) (/ (.-globalAlpha c) (max 1e-6 (* g g)))))))
       (when (< t (.-end p))
         (when less-motion (*! (.-globalAlpha c) (clamp (- 1 (/ t 0.9)) 0 1)))
         (thread p x y z gone)
         (each [w lights i]
           (when (and (< t (.-at w)) (zero? (js-mod i hop)))
             (light p w i x y z r gone (< i (.-gold p)) all))))))))

(defn draw-pours []
  (let [seen (near 36 130)]
    (when (pos? seen) (each [p pours] (draw-pour p seen)))))
