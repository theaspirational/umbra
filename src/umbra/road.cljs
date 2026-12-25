;; SPDX-License-Identifier: MPL-2.0
(ns umbra.road
  "Light is only yours once it is home. On the way it trails behind the spirit
  for all to see, and the closer to the heart, the more raiders look for it.

  Ten times a second the rules look at the road: does the load come off, does a
  raider come, does the sun burn? Between two looks only the motion goes on."
  (:refer-clojure :exclude [max])
  (:require [umbra.base :refer [PI clamp]]
            [umbra.belt :refer [load-up]]
            [umbra.crew :refer [skill-fact]]
            [umbra.home :refer [deliver burn-out save-soon]]
            [umbra.lang :refer [max cos sin atan2 hypot exp round pow random each each-back +! -! sets! put!]]
            [umbra.rules :refer [decide pull-law theft-law rings]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance span rim sun-r g-x g-y deep-at ring-of ground-of pilot-fact place-fact]]
            [umbra.state :refer [me home age light shots port cargo rare vital flown track hunters rays ring-now edge-at
                                 warm hot-at beat woke-at shade courier-load]]))

(def pace 0.1)
(def roll (fn [] (random)))
(defonce ^:private road-time 0)
(defonce ^:private sun-time 0)
(defonce ^:private sun-says {})

(defn follow "Adds a point to a flown path now and then." [path p]
  (let [q (aget path (dec (.-length path)))]
    (when (or (nil? q) (> (distance q p) 13))
      (.push path #js {:x (.-x p) :y (.-y p)})
      (when (> (.-length path) 130) (.shift path)))))

(defn tail-look "What others see of the load." []
  (let [n (min 56 (js/Math.ceil (pow cargo 0.8)))]
    #js {:tail n :gold (if (pos? cargo) (round (/ (* n rare) cargo)) 0)}))

;; ---------- raiders ----------
(defn raider [{:keys [strength speed]}]
  (let [a (+ (.-a me) (* (- (random) 0.5) 4.4)) far 1000]
    (.push hunters #js {:x (+ (.-x me) (* (cos a) far)) :y (+ (.-y me) (* (sin a) far)) :vx 0 :vy 0 :a (+ a PI)
                        :hp strength :speed speed :trail #js [] :name "Raider" :col "#ff5f6d"
                        :id (* (random) 9) :t 0 :loot 0 :gold 0})
    (say-line "Raider · NPC is after your light")
    (bell 98 1.1) (bell 104 1.1 0.05) (bell 98 0.9 0.32)))

(defn- look-around "One question to the rules about the way home." [dt]
  (let [said (apply decide
                    [:road {:seconds road-time :chance (roll) :raiders (.-length hunters)}] (pilot-fact) (place-fact)
                    [:errands {:out (.-called home)}] (skill-fact "guard") (skill-fact "lamplighter") (skill-fact "courier")
                    (map-indexed (fn [i h] [:raider {:id i :gap (distance h me) :ground (ground-of h)
                                                     :age (+ (.-t h) dt) :loot (.-loot h)}])
                                 hunters))]
    (set! road-time 0)
    (set! courier-load (round (:light (first (:courier-takes said)) 0)))
    (if-let [[load] (:delivered said)]
      (deliver load)
      (do
        (doseq [{:keys [id why]} (sort-by (comp - :id) (:raider-leaves said))]
          (.splice hunters id 1)
          (when (and (not= why "loot") (pos? cargo))
            (say-line (if (= why "heat") "Too hot for the raider" "You got away") 1.8)))
        (when-let [[r] (:raider-comes said)] (raider r))))))

(defn- steal "A raider reaches the tail." [h]
  (when-let [[took] (:stolen (decide [:touch {:strength (.-hp h)}] (pilot-fact)))]
    (put! h loot (min cargo (round (:light took))), gold (min rare (round (:sunlight took))), hp (:strength took))
    (-! rare (.-gold h))
    (-! cargo (.-loot h))
    (save-soon 0.5)
    (set! light 0.5)
    (.push shots #js {:x (.-x me) :y (.-y me) :r 190 :max 0.9 :life 0.9 :col (.-col h)})
    (say-line (str "Raider took " (.-loot h) " · chase it!") 3.4)
    (bell 147 0.8)
    (bell 110 1.2 0.12)))

(defn- chase "One step of a raider: after the spirit, or away with the loot." [h dt]
  (let [circle (if (or (pos? cargo) (pos? (.-loot h))) 0 130)   ; nothing to take: it prowls around, and the guards see to it
        u (+ (- (.-x me) (.-x h)) (* circle (cos (* 1.7 (.-t h)))))
        v (+ (- (.-y me) (.-y h)) (* circle (sin (* 1.7 (.-t h)))))
        l (hypot u v) l (if (zero? l) 1 l)
        laden (pos? (.-loot h))
        e (- 1 (exp (* (- dt) (if laden 5 2.6))))
        w (if laden (- (- (.-speed h)) 20) (.-speed h))]
    (+! (.-t h) dt)
    (+! (.-vx h) (* (- (* (/ u l) w) (.-vx h)) e))
    (+! (.-vy h) (* (- (* (/ v l) w) (.-vy h)) e))
    (+! (.-x h) (* (.-vx h) dt))
    (+! (.-y h) (* (.-vy h) dt))
    (set! (.-a h) (atan2 (.-vy h) (.-vx h)))
    (when (and (not laden) (< l (:near theft-law))) (steal h))))

(defn- stay-inside []
  (let [x (g-x) y (g-y) r (hypot x y) limit (* (+ rim 0.1) span)]
    (when (> r limit)
      (-! (.-x me) (* x (- 1 (/ limit r))))
      (-! (.-y me) (* y (- 1 (/ limit r))))
      (when (> (- age edge-at) 6) (say-line "Edge of the galaxy" 2))
      (set! edge-at age))))

(defn- notice-ring "Says when the spirit comes into another ring." []
  (let [k (ring-of (deep-at (.-x me) (.-y me)))]
    (when (not= k ring-now)
      (when (>= ring-now 0)
        (say-line (str (rings k)
                       (if (> k ring-now)
                         (if (= k 1) " · more light, and raiders" " · rare light, and heat")
                         (if (pos? k) " · cooler, but raiders wait" " · calm here")))
                  3.2))
      (set! ring-now k))))

(defn hunt [dt]
  (stay-inside)
  (notice-ring)
  (set! flown (if (pos? cargo)           ; grows in, never jumps
                (+ flown (* (- (min 56 (pow cargo 0.8)) flown) (- 1 (exp (* (- dt) 2.5)))))
                0))
  (follow track me)
  (when (>= (+! road-time dt) pace) (look-around dt))
  (each [h hunters] (chase h dt)))

;; ---------- the sun ----------
(defn- throw-sunlight "Born between the spirit and the sun, blown outward." [X Y r]
  (let [b (atan2 Y X)
        a (+ b (* (- (random) 0.5) 0.5))
        w (* (- (random) 0.5) 900)
        d (min 760 (- r sun-r))
        s (+ 130 (* (random) 150))]
    (.push rays #js {:x (- (.-x me) (* d (cos b)) (* w (sin b)))
                     :y (+ (- (.-y me) (* d (sin b))) (* w (cos b)))
                     :vx (* s (cos a)) :vy (* s (sin a)) :t 0 :i (* (random) 9)})))

(defn- catch-sunlight [dt]
  (each-back [p rays i]
    (let [d (distance p me)]
      (+! (.-t p) dt)
      (if (or (> (.-t p) 15) (> d 1900))
        (.splice rays i 1)
        (do
          (when (< d (:reach (:sunlight pull-law)))
            (let [k (- 1 (exp (* (- dt) 9)))]
              (+! (.-vx p) (* (- (* (- (.-x me) (.-x p)) 5) (.-vx p)) k))
              (+! (.-vy p) (* (- (* (- (.-y me) (.-y p)) 5) (.-vy p)) k))))
          (+! (.-x p) (* (.-vx p) dt))
          (+! (.-y p) (* (.-vy p) dt))
          (when (< d 30)
            (.splice rays i 1)
            (load-up "sunlight" 1)
            (when-not (pos? (.-met home))
              (set! (.-met home) 1)
              (say-line "Sunlight · the rarest light" 3))
            (dotimes [j 3] (bell (* 784 (pow 2 (/ j 3))) 1.1 (* j 0.06)))))))))

(defn sunshine
  "The sun throws off the rarest light there is, and its heat wears a spirit
  down. Armour, made at home, moves the line, and shade from the weavers holds
  for some seconds past it."
  [dt]
  (let [X (g-x) Y (g-y)
        r (hypot X Y) r (if (zero? r) 1 r)
        low (+ sun-r 70)
        fresh (>= (+! sun-time dt) pace)]
    (when fresh
      (set! sun-says (decide [:sunshine {:seconds sun-time :chance (roll) :awake (- age woke-at) :docked (if (pos? port) 1 0) :shade shade}]
                             (pilot-fact) (place-fact)))
      (set! sun-time 0))
    (let [{[burns] :burns [heals] :heals [shaded] :shaded weak :weak relief :relief [falls] :sunlight-falls} sun-says
          q (:rate burns 0)]
      (when (< r low)
        (+! (.-x me) (* (/ X r) (- low r)))
        (+! (.-y me) (* (/ Y r) (- low r))))
      (+! warm (* (- (clamp (* q 9) 0 1) warm) (- 1 (exp (* (- dt) 3)))))
      (set! vital (clamp (+ vital (* (- (:rate heals 0) q) dt)) 0 1))
      (cond
        shaded
        (do
          (when (zero? hot-at)
            (set! hot-at 0.5)
            (say-line (str "Your shade holds for " (round (/ shade (:rate shaded))) " seconds here") 2.6)
            (bell 523 0.9) (bell 659 1.1 0.1))
          (set! shade (max 0 (- shade (* dt (:rate shaded))))))
        (pos? q)
        (do
          (when (< hot-at 1)
            (set! hot-at 1)
            (say-line "Too hot · your glow is fading" 3)
            (bell 784 0.5) (bell 740 0.8 0.12))
          (when (and weak (> age beat))
            (set! beat (+ age 0.35 vital))
            (bell 92 0.3) (bell 82 0.35 0.15)
            (when (< hot-at 2) (set! hot-at 2) (say-line "Turn back to the dark" 2.4))))
        relief (set! hot-at 0))
      (if (and (pos? q) (zero? vital))
        (burn-out)
        (do
          (when fresh (dotimes [_ (round (:pieces falls 0))] (throw-sunlight X Y r)))
          (catch-sunlight dt))))))
