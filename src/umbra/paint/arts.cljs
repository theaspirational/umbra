;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.arts
  "How skills look: in the world, and on the bar at the bottom of the screen."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.arts :as arts :refer [place-of-caster tint-of wait-left slow-till]]
            [umbra.base :refer [PI T clamp white gold ice]]
            [umbra.battle :refer [each-gunner]]
            [umbra.canvas :refer [flare arc box label diamond] :refer-macros [saved at path]]
            [umbra.lang :refer [min max cos sin ceil each *!]]
            [umbra.skills :refer [icons]]
            [umbra.space :refer [sx sy edge near]]
            [umbra.state :refer [c W H age casts view-scale less-motion]]))

(def ^:private fire "#ffb27a")
(def ^:private violet "#b9a4ff")
(def ^:private mint "#80ffd5")

;; ---------- in the world ----------
(defn- draw-rocket [q z]
  (let [trail (.-trail q) n (alength trail) x (sx (.-x q)) y (sy (.-y q))]
    (dotimes [i (max 0 (dec n))]
      (let [u (aget trail i) v (aget trail (inc i)) f (/ i n)]
        (path [(sx (.-x u)) (sy (.-y u)), (sx (.-x v)) (sy (.-y v))] nil (str "rgba(255," (js/Math.round (+ 120 (* 90 f))) ",90," (* 0.7 f) ")") (max 1 (* 8 f z)))))
    (flare x y (max 14 (* 46 z)) "#ff9658" 0.9)
    (at [x y (.-a q) (clamp (* 1.5 z) 0.6 1.6)]
        (path [11 0, 4 -4, -7 -4, -7 4, 4 4] "#ffe9d6" fire 1)
        (path [-7 -4, -11 -8, -4 -4] fire)
        (path [-7 4, -11 8, -4 4] fire))))
(defn- draw-stasis [q z]
  (let [x (sx (.-x q)) y (sy (.-y q)) r (* z (.-r q)) t (- age (.-t q)) seen (min 1 (* 5 t) (* 2.5 (- (.-end q) age))) r (* r (min 1 (+ 0.3 (* 4 t))))]
    (when-not (edge x y (- r))
      (saved
       (*! (.-globalAlpha c) seen)
       (arc x y r "#8f7bff1f" (str violet "cc") 1.6)
       (arc x y (* r 0.96) nil (str violet "44") 5)
       (dotimes [i 12]                   ; the face of a clock that stands still
         (let [a (* i (/ PI 6)) k (if (zero? (js-mod i 3)) 0.84 0.9)]
           (path [(+ x (* r k (cos a))) (+ y (* r k (sin a))), (+ x (* r 0.95 (cos a))) (+ y (* r 0.95 (sin a)))] nil violet 1.6)))
       (path [x (- y (* r 0.6)), x y, (+ x (* r 0.36)) (+ y (* r 0.2))] nil (str violet "77") 2)))))
(defn- draw-wisp [q z]
  (let [x (sx (.-x q)) y (sy (.-y q)) s (clamp (* z 1.6) 0.7 1.7)]
    (flare x y (* 19 s) gold 0.95)
    (at [x y (sin (+ (* age 3) (.-i q))) s]
        (let [h (+ 5 (* 2 (sin (+ (* age 14) (.-i q)))))]
          (path [-1 -1, -8 (- h), -5 1] "#ffe5a2" gold 0.8)
          (path [1 -1, 8 (- h), 5 1] "#ffe5a2" gold 0.8))
        (arc 0 0 3 "#fff1a7"))))
(defn- draw-line "A shot of a wisp, or the way of a leap." [q color width]
  (let [left (/ (- (.-end q) age) (- (.-end q) (.-t q))) x (sx (.-x q)) y (sy (.-y q)) u (sx (+ (.-x q) (.-dx q))) v (sy (+ (.-y q) (.-dy q)))]
    (saved
     (*! (.-globalAlpha c) (clamp left 0 1))
     (path [x y, u v] nil (str color "55") (* 3 width))
     (path [x y, u v] nil "#fff" width))))

(defn- draw-beam [s w z]
  (let [p (place-of-caster s) x (sx (.-x p)) y (sy (.-y p)) l (* z (.-reach w)) shake (if less-motion 1 (+ 0.85 (* 0.15 (sin (* age 47))))) seen (min 1 (* 4 (- (.-till w) age)))]
    (saved
     (*! (.-globalAlpha c) seen)
     (at [x y (.-a w)]
         (let [k (max 2 (* z 26 shake))]
           (path [0 0, l (- k), l k] "#7dffea22" nil 1)
           (path [0 0, l 0] nil "#59ffe033" (* 2.2 k))
           (path [0 0, l 0] nil "#a6fff099" (* 0.8 k))
           (path [0 0, l 0] nil "#f6fffd" (max 1.6 (* 0.3 k))))
         (dotimes [i 5]                  ; what flies along in it
           (let [d (* l (mod (+ (* age 1.9) (* i 0.2)) 1))] (diamond d (* (if (odd? i) 1 -1) z 7) (max 1.5 (* 4 z)) "#fff" true))))
     (flare x y (max 20 (* 60 z)) "#8dffef" 0.9))))
(defn- draw-shield [s z]
  (let [p (place-of-caster s) x (sx (.-x p)) y (sy (.-y p)) left (- (.-shield s) age) r (max 20 (* z 46)) beat (if (and (< left 1.2) (not less-motion)) (+ 0.5 (* 0.5 (sin (* age 18)))) 1)]
    (saved
     (*! (.-globalAlpha c) (* beat (min 1 (* 3 left))))
     (arc x y r (str mint "17") (str mint "dd") 1.8)
     (arc x y (* r 0.86) nil (str mint "66") 3 (- (* age 1.3)) (- 1.1 (* age 1.3)))
     (arc x y (* r 0.86) nil (str mint "66") 3 (- PI (* age 1.3)) (- (+ PI 1.1) (* age 1.3))))))

(defn draw-arts "Everything that skills set going, over the invaders and raiders." []
  (let [z view-scale seen (near 150 230)]
    (when (pos? seen)
      (saved
       (*! (.-globalAlpha c) seen)
       (each [q casts] (when (= (.-kind q) "stasis") (draw-stasis q z)))
       (each-gunner (fn [s] (when-let [w (.-ray s)] (draw-beam s w z)) (when (< age (or (.-shield s) 0)) (draw-shield s z))))
       (each [q casts]
         (case (.-kind q) "rocket" (draw-rocket q z) "wisp" (draw-wisp q z) "bolt" (draw-line q gold 1.2) "leap" (draw-line q violet 2.4) nil))))))
(defn draw-slow "While time is slow the rim of the screen says so." []
  (when (< age slow-till)
    (let [left (- slow-till age) a (min 1 left)]
      (saved
       (*! (.-globalAlpha c) (* 0.8 a))
       (doseq [[x y w h dx dy] [[0 0 W 46 0 46] [0 (- H 46) W 46 0 -46]]]
         (let [g (.createLinearGradient c 0 (if (pos? dy) 0 H) 0 (if (pos? dy) dy (+ H dy)))]
           (.addColorStop g 0 "#8f7bff66")
           (.addColorStop g 1 "#8f7bff00")
           (set! (.-fillStyle c) g)
           (.fillRect c x y w h)))))))

;; ---------- on the bar ----------
(defonce ^:private drawn (js/Map.))      ; the icons as the canvas wants them
(defn draw-icon [name x y size color width]
  (when js/globalThis.Path2D
    (let [p (or (.get drawn name) (let [p (js/Path2D. (icons name))] (.set drawn name p) p)) k (/ size 26)]
      (at [x y 0 k]
          (set! (.-strokeStyle c) color)
          (set! (.-lineWidth c) (/ width k))
          (.stroke c p)))))

(defn draw-place "One skill on the bar: its icon, and over it how long it still has to wait." [name x y s hover]
  (let [r (/ s 2) color (tint-of name) [part seconds] (wait-left name) rest (pos? part) top (/ PI -2) now (- age (or (arts/ready-at name) -9))]
    (when (and (not rest) (< 0 now 0.7)) (flare x y (* s (+ 1 now)) color (- 0.9 now)))
    (box (- x r) (- y r) s s (* s 0.28) (if hover "#1b3444f0" "#0a1424e6") (if rest "#a7d4fa30" color))
    (draw-icon name x y (* s 0.68) (if rest "#a9bdd3cc" white) 1.7)
    (when rest
      (saved
       (.beginPath c)
       (.roundRect c (- x r) (- y r) s s (* s 0.28))
       (.clip c)
       (.beginPath c)
       (.moveTo c x y)
       (.arc c x y s (+ top (* T (- 1 part))) (+ top T))
       (.closePath c)
       (set! (.-fillStyle c) "#02060c99")
       (.fill c))
      (label (str (ceil seconds)) x (+ y 0.5) (* s 0.36) white "center" 700))))
(defn draw-free-place [x y s hover] (box (- x (/ s 2)) (- y (/ s 2)) s s (* s 0.28) (if hover "#1b3444c8" "#0a142499") "#a7d4fa30"))

(defn draw-level "The level, and around it how far the next one is. It shines while a point waits." [level part points x y r hover]
  (let [top (/ PI -2) waits (pos? points)]
    (when waits (flare x y (* r (+ 2 (* 0.25 (sin (* age 3))))) "#ffd27a" 0.8))
    (arc x y r (if hover "#1b3444ec" "#070d19e6") (if waits "#ffd27a" (str ice "44")))
    (arc x y (- r 3) nil (str ice "26") 2.4)
    (when (pos? part) (arc x y (- r 3) nil (if waits "#ffd27a" ice) 2.4 top (+ top (* part T))))
    (label level x (+ y 0.5) (* r (if (> level 9) 0.82 0.95)) (if waits "#ffe9b0" white) "center" 700)))
