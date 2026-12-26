;; SPDX-License-Identifier: MPL-2.0
(ns umbra.chores
  "What the familiars of the planet do while the spirit flies: guards shoot,
  couriers fetch. Lamplighters, gardeners and weavers need nothing here, the
  rules about raiders, squares and heat ask how good they are."
  (:refer-clojure :exclude [min max])
  (:require [umbra.belt :refer [regrow]]
            [umbra.crew :refer [jobs crew-size idle-count escort-size skill skill-fact]]
            [umbra.defence :refer [nearest ground from-spirit spot-of hurt]]
            [umbra.familiar :refer [strike]]
            [umbra.home :refer [save-home save-shards save-soon]]
            [umbra.lang :refer [min max hypot exp floor round each each-back +! -! sets! put!]]
            [umbra.rules :refer [decide watch-law errand-law familiar-law suns]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [g-x g-y gx gy span ground-of distance planet-at away radius pilot-fact place-fact]]
            [umbra.state :refer [me home age port cargo rare shards hunters courier-load runner bolts along]]))

;; ---------- who does what ----------
(defn employ "One familiar more or less for a job. It costs nothing." [job more]
  (let [n (+ (crew-size job) more)]
    (when (and (>= n 0) (<= more (idle-count)))
      (aset (.-crew home) job n)
      (when (= job "gardener") (regrow (.-n home)))
      (bell (* (if (pos? more) 392 262) (+ 1 (* 0.12 (.indexOf jobs job)))) 0.7)
      (save-home))))

(defn share-out "Everybody who waits joins the smallest team." []
  (dotimes [_ (idle-count)]
    (let [job (apply min-key crew-size (reverse jobs))]
      (aset (.-crew home) job (inc (crew-size job)))))
  (regrow (.-n home))
  (chord 330 #js [0 4 7 12] 1 0.07)
  (save-home))

;; ---------- guards ----------
(defonce ^:private loaded #js [0 0])     ; shots ready to go, at home and in the escort
(defonce ^:private turn 0)
(defonce ^:private rang 0)                ; when a shot at a wave was last heard

(defn- shoot
  "Each guard has its own pause, so more of them shoot more often. The guards
  from first on count as one watch, gap says how far a raider is from it, and
  far how far one of a wave is, both seen from the place at. The nearest of all is
  shot, but one that is hard from there only if nothing else is in reach."
  [watch first size reach gap far at dt]
  (aset loaded watch (min 2 (+ (aget loaded watch) (/ (* dt size) (:pause watch-law)))))
  (when (and (pos? size) (>= (aget loaded watch) 1))
    (let [near (volatile! nil) best (volatile! reach)]
      (each [h hunters] (let [d (gap h)] (when (< d @best) (vreset! best d) (vreset! near h))))
      (let [q (nearest @best far (.-x at) (.-y at))]
        (when-let [h (if q (spot-of q) @near)]
          (aset loaded watch (dec (aget loaded watch)))
          (set! turn (inc turn))
          (.push bolts #js {:i (+ first (mod turn size)) :h h :t age})
          ;; A wave takes many more hits than a raider, so not every one of them rings.
          (when (or (nil? q) (> age (+ rang 0.14)))
            (set! rang age)
            (bell (+ 300 (* 9 (if q (min 30 (.-hp h)) (.-hp h)))) 0.12))
          (if q (hurt q 1 (.-x at) (.-y at) "bolt") (strike h)))))))

(defn- guard [dt]
  (each-back [b bolts i] (when (> (- age (.-t b)) 0.22) (.splice bolts i 1)))
  (let [n (crew-size "guard") aside (if (zero? port) (escort-size) 0) p (away)]
    (+! along (* (- (if (zero? port) 1 0) along) (- 1 (exp (* dt -1.6)))))
    (shoot 0 0 (- n aside) (skill "guard") ground-of ground #js {:x 0 :y 0} dt)
    (shoot 1 (- n aside) aside (* 1.3 (:reach (:fight familiar-law))) #(distance % me) (from-spirit) #js {:x (- (.-x me) (.-x p)) :y (- (.-y me) (.-y p))} dt)))

;; ---------- couriers ----------
(defn- land-spot [] (let [n (.-n home) p (planet-at n)] #js {:x (+ (* (gx n) span) (.-x p)) :y (+ (* (gy n) span) (.-y p))}))

(defn send-courier "It leaves its orbit, comes for a part of the load and takes it home." []
  (when (and (pos? courier-load) (nil? runner))
    (let [p (land-spot)]
      (set! runner #js {:x (.-x p) :y (.-y p) :vx 0 :vy 0 :a 0 :load 0 :gold 0 :back false :trail #js []})
      (set! (.-called home) 1)
      (set! courier-load 0)
      (say-line "A courier is coming for part of your light" 2.4)
      (chord 523 #js [0 5 9] 0.7 0.06)
      (save-home))))

(defn- hand-over "What the rules let it take right now." [r]
  (let [took (first (:courier-takes (decide [:errands {:out 0}] (pilot-fact) (place-fact) (skill-fact "courier"))))
        n (min cargo (round (:light took 0))) gold (min rare (round (:sunlight took 0)))]
    (put! r load n, gold gold, back true)
    (-! cargo n)
    (-! rare gold)
    (set! (.-sent home) n)
    ;; Light of another sun counts as brought home, also when all of it goes with the courier.
    (let [from (or (.-from home) 0) before (or (.-suns home) 0)
          new (when (pos? n) (first (filter #(pos? (bit-and (bit-and from (bit-not before)) (bit-shift-left 1 (.-k %)))) suns)))]
      (when (pos? n) (put! home suns (bit-or before from), from (if (pos? cargo) from 0)))
      (save-home)
      (if (pos? n)
        (do (say-line (if new
                        (str "First light from " (.-name new) " is on its way home")
                        (str n " light is on its way home")) 2.4) (chord 440 #js [0 4 7] 0.8 0.07))
        (say-line "The courier flies back with nothing" 2)))))

(defn- hand-in "The light is home, whatever happens on the road." [r]
  (set! runner nil)
  (when (pos? (.-load r))
    (+! shards (.-sent home))
    (set! (.-sent home) 0)
    (save-shards)
    (save-home)
    (say-line (str "Your courier is home · +" (.-load r) " light") 2.6)
    (chord 330 #js [0 7 12] 1.1 0.08)))

(defn- run "One step of the courier. It slows down before it arrives." [dt]
  (when-let [r runner]
    (when (and (pos? port) (not (.-back r))) (set! (.-back r) true))
    (let [home-spot (land-spot)
          x (- (if (.-back r) (.-x home-spot) (g-x)) (.-x r))
          y (- (if (.-back r) (.-y home-spot) (g-y)) (.-y r))
          far (hypot x y) d (if (zero? far) 1 far)
          speed (min (:speed errand-law) (+ 260 (* 3 far)))
          k (- 1 (exp (* dt (if (< far 400) -9 -3.2))))]
      (+! (.-vx r) (* k (- (/ (* x speed) d) (.-vx r))))
      (+! (.-vy r) (* k (- (/ (* y speed) d) (.-vy r))))
      (+! (.-x r) (* dt (.-vx r)))
      (+! (.-y r) (* dt (.-vy r)))
      (when (> age (+ (or (.-t r) 0) 0.03))
        (set! (.-t r) age)
        (.push (.-trail r) #js {:x (.-x r) :y (.-y r)})
        (when (> (.-length (.-trail r)) 26) (.shift (.-trail r))))
      (cond
        (and (.-back r) (< far (+ (radius) 30))) (hand-in r)
        (and (not (.-back r)) (< far 60)) (hand-over r)))))

(defn chores [dt]
  (guard dt)
  (run dt))
