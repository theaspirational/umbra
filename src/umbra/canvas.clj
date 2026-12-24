;; SPDX-License-Identifier: MPL-2.0
(ns umbra.canvas)

(defmacro saved "Draws without leaving a trace in the state of the canvas." [& body]
  `(do (.save umbra.state/c) ~@body (.restore umbra.state/c)))

(defmacro at "Draws around a point: (at [x y angle scale] …)" [[x y a s] & body]
  `(do (umbra.canvas/enter ~x ~y ~(or a 0) ~(or s 1)) ~@body (.restore umbra.state/c)))

(defmacro path
  "A line through points: (path [x y, x y] fill stroke width). A written-out
  vector becomes an array while the game is built, so it costs nothing."
  [points & style]
  `(umbra.canvas/line ~(if (vector? points) `(cljs.core/array ~@points) points) ~@style))
