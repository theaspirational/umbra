;; SPDX-License-Identifier: MPL-2.0
(ns umbra.canvas
  "Lines, circles, letters and the soft light everything here is made of."
  (:refer-clojure :exclude [max])
  (:require [umbra.base :refer [T clamp white rng]]
            [umbra.lang :refer [max cos sin hypot floor put!]]
            [umbra.state :refer [c]])
  (:require-macros [umbra.canvas :refer [path]]))

(defn new-canvas [w h]
  (put! (js/document.createElement "canvas") width w height h))

(defn enter "Used by the macro (at [x y angle scale] …)." [x y a s]
  (.save c)
  (.translate c x y)
  (when-not (zero? a) (.rotate c a))
  (when-not (== s 1) (.scale c s s)))

(defn fill! [color] (set! (.-fillStyle c) color) (.fill c))
(defn stroke! [color width] (set! (.-strokeStyle c) color) (set! (.-lineWidth c) width) (.stroke c))

(defn line "Used by the macro (path [x y, x y] fill stroke width)."
  ([points fill] (line points fill nil 1))
  ([points fill stroke] (line points fill stroke 1))
  ([points fill stroke width]
   (.beginPath c)
   (.moveTo c (aget points 0) (aget points 1))
   (let [n (alength points)]
     (loop [i 2]
       (when (< i n)
         (.lineTo c (aget points i) (aget points (inc i)))
         (recur (+ i 2)))))
   (when fill (.closePath c) (fill! fill))
   (when stroke (stroke! stroke width))))

(defn arc
  ([x y r fill] (arc x y r fill nil 1 0 T))
  ([x y r fill stroke] (arc x y r fill stroke 1 0 T))
  ([x y r fill stroke width] (arc x y r fill stroke width 0 T))
  ([x y r fill stroke width from to]
   (.beginPath c)
   (.arc c x y r from to)
   (when fill (fill! fill))
   (when stroke (stroke! stroke width))))

(defn ellipse [x y rx ry fill stroke width]
  (.beginPath c)
  (.ellipse c x y rx ry 0 0 T)
  (when fill (fill! fill))
  (when stroke (stroke! stroke width)))

(defn box [x y w h r fill stroke]
  (.beginPath c)
  (if (.-roundRect c) (.roundRect c x y w h r) (.rect c x y w h))
  (when fill (fill! fill))
  (when stroke (stroke! stroke 1)))

(def mono "ui-monospace,Menlo,Consolas,\"DejaVu Sans Mono\",monospace")
(def sans "-apple-system,BlinkMacSystemFont,\"Segoe UI\",Arial,\"DejaVu Sans\",sans-serif")
(defn label
  ([s x y size] (label s x y size white "left" 500 false))
  ([s x y size color] (label s x y size color "left" 500 false))
  ([s x y size color align] (label s x y size color align 500 false))
  ([s x y size color align weight] (label s x y size color align weight false))
  ([s x y size color align weight mono?]
   (set! (.-font c) (str weight " " size "px " (if mono? mono sans)))
   (set! (.-textAlign c) align)
   (set! (.-textBaseline c) "middle")
   (set! (.-fillStyle c) color)
   (.fillText c s x y)))
(defn text-width [s] (.-width (.measureText c s)))

(defn diamond [x y r color full?]
  (path [(- x r) y, x (- y r), (+ x r) y, x (+ y r), (- x r) y] (when full? color) color 1.4))

;; ---------- light ----------
(defonce ^:private sprites (js/Map.))
(defn- sprite "A round glow of one colour, painted once." [color]
  (or (.get sprites color)
      (let [img (new-canvas 128 128)
            b (.getContext img "2d")
            glow (.createRadialGradient b 64 64 0 64 64 64)]
        (doseq [[stop alpha] [[0 "ff"] [0.05 "db"] [0.19 "72"] [0.4 "30"] [0.72 "0e"] [1 "00"]]]
          (.addColorStop glow stop (str color alpha)))
        (set! (.-fillStyle b) glow)
        (.fillRect b 0 0 128 128)
        (.set sprites color img)
        (when js/window.createImageBitmap
          (-> (js/createImageBitmap img) (.then #(.set sprites color %)) (.catch (fn []))))
        img)))

(defn flare
  ([x y w color] (flare x y w color 1 w c))
  ([x y w color alpha] (flare x y w color alpha w c))
  ([x y w color alpha h] (flare x y w color alpha h c))
  ([x y w color alpha h g]
   (let [img (sprite color) before (.-globalAlpha g)]
     (set! (.-globalAlpha g) (* before (clamp alpha 0 1)))
     (.drawImage g img (- x w) (- y h) (* 2 w) (* 2 h))
     (set! (.-globalAlpha g) before))))

(defn glitter "A star with two rays." [g x y size color]
  (flare x y (* size 1.5) color 0.7 (* size 1.5) g)
  (flare x y (* size 2) color 0.54 0.85 g)
  (flare x y 0.84 color 0.6 (* size 1.4) g)
  (set! (.-fillStyle g) "#fff")
  (.beginPath g)
  (.arc g x y (clamp (* size 0.145) 0.5 1.7) 0 T)
  (.fill g))

(defn halo "A radial gradient with [place colour] stops." [x0 y0 r0 x1 y1 r1 stops]
  (let [g (.createRadialGradient c x0 y0 r0 x1 y1 r1)]
    (doseq [[place color] stops] (.addColorStop g place color))
    g))

;; ---------- asteroids ----------
(defn- stone "One asteroid: a random mesh of triangles, lit from the upper right." [j]
  (let [img (new-canvas 190 190)
        d (.getContext img "2d")
        r (rng (* 651 (+ 597 j)))
        vertex (fn [a k]
                 (let [s (* k (+ 0.72 (* 0.29 (r))))
                       x (+ 95 (* (cos a) s))]
                   #js [x (+ 95 (* (sin a) s (+ 0.63 (* 0.29 (r)))))]))
        third (fn [p q t k] (/ (+ (aget p k) (aget q k) (aget t k)) 3))
        tri (fn tri [p q t depth]
              (let [far (hypot (- (aget p 0) 95) (- (aget p 1) 95))
                    u (r)
                    v (clamp (+ (/ (- 95 (aget p 1)) 75) (max 0 (/ (- (aget p 0) 91) 145))) 0 1)]
                (if (pos? depth)
                  (let [g #js [(third p q t 0) (third p q t 1)]]
                    (tri p q g (dec depth))
                    (tri q t g (dec depth))
                    (tri t p g (dec depth)))
                  (let [z (clamp (+ (* (- v 0.17) u u 0.8) (* 0.12 (r))) 0.01 1)
                        b (if (and (> far 52) (> v 0.46)) z 0)
                        color (str "rgb(" (floor (+ 4 (* z 62) (* b 161))) ","
                                   (floor (+ 9 (* z 74) (* b 102))) ","
                                   (floor (+ 19 (* z 96) (* b 48))) ")")]
                    (.beginPath d)
                    (.moveTo d (aget p 0) (aget p 1))
                    (.lineTo d (aget q 0) (aget q 1))
                    (.lineTo d (aget t 0) (aget t 1))
                    (.closePath d)
                    (set! (.-fillStyle d) color)
                    (.fill d)
                    (set! (.-strokeStyle d) color)
                    (set! (.-lineWidth d) 1)
                    (.stroke d)))))
        m 12
        rim (vec (for [k (range m)]
                   (let [a (/ (* T k) m)
                         outer (vertex a 89)]
                     [outer (vertex (+ a 0.22) 48)])))]
    (dotimes [k m]
      (let [[outer inner] (rim k)
            [outer2 inner2] (rim (mod (inc k) m))]
        (tri outer outer2 inner 2)
        (tri outer2 inner2 inner 2)
        (tri inner inner2 #js [91 94] 2)))
    img))
(defonce stones #js [])
(defn paint-stones [] (dotimes [i 12] (aset stones i (stone i))))
