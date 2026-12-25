;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.spirit
  "A spirit with its wings, trail, armour and companion, and the tail of light."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [T ice gold white clamp digits16 meters]]
            [umbra.belt :refer [belt]]
            [umbra.canvas :refer [flare arc ellipse label diamond fill! stroke! glitter] :refer-macros [saved at path]]
            [umbra.crew :refer [skill]]
            [umbra.familiar :as familiar :refer [cells-around prepare-field spark spark-time]]
            [umbra.flight :refer [record]]
            [umbra.lang :refer [min max cos sin sqrt atan2 ceil each *!]]
            [umbra.rules :refer [familiar-law]]
            [umbra.sky :refer [skies lit? lit-count]]
            [umbra.space :refer [distance near sx sy edge zone lights at-home adrift]]
            [umbra.state :refer [c W H me wisp home stage age moved visible low compact less-motion scale view-scale map-mix cx cy
                                 vital shade hunters flown track cargo rare]]))

;; ---------- armour and health ----------
(defn- plates "Worn armour: one more pair of golden plates per level." [n]
  (dotimes [i n]
    (doseq [s [-1 1]]
      (let [a (* s (+ 0.62 (* i 0.62))) r (+ 25 (* (js-mod i 2) 3))]
        (arc 0 0 r nil "#3b2410" 5 (- a 0.24) (+ a 0.24))
        (arc 0 0 r nil gold 2.6 (- a 0.24) (+ a 0.24))))))

(defn- shade-ring "The shade of the weavers, once it wears." [x y size]
  (let [all (skill "weaver") top (/ T -4)]
    (when (and (pos? shade) (< shade (- all 0.2)))
      (arc x y (* 43 size) nil "#ff9bc12c" 3)
      (arc x y (* 43 size) nil "#ff9bc1" 3 top (+ top (* (min 1 (/ shade all)) T))))))

(defn- vitals "A ring of health, once it is not full." [x y size]
  (when (<= vital 0.995)
    (let [color (cond (> vital 0.6) ice (> vital 0.33) gold :else "#ff5f4a")
          r (* 37 size) top (/ T -4)]
      (arc x y r nil (str color "2c") 3)
      (arc x y r nil color (if (< vital 0.33) (+ 3 (sin (* age 12))) 3) top (+ top (* vital T))))))

;; ---------- the spirit ----------
(defn- trail "Where it flew in the last half second." [p color size strength]
  (let [points (.-trail p) n (alength points)]
    (loop [i 1]
      (when (< i n)
        (let [u (aget points (dec i)) v (aget points i) f (/ i n)]
          (set! (.-globalAlpha c) (* f f 0.68 strength))
          (path [(sx (.-x u)) (sy (.-y u)), (sx (.-x v)) (sy (.-y v))] nil color (* size f 12)))
        (recur (inc i))))))

(defn- wings [n color]
  (dotimes [i n]
    (let [phase (+ (/ (* i T) n) (* age 1.8))
          wing (sin phase)
          h (+ 15 (* 4 (cos (+ (* age 3) i))))]
      (doto c
        (.beginPath)
        (.moveTo 9 0)
        (.bezierCurveTo 3 (* wing h 2) -16 (* wing h) (- -36 (* 10 (cos phase))) (* wing h 1.5))
        (.quadraticCurveTo -17 (* wing h 0.3) 3 0))
      (fill! (str color "6e")))))

(defn- companion "The familiar, and the thread to the star it is waking." [w self x y size]
  (when-let [star (and self (.-star wisp))]
    (let [a (sx (.-x star)) b (sy (.-y star))]
      (saved
       (*! (.-globalAlpha c) (* 0.36 (clamp (* (+ (- age (.-next wisp)) 0.24) 5) 0 1)))
       (doto c (.beginPath) (.moveTo x y) (.quadraticCurveTo (/ (+ a x) 2) (- (/ (+ b y) 2) 14) a b))
       (stroke! gold 0.75)
       (flare a b 7 gold 0.58))))
  (at [x y (* 0.3 (sin (* age 1.6))) size]
      (flare 0 0 35 gold 0.95)
      (let [h (+ 8 (* 2.4 (sin (* age 3.3))))]
        (path [-2 -3, -13 (- h), -9 0, -2 4] "#ffe5a2" gold)
        (path [2 -3, 13 (- h), 9 0, 2 4] "#ffe5a2" gold))
      (arc 0 0 5.6 "#fff1a7" gold)
      (arc -2 0 1 "#5c321b")
      (arc 2 0 1 "#5c321b")))

(defn spirit "Any spirit: yours, another pilot's or a raider's, which has a name." [p self]
  (let [x (sx (.-x p)) y (sy (.-y p))
        size (* (clamp scale 0.77 1.34) (max 1 (if (at-home) 1.15 (/ view-scale scale))) (- 1 (* 0.56 map-mix)))
        name (.-name p)]
    (when-not (edge x y -150)
      (let [h (.-h (belt stage))
            color (if self ice (.-col p))
            accent (cond (not self) color (= stage 1) "#7f8bff" :else (.-ink h))
            wake (near 420 1000)]
        (saved
         (set! (.-globalCompositeOperation c) "lighter")
         (let [alpha (.-globalAlpha c)]
           (when (and (not less-motion) (pos? wake)) (trail p accent size (* wake alpha)))
           (set! (.-globalAlpha c) (* (near 150 330) alpha)))
         (at [x y (.-a p) size]
             (flare 0 0 (* 72 (if self (+ 0.55 (* 0.45 vital)) 1)) (if (and self (< vital 0.5)) gold accent)
                    (if self (+ 0.25 (* 0.45 vital)) 0.7))
             (wings (+ 3 (js-mod (if (or self name) (.-lobes h) (.-id p)) 6)) color)
             (arc 0 0 (+ 14 (* (sin (* age 3)) 1.5)) nil (str color "80") 1.3 -2.4 2.4)
             (arc 0 0 (+ 9 (sin (* age 3))) (str color "88") color 1)
             (arc 2 0 5.4 white)
             (plates (if self (.-arm home) (or (.-arm p) 0)))))
        (when self (vitals x y size) (shade-ring x y size))
        (if name
          (when (pos? wake) (label (str name " · NPC") x (+ y (* 34 size)) 11 color "center" 600))
          (let [close (near 380 900) w (if self wisp (.-wisp p))]
            (when (pos? close)
              (saved
               (*! (.-globalAlpha c) close)
               (companion w self (sx (.-x w)) (sy (.-y w)) size)))))))))

(defn dawn "The first two seconds: the spirit alone in the dark." []
  (when-not (or less-motion (>= age 2.1) moved (not= visible "") (adrift) (> map-mix 0.1))
    (saved
     (set! (.-globalAlpha c) (clamp (/ (- 2.1 age) 1.3) 0 1))
     (set! (.-fillStyle c) "#000")
     (.fillRect c 0 0 W H)
     (spirit me true))))

;; ---------- the tail ----------
(defn draw-tail
  "The longer the tail, the more there is to lose. It hangs on any flown path:
  a head, the points behind it, a number of lights and the share of sunlight."
  ([] (draw-tail me track flown (/ rare cargo)))
  ([head points flow hot]
   (let [seen (near 36 130) n (ceil flow) end (dec (alength points))]
     (when (and (pos? seen) (>= end 0) (pos? n))
       (let [z view-scale
             long (loop [i end all (distance head (aget points end))]
                    (if (pos? i) (recur (dec i) (+ all (distance (aget points i) (aget points (dec i))))) all))
             step (/ (min 28 (/ (max 0 (- long 40)) flow)) 2)
             xs #js [] ys #js [] last (* 2 n)]
         ;; Walk back along the flown path by distance, not by recorded point, so
         ;; every light glides. Bunched up at rest, the tail unrolls in flight.
         (loop [i 0 q end u head v (aget points end) run 0 gap (distance head v)]
           (when (<= i last)
             (let [s (+ 30 (* i step))]
               (if (and (> s (+ run gap)) (pos? q))
                 (let [next (aget points (dec q))]
                   (recur i (dec q) v next (+ run gap) (distance v next)))
                 (let [f (if (zero? gap) 1 (min 1 (/ (- s run) gap)))]
                   (.push xs (+ (.-x u) (* (- (.-x v) (.-x u)) f)))
                   (.push ys (+ (.-y u) (* (- (.-y v) (.-y u)) f)))
                   (recur (inc i) q u v run gap))))))
         (let [smooth (fn [a i] (/ (+ (aget a (max 0 (dec i))) (* 2 (aget a i)) (aget a (min last (inc i)))) 4))]
           (saved
            (*! (.-globalAlpha c) seen)
            (.beginPath c)
            (dotimes [i (inc last)] (.lineTo c (sx (smooth xs i)) (sy (smooth ys i))))
            (when (> z 0.2) (stroke! "#53eabd1c" (max 1.5 (* z 9))))
            (stroke! "#9dffe238" (max 0.7 (* z 1.6)))
            (let [hop (ceil (/ 4 (max 0.1 (* 56 z))))]
              (loop [i 0]
                (when (< i n)
                  (let [a (+ (* i 2.4) (* age 1.4))
                        o (+ 5 (* 3 (sin (* i 1.7))))
                        x (sx (+ (smooth xs (* 2 i)) (* (cos a) o)))
                        y (sy (+ (smooth ys (* 2 i)) (* (sin a) o)))
                        s (* (max 1 (* z (- 4.6 (/ (* 2.4 i) n)))) (min 1 (- flow i)))
                        golden (< i (* flow hot))]
                    (flare x y (* s 4.5) (if golden "#ffb347" "#53eabd") 0.75)
                    (diamond x y (* s (if golden 1.25 1)) (if golden "#ffe2a0" "#9dffe2") true))
                  (recur (+ i hop))))))))))))

;; ---------- raiders ----------
(defn guide "An arrow at the edge of the screen toward something out of sight. Gives its place, if there is one." [p color text]
  (let [x (sx (.-x p)) y (sy (.-y p)) u (sx (.-x me)) v (sy (.-y me)) seen (near 300 700)]
    (when (and (edge x y 24) (pos? seen))
      (let [dx (- x u) dy (- y v)
            tx (clamp u 55 (- W 55)) ty (clamp v 84 (- H 85))
            across (/ (if (pos? dx) (- W 45 tx) (- 45 tx)) dx)
            down (/ (if (pos? dy) (- H 115 ty) (- 85 ty)) dy)
            t (cond (zero? dx) down (zero? dy) across :else (min across down))
            px (+ tx (* dx t)) py (+ ty (* dy t))
            py (if (and (< py 210) (< px 255)) (min (if compact 201 229) (* H 0.5)) py)]
        (saved
         (set! (.-globalAlpha c) seen)
         (at [px py (atan2 dy dx)]
             (flare 0 0 18 color 0.5)
             (path [10 -5, 16 0, 10 5] nil color 1.7))
         (arc px py 5 nil color 1.8)
         (label text (let [w (+ 6 (* 3.1 (count text)))] (clamp px w (- W w))) (+ py 17) 10 color "center" 600 true))
        #js {:x px :y py}))))

(defn- draw-loot "What a raider took swings behind it." [h]
  (let [trail (.-trail h)]
    (dotimes [i (min 9 (.-loot h))]
      (let [a (+ (* i 0.7) (* age 3))
            p (or (aget trail (max 0 (- (alength trail) 3 (* i 2)))) h)
            x (sx (+ (.-x p) (* 7 (cos a)))) y (sy (+ (.-y p) (* 7 (sin a))))]
        (flare x y 11 "#53eabd" 0.8)
        (diamond x y 2.4 "#9dffe2" true)))))

(defn draw-hunters []
  (each [h hunters]
    (let [x (sx (.-x h)) y (sy (.-y h)) color (.-col h) dot (- 1 (near 300 560)) reach (:reach (:fight familiar-law))]
      (when (pos? dot)
        (saved
         (set! (.-globalAlpha c) dot)
         (arc x y 3.2 color)
         (arc x y (+ 7 (* 2 (sin (* age 6)))) nil (str color "aa"))))
      (when (< dot 1)
        (record h)
        (guide h color (str "Raider " (meters (/ (distance h me) 10))))
        (when (and (not (edge x y -60)) (< (distance h me) reach))
          (arc (sx (.-x me)) (sy (.-y me)) (* reach view-scale) nil (str gold "30") 1))
        (spirit h false)
        (draw-loot h)))))

;; ---------- the stars it wakes ----------
(defn constellations "The stars of this square, and a web between neighbours that are awake." []
  (when (not= (.-sector wisp) stage) (prepare-field))
  (let [sky (.get skies stage)
        color (lights (zone stage))
        z view-scale
        t0 (near 560 1300)
        crowd (or low (< t0 1) (> (or (.get lit-count stage) 0) 650))
        thread (clamp (- (* t0 2) 1) 0 1)
        web #js []]
    (saved
     (set! (.-globalAlpha c) (near 200 340))
     (cells-around
      cx cy (/ (+ (* W 0.5) 16) z) (/ (+ (* H 0.62) 16) z)
      (fn [p]
        (let [x (sx (.-x p)) y (sy (.-y p)) i (.-i p)]
          (when-not (or (< x -24) (> x (+ W 24)) (< y -24) (> y (+ H 24)))
            (cond
              (not (lit? sky i)) (when (and (pos? t0) (< (distance p me) 234)) (arc x y 0.9 "#ffe5b51b"))
              (zero? t0) (do (set! (.-fillStyle c) color) (.fillRect c (- x 1) (- y 1) 2 2))
              :else
              (let [tie (fn [j]
                          (when (and (>= j 0) (lit? sky j))
                            (let [q (aget familiar/field j)]
                              (when (< (distance q p) 93) (.push web x y (sx (.-x q)) (sy (.-y q)))))))
                    t (if (identical? p spark) (max 0 (- 1 (* (- age spark-time) 1.4))) 0)]
                (when (pos? thread) (tie (dec i)) (tie (- i 64)))
                (when (and (pos? t) (not less-motion)) (arc x y (+ 4 (* 42 (- 1 t))) nil (str color "81") 1.3))
                (if (and crowd (or (pos? (js-mod i 3)) (< t0 1)))
                  (let [s (+ 2 (* 1.2 t0))]
                    (set! (.-fillStyle c) color)
                    (.fillRect c (- x (/ s 2)) (- y (/ s 2)) s s)
                    (when (zero? (js-mod i 3)) (flare x y 10 color t0)))
                  (glitter c x y (+ 5.2 (* 1.25 (sin (+ i (* age 2)))) (* t 23)) color))))))))
     ;; One stroke for the whole web costs far less than one per thread.
     (.beginPath c)
     (loop [i 0]
       (when (< i (alength web))
         (.moveTo c (aget web i) (aget web (+ i 1)))
         (.lineTo c (aget web (+ i 2)) (aget web (+ i 3)))
         (recur (+ i 4))))
     (stroke! (str color (digits16 (* 97 thread))) 0.85))))
