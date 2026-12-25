;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.estate
  "Your other planets, as only you see them: quiet discs in their squares and
  stars on the map. A tap goes there."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [T ice clamp]]
            [umbra.canvas :refer [flare arc label glitter] :refer-macros [saved at]]
            [umbra.estate :refer [travel-to]]
            [umbra.lang :refer [min log2]]
            [umbra.paint.planet :refer [house nightfall]]
            [umbra.space :refer [span gx gy near sx sy edge radius place-of at-home sunward-from]]
            [umbra.state :refer [c stage others view-scale taps]]))

(def ^:private tint "#bfafff")
(defn- seen-from-here "Where it is, seen from this square." [p]
  (let [q (place-of p)]
    #js {:x (+ (* (- (gx (.-n p)) (gx stage)) span) (.-x q)) :y (+ (* (- (gy (.-n p)) (gy stage)) span) (.-y q))}))

(defn draw-estate "m is how far away the view is." [m]
  (.forEach others
            (fn [r]
              (let [p (.-p r) q (seen-from-here p) x (sx (.-x q)) y (sy (.-y q)) z view-scale R (radius p)
                    life (min 1 (/ (.-shards p) 900)) close (near 170 300)]
                (when-not (edge x y (* -3 R z))
                  (when (pos? close)
                    (saved
                     (set! (.-globalAlpha c) close)
                     (at [x y 0 z]
                         (flare 0 0 (* R (+ 1.7 life)) tint (+ 0.2 (* 0.3 life)))
                         (arc 0 0 R "#04070f")
                         (flare 0 0 (* R 0.95) tint (+ 0.15 (* 0.4 life)))
                         (nightfall R (sunward-from (.-n p) (place-of p)))
                         (arc 0 0 R nil (str tint "a0") 1.3)
                         (arc 0 0 (* R 0.72) nil (str tint "38") 1)
                         (house 0 0 (/ R 34) (str tint "b0")))
                     (label (.-name p) x (+ y (* (+ R 26) z) 10) 12 tint "center" 600)))
                  (when (pos? m)
                    (let [w (* (+ 11 (* 7 (log2 (+ 1 (/ (.-shards p) 25))))) (clamp (+ 0.4 (/ (* z span) 30)) 0 1))]
                      (saved
                       (set! (.-globalAlpha c) m)
                       (flare x y (* w 1.4) tint 0.7)
                       (glitter c x y (* w 0.35) "#efeaff")
                       (arc x y 9 nil (str tint "88") 1)
                       (when (> (* z span) 10) (label (.-name p) x (+ y (* w 0.3) 17) 12 "#ddd4ff" "center" 600)))))
                  (when-not (at-home)
                    (.push taps #js {:x x :y y :r (clamp (* R z) 22 90) :f #(travel-to (.-id p))})))))))
