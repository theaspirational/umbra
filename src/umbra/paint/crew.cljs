;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.crew
  "The familiars around the planet. Every job has an orbit of its own, and all
  orbits lie in one tilted plane, like the rings of Saturn: the far half passes
  behind the planet, the near half in front of it."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [PI T gold white clamp]]
            [umbra.canvas :refer [new-canvas flare arc ellipse label diamond stroke!] :refer-macros [saved at path]]
            [umbra.crew :refer [jobs crew-size escort-size idle-count skill]]
            [umbra.lang :refer [min max cos sin hypot sqrt floor each *! sets!]]
            [umbra.paint.spirit :refer [guide]]
            [umbra.rules :refer [law]]
            [umbra.space :refer [span near sx sy edge away radius gx gy ground-of guarded? lights]]
            [umbra.state :as state :refer [c dpr me home stage age scale view-scale less-motion hunters bolts runner along clock]]))

(def ^:private colours (let [[amber aqua pink leaf violet] lights]
                         {"guard" amber "courier" aqua "lamplighter" violet "gardener" leaf "weaver" pink "" white}))
(defn colour-of "The colour of a job, white for none." [job] (colours job))

;; ---------- one familiar ----------
(defn- wing "One side of the wings, s is 1 or -1." [s long h color]
  (path [(* s 2) -2, (* s long) (- h), (* s long 0.72) 1, (* s 2) 3] (str color "66") color 0.9))

(def ^:private beat 3.3)                 ; everything about it moves in this rhythm, so it can be kept
(defn- mark "What it carries tells its job." [job t color]
  (case job
    "guard" (path [-2 -3.4, 0 -10, 2 -3.4] "#fff3d0" color 0.9)
    "courier" (diamond 0 6.4 2 "#80ffd5" true)
    "lamplighter" (do (path [0 -3, 0 -8] nil color 0.9)
                      (flare 0 -10 12 color (+ 0.75 (* 0.25 (sin (* t beat)))))
                      (arc 0 -10 1.7 white))
    "gardener" (doseq [s [-1 1]] (at [(* s 2.6) -6.4 (* s 0.7)] (ellipse 0 0 1.6 3.6 (str color "88") color 0.9)))
    "weaver" (dotimes [i 2] (let [a (+ (* t beat (if (zero? i) 1 -1)) i)] (arc 0 0 (+ 8 (* 2.6 i)) nil color 0.9 a (+ a 2.3))))
    (label "+" 0 -9 9 white "center" 700)))

(defn draw-one "A familiar at the origin of the canvas, about 20 units wide." [job t]
  (let [color (colours job) h (+ 5 (* 2.4 (sin (* t beat)))) long (if (= job "courier") 12 8.4)]
    (flare 0 0 19 color 0.85)
    (wing -1 long h color)
    (wing 1 long h color)
    (arc 0 0 3.7 "#fffaf0" color 0.9)
    (arc -1.3 -0.2 0.7 "#33231c")
    (arc 1.3 -0.2 0.7 "#33231c")
    (mark job t color)))

;; A crowd is drawn from pictures: 48 moments of one beat of the wings for each job.
(def ^:private moments 48)
(def ^:private room 20)                  ; units from the middle of a picture to its edge
(defonce ^:private pictures (js/Map.))
(defonce ^:private painted 0)            ; how many in this frame
(defonce ^:private painted-at -1)
(defn- picture [job i]
  (let [key (str job i)]
    (or (.get pictures key)
        (let [size (* 4.8 room) img (new-canvas size size) screen state/c]
          (set! state/c (.getContext img "2d"))
          (sets! (.-lineJoin state/c) "round", (.-lineCap state/c) "round")
          (try (at [(/ size 2) (/ size 2) 0 2.4] (draw-one job (/ (* i T) moments beat)))
               (finally (set! state/c screen)))
          (.set pictures key img)
          (.set pictures job img)        ; stands in for those that are not painted yet
          (set! painted (inc painted))
          img))))
(defn- draw-kept [job t]
  (if (> (* view-scale dpr) 3)           ; so close that a picture would be soft
    (draw-one job t)
    (let [i (mod (floor (/ (* t beat moments) T)) moments)]
      ;; Only a few are painted in one frame, so that a crowd does not hold up the start.
      (when (not= painted-at clock) (sets! painted-at clock, painted 0))
      (.drawImage c (or (.get pictures (str job i)) (when (> painted 5) (.get pictures job)) (picture job i))
                  (- room) (- room) (* 2 room) (* 2 room)))))

;; ---------- the orbits ----------
(def ^:private lean 0.36)                ; the plane is turned clockwise by this
(def ^:private flat 0.36)                ; and seen from this low
(def ^:private turn-x (cos lean))
(def ^:private turn-y (sin lean))

(defn- teams "Who has an orbit now, from the ground outwards: [job size orbit]." [crew idle]
  (map-indexed (fn [i [job n]] [job n i])
               (filter #(pos? (second %)) (conj (mapv (fn [job] [job (or (aget crew job) 0)]) jobs) ["" idle]))))
(defn circling "How far something has gone around a planet: the further out, the slower, as Kepler found." [r a t] (let [k (/ r a)] (* t 0.13 k (sqrt k))))
(defn- reach-of "The long half of an orbit." [r i] (+ r 24 (* i 12)))

(defn in-orbit? "Is a place, counted from the middle of the own planet, among the familiars around it?" [r x y]
  (let [n (count (teams (.-crew home) (idle-count))) a (+ (reach-of r (dec n)) 14)
        u (+ (* x turn-x) (* y turn-y)) v (- (* y turn-x) (* x turn-y))]
    (< (hypot (/ u a) (/ v (+ (* a flat) 10))) 1)))
(defn- spot "Where the k-th of n is, from the middle of the planet, and how near it is: -1 behind, 1 in front." [r i k n t visit]
  (let [a (reach-of r i)
        q (+ (/ (* k T) n) (* i 2.4) (circling r a t))
        x (* a (cos q)) y (* a flat (sin q))]
    (visit (- (* x turn-x) (* y turn-y)) (+ (* x turn-y) (* y turn-x)) (sin q))))

(defn draw-orbits
  "One half of all orbits, inside the picture of a planet, its own or another
  one: crew says how many have each job. The last guards may be gone with the spirit."
  [r t front {:keys [crew idle gone]}]
  (let [z view-scale
        close (clamp (- (* z 6) 1) 0 1) ; from afar they are grains of a ring
        grain (/ (max 1.1 (* z 2.6)) z)]
    (doseq [[job n i] (teams crew idle)]
      (let [a (reach-of r i) color (colours job)]
        (saved
         (.beginPath c)
         (.ellipse c 0 0 a (* a flat) lean (if front 0 PI) (if front PI T))
         (stroke! (str color (if front "4d" "2b")) (/ 0.9 z))
         ;; Dust in the orbit makes it a ring.
         (set! (.-fillStyle c) (str color "88"))
         (when (> z 0.12)
           (dotimes [k 34]
             (spot r i (+ k (* 0.37 (sin (* k 12.9)))) 34 (* t 0.8)
                   (fn [x y s] (when (= front (pos? s))
                                 (let [w (+ 0.5 (* 0.7 (js-mod k 3) 0.5)) o (* 2.4 (sin (* k 7.7)))] (.fillRect c x (+ y o) w w)))))))
         (dotimes [k (if (= job "guard") (- n gone) n)]
           (spot r i k n t
                 (fn [x y s]
                   (when (= front (pos? s))
                     (set! (.-fillStyle c) color)
                     (when (< close 1) (.fillRect c (- x (/ grain 2)) (- y (/ grain 2)) grain grain))
                     (when (pos? close)
                       (saved
                        (*! (.-globalAlpha c) close)
                        (at [x y (* 0.16 (sin (+ (* t 1.3) (* k 2.1)))) (* (+ 1 (* 0.2 s)) (if (> n 16) 0.72 0.94) (+ 0.6 (/ r 300)))]
                            (draw-kept job (+ t (* k 1.7)))))))))))))))

;; ---------- at work ----------
(defn- guard-spot "Where the k-th guard is: in orbit, beside the spirit, or on the way between." [k visit]
  (let [n (crew-size "guard") first (- n (escort-size)) t (if less-motion 0 age) p (away)]
    (spot (radius) 0 k n t               ; guards have the lowest orbit
          (fn [x y _]
            (let [x (+ (.-x p) x) y (+ (.-y p) y)]
              (if (< k first)
                (visit x y)
                (let [e (- n first) a (+ (/ (* T (- k first)) e) (* t 0.7)) f (* along along (- 3 (* 2 along)))
                      u (+ (- (.-x me) (* 0.1 (.-vx me))) (* 74 (cos a)))
                      v (+ (- (.-y me) (* 0.1 (.-vy me))) (* 58 (sin a)))]
                  (visit (+ x (* f (- u x))) (+ y (* f (- v y)))))))))))

(defn draw-escort "Guards that fly along with the spirit." []
  (let [n (crew-size "guard") e (escort-size) seen (near 380 900)]
    (when (and (pos? e) (> along 0.02) (pos? seen))
      (saved
       (*! (.-globalAlpha c) seen)
       (dotimes [k e]
         (guard-spot (+ (- n e) k)
                     (fn [x y] (at [(sx x) (sy y) 0 (* 0.95 (clamp scale 0.77 1.34))] (draw-one "guard" (+ age k))))))))))

(defn draw-guards "Their shots, and how far they reach while a raider is about." []
  (let [seen (near 200 500)]
    (when (and (pos? seen) (pos? (crew-size "guard")))
      (saved
       (*! (.-globalAlpha c) seen)
       (when (some #(< (ground-of %) (+ (skill "guard") 700)) hunters)
         (let [q (away)]
           (arc (sx (.-x q)) (sy (.-y q)) (* view-scale (+ (radius) (skill "guard"))) nil (str gold "3c") 1.2)))
       (each [b bolts]
         (let [f (- 1 (/ (- age (.-t b)) 0.22)) h (.-h b) p (sx (.-x h)) q (sy (.-y h))]
           (when (pos? f)
             (guard-spot (.-i b)
                         (fn [x y]
                           (let [u (sx x) v (sy y)]
                             (saved
                              (*! (.-globalAlpha c) f)
                              (path [u v, p q] nil (str gold "66") 5)
                              (path [u v, p q] nil "#fff3d0" 1.4)
                              (flare u v 16 gold 0.9)
                              (flare p q 26 gold 0.9))))))))))))

(defn draw-courier "On its way, with the light it carries behind it." []
  (when-let [r runner]
    (let [seen (near 40 160) u (* (gx stage) span) v (* (gy stage) span)
          p #js {:x (- (.-x r) u) :y (- (.-y r) v)}
          x (sx (.-x p)) y (sy (.-y p)) size (* 1.25 (clamp scale 0.77 1.34)) color (colours "courier")]
      (when (pos? seen)
        (when-not (.-back r) (guide p color "Courier"))
        (when-not (edge x y -200)
          (saved
           (*! (.-globalAlpha c) seen)
           (let [trail (.-trail r) n (alength trail) full (min 14 (.-load r))]
             (.beginPath c)
             (each [q trail] (.lineTo c (sx (- (.-x q) u)) (sy (- (.-y q) v))))
             (stroke! (str color "55") 2)
             (dotimes [i full]
               (when-let [q (aget trail (- n 3 (floor (* i 1.6))))]
                 (let [a (+ (* i 2.4) (* age 3)) x (sx (+ (- (.-x q) u) (* 8 (cos a)))) y (sy (+ (- (.-y q) v) (* 8 (sin a))))
                       golden (< i (* full (/ (.-gold r) (.-load r))))]
                   (flare x y 11 (if golden "#ffb347" "#53eabd") 0.75)
                   (diamond x y 2.6 (if golden "#ffe2a0" "#9dffe2") true)))))
           (at [x y 0 size] (draw-one "courier" (* age 2)))))))))

(defn draw-lamplight "On the map: how far around home no new raider shows up." []
  (when (pos? (crew-size "lamplighter"))
    (let [seen (* (near 12 45) (- 1 (near 700 1500)))]
      (when (pos? seen)
        (let [far (* span (+ (:safe (first (:gang law))) (skill "lamplighter")))
              x (sx (* (- (gx (.-n home)) (gx stage)) span)) y (sy (* (- (gy (.-n home)) (gy stage)) span))
              r (* far view-scale)]
          (when-not (edge x y (- r))
            (saved
             (*! (.-globalAlpha c) seen)
             (flare x y (* r 1.25) (colours "lamplighter") 0.15)
             (.setLineDash c #js [3 7])
             (arc x y r nil (str (colours "lamplighter") "80") 1.2)
             (.setLineDash c #js []))))))))
