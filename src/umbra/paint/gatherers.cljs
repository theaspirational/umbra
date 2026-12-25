;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.gatherers
  "Gatherers and the rich place they are after. All that a race needs can be
  read: where each of them is going, how long it takes, and what is left."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [T gold white sub clamp meters]]
            [umbra.canvas :refer [flare arc label glitter] :refer-macros [saved at path]]
            [umbra.flight :refer [record]]
            [umbra.gatherers :refer [spot-here goal-spot bounty-left follow-gatherer go-to-bounty]]
            [umbra.lang :refer [min max cos sin atan2 hypot ceil each *!]]
            [umbra.paint.spirit :refer [spirit draw-tail guide]]
            [umbra.rules :refer [flight-law]]
            [umbra.space :refer [distance sx sy edge near adrift]]
            [umbra.state :refer [c W H me age view-scale gatherers bounty taps homing]]))

(def ^:private mint "#80ffd5")
(defn- seconds [n] (str (ceil (max 0 n)) " s"))

(defn- who-comes "Who will be there, and when." [p]
  (let [all (.filter gatherers #(nil? (.-off %))) n (.-length all)]
    (cond
      (< age (.-ripe bounty)) (str "ripe in " (seconds (- (.-ripe bounty) age)))
      (zero? n) (str "over in " (seconds (- (.-ends bounty) age)))
      :else (let [t (apply js/Math.min (map #(/ (max 0 (- (distance % p) (.-r bounty))) (.-speed %)) all))]
              (if (< t 0.5) (if (= n 1) "a gatherer is at it" "gatherers are at it") (str "gatherer in " (seconds t)))))))

(defn draw-bounty []
  (when bounty
    (let [p (spot-here bounty) x (sx (.-x p)) y (sy (.-y p)) z view-scale r (* z (.-r bounty))
          ripe (>= age (.-ripe bounty)) seen (near 45 110) close (near 300 700)
          grown (clamp (/ (- age (.-born bounty)) (- (.-ripe bounty) (.-born bounty))) 0.15 1)]
      (when (and (pos? seen) (not (edge x y (- (- r) 40))))
        (saved
         (*! (.-globalAlpha c) seen)
         (flare x y (max 14 (* r 1.5)) gold (* 0.14 grown))
         (each [q (.-list bounty) i]
           (let [q (spot-here q) u (sx (.-x q)) v (sy (.-y q)) beat (sin (+ (* age 2.4) i))]
             (flare u v (* (+ 74 (* 9 beat)) (max 0.12 z)) gold (* 0.95 grown))
             (when (and ripe (pos? close)) (arc u v (* z (+ (.-r q) 24 (* 3 beat))) nil (str gold "a6") 1.5))))
         (when ripe
           (.setLineDash c #js [3 9])
           (set! (.-lineDashOffset c) (* age 6))
           (arc x y (max 9 r) nil (str gold "8c") 1.3)
           (.setLineDash c #js [])
           (arc x y (max 9 r) nil gold 2 (/ T -4) (+ (/ T -4) (* T (clamp (/ (- (.-ends bounty) age) (- (.-ends bounty) (.-ripe bounty))) 0 1))))))))))

(defn- tell-bounty "How much is left there, for how long, and where it is once it is out of sight." []
  (let [p (spot-here bounty) x (sx (.-x p)) y (sy (.-y p)) r (* view-scale (.-r bounty))
        ripe (>= age (.-ripe bounty)) close (near 300 700) left (bounty-left)]
    (when (and (pos? close) (not (edge x y (- (- r) 40))))
      (saved
       (*! (.-globalAlpha c) close)
       (set! (.-shadowColor c) "#000")
       (set! (.-shadowBlur c) 6)
       (let [v (clamp (- y r 30) 104 (- H 190))]
         (label (if (pos? left) (str left " light") "Rich place") x v 13.5 (if ripe gold sub) "center" 650)
         (label (who-comes p) x (+ v 16) 11 sub "center" 500))))
    (when (and ripe (edge x y 24) (pos? close))
      (when-let [at (guide p gold (str left " light · " (meters (distance p me))))]
        (.push taps #js {:x (.-x at) :y (.-y at) :r 28 :f go-to-bounty})))))

(defn- draw-way "A thin line to what it wants next." [g x y]
  (when-let [p (goal-spot g)]
    (let [u (sx (.-x p)) v (sy (.-y p)) l (hypot (- u x) (- v y))]
      (when (> l 34)
        (at [x y (atan2 (- v y) (- u x))]
            (.setLineDash c #js [2 7])
            (set! (.-lineDashOffset c) (* age -16))
            (path [24 0, (- l 10) 0] nil (str (.-col g) "66") 1.1)
            (.setLineDash c #js [])))
      (when (and bounty (>= age (.-ripe bounty)) (> l 12))
        (arc u v 9 nil (str (.-col g) "99") 1.2)))))

(defn draw-gatherers []
  (when bounty (tell-bounty))
  (each [g gatherers]
    (let [x (sx (.-x g)) y (sy (.-y g)) dot (- 1 (near 300 560)) color (.-col g)]
      (when (and (pos? dot) (not (edge x y -12)))
        (saved
         (*! (.-globalAlpha c) dot)
         (flare x y 14 color 0.6)
         (arc x y 2.8 color)))
      (when (< dot 1)
        (record g)
        (saved
         (*! (.-globalAlpha c) (- 1 dot))
         (draw-way g x y)
         (when (< (- age (.-hit g)) 0.2)
           (let [q (spot-here (.-on g)) u (sx (.-x q)) v (sy (.-y q))]
             (*! (.-globalAlpha c) (- 1 (/ (- age (.-hit g)) 0.2)))
             (path [x y, u v] nil (str color "66") 5)
             (path [x y, u v] nil white 1.3)
             (glitter c u v 16 color))))
        (when-not (edge x y -400) (draw-tail g (.-track g) (.-flow g) 0))
        (spirit g false)
        (when-not (or bounty (adrift) (edge x y 0)) ; in a race a tap is always a point to fly to
          (.push taps #js {:x x :y y :r 26 :f #(follow-gatherer g)}))))))
