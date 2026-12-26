;; SPDX-License-Identifier: MPL-2.0
(ns umbra.arts
  "The learned skills in flight: what each one does when it is used, and what the
  others do by themselves. The tree and the points are in growth.cljs, numbers in
  rules/skills.clp, how it looks in paint/arts.cljs.

  A skill works on whatever is near: raiders on the road, and the invaders of any
  wave at the own planet. The same functions run for a friend who helps here
  (aid.cljs), so a skill is always used by somebody, a shooter of battle.cljs. At
  a friend's planet the friend's device decides, and here is only the look of it."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T clamp]]
            [umbra.battle :as battle :refer [gunner helpers foe-of dart-hits gentle? slow!]]
            [umbra.crew :refer [crew-total]]
            [umbra.defence :refer [hurt]]
            [umbra.familiar :refer [strike]]
            [umbra.growth :as growth :refer [rank worth bonus talent on-bar earn]]
            [umbra.home :refer [save-home]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot exp each each-back +! put! sets!]]
            [umbra.rules :refer [law]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.siege :refer [siege-on]]
            [umbra.space :refer [distance away radius]]
            [umbra.state :refer [me age vital light moved target hunters casts shots wave invaders visible resting?]]))

(defn tint-of [name] (let [b (:branch (talent name))] (some #(when (= b (:name %)) (:tint %)) (growth/branches))))
(defn- lasting "Seconds, longer with an echo." [name rank more] (* (worth name "seconds" rank) (+ 1 more)))

;; ---------- who, and whom ----------
(defn place-of-caster "Where somebody is who uses a skill, seen from this square." [s]
  (if (identical? s gunner)
    me
    (let [p (or (.-around s) (away))] #js {:x (+ (.-x p) (.-x s)) :y (+ (.-y p) (.-y s))})))
(defonce friend-foes (fn []))            ; at a friend's planet: #js {:p its middle :foes …}, see aid.cljs
(defn- at-planet? [] (and wave (< (distance me (away)) (+ (radius) 2600))))
(defn prey
  "All that a skill can strike now, seen from this square: h a raider, q an invader
  here, f one at a friend's planet." []
  (let [out #js []
        add (fn [p q k] (.push out (doto #js {:x (+ (.-x p) (.-x q)) :y (+ (.-y p) (.-y q)) :vx (or (.-vx q) 0) :vy (or (.-vy q) 0)
                                              :size (.-size (foe-of (.-kind q))) :hp (.-hp q)} (aset k q))))]
    (each [h hunters] (.push out #js {:x (.-x h) :y (.-y h) :vx (.-vx h) :vy (.-vy h) :size 24 :hp (.-hp h) :h h}))
    (when (or (at-planet?) (pos? (.-size helpers)))
      (let [p (away)] (each [q invaders] (when-not (or (.-far q) (gentle? q)) (add p q "q")))))
    (when-let [o (friend-foes)] (each [q (.-foes o)] (when-not (or (.-far q) (gentle? q)) (add (.-p o) q "f"))))
    out))
(defn- nearest-to "The nearest one to a place under reach, or nothing." [p list reach]
  (let [near (volatile! nil) best (volatile! reach)]
    (each [t list] (let [d (- (distance p t) (.-size t))] (when (< d @best) (vreset! best d) (vreset! near t))))
    @near))
(defn- still-there? [t] (cond (.-h t) (.includes hunters (.-h t)) (.-q t) (.includes invaders (.-q t)) :else true))

(defn- hit!
  "So many darts strike it, from this place, in this way (the table harm)." [t n from how]
  (when (still-there? t)
    (cond
      (.-q t) (let [p (away)] (hurt (.-q t) (* n (dart-hits (crew-total))) (- (.-x from) (.-x p)) (- (.-y from) (.-y p)) how))
      (.-f t) (set! (.. t -f -hit) age)
      :else
      (let [h (.-h t)]                   ; a raider counts whole hits
        (when (= how "pulse")            ; and a ring throws it back
          (let [a (atan2 (- (.-y h) (.-y from)) (- (.-x h) (.-x from)))] (+! (.-vx h) (* 420 (cos a))) (+! (.-vy h) (* 420 (sin a)))))
        (set! (.-owed h) (+ (or (.-owed h) 0) (/ n (:raider (first (:toolbar law))))))
        (while (and (>= (.-owed h) 1) (.includes hunters h)) (set! (.-owed h) (dec (.-owed h))) (strike h))))))
(defn- all-near! [from list reach n how]
  (each [t list] (when (< (- (distance from t) (.-size t)) reach) (hit! t n from how))))
(defn- circle! [p r color max burst] (.push shots #js {:x (.-x p) :y (.-y p) :r r :max max :life max :col color :burst burst}))

;; ---------- slower, or not at all ----------
(defonce slow-till 0)
(defonce slow-pace 1)
(defn- hold! "One of them has only so much of its pace for a moment." [t pace]
  (if-let [q (.-q t)]
    (slow! q pace 0.2)
    (when-let [h (.-h t)] (put! h lag pace, lagTill (+ age 0.2)))))

;; ---------- each skill ----------
(def ^:private waits-for "Metres in which there has to be somebody, or a skill would be wasted."
  {"rockets" 900 "pulse" 520 "neutron" 760 "slow" 1500 "stasis" 700 "swarm" 900})
(defn- launch-rockets [s n]
  (let [p (place-of-caster s) k (worth "rockets" "count" n) t (nearest-to p (prey) 1e9) a (if t (atan2 (- (.-y t) (.-y p)) (- (.-x t) (.-x p))) (.-a me))]
    (dotimes [i k]
      (let [b (+ a (* (- i (/ (dec k) 2)) 0.9) (if (= k 1) 0.4 0))]
        (.push casts #js {:kind "rocket" :x (.-x p) :y (.-y p) :vx (* 260 (cos b)) :vy (* 260 (sin b)) :a b :t age :end (+ age 3.2) :trail #js []
                          :i i :darts (worth "rockets" "darts" n) :blast (worth "rockets" "blast" n)})))
    (bell 110 0.7) (bell 220 0.5 0.05) (bell 165 0.6 0.12)))

(defn- leap! [s n]
  (when (identical? s gunner)
    (let [far (worth "leap" "far" n) gap (if target (distance me target) 0) v (hypot (.-vx me) (.-vy me))
          a (cond (> gap 60) (atan2 (- (.-y target) (.-y me)) (- (.-x target) (.-x me))) (> v 40) (atan2 (.-vy me) (.-vx me)) :else (.-a me))
          d (if (> gap 60) (min far gap) far) x (.-x me) y (.-y me)]
      (.push casts #js {:kind "leap" :x x :y y :dx (* d (cos a)) :dy (* d (sin a)) :t age :end (+ age 0.45)})
      (put! me x (+ x (* d (cos a))), y (+ y (* d (sin a))))
      (set! moved true)
      (circle! me 90 "#b9a4ff" 0.5 false)))
  (put! s safe (max (if (< (.-safe s) 1e9) (.-safe s) 0) (+ age (worth "leap" "safe" n))))
  (bell 784 0.3) (bell 1175 0.4 0.05))

(defn- mendable "What a skill that mends would find: the called wave whose heart is hurt, or nil." []
  (when-let [S (siege-on)] (when (and wave (at-planet?) (< (.-h S) (.-f S))) S)))
(defn- mend-now! [s n]
  (when-let [S (mendable)]
    (put! S h (min (.-f S) (+ (.-h S) (worth "mend" "heart" n))))
    (set! (.-heart wave) (.-h S))
    (circle! (away) (+ (radius) 60) "#80ffd5" 1 false)
    (save-home))
  (when (identical? s gunner) (set! vital (min 1 (+ vital (worth "mend" "health" n)))))
  (circle! (place-of-caster s) 70 "#80ffd5" 0.8 false)
  (chord 392 #js [0 4 7 11 14] 1.3 0.07))

(defn cast!
  "Somebody uses a skill with this rank. more is the share by which it lasts longer.
  False if there is nothing it could do."
  [s name n more]
  (let [p (place-of-caster s) own (identical? s gunner) color (tint-of name)]
    (when (or (not own) (nil? (waits-for name)) (nearest-to p (prey) (waits-for name)))
      (case name
        "rockets" (launch-rockets s n)
        "pulse" (do (set! (.-pulse s) #js {:till (+ age (lasting name n more)) :next age :every (worth name "every" n) :darts (worth name "darts" n) :reach (worth name "reach" n)})
                    (bell 98 1.2))
        "neutron" (let [t (nearest-to p (prey) 1e9)]
                    (set! (.-ray s) #js {:till (+ age (lasting name n more)) :a (if t (atan2 (- (.-y t) (.-y p)) (- (.-x t) (.-x p))) 0)
                                         :darts (worth name "darts" n) :reach (worth name "reach" n) :next age})
                    (chord 131 #js [0 7 19] 2.4 0.04))
        "slow" (do (set! slow-pace (min (if (< age slow-till) slow-pace 1) (worth name "pace" n)))
                   (set! slow-till (max slow-till (+ age (lasting name n more))))
                   (circle! p 900 color 1.3 false) (bell 392 1.6) (bell 262 1.9 0.18) (bell 175 2.2 0.4))
        "leap" (leap! s n)
        "stasis" (when-let [t (nearest-to p (prey) (worth name "far" n))]
                   (.push casts #js {:kind "stasis" :x (+ (.-x t) (* 0.25 (.-vx t))) :y (+ (.-y t) (* 0.25 (.-vy t))) :r (worth name "reach" n) :t age :end (+ age (lasting name n more))})
                   (chord 523 #js [12 7 0] 1.8 0.1))
        "mend" (mend-now! s n)
        "shield" (let [till (+ age (lasting name n more))] (put! s shield till, safe till, dazed 0) (chord 330 #js [0 7 12] 1.2 0.05))
        "swarm" (dotimes [i (worth name "count" n)]
                  (.push casts #js {:kind "wisp" :s s :i i :n (worth name "count" n) :x (.-x p) :y (.-y p) :t age :end (+ age (lasting name n more))
                                    :next (+ age 0.3 (* i 0.12)) :pause (worth name "pause" n) :darts (worth name "darts" n) :reach (worth name "reach" n)})
                  (bell (* 659 (js/Math.pow 2 (/ (* i 4) 12))) 0.8 (* i 0.07)))
        nil)
      true)))

;; ---------- the own bar ----------
(defonce ^:private ready #js {})         ; when each may be used again
(defn wait-left "How much of its wait is left, from 1 to 0, and in seconds." [name]
  (let [r (aget ready name)] (if (and r (> (.-at r) age)) [(min 1 (/ (- (.-at r) age) (.-all r))) (- (.-at r) age)] [0 0])))
(defn ready-at [name] (some-> (aget ready name) .-at))
(defn wait-of "Seconds until it can be used again, with the skill that shortens every wait." [t] (* (:wait t) (- 1 (bonus "haste"))))
(defn sooner! "A caught spark shortens every wait." [n]
  (let [k (* n (:spark (first (:toolbar law))))] (doseq [r (js/Object.values ready)] (set! (.-at r) (- (.-at r) k)))))
(defonce abroad (fn [_t _n]))      ; the friend's device has to do it, see aid.cljs
(defn- refuse [why] (bell 165 0.3) (say-line why 2) nil)
(defn use-skill! "What is on this place of the bar. An empty place does nothing here." [slot]
  (when (and (= visible "") (not (resting?)))
    (when-let [[t n] (aget (on-bar) slot)]
      (let [name (:name t) more (bonus "echo") friends (some? (friend-foes))]
        (cond
          (pos? (first (wait-left name))) (bell 165 0.2)
          (and (= name "mend") (not friends) (>= vital 0.995) (nil? (mendable))) (refuse "Nothing to mend")
          (and friends (not (#{"leap"} name)) (false? (abroad t n))) (refuse "Your friend's game is older and does not know skills")
          (not (cast! gunner name n more)) (refuse "Nobody is near enough")
          :else (do (aset ready name #js {:at (+ age (wait-of t)) :all (wait-of t)}) true))))))
(defn use-for "A friend who helps here used one." [s number n]
  (when-let [t (growth/talent-no number)]
    (when (and (pos? (:wait t)) (<= 1 n (:most t))
               (>= age (or (aget (or (.-waits s) (set! (.-waits s) #js {})) number) 0)))
      ;; Nobody waits less than the best of them would.
      (aset (.-waits s) number (+ age (* 0.6 (:wait t))))
      (cast! s (:name t) n 0))))

;; ---------- what goes on by itself ----------
(defn- fly-rocket [q list dt]
  (let [t (nearest-to q list 1e9)]
    (when t
      (let [a (atan2 (- (.-y t) (.-y q)) (- (.-x t) (.-x q))) turn (- a (.-a q)) turn (atan2 (sin turn) (cos turn)) k (* dt (+ 3 (* 7 (- age (.-t q)))))]
        (+! (.-a q) (clamp turn (- k) k))))
    (let [v (min 860 (+ 260 (* 900 (- age (.-t q)))))]
      (put! q vx (* v (cos (.-a q))), vy (* v (sin (.-a q)))))
    (+! (.-x q) (* dt (.-vx q)))
    (+! (.-y q) (* dt (.-vy q)))
    (let [trail (.-trail q)] (.push trail #js {:x (.-x q) :y (.-y q)}) (when (> (.-length trail) 26) (.shift trail)))
    (when (or (> age (.-end q)) (and t (< (distance q t) (+ (.-size t) 8))))
      (.splice casts (.indexOf casts q) 1)
      (circle! q (.-blast q) "#ffb27a" 0.7 false)
      (set! light (max light 0.12))
      (bell 73 0.9) (bell 55 1.1 0.04)
      (all-near! q list (.-blast q) (.-darts q) "rocket"))))
(defn- fly-wisp [q list dt]
  (let [s (.-s q) p (place-of-caster s) a (+ (* age 1.9) (/ (* T (.-i q)) (.-n q))) r (+ 74 (* 9 (sin (+ (* age 2.3) (.-i q))))) k (- 1 (exp (* dt -9)))]
    (+! (.-x q) (* k (- (+ (.-x p) (* r (cos a))) (.-x q))))
    (+! (.-y q) (* k (- (+ (.-y p) (* r (sin a))) (.-y q))))
    (when (>= age (.-next q))
      (set! (.-next q) (+ age 0.12))
      (when-let [t (nearest-to q list (.-reach q))]
        (set! (.-next q) (+ age (.-pause q)))
        (.push casts #js {:kind "bolt" :x (.-x q) :y (.-y q) :dx (- (.-x t) (.-x q)) :dy (- (.-y t) (.-y q)) :t age :end (+ age 0.16)})
        (hit! t (.-darts q) q "wisp")))))
(defn- beat "One ring of the pulse." [s list]
  (when-let [w (.-pulse s)]
    (cond (> age (.-till w)) (set! (.-pulse s) nil)
          (>= age (.-next w))
          (let [p (place-of-caster s)]
            (set! (.-next w) (+ age (.-every w)))
            (circle! p (.-reach w) "#ffb27a" 0.55 false)
            (bell 82 0.35)
            (all-near! p list (.-reach w) (.-darts w) "pulse")))))
(defn- shine "The neutron beam turns to the nearest one and goes through everything on its line." [s list dt]
  (when-let [w (.-ray s)]
    (if (> age (.-till w))
      (set! (.-ray s) nil)
      (let [p (place-of-caster s) t (nearest-to p list (.-reach w)) strikes (>= age (.-next w))]
        (when t
          (let [turn (- (atan2 (- (.-y t) (.-y p)) (- (.-x t) (.-x p))) (.-a w)) turn (atan2 (sin turn) (cos turn)) k (* dt 3.4)] (+! (.-a w) (clamp turn (- k) k))))
        (when strikes
          (set! (.-next w) (+ age 0.1))
          (let [i (cos (.-a w)) j (sin (.-a w))]
            (each [q list]
              (let [x (- (.-x q) (.-x p)) y (- (.-y q) (.-y p)) along (+ (* x i) (* y j))]
                (when (and (< 0 along (+ (.-reach w) (.-size q))) (< (abs (- (* y i) (* x j))) (+ (.-size q) 9)))
                  (hit! q (* 0.1 (.-darts w)) p "neutron"))))))))))
(defn- slow-down [list]
  (when (< age slow-till) (each [t list] (hold! t slow-pace)))
  (each [q casts] (when (= (.-kind q) "stasis") (each [t list] (when (< (distance q t) (+ (.-r q) (* 0.5 (.-size t)))) (hold! t 0))))))

(defn- busy? [s] (or (.-pulse s) (.-ray s)))
(declare refresh! learned-by)
(defn practise "One step of everything that skills set going." [dt]
  (when-not (identical? law learned-by) (refresh!))
  (each-back [q casts i] (when (and (> age (.-end q)) (not= (.-kind q) "rocket")) (.splice casts i 1)))
  (when (or (pos? (.-length casts)) (busy? gunner) (< age slow-till) (pos? (.-size helpers)))
    (let [list (prey)]
      (slow-down list)
      (battle/each-gunner (fn [s] (beat s list) (shine s list dt)))
      (each-back [q casts _] (case (.-kind q) "rocket" (fly-rocket q list dt) "wisp" (fly-wisp q list dt) nil)))))
(defn shielded? "Does nothing touch the own spirit just now?" [] (< age (or (.-shield gunner) 0)))

;; ---------- skills that work by themselves ----------
(defonce ^:private learned-by nil)       ; the rules it was worked out with
(defn- refresh! "Once whenever something was learned, or the rules changed." []
  (sets! learned-by law, battle/keen (+ 1 (bonus "keen")), battle/grasp (+ 1 (bonus "grasp")), battle/lasting (+ 1 (bonus "echo"))))
(set! growth/changed #(refresh!))
(refresh!)
(set! battle/on-spark #(sooner! %))

(defn- burst-open "What breaks throws splinters at whatever is near. Splinters throw none." [q how]
  (let [n (rank "splinters")]
    (when (and (pos? n) (#{"dart" "burst" "rocket" "pulse" "neutron" "wisp"} how))
      (let [reach (worth "splinters" "reach" n) lent (dart-hits (crew-total)) p (away)]
        (circle! #js {:x (+ (.-x p) (.-x q)) :y (+ (.-y p) (.-y q))} reach "#ffb27a" 0.35 false)
        (doseq [other (.slice invaders)]
          (when-not (or (identical? other q) (.-far other) (gentle? other) (>= (- (battle/apart-from q other) (.-size (foe-of (.-kind other)))) reach))
            (hurt other (* lent (worth "splinters" "darts" n)) (.-x q) (.-y q) "splinter")))))))
(set! battle/on-break
      (fn [q how]
        (earn (.-kind q) (.-cap q) (if (< (distance me (away)) (+ (radius) 1400)) "spirit" "familiars"))
        (burst-open q how)))
