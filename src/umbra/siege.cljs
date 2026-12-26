;; SPDX-License-Identifier: MPL-2.0
(ns umbra.siege
  "Waves that the player calls. At home, a button opens the strengths, from one
  that teaches to one that nobody can hold. What is at stake is said before it
  begins and is written into the planet, with the round and the heart. So a closed
  page, a file or a linked device goes on with the same wave: nothing saves the
  planet from a loss, and nothing makes it lose more. Numbers are in rules/siege.clp.

  Every kind strikes in its own way. Burrs march in ranks around the planet, sway
  from side to side and come a step nearer at each turn, faster the fewer they
  are. Now and then one breaks out and dives. Squints keep away, open their eye
  and send a sting. Boulders break into rocks, shellbacks push a plate ahead,
  murks cling to the planet and gnaw at it, a grudge hunts the spirit and not the
  planet, and a thicket sends burrs. Where each one is soft is in battle.cljs.
  Butterflies are kind: one brings a gift to whoever flies to it."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T]]
            [umbra.battle :as battle :refer [trait pace-of slow! gentle? each-gunner apart-from gunner helpers shooter place-gunner volley drip take-spark drop-ember drift-embers foe-of boon-worth dart-hits
                                             flash-at set-off]]
            [umbra.crew :refer [jobs crew-total crew-size astray idle-count]]
            [umbra.cues :refer [learned learn!]]
            [umbra.defence :as defence :refer [butterflies! hurt stand veil-whole ring ground herald]]
            [umbra.growth :refer [bonus]]
            [umbra.home :as nest :refer [save-home save-shards]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot log floor ceil round random each each-back +! -! sets! put!]]
            [umbra.lens :refer [home-view]]
            [umbra.rules :refer [law decide]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [gx gy away radius sun-of distance planet-at free in-zone?]]
            [umbra.state :refer [W H me home stage age shards scale view-scale depth want pan-x pan-y loose map-open rejoin light sparks fetches fighting
                                 wave invaders veil darts embers boons resting?]]))

(def ARENA "Metres from the ground to the edge of the view in a called wave." 690)
(defn might "All about one strength." [level] (some #(when (= (:level %) level) %) (:might law)))
(defn siege-on "The called wave that is written into the planet, or nil." [] (.-siege home))

;; ---------- what it is about ----------
(defn stakes "What this strength would cost and bring now: {:light :crew :prize}, or {:least …} for a planet that keeps too little." [level]
  (let [said (decide [:dare {:level level}] [:keep {:light shards :crew (crew-total)}])]
    (or (first (:at-stake said)) (first (:too-poor said)))))
(defn record-of "How often it was called, held (or the most rounds, if it has no end), and the longest time." [level]
  (or (some-> (.-sieges home) (aget (dec level))) #js [0 0 0]))
(defn- note-record! [level f]
  (when-not (.-sieges home) (set! (.-sieges home) (js/Array.from #js {:length 6} (fn [] #js [0 0 0]))))
  (f (aget (.-sieges home) (dec level))))

;; ---------- the view ----------
(defn arena-view "Opens the view around a planet, whose middle is p, so far that all of the fight is in it." [p r]
  (let [z (/ (min W (- H 190)) 2 (+ r ARENA))]
    (sets! loose false, rejoin false, depth (max 0.05 (log (/ scale z))), map-open false, pan-x (.-x p), pan-y (.-y p))
    (set! want depth)))
(defonce ^:private viewed 0)             ; the depth this file chose, 0 if it did not
(defn- close-view [] (when (and (pos? viewed) (not loose) (< (abs (- depth viewed)) 0.05)) (home-view)) (set! viewed 0))
(defonce ^:private was-near false)
(defn- tend-view "Once when it begins, and again when the spirit comes back from afar." []
  (let [d (distance me (away)) near (< d (+ (radius) 1100))]
    (when (and near (not was-near)) (arena-view (away) (radius)) (set! viewed depth))
    (when (and was-near (> d (+ (radius) 2200))) (close-view))
    (set! was-near (if was-near (< d (+ (radius) 2200)) near))))

;; ---------- a round begins ----------
(defonce ^:private counter 0)
(defn- foe "One invader. Its number is small, so that it fits into a packet." [kind hits a d more]
  (set! counter (js-mod (inc counter) 65536))
  (let [q (js/Object.assign #js {:kind kind :a a :d d :x 0 :y 0 :vx 0 :vy 0 :hp hits :cap hits :i counter :state 0
                                 :t (* (random) T) :spin (- (random) 0.5) :sway 0 :speed (.-speed (foe-of kind))
                                 :slow 0 :hit -9 :loot 0 :next 0 :called true :far true}
                            more)]
    (when (= kind "thicket") (let [h (/ hits 3)] (set! (.-knots q) #js [h h h])))
    (when-not (= kind "butterfly") (put! q x (* d (cos a)), y (* d (sin a))))
    q))

(defn- ranks "Burrs in ranks of six. More than a dozen come from two sides, more than two dozen from three." [size hits from start]
  (let [groups (cond (<= size 12) 1 (<= size 24) 2 :else 3)]
    (dotimes [g groups]
      (let [n (+ (floor (/ size groups)) (if (< g (js-mod size groups)) 1 0))
            cols (min 6 (max 3 (ceil (/ n (if (> n 12) 3 2)))))
            f #js {:a (+ from (/ (* T g) groups)) :o 0 :s (if (even? g) 1 -1) :d (+ start (* g 60)) :to (+ (radius) 560) :all n :left n}]
        (.push (.-flights wave) f)
        (dotimes [i n]
          (.push invaders (foe "burr" hits (.-a f) (.-d f)
                               #js {:f f :row (floor (/ i cols)) :col (- (js-mod i cols) (/ (dec cols) 2))})))))))

(defn- begin-round "Everybody of this round is on the way at once." [k warning]
  (let [S (siege-on) level (.-l S) from (+ (.-from wave) (* (dec k) 1.9)) r (radius)
        bands (:band (decide [:next-round {:level level :number k}]))
        side #(+ from (* (- (random) 0.5) (if (> k 1) T 2.4)))]
    (put! S k k)
    (put! wave round k, at (+ age warning), next (+ age warning (:every (might level))), gap 0
          flights (.filter (.-flights wave) #(pos? (.-left %))))
    (when (< (.-length invaders) 100)    ; a crowd that stands on the ground already is enough
      (doseq [{:keys [kind size hits]} bands]
        (+! (.-came wave) (if (= kind "butterfly") 0 size))
        (case kind
          "burr" (ranks size hits from (+ r 620 (* 240 warning)))
          ("rock" "boulder" "shell" "murk") (let [v (.-speed (foe-of kind))]
                               (dotimes [i size]
                                 (.push invaders (foe kind hits (side) (+ r ARENA (* v (+ warning (* i (case kind "rock" 2.1 "murk" 3.7 5.5))))) nil))))
          "grudge" (dotimes [i size] (.push invaders (foe kind hits (side) (+ r ARENA (* 165 (+ warning 3 (* i 7)))) nil)))
          "squint" (dotimes [i size]
                     (.push invaders (foe kind hits (+ from 0.6 (/ (* T i) size)) (+ r 800 (* 240 warning) (* i 90))
                                          #js {:to (+ r 380 (* 40 (js-mod i 3))) :s (if (even? i) 1 -1) :next (+ age warning 5 (* i 0.8))})))
          "thicket" (.push invaders (foe kind hits from (+ r 900 (* 120 warning)) #js {:to (+ r 500) :s 1 :next (+ age warning 9)}))
          "butterfly" (let [a (* (random) T)]
                        (.push invaders (foe kind 1 a (+ r 230 (* 200 (random))) #js {:u (- (- 760) (* (.-speed (foe-of kind)) (+ warning 5 (* 6 (random)))))})))
          nil)))
    (set! veil (veil-whole))             ; the weavers mend it between two rounds
    (save-home)))

(defn- name-of-round [k] (let [n (:rounds (might (.-call wave)))] (if (pos? n) (str "round " k " of " n) (str "round " k))))
(defn- open-war "The wave that is written into the planet begins, or goes on." [warning]
  (let [S (siege-on) level (.-l S) n (.-n home) s (sun-of n)]
    (sets! invaders #js [], darts #js [], embers #js [], fetches #js [], was-near false, viewed 0)
    (put! boons fan 0, hush 0)
    (put! gunner charge 0, dazed 0, ready 0)
    (set! wave #js {:call level :name (:name (might level)) :n 0 :born age :came 0 :broken 0 :through 0 :lost 0 :won 0 :round (.-k S)
                    :whole (veil-whole) :shown true :deep 0 :flights #js [] :dive (+ age warning 6) :from (atan2 (- (.-y s) (gy n)) (- (.-x s) (gx n)))
                    :heart (.-h S) :full (.-f S) :fall 0})
    (begin-round (.-k S) warning)
    (bell 147 0.9) (bell 196 0.9 0.2) (bell 147 0.9 0.4) (bell 294 1.4 0.6)))

(defn call-wave "The player wants it. False if it cannot begin now." [level]
  (let [{:keys [light crew prize]} (stakes level)]
    (when (and light (in-zone?) (nil? wave) (nil? (siege-on)) (not (resting?)))
      (let [hits (+ (bonus "roots" "heart") (:hits (first (:heart-of (decide [:planting {:level level}] [:stand {:job "gardener" :power (stand "gardener")}])))))]
        (set! (.-siege home) #js {:l level :k 1 :h hits :f hits :b (floor (/ (js/Date.now) 1000)) :t 0 :g light :c crew :p prize})
        (note-record! level #(aset % 0 (inc (aget % 0))))
        (open-war 7)
        (say-line (if (.has learned "shoot") (str (.-name wave) " · " (name-of-round 1)) "Hold a finger down: your spirit follows and shoots") 5)
        true))))

;; ---------- the end ----------
(defn- clock-of [t] (str (floor (/ t 60)) ":" (.padStart (str (floor (js-mod t 60))) 2 "0")))
(defn- over [text]
  (close-view)
  (set! (.-siege home) nil)
  (sets! defence/quiet-from age, defence/wave-told #js [text (+ age 9)], wave nil, invaders #js [], veil 0, darts #js [], was-near false)
  (save-shards)
  (save-home)
  (say-line text 7))
(defn- hold-out "The last round is beaten." []
  (let [S (siege-on) name (.-name wave)]
    (defence/farewell true)
    (butterflies!)
    (+! shards (.-p S))
    (note-record! (.-l S) #(do (aset % 1 (inc (aget % 1))) (aset % 2 (max (aget % 2) (round (.-t S))))))
    (learn! "shoot")
    (over (str name " held · +" (.-p S) " light"))
    (chord 262 #js [0 4 7 12 16 19] 1.8 0.1)))

(defn- scatter-crew "So many familiars fly off. Those without a job go first, then some of the biggest teams." [n]
  (let [n (min n (- (crew-total) 2))]
    (when (pos? n)
      (set! (.-strays home) (+ (astray) n))
      (while (> (reduce + (map crew-size jobs)) (crew-total))
        (let [job (apply max-key crew-size jobs)] (aset (.-crew home) job (dec (crew-size job)))))
      n)))
(defn- break-down "The heart is gone, and with it what was at stake. Neither more nor less." []
  (let [S (siege-on) level (.-l S) endless (zero? (:rounds (might level))) p (away)
        gone (min shards (.-g S)) name (.-name wave) k (.-k S)
        out (or (scatter-crew (.-c S)) 0)]
    (defence/farewell false)
    (-! shards gone)
    (note-record! level #(do (when endless (aset % 1 (max (aget % 1) (dec k)))) (aset % 2 (max (aget % 2) (round (.-t S))))))
    (learn! "shoot")
    (over (str name (if endless (str " · you held " (dec k) (if (= k 2) " round" " rounds") ", " (clock-of (.-t S))) " broke the heart")
               (when (pos? gone) (str " · " gone " light lost"))
               (when (pos? out) (str " · " out " familiars scattered"))))
    (dotimes [i 4] (flash-at p #js {:x 0 :y 0} (* 260 (inc i)) (if (odd? i) "#ff8058" "#80ffd5")))
    (dotimes [i 40]
      (let [a (* i 2.4)] (.push sparks #js {:n (.-n home) :x (+ (.-x (planet-at (.-n home))) (* (radius) (cos a))) :y (+ (.-y (planet-at (.-n home))) (* (radius) (sin a)))
                                            :vx (* (+ 160 (* i 7)) (cos a)) :vy (* (+ 160 (* i 7)) (sin a)) :start age :f i})))
    (set! light 1)
    (dotimes [i 6] (bell (/ 330 (js/Math.pow 2 (/ i 3))) 1.4 (* i 0.13)))))

;; ---------- one is hit ----------
(defn- boon! [kind]
  (case kind
    "fan" (set! (.-fan boons) (+ (max age (.-fan boons)) (* battle/lasting (boon-worth "fan"))))
    "hush" (set! (.-hush boons) (+ age (* battle/lasting (boon-worth "hush"))))
    "mend" (let [S (siege-on) h (min (.-f S) (+ (.-h S) (boon-worth "mend")))] (put! S h h) (set! (.-heart wave) h) (save-home))
    nil)
  (chord 659 #js [0 4 9 12] 0.9 0.05)
  (say-line (case kind "fan" "Three darts at once" "hush" "They all slow down" "mend" "The heart mends" "") 2))
(defn- caught [kind]
  (if (= kind "spark")
    (do (take-spark 1) (bell ([988 1175 1319 1480 1760] (js-mod (floor (.-charge gunner)) 5)) 0.12))
    (boon! kind)))

(defn- fray "A hit on a thicket. A knot that breaks makes it stand still for a moment, and with the last one all of it falls apart." [q n x y]
  (when (.-weakly q)
    (let [k (battle/knot-from q x y) h (- (aget (.-knots q) k) n)]
      (aset (.-knots q) k h)
      (when (<= h 0)
        (-! (.-hp q) h)                  ; what one knot did not need, the others still have
        (if (.some (.-knots q) pos?)
          (do (slow! q 0 (trait "stagger"))
              (drop-ember #js {:x (+ (.-x q) (* 70 (cos (battle/knot-of q k)))) :y (+ (.-y q) (* 70 (sin (battle/knot-of q k))))} "spark" 5)
              (ring q 170 "#ffd27a") (bell 131 1.1) (bell 523 0.8 0.08))
          (set! (.-hp q) 0))))))
(defn- blast "A grudge ends with a blast that strikes all the others around it." [q]
  (let [far (trait "blast")]
    (ring q far "#ff7fa8")
    (bell 73 1.2)
    (each [o (.slice invaders)]
      (when (and (not (.-far o)) (< (apart-from q o) (+ far (* 0.5 (.-size (foe-of (.-kind o))))))) (hurt o (.-cap q) (.-x q) (.-y q) "blast")))))
(defn wound "So many hits on one of a called wave, with its weak spot counted in. The last one
  breaks it. Everybody comes here through hurt in defence.cljs." [q n x y how]
  (-! (.-hp q) n)
  (when (.-knots q) (fray q n x y))
  (when (< (.-hp q) 0.01)
    (let [kind (.-kind q) big (#{"boulder" "thicket"} kind)]
      (.splice invaders (.indexOf invaders q) 1)
      (when (and (.-f q) (= (.-state q) 0)) (-! (.-left (.-f q)) 1))
      (when-not (= kind "sting")
        (+! (.-broken wave) 1)
        (drop-ember q "spark" (.-sparks (foe-of kind)))
        (case kind
          "boulder" (when-not (.-weakly q) (doseq [s [-1 1]] (.push invaders (foe "rock" (max 1 (round (/ (.-cap q) 3))) (+ (.-a q) (* s (/ 46 (max 60 (.-d q))))) (.-d q) nil)) (+! (.-came wave) 1)))
          "grudge" (blast q)
          nil)
        (ring q (if big 260 80) (case kind "burr" "#b9d98a" "squint" "#ff7fa8" "thicket" "#ffd27a" "shell" "#9fc4e8" "murk" "#bfafff" "#ff9658"))
        (bell (if big 98 (+ 220 (* 60 (js-mod (.-broken wave) 5)))) (if big 1.4 0.3))
        (battle/on-break q how)))))

(defn- lands "The veil takes it, or the heart." [q]
  (let [said (decide [:ram {:kind (.-kind q) :veil veil :heart (.-heart wave)}])]
    ;; A murk does not break on the ground. It clings to it and bites again.
    (if (= (.-kind q) "murk")
      (set! (.-next q) (+ age (trait "gnaw")))
      (.splice invaders (.indexOf invaders q) 1))
    (when (and (.-f q) (= (.-state q) 0)) (-! (.-left (.-f q)) 1))
    (if-let [[held] (:veil-holds said)]
      (do (set! veil (round (:left held))) (ring q 80 "#ff9bc1") (bell 988 0.5) (bell 1319 0.6 0.06))
      (let [h (round (:left (first (:heart-beats said)) 0))]
        (when-not (.-bit q) (+! (.-through wave) 1))
        (set! (.-bit q) true)
        (put! wave heart h, fall age)
        (ring q 190 "#ff5a4a")
        (set! light (max light 0.4))
        (bell 82 1.2) (bell 62 1.4 0.05)
        (if (pos? h)
          (do (put! (siege-on) h h) (save-home)) ; now, so that no reload brings it back
          (break-down))))))

;; ---------- how each of them moves ----------
(defn- march "The ranks sway from side to side and come nearer at every turn. The fewer, the faster." [f v lamps slow dt]
  (let [dt (if (and (pos? slow) (< (- (.-d f) (radius)) lamps)) (* dt (- 1 slow)) dt)]
    (cond
      (> (.-d f) (+ (.-to f) 90)) (-! (.-d f) (* 240 dt))
      (> (.-d f) (.-to f)) (-! (.-d f) (* 95 dt))
      :else (do (+! (.-o f) (* dt (.-s f) (/ (* v (+ 1 (* 1.7 (- 1 (/ (.-left f) (.-all f)))))) (max 120 (.-d f)))))
                (when (> (* (.-s f) (.-o f)) 0.5) (put! f s (- (.-s f)), to (- (.-d f) 66)))))))

(defn- gift! "A butterfly gives what helps most to whoever comes to it, and flies off." [q]
  (let [hurt (< (.-heart wave) (.-full wave)) roll (random)]
    (set! (.-state q) 1)
    (set! (.-gave q) age)
    (boon! (cond (and hurt (< roll 0.45)) "mend" (< roll 0.75) "fan" :else "hush"))
    (ring q 90 "#ffe9b0")))
(defn- flit "A butterfly crosses the field on a wavy line." [q dt]
  (let [v (.-speed q) u (+ (.-u q) (* v dt (if (= (.-state q) 1) 3.2 1))) a (.-a q) w (* 42 (sin (+ (.-t q) (* 0.011 u))))]
    (put! q u u, x (- (* (+ (.-d q) w) (cos a)) (* u (sin a))), y (+ (* (+ (.-d q) w) (sin a)) (* u (cos a))))
    (when (and (zero? (.-state q)) (not (.-far q)))
      (each-gunner #(when (and (zero? (.-state q)) (< (apart-from % q) (.-size (foe-of "butterfly")))) (gift! q))))))

(defn- lit? [q lit] (let [near (trait "light") found (volatile! lit)] (each-gunner #(when (< (apart-from % q) near) (vreset! found true))) @found))
(defn- hunt "A grudge turns to the nearest spirit, not very quickly. When its time is over, or nobody is there, it falls on the planet." [q dt]
  (let [near (volatile! nil) best (volatile! 1500) x (.-x q) y (.-y q)]
    (when-not (.-since q) (when-not (.-far q) (set! (.-since q) age)))
    (when (< age (+ (or (.-since q) age) (trait "fuse")))
      (each-gunner #(let [d (apart-from % q)] (when (< d @best) (vreset! best d) (vreset! near %)))))
    (let [s @near want (if s (atan2 (- (.-y s) y) (- (.-x s) x)) (atan2 (- y) (- x)))
          course (if (some? (.-course q)) (.-course q) want)
          off (atan2 (sin (- want course)) (cos (- want course)))
          ;; The nearer, the sharper. Otherwise it would circle around its goal for ever.
          most (* dt (max 1.7 (/ 420 (max 1 (if s @best (hypot x y))))))
          course (+ course (max (- most) (min most off)))
          x (+ x (* dt (.-speed q) (cos course))) y (+ y (* dt (.-speed q) (sin course)))]
      (put! q course course, x x, y y, d (hypot x y), a (atan2 y x)))))

(defn- step-foe "Real seconds go in. A hush, the lamps and whatever holds this one make them shorter for it." [q real slow lamps]
  (let [ox (.-x q) oy (.-y q) lit (and (pos? slow) (< (- (hypot ox oy) (radius)) lamps))
        full (if (< age (.-hush boons)) (* real 0.35) real) dt full dt (if lit (* dt (- 1 slow)) dt) dt (* dt (pace-of q)) v (.-speed q) circle #(+! (.-a q) (* dt (.-s q) (/ v (.-d q))))]
    (set! (.-slow q) (if lit 1 0))
    (case (.-kind q)
      "butterfly" (flit q real)
      "grudge" (hunt q dt)
      "murk" (let [low (<= (ground q) 6)]
               (set! (.-state q) (+ (if low 2 0) (if (lit? q lit) 1 0)))
               (if low
                 (when (pos? (.-next q)) (+! (.-next q) (- real dt))) ; who is held does not bite
                 (do (-! (.-d q) (* dt v)) (+! (.-a q) (* dt 0.35 (sin (+ (.-t q) (* age 1.3))))))))
      "burr" (if-let [f (when (= (.-state q) 0) (.-f q))]
               (let [d (+ (.-d f) (* 60 (.-row q)))
                     a (+ (.-a f) (.-o f) (* (.-col q) (min 0.32 (/ 74 (max 1 (.-d f))))) (* 0.012 (sin (+ (.-t q) (* age 2)))))
                     held (< (pace-of q) 1)]
                 ;; One that something holds falls behind its rank, and catches up afterwards.
                 (when held (set! (.-late q) true))
                 (if (.-late q)
                   (let [k (min 1 (* 4 dt))]
                     (when (and (not held) (< (abs (- d (.-d q))) 5)) (set! (.-late q) false))
                     (put! q d (+ (.-d q) (* k (- d (.-d q)))), a (+ (.-a q) (* k (- a (.-a q))))))
                   (put! q d d, a a)))
               (do (-! (.-d q) (* dt v 2.1)) (+! (.-a q) (* dt 0.5 (sin (+ (.-t q) (* age 3.1)))))))
      "squint" (if (> (.-d q) (.-to q))
                 (-! (.-d q) (* 240 dt))
                 (do (circle)
                     (-! (.-to q) (* 6 dt))
                     ;; next is when the sting goes. The eye is open for a while before it.
                     (+! (.-next q) (- real dt))
                     (let [open (> age (- (.-next q) (trait "open")))]
                       (when (and open (zero? (.-state q))) (bell 1245 0.12))
                       (set! (.-state q) (if open 1 0)))
                     (when (and (> age (.-next q)) (pos? dt))
                       (put! q state 0, next (+ age (trait "closed") (trait "open") (random)))
                       (.push invaders (foe "sting" 1 (.-a q) (- (.-d q) 20) nil)))))
      "thicket" (if (> (.-d q) (.-to q))
                (-! (.-d q) (* 120 dt))
                (do (circle)
                    (+! (.-next q) (- real dt))
                    (-! (.-to q) (* 7 dt))
                    (when (and (pos? dt) (> age (.-next q)))
                      (set! (.-next q) (+ age (trait "brood")))
                      (+! (.-came wave) 1)
                      (.push invaders (foe "burr" (max 1 (round (/ (.-cap q) 45))) (.-a q) (- (.-d q) 40) #js {:state 3})))))
      (-! (.-d q) (* dt v)))
    (when-not (#{"butterfly" "grudge"} (.-kind q)) (put! q x (* (.-d q) (cos (.-a q))), y (* (.-d q) (sin (.-a q)))))
    (set! (.-far q) (> (hypot (.-x q) (.-y q)) (+ (radius) (:edge (first (:arena law))))))
    (when (pos? real) (put! q vx (/ (- (.-x q) ox) real), vy (/ (- (.-y q) oy) real)))))

(defn- break-out "One of the ranks dives." []
  (let [able (.filter invaders #(and (= (.-kind %) "burr") (= (.-state %) 0) (<= (.-d (.-f %)) (+ (.-to (.-f %)) 5))))]
    (when-let [q (aget able (floor (* (random) (.-length able))))]
      (set! (.-state q) 3)
      (-! (.-left (.-f q)) 1)
      (bell 1480 0.2) (bell 1245 0.3 0.1))))

(defonce ^:private in-hand 0)
(defn- couriers "They fetch sparks from anywhere around the planet." [dt]
  (set! in-hand (min 2 (+ in-hand (* dt (stand "courier")))))
  (when (>= in-hand 1)
    (when-let [e (.find embers #(= (.-kind %) "spark"))]
      (-! in-hand 1)
      (.splice embers (.indexOf embers e) 1)
      (.push fetches #js {:x (.-x e) :y (.-y e) :t age})
      (take-spark 1)))
  (each-back [f fetches i] (when (> (- age (.-t f)) 0.3) (.splice fetches i 1))))

;; ---------- one step ----------
(defonce friend-step (fn [_dt]))         ; one step at a friend's planet
(defonce tend-friends (fn [_dt]))        ; where the friends are who help here
(defonce friend-arena (fn []))           ; the same at a friend's planet, see aid.cljs
(defn arena "Where the spirit fights just now, as the middle of a planet and its radius, or nil." []
  (cond
    (resting?) nil
    (and wave (.-call wave) (< (distance me (away)) (+ (radius) 2200))) (doto (away) (aset "r" (radius)))
    :else (friend-arena)))
(defn can-call? "Is this a time to call one?" [] (and (nil? wave) (nil? (siege-on)) (not (resting?))))
(defonce wants-burst false)              ; the button was pressed
(defn- turn-round "The next round, or the end." []
  (let [S (siege-on) k (.-k S) n (:rounds (might (.-l S))) last (and (pos? n) (>= k n))
        empty (not (.some invaders #(not (#{"butterfly" "sting"} (.-kind %)))))]
    (cond
      (and empty last) (hold-out)
      (and empty (zero? (.-gap wave))) (set! (.-gap wave) (+ age 2.5))
      (and (not last) (or (> age (.-next wave)) (and empty (> age (.-gap wave)))))
      (do (begin-round (inc k) (if empty 4 2))
          (say-line (str (.-name wave) " · " (name-of-round (inc k))) 2.4)
          (bell 196 0.8) (bell 262 1 0.15)))))

(defn besiege "One step of a called wave. One that is written into the planet goes on wherever it was left." [dt]
  (set! fighting (some? (arena)))
  (friend-step dt)
  (when (and (nil? wave) (siege-on))
    (open-war 9)
    (say-line (str "The wave you called goes on · " (name-of-round (.-k (siege-on)))) 5))
  (when (and wave (.-call wave))
    (tend-view)
    (let [slow (stand "lamplighter") lamps (:lamps (first (:siege law))) r (radius)
          pace (* dt (if (< age (.-hush boons)) 0.35 1)) v (.-speed (foe-of "burr"))]
      (+! (.-t (siege-on)) dt)
      (place-gunner (away))
      (set! battle/lent (dart-hits (crew-total)))
      (each [f (.-flights wave)]
        ;; A rank is as fast as those who march in it.
        (let [n (volatile! 0) all (volatile! 0)]
          (each [q invaders] (when (and (identical? (.-f q) f) (zero? (.-state q))) (vswap! n inc) (vswap! all + (pace-of q))))
          (march f v lamps slow (if (pos? @n) (* pace (/ @all @n)) pace))))
      (when (> age (.-dive wave))
        (set! (.-dive wave) (+ age (* (:dive (might (.-call wave))) (+ 0.7 (* 0.6 (random))))))
        (break-out))
      (each-back [q invaders _] (step-foe q dt slow lamps))
      (each-back [q invaders i] (when (and (gentle? q) (> (.-u q) 1500)) (.splice invaders i 1)))
      (tend-friends dt)
      (volley invaders hurt dt)
      (when wants-burst (set-off (away) gunner invaders hurt))
      (set! wants-burst false)
      (battle/introduce invaders #(not (.-far %)))
      (drip dt)
      (drift-embers caught dt)
      (couriers dt)
      ;; Whatever is on the ground now. The last one may end it all.
      (each [q (.filter invaders #(and (not (gentle? %)) (<= (ground %) (cond (= (.-kind %) "murk") (if (> age (.-next %)) 6 -1e9) (pos? veil) 22 :else 0))))]
        (when wave (lands q)))
      (when wave (turn-round)))))

(defn- line-now [] (when (and wave (.-call wave))
                     (let [wait (- (.-at wave) age) left (.reduce invaders (fn [n q] (if (#{"sting" "butterfly"} (.-kind q)) n (inc n))) 0)]
                       (str (.-name wave) " · " (name-of-round (.-round wave)) " · " (if (> wait 1) (str "in " (round wait) " s") (str left " left"))))))
(defonce friend-line (fn []))
(sets! defence/called-step #(besiege %)
       defence/called-hit #(wound %1 %2 %3 %4 %5)
       defence/call-line #(or (line-now) (friend-line)))

;; ---------- familiars come back ----------
(defn- way-back "Light that comes home shows some of the scattered ones the way." [load]
  (when-let [[f] (:find-home (decide [:load-home {:light load :astray (astray)}]))]
    (let [n (min (astray) (round (:crew f)))]
      (-! (.-strays home) n)
      (save-home)
      (js/setTimeout #(do (say-line (str (if (= n 1) "A familiar" (str n " familiars")) " found the way home" (when (pos? (astray)) (str " · " (astray) " still out there"))) 4)
                          (chord 392 #js [0 7 12] 1.2 0.07)) 3400))))
(set! nest/arrived #(do (when (pos? (astray)) (way-back %)) (herald %)))
