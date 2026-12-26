;; SPDX-License-Identifier: MPL-2.0
(ns umbra.lens
  "Where the view is and how it moves. Depth is a natural log of the zoom."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [clamp]]
            [umbra.lang :refer [min max abs hypot sqrt exp log round sets! +!]]
            [umbra.rules :refer [remembered suns]]
            [umbra.space :refer [span gx gy planet-at free middle mix-at lens-scale whole deepest fit-home hub-lift docked]]
            [umbra.state :refer [canvas c W H dpr portrait compact low scale me stage target port guest
                                 snug
                                 cx cy cent-x cent-y view-scale map-open map-mix depth want loose rejoin pan-x pan-y dragged touches weather]]))

(defn resize []
  (sets! W js/innerWidth, H js/innerHeight)
  (sets! portrait (< W (* H 0.93))
         compact (or (< W 750) (< H 510))
         dpr (min (if low 1.05 2) (or js/devicePixelRatio 1) (sqrt (/ (if low 1350000 3100000) (* W H)))))
  (set! (.-width canvas) (round (* W dpr)))
  (set! (.-height canvas) (round (* H dpr)))
  (.setTransform c dpr 0 0 dpr 0 0)
  (set! (.-lineJoin c) "round")
  (set! (.-lineCap c) "round")
  (sets! scale (clamp (min (/ H 765) (/ W (if portrait 664 1150))) 0.49 1.48)
         cent-x (* W 0.5)
         cent-y (* H (if portrait 0.56 0.565))))

(defn home-view "Back to the spirit. With snap, at once."
  ([] (home-view false))
  ([snap]
   (sets! depth 0, want 0, pan-x 0, pan-y 0, map-open false, loose false, rejoin false)
   (when snap (sets! cx (.-x me), cy (.-y me), view-scale scale, map-mix 0))))

(defn find-spirit "Back to the spirit from wherever the view is, and close to the planet it rests at." []
  (home-view)
  (when (docked) (set! snug true)))

(defn- far-edge "Steps from the first sun to the furthest edge of any other, across and down." []
  (remembered "edge" (fn [] (let [most (fn [f] (reduce #(max %1 (+ 0.9 (abs (f %2)) (.-reach %2))) 9.5 suns))]
                              [(most #(.-x %)) (most #(.-y %))]))))
(defn- bound-camera "Keeps the suns on the screen." []
  (let [z (lens-scale)
        q (* (max 0 (- 1 (/ (whole) z))) span)
        [u v] (map #(* q %) (far-edge))
        x (* (gx stage) span) y (* (gy stage) span)]
    (sets! pan-x (- (clamp (+ pan-x x) (- u) u) x)
           pan-y (- (clamp (+ pan-y y) (- v) v) y))))

(defn set-depth
  "Zooms to a depth around a point of the screen, which came from another point
  if the fingers moved too. Dragging is the same without a change of depth."
  ([v] (set-depth v (/ W 2) (/ H 2)))
  ([v x y] (set-depth v x y x y false))
  ([v x y from-x from-y] (set-depth v x y from-x from-y false))
  ([v x y from-x from-y drag]
   (let [held (free)
         before (if held (lens-scale) view-scale)
         v (if (and (or (docked) (> (.-wind weather) 0.02)) (zero? depth) (not loose)) (+ v (log (/ scale view-scale))) v)
         a (+ (if held pan-x cx) (/ (- from-x cent-x) before))
         b (+ (if held pan-y cy) (/ (- from-y (if held (middle before) cent-y)) before))
         far (> (* (hypot (- a (/ (- x (/ W 2)) scale) (.-x me)) (- b (/ (- y (middle scale)) scale) (.-y me))) scale)
                (* (min W H) 0.42))
         v (clamp v (if (or (docked) loose) -1.3 -0.86) (deepest))]
     ;; Out on the map a drag is only looking around. Near the spirit it lets go of it.
     (cond
       (> v 1) (set! loose false)
       (or drag (and (pos? depth) (<= v 0.025) far)) (set! loose true))
     (sets! rejoin false, depth v)
     (when (and (not loose) (<= (abs v) 0.025))
       (if (and (docked) snug) (set! depth 0.03) (home-view)))
     (set! want v)
     (when (or loose (not (zero? depth)))
       (set! map-open (> (abs depth) 0.025))
       (if-not (free)
         (sets! pan-x (.-x me), pan-y (.-y me))
         (do (sets! pan-x (- a (/ (- x (/ W 2)) (lens-scale)))
                    pan-y (- b (/ (- y (middle (lens-scale))) (lens-scale))))
             (bound-camera)))))))

(defn camera "Moves the view a little further towards where it belongs." [dt]
  ;; A tap in a dragged view lets the spirit fly in, then the view goes along.
  (when (and loose rejoin (<= depth 0.025)
             (or (nil? target) (< (* (hypot (- (.-x me) pan-x) (- (.-y me) pan-y)) view-scale) (* (min W H) 0.25))))
    (sets! loose false, rejoin false)
    (when-not map-open (home-view)))
  (when (free) (set! depth (min depth (deepest))) (bound-camera))
  (let [k (- 1 (exp (* (- dt) (if (and dragged (pos? (.-size touches))) 26 9))))
        old view-scale
        hub (when-not (free) (if (pos? port) (planet-at port) guest))
        z (cond (or loose (not (zero? depth))) (lens-scale)
                ;; Nobody is pulled closer to a planet by flying there. The view only opens, if the planet needs it.
                hub (let [fit (if (pos? port) (fit-home) (fit-home (.-r guest)))] (if snug fit (min scale fit)))
                ;; In the dark the view opens, for what comes along comes fast.
                :else (* scale (if (.-boost me) 0.83 1) (- 1 (* 0.5 (.-wind weather)))))]
    (set! view-scale (exp (+ (* (log (max old 0.0001)) (- 1 k)) (* (log z) k))))
    (when (< (abs (- view-scale z)) (* z 0.001)) (set! view-scale z))
    (sets! map-mix (mix-at view-scale), cent-y (middle view-scale))
    (let [a (cond (free) pan-x hub (.-x hub) :else (+ (.-x me) (* (.-vx me) 0.17)))
          b (cond (free) pan-y
                  hub (+ (.-y hub) (/ (+ (- cent-y (/ H 2)) (hub-lift)) z))
                  :else (+ (.-y me) (* (.-vy me) 0.17)))
          ;; Re-centre early on the way back in so a distant pan cannot whip past.
          gap (- (/ 1 z) (/ 1 old))
          stick (cond (and (free) (> (abs gap) (* 1e-9 (abs (/ 1 z))))) (- 1 (/ (- (/ 1 z) (/ 1 view-scale)) gap))
                      (or (free) (not (zero? depth))) k
                      hub (- 1 (exp (* (- dt) (if snug 7 2.4)))) ; from the spirit over to the planet, without a jerk
                      :else (- 1 (exp (* (- dt) (if (< view-scale (* scale 0.8)) 27 7)))))]
      (+! cx (* (- a cx) stick))
      (+! cy (* (- b cy) stick)))))
