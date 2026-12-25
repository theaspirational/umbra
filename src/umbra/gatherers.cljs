;; SPDX-License-Identifier: MPL-2.0
(ns umbra.gatherers
  "Computer pilots who are after the same light. They break rocks and tend
  creatures like your own familiar does, and never touch what you carry. Now and
  then a place ripens and holds more than usual, and they set out for it. How
  many come and what they are like is in rules/gatherers.clp.

  Like raiders they live on this device only. Near people they make room."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [T]]
            [umbra.belt :refer [belt left-by handfuls]]
            [umbra.helm :refer [steer-to]]
            [umbra.lang :refer [min max cos sin atan2 hypot exp floor round pow random each each-back +! sets! put!]]
            [umbra.lens :refer [home-view]]
            [umbra.road :refer [follow]]
            [umbra.rules :refer [decide habit-law limits law]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [distance span gx gy zone adjacent in-dark? centre? sun-here from-sun square-rule
                                 pilot-fact place-fact people-near]]
            [umbra.state :refer [me home stage age port notice moved homing voyage gatherers bounty drops sparks]]))

(def colour "#b9c9e6")
(def look-pace 1)                            ; seconds between two questions to the rules
(defonce ^:private field-time 0)
(defonce ^:private told #{})             ; what was explained since the launch
(defonce ^:private room-at -99)
(defonce ^:private room-due false)

(defn- tell-once [key text]
  (when (and (not (told key)) (<= notice 0))
    (set! told (conj told key))
    (say-line text 3.4)))

(defn spot-here "A rock or creature of any square, seen from this one." [q]
  (let [n (.-n q)]
    (if (= n stage)
      q
      #js {:n n :of q :i (.-i q) :r (.-r q) :x (+ (.-x q) (* span (- (gx n) (gx stage)))) :y (+ (.-y q) (* span (- (gy n) (gy stage))))})))
(defn- wake "What has grown back is there again." [q]
  (when (and (zero? (.-hp q)) (>= age (.-reset q))) (set! (.-hp q) (.-cap q)))
  (pos? (.-hp q)))
(defn- square-under [x y] (adjacent (floor (+ (/ x span) 0.5)) (floor (+ (/ y span) 0.5))))
(defn too-near-sun? [x y share]
  (let [s (sun-here x y)] (< (from-sun s x y) (* share (:heat (.-law s))))))
(defn- kind-of [q] (if (zero? (zone (.-n q))) "asteroid" "creature"))
(defn- light-in "The light a rock or creature of the rich place holds." [q]
  (let [p (spot-here q)] (:pieces (left-by (kind-of q) (if (= "asteroid" (kind-of q)) (.-cap q) 1) p))))

;; ---------- a rich place ----------
(defn ripen "Finds a crowd of rocks or creatures ahead that is not too hot for you." [{:keys [size times buds lasts]}]
  (let [{:keys [near far]} (first (:bounty law)) {:keys [sun safe]} (first (:swarm law))
        ahead (atan2 (.-vy me) (.-vx me)) moving (> (hypot (.-vx me) (.-vy me)) 60)
        cool (max sun (aget limits (.-arm home)))]
    (loop [i 0]
      (when (< i 8)
        (let [a (if moving (+ ahead (* (- (random) 0.5) 3.6)) (* (random) T))
              d (+ near (* (random) (- far near)))
              x (+ (.-x me) (* d (cos a))) y (+ (.-y me) (* d (sin a)))
              n (square-under x y)
              crowd (when-not (or (in-dark? n) (centre? n) (too-near-sun? x y (+ cool 0.02))
                                  (< (hypot (- (gx n) (gx (.-n home))) (- (gy n) (gy (.-n home)))) safe))
                      (let [at (fn [q] (distance (spot-here q) #js {:x x :y y}))]
                        (.slice (.sort (.filter (belt n) #(and (wake %) (< (at %) 620))) #(- (at %1) (at %2))) 0 size)))]
          (if (and crowd (>= (.-length crowd) (- size 1)))
            (let [n1 (.-length crowd) sum (fn [f] (/ (reduce + (map f crowd)) n1))]
              (set! bounty #js {:n n :x (sum #(.-x %)) :y (sum #(.-y %)) :list crowd :times times
                                :born age :ripe (+ age buds) :ends (+ age buds lasts) :mine 0 :theirs 0 :rung false :r 0})
              (set! (.-r bounty) (+ 90 (apply js/Math.max (map #(distance % bounty) crowd))))
              (each [q crowd] (put! q worth nil, taken nil))
              (each [g gatherers] (set! (.-goal g) nil)))
            (recur (inc i))))))))

(defn bounty-left "Light that is still in the rich place." []
  (reduce (fn [sum q] (+ sum (or (.-worth q) 0))) 0 (.-list bounty)))

(defn- count-up "What is gone from the rich place, and who has it." []
  (let [ripe (>= age (.-ripe bounty)) list (.-list bounty)]
    (when (and ripe (not (.-rung bounty)))
      (set! (.-rung bounty) true)
      (chord 392 #js [0 7 12] 1.6 0.16)
      (when (seq gatherers) (tell-once :rich "A rich place is ripe · the gatherers want it too")))
    ;; One question at a time, so that no frame waits for all of them.
    (when ripe (when-let [q (.find list #(nil? (.-worth %)))] (set! (.-worth q) (light-in q))))
    (each-back [q list i]
      (when-not (pos? (.-hp q))
        (when ripe
          (if (.-taken q) (+! (.-theirs bounty) (.-worth q)) (+! (.-mine bounty) (or (.-worth q) 0))))
        (put! q worth nil, taken nil)
        (.splice list i 1)))
    (when (or (zero? (.-length list)) (> age (.-ends bounty)))
      (let [mine (.-mine bounty) theirs (.-theirs bounty) near (< (distance me (spot-here bounty)) 900)]
        (each [q list] (set! (.-worth q) nil))
        (set! bounty nil)
        (cond
          (and (pos? mine) (pos? theirs)) (say-line (str "Rich place gone · you " mine ", gatherers " theirs) 3)
          (and (pos? mine) (zero? (.-length list))) (do (say-line (str "All yours · " mine " light") 2.6) (chord 523 #js [0 4 7] 0.8 0.07))
          (and near (pos? theirs)) (say-line "The gatherers were faster" 2.4))))))

;; ---------- one of them ----------
(defn gatherer "It comes in from somewhere out of sight." [{:keys [speed]}]
  (let [a (* (random) T) far 1700]
    (.push gatherers #js {:x (+ (.-x me) (* far (cos a))) :y (+ (.-y me) (* far (sin a))) :vx 0 :vy 0 :a (+ a js/Math.PI)
                          :trail #js [] :track #js [] :name "Gatherer" :col colour :id (floor (* (random) 1e6))
                          :speed speed :t 0 :load 0 :flow 0 :next 0 :goal nil :off nil :hit -9 :on nil})))

(defn- dismiss "It flies off with what it has, outwards and away from you." [g]
  (let [s (sun-here (.-x g) (.-y g))
        out (atan2 (+ (* (- (gy stage) (.-y s)) span) (.-y g)) (+ (* (- (gx stage) (.-x s)) span) (.-x g)))
        off (atan2 (- (.-y g) (.-y me)) (- (.-x g) (.-x me)))]
    (put! g goal nil, off (atan2 (+ (sin out) (* 1.4 (sin off))) (+ (cos out) (* 1.4 (cos off)))))))

(defn look-over "One question to the rules about the light out here." []
  (let [here (.filter gatherers #(nil? (.-off %)))
        people (people-near)
        said (apply decide [:field {:seconds field-time :chance (random) :luck (random) :gatherers (.-length here)
                                    :rich (if bounty 1 0) :people people}]
                    (pilot-fact) (place-fact)
                    (map-indexed (fn [i g] [:gatherer {:id i :gap (distance g me) :age (.-t g) :load (.-load g)}]) here))
        leave (:gatherer-leaves said)]
    (doseq [{:keys [id]} leave] (let [g (aget here id)] (when (nil? (.-off g)) (dismiss g))))
    (when (and (some #(= (:why %) "people") leave) (> (- age room-at) 90)) (sets! room-due true, room-at age))
    (when-let [[g] (:gatherer-comes said)] (gatherer g))
    (when-let [[b] (:place-ripens said)] (ripen b))))

(defn- choose
  "What it goes for next: the rich place first, otherwise the nearest that no
  other gatherer wants. It leaves alone what lies right around you."
  [g]
  (let [best (volatile! nil) gap (volatile! 1e9)
        look (fn [q p more shared]
               (let [d (+ (distance p g) more)]
                 (when (and (< d @gap) (wake q) (or shared (not (.some gatherers #(identical? (.-goal %) q)))))
                   (vreset! gap d)
                   (vreset! best q))))]
    (if bounty
      (do (each [q (.-list bounty)] (look q (spot-here q) 0 false))
          (when (nil? @best) (each [q (.-list bounty)] (look q (spot-here q) 0 true))))
      (let [sun (:sun (first (:swarm law)))]
        (each [q (belt (square-under (.-x g) (.-y g)))]
          (let [p (spot-here q) d (distance p me)]
            (when (and (> d 330) (not= (.-reset q) js/Infinity) (not (too-near-sun? (.-x p) (.-y p) sun)))
              (look q p (* 0.8 (max 0 (- d 900))) false))))))
    @best))

(defn- finish "The last hit. Most of the light goes with the gatherer, a little stays for whoever comes along." [g q]
  (let [n (.-n q) rich (and bounty (.includes (.-list bounty) q))
        pieces (or (when rich (.-worth q)) (light-in q))
        left (round (* pieces (:spills habit-law)))]
    (put! q hp 0, reset (+ age (:back (square-rule n))), flash (+ age 1.2))
    (when rich (put! q taken true, worth pieces))
    (+! (.-load g) (- pieces left))
    (doseq [[i v] (map-indexed vector (handfuls left))]
      (.push drops #js {:n n :x (.-x q) :y (.-y q) :vx (* 60 (cos (* i 2.4))) :vy (* 60 (sin (* i 2.4))) :start age :v v}))
    (when (zero? (zone n))
      (dotimes [i 7]
        (.push sparks #js {:n n :x (.-x q) :y (.-y q) :vx (* 120 (cos (* i 2.4))) :vy (* 120 (sin (* i 2.4))) :start age :f i})))))

(defn- work "One hit on a rock, or some care for a creature." [g q]
  (let [rock (zero? (zone (.-n q)))]
    (put! g hit age, on q, next (+ age (* (:pause habit-law) (if rock 1 3))))
    (if (and rock (> (.-hp q) 1))
      (put! q hp (dec (.-hp q)), flash (+ age 0.115))
      (do (finish g q) (set! (.-goal g) nil)))))

(defn goal-spot "Where it is going, or nothing: this can be seen." [g]
  (cond (.-off g) nil
        (and bounty (< age (.-ripe bounty))) (spot-here bounty)
        (.-goal g) (spot-here (.-goal g))))

(defn- step "One step of a gatherer. It never turns or stops at once." [g dt]
  (+! (.-t g) dt)
  (let [q (.-goal g) waits (and bounty (nil? (.-off g)) (< age (.-ripe bounty)))]
    (when (and q (not (pos? (.-hp q)))) (set! (.-goal g) nil)) ; somebody was faster
    (when (and (nil? (.-goal g)) (nil? (.-off g)) (not waits) (>= age (.-next g)))
      (put! g goal (choose g), next (+ age 0.4)))
    (let [q (.-goal g) p (goal-spot g)
          ring (cond waits (* 0.7 (.-r bounty)) p 74 :else 0)       ; it circles what it works on
          w (+ (.-id g) (* (.-t g) (if waits 0.5 0.8)))
          [u v] (cond (.-off g) [(* 1e4 (cos (.-off g))) (* 1e4 (sin (.-off g)))]
                      p [(- (+ (.-x p) (* ring (cos w))) (.-x g)) (- (+ (.-y p) (* ring (sin w))) (.-y g))]
                      :else [(* 200 (cos w)) (* 200 (sin w))])
          l (max 1 (hypot u v)) speed (* (.-speed g) (min 1 (/ l 190)))
          k (- 1 (exp (* dt -2.6)))]
      (+! (.-vx g) (* k (- (* speed (/ u l)) (.-vx g))))
      (+! (.-vy g) (* k (- (* speed (/ v l)) (.-vy g))))
      (+! (.-x g) (* dt (.-vx g)))
      (+! (.-y g) (* dt (.-vy g)))
      (let [turn (- (atan2 (.-vy g) (.-vx g)) (.-a g))]
        (+! (.-a g) (* (atan2 (sin turn) (cos turn)) (- 1 (exp (* dt -7))))))
      (follow (.-track g) g)
      (+! (.-flow g) (* (- (min 18 (pow (.-load g) 0.8)) (.-flow g)) (- 1 (exp (* dt -2)))))
      (when (and q p (not waits) (>= age (.-next g)) (< (distance g p) (:reach habit-law))) (work g q)))))

(defn follow-gatherer "Flies along with one, to find out where it is going." [g]
  (home-view)
  (let [beside (fn [] (when (.includes gatherers g)
                        #js {:x (- (.-x g) (* 95 (cos (.-a g)))) :y (- (.-y g) (* 95 (sin (.-a g))))}))]
    (steer-to (beside))
    (sets! homing #js {:berth beside}, voyage nil, moved true)
    (say-line "Following the gatherer" 2)))
(defn go-to-bounty [] (when bounty (steer-to (spot-here bounty)) (sets! voyage nil, moved true) (bell 523 0.5)))

(defn compete [dt]
  (when (and (>= (+! field-time dt) look-pace) (zero? port))
    (look-over)
    (set! field-time 0))
  (when bounty (count-up))
  (when (and room-due (<= notice 0))
    (set! room-due false)
    (say-line "People are near · the gatherers make room" 3))
  (each-back [g gatherers i]
    (step g dt)
    (let [d (distance g me)]
      (when (and (< d 420) (nil? (.-off g))) (tell-once :seen "Gatherer · NPC · it wants the same light, not yours"))
      (when (> d (if (.-off g) 2600 (* 1.5 (:sight habit-law)))) (.splice gatherers i 1)))))
