;; SPDX-License-Identifier: MPL-2.0
(ns umbra.road
  "Light is only yours once it is home. On the way it trails behind the spirit
  for all to see, and the closer to the heart, the more raiders look for it.

  Ten times a second the rules look at the road: does the load come off, does a
  raider come, does the sun burn? Between two looks only the motion goes on."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [PI T clamp]]
            [umbra.battle :refer [gunner]]
            [umbra.belt :refer [load-up]]
            [umbra.crew :refer [skill-fact]]
            [umbra.home :refer [deliver burn-out save-soon]]
            [umbra.lang :refer [min max cos sin atan2 hypot exp floor round pow random each each-back +! -! sets! put!]]
            [umbra.rules :refer [decide pull-law theft-law dark-law rings suns]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [distance sun-here out-of deep-at ring-of ground-of pilot-fact place-fact people-near]]
            [umbra.state :refer [me home age light shots port cargo rare vital flown track hunters rays ring-now edge-at
                                 warm hot-at beat woke-at shade courier-load weather novice? fighting]]
            [umbra.voyage :refer [sun-spot wind-at]]))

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
                        :hp strength :cap strength :speed speed :trail #js [] :name "Raider" :col "#ff5f6d"
                        :id (* (random) 9) :t 0 :loot 0 :gold 0})
    (say-line "A raider is after your light")
    (bell 98 1.1) (bell 104 1.1 0.05) (bell 98 0.9 0.32)))

(defn- look-around "One question to the rules about the way home." [dt]
  (let [said (apply decide
                    [:road {:seconds road-time :chance (roll) :raiders (.-length hunters) :people (people-near)}] (pilot-fact) (place-fact)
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

(defn- chase "One step of a raider: after the spirit, or away with the loot. A skill may slow it." [h dt]
  (let [dt (if (< age (or (.-lagTill h) 0)) (* dt (.-lag h)) dt)
        circle (if (or (pos? cargo) (pos? (.-loot h))) 0 130)   ; nothing to take: it prowls around, and the guards see to it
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
    (when (and (not laden) (< l (:near theft-law)) (>= age (or (.-shield gunner) 0))) (steal h))))

(defn- stay-near "The dark goes on for ever, but nobody comes back from there." []
  (let [s (sun-here) out (out-of s (.-x me) (.-y me)) most (:most dark-law)]
    (when (> out most)
      (let [c (sun-spot s) d (distance me c) k (/ (- out most) d)]
        (-! (.-x me) (* (- (.-x me) (.-x c)) k))
        (-! (.-y me) (* (- (.-y me) (.-y c)) k)))
      (when (> (- age edge-at) 6) (say-line "Nothing out there but the dark" 2))
      (set! edge-at age))))

(def NOWHERE 99)
(defn whereabouts "Which ring the spirit is in: 0, 1, 2 at the first sun, 10 at the next one, 20, 30, or 99 in the dark." []
  (let [x (.-x me) y (.-y me) s (sun-here) out (out-of s x y)]
    (cond (> out (if (= ring-now NOWHERE) 0 300)) NOWHERE
          (pos? (.-k s)) (* 10 (.-k s))
          :else (ring-of (deep-at x y)))))

(defn- notice-ring "Says when the spirit comes into another ring, to another sun or into the dark." []
  (let [k (whereabouts) was ring-now]
    (when (not= k was)
      (set! ring-now k)
      (when (and (>= was 0) (not fighting) (or (>= (max k was) 10) (not (novice?)))) ; one thing at a time
        (say-line (cond
                    (= k NOWHERE) (if (pos? cargo) "Into the dark · your light burns to keep you warm" "Without light the dark is deadly cold · turn back")
                    (>= k 10) (let [s (aget suns (/ k 10))] (str (.-name s) " · " (.-says s)))
                    :else (str (rings k)
                               (if (and (> k was) (< was 10))
                                 (if (= k 1) " · more light, and raiders" " · rare light, and heat")
                                 (if (pos? k) " · cooler, but raiders wait" " · calm here"))))
                  (if (or (>= k 10) (>= was 10)) 4.5 3.2))
        (cond (= k NOWHERE) (chord 131 #js [0 7 10] 2 0.2)
              (= was NOWHERE) (chord 196 #js [0 7 12 16] 1.8 0.12))))))

(defn hunt [dt]
  (stay-near)
  (notice-ring)
  (set! flown (if (pos? cargo)           ; grows in, never jumps
                (+ flown (* (- (min 56 (pow cargo 0.8)) flown) (- 1 (exp (* (- dt) 2.5)))))
                0))
  (follow track me)
  (when (>= (+! road-time dt) pace) (look-around dt))
  (each [h hunters] (chase h dt)))

;; ---------- the sun ----------
(defn- throw-sunlight "Born between the spirit and the sun, blown outward." [X Y r body]
  (let [b (atan2 Y X)
        a (+ b (* (- (random) 0.5) 0.5))
        w (* (- (random) 0.5) 900)
        d (min 760 (- r body))
        s (+ 130 (* (random) 150))]
    (.push rays #js {:x (- (.-x me) (* d (cos b)) (* w (sin b)))
                     :y (+ (- (.-y me) (* d (sin b))) (* w (cos b)))
                     :vx (* s (cos a)) :vy (* s (sin a)) :t 0 :i (* (random) 9)})))
(defn- drop-stray "Lost sunlight comes in sight ahead, a little off the way." []
  (let [a (atan2 (.-vy me) (.-vx me)) far (+ 1100 (* (hypot (.-vx me) (.-vy me)) 0.6))
        w (* (if (< (random) 0.5) -1 1) (+ 200 (* (random) 450))) b (* (random) T)]
    (.push rays #js {:x (- (+ (.-x me) (* far (cos a))) (* w (sin a)))
                     :y (+ (.-y me) (* far (sin a)) (* w (cos a)))
                     :vx (* 25 (cos b)) :vy (* 25 (sin b)) :t 0 :i (* (random) 9)})))

(defn- catch-sunlight [dt]
  (each-back [p rays i]
    (let [d (distance p me) w (.-wind weather)]
      (+! (.-t p) dt)
      (if (or (> (.-t p) 15) (> d (+ 1900 (* 900 w))))
        (.splice rays i 1)
        (do
          (when (< d (* (:reach (:sunlight pull-law)) (+ 1 w)))
            (let [k (- 1 (exp (* (- dt) (+ 9 (* 30 w)))))]  ; in the dark it has to keep up
              (+! (.-vx p) (* (- (+ (* (- (.-x me) (.-x p)) 5) (* w (.-vx me))) (.-vx p)) k))
              (+! (.-vy p) (* (- (+ (* (- (.-y me) (.-y p)) 5) (* w (.-vy me))) (.-vy p)) k))))
          (+! (.-x p) (* (.-vx p) dt))
          (+! (.-y p) (* (.-vy p) dt))
          (when (< d 30)
            (.splice rays i 1)
            (load-up "sunlight" 1)
            (when-not (pos? (.-met home))
              (set! (.-met home) 1)
              (say-line "Sunlight · the rarest light" 3))
            (dotimes [j 3] (bell (* 784 (pow 2 (/ j 3))) 1.1 (* j 0.06)))))))))

(defonce ^:private owed 0)              ; light that burned or was torn off, less than one piece
(defonce ^:private flare-told 0)
(defonce ^:private chill 0)

(defn- lose "Light that is gone for good. Sunlight goes last." [dt]
  (let [spent (.-spent weather) torn (.-torn weather)]
    (if (and (pos? cargo) (or (pos? spent) (pos? torn)))
      (do
        (+! owed (* dt (+ spent (* torn cargo))))
        (let [n (min cargo (floor owed))]
          (when (pos? n)
            (-! owed n)
            (-! cargo n)
            (set! rare (min rare cargo))
            (when (zero? cargo) (say-line "Your last light is gone" 3) (bell 165 1.2)))))
      (set! owed 0))))

(defn- warn-of-flare "Once before each flare that would reach the spirit." [near]
  (when (and near (> (- age flare-told) 20))
    (set! flare-told age)
    (say-line (str "A flare in " (round (:seconds near)) " seconds · get out") 3.4)
    (dotimes [i 3] (bell 523 0.5 (* i 0.35)))))

(defn- cold "Out in the dark, with nothing left to burn." [rate]
  (if (pos? rate)
    (when (zero? chill)
      (set! chill 1)
      (say-line "So cold · your glow is fading" 3)
      (bell 1047 0.7) (bell 988 1 0.15))
    (set! chill 0)))

(defn sunshine
  "The sun throws off the rarest light there is, and its heat wears a spirit
  down. Armour, made at home, moves the line, and shade from the weavers holds
  for some seconds past it. Other suns flare or pull, and between them it is cold."
  [dt]
  (let [s (sun-here) at (sun-spot s)
        X (- (.-x me) (.-x at)) Y (- (.-y me) (.-y at))
        r (hypot X Y) r (if (zero? r) 1 r)
        low (+ (.-r s) 70)
        out (out-of s (.-x me) (.-y me))
        fresh (>= (+! sun-time dt) pace)]
    (when fresh
      (set! sun-says (decide [:sunshine {:seconds sun-time :chance (roll) :awake (- age woke-at) :docked (if (pos? port) 1 0) :shade shade}]
                             (pilot-fact)
                             ;; The light of a planet keeps all warm who fight for it, also on its dark side.
                             (cond-> (place-fact) fighting (assoc-in [1 :out] 0))))
      (set! sun-time 0)
      (let [{[line] :line [burden] :burden [pulled] :pulled [torn] :torn [spent] :spent [freezes] :freezes} sun-says]
        (put! weather out out, wind (wind-at out), line (:at line 0), burden (:at burden 0), pull (:speed pulled 0)
              torn (:share torn 0), spent (:rate spent 0), freezes (:rate freezes 0))
        (warn-of-flare (first (:flare-nears sun-says)))
        (cold (.-freezes weather))
        (when (and torn (> age beat))
          (set! beat (+ age 1.6))
          (bell 73 0.9)
          (say-line (str "Too heavy to climb · " (.-name s) " is taking your light") 1.8))))
    (lose dt)
    (let [{[burns] :burns [heals] :heals [shaded] :shaded weak :weak relief :relief [falls] :sunlight-falls [stray] :stray-falls} sun-says
          q (:rate burns 0) f (.-freezes weather)]
      (when (and (< r low) (zero? (.-pull weather)))
        (+! (.-x me) (* (/ X r) (- low r)))
        (+! (.-y me) (* (/ Y r) (- low r))))
      (+! warm (* (- (clamp (* q 9) 0 1) warm) (- 1 (exp (* (- dt) 3)))))
      (set! vital (clamp (+ vital (* (- (:rate heals 0) q f) dt)) 0 1))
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
            (when (< hot-at 2) (set! hot-at 2) (say-line "Turn back · away from the sun" 2.4))))
        relief (set! hot-at 0))
      (cond
        (and (pos? q) (zero? vital)) (burn-out)
        (and (pos? f) (zero? vital)) (burn-out "You froze in the dark" "on the way")
        (and (< r low) (pos? (.-pull weather))) (burn-out (str (.-name s) " swallowed you") "with you")
        :else
        (do
          (when fresh
            (dotimes [_ (round (:pieces falls 0))] (throw-sunlight X Y r (.-r s)))
            (dotimes [_ (round (:pieces stray 0))] (drop-stray)))
          (catch-sunlight dt))))))
