;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.map
  "The galaxy from afar. Below 30 pixels per square it is one picture of a star
  field, painted once, in which every point is the actual gate of a square."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T ice white sub clamp rng meters]]
            [umbra.canvas :refer [new-canvas flare arc label glitter text-width] :refer-macros [saved at path]]
            [umbra.flight :refer [record]]
            [umbra.friends :refer [apart called crowd visit]]
            [umbra.home :refer [here]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot exp pow floor imul each +! -! *!]]
            [umbra.neighbours :refer [looks]]
            [umbra.paint.spirit :refer [spirit draw-tail guide]]
            [umbra.paint.sun :refer [draw-suns draw-rings danger-line]]
            [umbra.rules :refer [suns]]
            [umbra.sky :refer [lit-count]]
            [umbra.space :refer [distance span cols gx gy near sx sy edge zone lights deep-of title-of waygate course-end each-world from-sun
                                 at-home orbit-of place-of]]
            [umbra.state :refer [c W H me home others stage age clock stamp target compact scale view-scale map-mix cx cy pilots taps cargo weather voyage novice?]]
            [umbra.voyage :refer [fare embark sun-spot]]))

(defonce chart nil)
(defonce chart-row -49)

(defn- chart-star [b i j]
  (let [r (rng (imul (+ (* (+ j 60) 101) i 99) 0x56a8715))
        u (+ i (r) -0.5) v (+ j (r) -0.5) x (* 12 (+ 50.5 u)) y (* 12 (+ 49.5 v))
        d (hypot u v) a (atan2 v u)
        ;; Gate locations are real. Diffuse light and companion stars break the
        ;; visual cadence of the addresses, especially at low resolution.
        t (+ (* d 0.42) (* 0.35 (sin (+ (* a 3) (* d 0.1)))) (* 0.8 (r)))]
    (when (<= d 47)
      (let [arm (pow (+ 0.5 (* 0.5 (cos t))) 3)
            fade (clamp (/ (- 47 d) 20) 0 1)
            w (* (+ 0.1 (* 0.84 arm) (* 0.39 (r))) fade)
            hot (exp (* d -0.07))
            w (min 1 (+ w (* hot 0.75)))
            color (cond (> hot 0.37) "#ffcf94" (> (sin (+ (* a 3) (* 0.12 d))) 0.09) "#89b5ff" :else "#92ffdf")]
        (set! (.-globalAlpha b) (+ 0.07 (* 0.69 w)))
        (set! (.-fillStyle b) (lights (floor (* (r) 5))))
        (.beginPath b)
        (.arc b x y (+ 0.75 (* (r) 0.9) (* w 0.65)) 0 T)
        (.fill b)
        (when (> w 0.41) (flare x y (+ 15 (* 12 (r))) color (* 0.24 w) 19 b))
        (dotimes [l (floor (* 7 w))]
          (let [xx (+ x (* (- (r) 0.5) 38)) yy (+ y (* (- (r) 0.5) 38))]
            (set! (.-fillStyle b) (if (odd? l) color "#dadbff"))
            (set! (.-globalAlpha b) (* (r) 0.67 w))
            (let [wide (+ 1.3 (r)) high (+ 1.2 (r))] (.fillRect b xx yy wide high))))
        (when (and (> w 0.92) (< (r) 0.31))
          (set! (.-globalAlpha b) 0.84)
          (glitter b x y (+ 6 (* (r) 8)) color))))))

(defn build-chart "Paints the rest of the star field, or only up to a row: one a frame is not felt."
  ([] (build-chart 49))
  ([end]
   (when-not chart (set! chart (new-canvas 1212 1212)))
   (let [b (.getContext chart "2d")]
     (loop [j chart-row]
       (when (<= j end)
         (loop [i -50] (when (<= i 50) (chart-star b i j) (recur (inc i))))
         (recur (inc j)))))
   (set! chart-row (max chart-row (inc end)))))
(defn chart-ready? [] (>= chart-row 50))

(defonce ^:private clusters (js/Map.))
(defn- cluster "A square as a sprite: kind of life k, variant v." [k v]
  (let [id (+ (* k 4) v)]
    (or (.get clusters id)
        (let [img (new-canvas 144 144) b (.getContext img "2d") r (rng (+ (* id 9751) 77))]
          (.set clusters id img)
          (flare 72 72 56 (lights k) 0.82 56 b)
          (set! (.-fillStyle b) (lights k))
          (dotimes [j 18]
            (let [t (+ (* j 2.4) id) d (if (pos? j) (* (+ (* (r) 0.25) 0.05) 205) 0)]
              (set! (.-globalAlpha b) (if (pos? j) 0.6 1))
              (.beginPath b)
              (.arc b (+ 72 (* d (cos t))) (+ 72 (* d (sin t) 0.75)) (if (pos? j) (+ 1 (* (r) 1.6)) 6) 0 T)
              (.fill b)))
          img))))

(defn- awakened "Squares where stars were woken shine." [size]
  (saved
   (set! (.-globalCompositeOperation c) "lighter")
   (.forEach lit-count
             (fn [k n]
               (when (pos? k)
                 (let [p (course-end n) w (waygate n)
                       x (sx (+ (.-x p) (.-x w))) y (sy (+ (.-y p) (.-y w)))
                       f (min 1 (+ 0.3 (/ k 900)))]
                   (when-not (edge x y -90)
                     (flare x y (* (+ 11 (* size 0.5)) (+ 0.6 f)) (lights (zone n)) (+ 0.55 (* 0.45 f)))
                     (glitter c x y (* (+ 5 (* size 0.05)) (+ 0.6 f)) "#fff2d0"))))))))

(defn- far-suns "Further than anybody flies there are more of them." [x y u size]
  (loop [i 4]
    (when (< i 13)
      (let [a (* i 2.4) d (* u (+ 0.72 (* i 0.17))) z (* u (+ 0.34 (* 0.3 (abs (sin (* i 7))))))
            color (["#ffb25e" "#9fc4ff" "#ff7f6a" "#ffe9b8"] (js-mod i 4))]
        (saved
         (*! (.-globalAlpha c) (clamp (/ (- 16 size) 9) 0 1))
         (.translate c (+ x (* (cos a) d)) (+ y (* (sin a) d)))
         (.rotate c (* i 1.7))
         (.scale c 1 (+ 0.5 (* 0.45 (abs (cos (* i 3))))))
         (let [alpha (.-globalAlpha c)]
           (set! (.-globalAlpha c) (* alpha 0.55))
           (.drawImage c chart (/ z -2) (/ z -2) z z)
           (set! (.-globalAlpha c) alpha))
         (flare 0 0 (* z 0.16) color 0.9)
         (glitter c 0 0 (+ 3 (* z 0.035)) color)))
      (recur (inc i)))))

(defn- draw-system "Another sun with its squares, its name and the light it takes to get there." [s size]
  (let [x (sx (* (- (.-x s) (gx stage)) span)) y (sy (* (- (.-y s) (gy stage)) span)) u (* (.-reach s) size)
        tint (.-tint s) far (clamp (/ (- 60 size) 25) 0 1)]
    (when-not (edge x y (- (* -1.3 u) 60))
      (saved
       (set! (.-globalAlpha c) (* (.-globalAlpha c) (clamp (/ (- 100 size) 76) 0 1)))
       (at [x y (* 2.1 (.-k s))]
           (flare 0 0 (* u 1.25) tint 0.3)
           (.drawImage c chart (* u -1.12) (* u -1.12) (* u 2.24) (* u 2.24)))
       (.setLineDash c #js [2 6])
       (arc x y u nil (str tint "8a") 1.2))
      (danger-line s x y size)
      (when (pos? far)
        (saved
         (set! (.-globalAlpha c) far)
         (label (.-name s) x (+ y u 13) 12.5 tint "center" 650)
         (when-not (< (from-sun s (.-x me) (.-y me)) 1)
           (let [n (fare s)]
             (label (str "◆ " n " to cross") x (+ y u 28) 10.5 (if (>= cargo n) "#80ffd5" sub) "center" 600))))
        (when-not (at-home) (.push taps #js {:x x :y y :r (clamp u 24 90) :f #(embark s)}))))))

(defn universe-map "size is a square in pixels." [size]
  (when (< size 100)
    (when-not (chart-ready?) (build-chart))
    (let [u (* cols size) x (sx (* (- (gx stage)) span)) y (sy (* (- (gy stage)) span))]
      (saved
       (set! (.-globalAlpha c) (clamp (/ (- 100 size) 76) 0 1))
       (.drawImage c chart (- x (/ u 2)) (- y (/ u 2)) u u)
       (when (< size 16) (far-suns x y u size)))
      (each [s suns i] (when (pos? i) (draw-system s size)))
      (when (< size 60) (draw-suns size))
      (when (< size 90) (draw-rings x y size))
      (danger-line (aget suns 0) x y size)))
  (when (> size 19)
    (let [a (clamp (/ (- size 19) 23) 0 1) f (clamp (/ (- 260 size) 94) 0 1)]
      (each-world 40
                  (fn [n u v]
                    (let [p (waygate n) x (sx (+ u (.-x p))) y (sy (+ v (.-y p))) k (zone n)]
                      (when-not (edge x y -55)
                        (at [x y]
                            (set! (.-globalAlpha c) (* a f (+ 0.3 (* 0.7 (deep-of n)))))
                            (when (or (not= n stage) (< size 132))
                              (.drawImage c (cluster k (bit-and n 3)) (* size -0.35) (* size -0.35) (* size 0.7) (* size 0.7))
                              (when (> size 104) (label (title-of n) 0 19 11 (lights k) "center" 600))))))))))
  (awakened size))

(defn draw-ways "The orbits on which planets stand that you know, your own brightest." []
  (let [size (* view-scale span) x (sx (* (- (gx stage)) span)) y (sy (* (- (gy stage)) span))
        seen (* (clamp (/ (- size 7) 8) 0 1) (- 1 (* 0.55 (near 150 400)))) ways (js/Map.)
        note (fn [n p color width] (.set ways (orbit-of (+ (* (gx n) span) (.-x p)) (+ (* (gy n) span) (.-y p))) #js [color width]))]
    (when (pos? seen)
      (.forEach looks (fn [l] (note (.-n l) l "#cfe6ff4d" 1)))
      (.forEach others (fn [o] (note (.. o -p -n) (place-of (.-p o)) "#bfafff80" 1)))
      (note (.-n home) (place-of home) (str ice "80") 1.3)
      (saved
       (set! (.-globalAlpha c) seen)
       (.forEach ways (fn [[color width] o]
                        (let [r (* o view-scale)]
                          (when (< (abs (- (hypot (- x (/ W 2)) (- y (/ H 2))) r)) (hypot W H)) (arc x y r nil color width)))))))))

(defn beacons "In the dark every sun shines over the edge of the screen, the brighter the nearer." []
  (when (and (pos? (.-out weather)) (< map-mix 0.8))
    (each [s suns]
      (let [p (sun-spot s) far (- (distance me p) (* (.-reach s) span)) tint (.-tint s)]
        (when (or (< far 9e4) (identical? s voyage))
          (let [x (- (sx (.-x p)) (/ W 2)) y (- (sy (.-y p)) (/ H 2))
                k (min 1 (/ (* 0.5 W) (max 1 (abs x))) (/ (* 0.5 H) (max 1 (abs y))))
                shine (clamp (- 1 (/ far 6e4)) 0.12 1)]
            (when (< k 1)
              (saved
               (set! (.-globalCompositeOperation c) "lighter")
               (flare (+ (/ W 2) (* x k)) (+ (/ H 2) (* y k)) (* (+ 60 (* 260 shine shine)) (max 0.6 scale)) tint (+ 0.2 (* 0.5 shine))))
              (guide p tint (str (.-name s) " " (.toFixed (/ (max 0 far) 1000) 1) " km")))))))))

(defn- course-line "A dashed line to the target." [a b color width alpha]
  (let [x (sx (.-x a)) y (sy (.-y a)) dx (- (sx (.-x b)) x) dy (- (sy (.-y b)) y) l (hypot dx dy)]
    (when (>= l 42)
      (at [x y (atan2 dy dx)]
          (set! (.-globalAlpha c) alpha)
          (.setLineDash c #js [3 8])
          (set! (.-lineDashOffset c) (* age -19))
          (path [32 0, (min (- l 32) (* 2 (+ W H))) 0] nil color width)))))

(defn markers "The target, and from afar the spirit as a dot. m is how far away the view is." [m]
  (let [x (sx (.-x me)) y (sy (.-y me))]
    (when target
      (let [u (sx (.-x target)) v (sy (.-y target))]
        (course-line me target ice 1.1 0.7)
        (when (and (< m 1) (edge u v 22) (not (and voyage (pos? (.-out weather))))) (guide target ice (meters (distance me target))))
        (arc u v (+ (- 10 (* 3 m)) (* (- 1 m) (sin (* age 4)) 2)) nil (if (> m 0.5) white ice) (+ 1 (* 0.4 m)))
        (set! (.-globalAlpha c) m)
        (arc u v 2 white)
        (set! (.-globalAlpha c) 1)))
    (when (and (pos? m) (not (edge x y -12)))
      (saved
       (set! (.-globalAlpha c) m)
       (flare x y 26 ice 0.8)
       (arc x y 8 "#021017" ice 1.4)
       (at [x y (.-a me)] (path [5 0, -3 -3, -2 0, -3 3] white))))))

;; ---------- other pilots ----------
(defonce ^:private crowd-at 0)
(defn- draw-pilot [p i body dot frame]
  (let [x (sx (.-x p)) y (sy (.-y p)) close (and (pos? body) (< i 12)) color (.-col p)]
    (when-not (edge x y (- -90 (* (.-flow p) 28 view-scale)))
      (saved
       (set! (.-globalAlpha c) (if (.-away p) 0.42 1))
       (when (< i 12) (draw-tail p (.-track p) (.-flow p) (/ (.-gold p) (.-tail p))))
       (when close
         (if (and frame (pos? (near 420 421))) (record p) (set! (.. p -trail -length) 0))
         (spirit p false))
       (when-not (edge x y -12)
         (let [k (if close dot 1)]
           (when (pos? k)
             (saved
              (*! (.-globalAlpha c) k)
              (flare x y 22 color 0.8)
              (arc x y 6 "#021017" color 1.4)
              (at [x y (.-a p)] (path [4 0, -2 -2, -1 0, -2 2] white)))))
         (when (< i 24)
           (label (if (.-planet p) (str (called p) " · " (.-call p)) (.-call p)) x (+ y 18 (* 22 (near 330 900) (max 1 (/ view-scale scale)))) 11 color "center" 600))))
      (when-not (at-home) (.push taps #js {:x x :y y :r 22 :f #(visit p)})))))

(defn- point-to "Where a pilot is who is out of sight, on the rim of the screen." [p]
  (let [q (here p) x (sx (.-x q)) y (sy (.-y q)) d (apart p) m 30 top (if compact 120 110) bottom (- H (if compact 132 140))]
    (when-not (and (> x 8) (< x (- W 8)) (> y 70) (< y (- H 90)))
      (let [U (/ W 2) V (/ (+ top bottom) 2) dx (- x U) dy (- y V)
            k (min (/ (- U m) (abs (if (zero? dx) 1 dx))) (/ (- bottom top) 2 (abs (if (zero? dy) 1 dy))))
            px (+ U (* dx k))
            crowded (fn [py] (.some taps #(and (< (abs (- (.-x %) px)) 60) (< (abs (- (.-y %) py)) 44))))
            py (loop [py (+ V (* dy k)) n 0]
                 (if (and (< n 6) (crowded py)) (recur (+ py (if (< py V) 46 -46)) (inc n)) py))
            color (.-col p)
            text (str (called p) " " (meters d))]
        (at [px py (atan2 dy dx)]
            (flare 0 0 18 color 0.5)
            (path [13 -4, 18 0, 13 4] nil color 1.7))
        (arc px py 5 (str color "55") color 1.6)
        (set! (.-font c) "600 10.5px ui-monospace,Menlo,monospace")
        (let [w (+ (/ (text-width text) 2) 8)]
          (label text (clamp px w (- W w)) (+ py 18) 10.5 color "center" 600 true))
        (.push taps #js {:x px :y py :r 24 :f #(visit p)})
        true))))

(defn draw-others []
  (let [dt (clamp (/ (- clock crowd-at) 1000) 0 0.1)]
    (set! crowd-at clock)
    (when (pos? (.-size pilots))
      (crowd (/ dt 2))
      (crowd (/ dt 2))
      (let [list (.sort (js/Array.from (.values pilots)) #(- (apart %1) (apart %2)))
            u (* (gx stage) span) v (* (gy stage) span)
            body (near 150 330) dot (- 1 (near 190 480))]
        (+! cx u)                        ; pilots live in coordinates around the sun
        (+! cy v)
        (each [p list i] (draw-pilot p i body dot (= stamp clock)))
        (-! cx u)
        (-! cy v)
        (when-not (or (at-home) (> map-mix 0.8) (novice?)) ; first the own planet, then the others
          (reduce (fn [n p]               ; the nearest three
                    (cond (= n 3) (reduced n) (and (not (.-away p)) (point-to p)) (inc n) :else n))
                  0 list))))))
