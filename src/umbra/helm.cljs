;; SPDX-License-Identifier: MPL-2.0
(ns umbra.helm
  "Orders to the spirit: fly there, stop, wake up in another square."
  (:require [umbra.lang :refer [sets! put!]]
            [umbra.space :refer [distance]]
            [umbra.state :refer [me wisp stage target homing pending-gate map-open rejoin view-scale
                                 cx cy ring-now track hunters gatherers bounty rays voyage casts]]))

(defn stop []
  (sets! pending-gate 0, target nil, voyage nil)
  (put! me vx 0, vy 0))
(defn steer-to [p]
  (sets! homing nil, pending-gate 0, target #js {:x (.-x p) :y (.-y p)}))
(defn fly-to [p]
  (if (< (* (distance p me) view-scale) 10)
    (stop)
    (do (steer-to p) (set! rejoin true))))

(defn sector [n] (sets! stage n, map-open false))
(defn reset-flight "A fresh start at this place of the square." [x y]
  (sets! ring-now -1, voyage nil, track #js [], hunters #js [], gatherers #js [], bounty nil, rays #js [], casts #js [], pending-gate 0, target nil, cx x, cy y)
  (put! me x x, y y, vx 0, vy 0)
  (put! wisp x (+ x 36), y (- y 24), dx 36, dy -24, vx 0, vy 0)
  (set! (.. me -trail -length) 0))
(defn arrive "To a square and a place in it." [n x y] (sector n) (reset-flight x y))
