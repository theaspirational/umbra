;; SPDX-License-Identifier: MPL-2.0
(ns umbra.space
  "The map. Squares lie on one endless grid around the first sun. Each sun owns
  the disc of squares around it: poor and calm at the edge, rich and risky toward
  the middle. The first one has the numbers 1 to 361, row by row on a wrapped
  grid with 1 at its sun. The next one goes on from 362, and so forth. Squares of
  the dark between them have numbers from a million up. The view of all that is
  at the end."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T clamp rng check-sum encode-text]]
            [umbra.crew :refer [skill skill-fact]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot sqrt floor round exp log log2 each]]
            [umbra.rules :refer [rim sun-r suns dark-law people-law ring-start size-law remembered decide exact]]
            [umbra.state :refer [W H me stage world-offset home shards cargo rare vital cx cy cent-x cent-y view-scale guest
                                 scale depth loose port portrait others pilots]]))

(def span 4200)                          ; metres along a square
(def cols 19)
(def rows 19)
(def per-sun (* cols rows))
(def DARK 1e6)                           ; numbers from here on are squares between the suns

(defn distance [a b] (hypot (- (.-x a) (.-x b)) (- (.-y a) (.-y b))))

(defn- wrap [v n] (let [half (floor (/ n 2))] (- (mod (+ v half) n) half)))
(defn tile "The number of the square at these steps from the first sun, on its own grid." [x y]
  (+ 1 (mod x cols) (* cols (mod y rows))))
(defn in-dark? "Is it a square between the suns?" [n] (>= n DARK))
(defn- owner "The sun a numbered square belongs to, or nothing." [n] (aget suns (floor (/ (dec n) per-sun))))
(defn gx "Steps east of the first sun." [n]
  (cond (<= n per-sun) (wrap (js-mod (dec n) cols) cols)
        (in-dark? n) (- (js-mod (- n DARK) 1000) 500)
        :else (+ (wrap (js-mod (js-mod (dec n) per-sun) cols) cols) (or (some-> (owner n) .-x) 0))))
(defn gy "Steps south of it." [n]
  (cond (<= n per-sun) (wrap (floor (/ (dec n) cols)) rows)
        (in-dark? n) (- (floor (/ (- n DARK) 1000)) 500)
        :else (+ (wrap (floor (/ (js-mod (dec n) per-sun) cols)) rows) (or (some-> (owner n) .-y) 0))))
(defn square-at "The number of the square at these steps from the first sun, wherever that is." [x y]
  (loop [i 0]
    (if (< i (alength suns))
      (let [s (aget suns i) u (- x (.-x s)) v (- y (.-y s))]
        (if (<= (hypot u v) (.-reach s))
          (+ (* i per-sun) (tile u v))
          (recur (inc i))))
      (+ DARK (+ x 500) (* 1000 (+ y 500))))))
(defn adjacent [x y] (square-at (+ (gx stage) x) (+ (gy stage) y)))
(defn inside "Is it a square of a sun?" [n]
  (and (not (in-dark? n))
       (if-let [s (owner n)] (<= (hypot (- (gx n) (.-x s)) (- (gy n) (.-y s))) (.-reach s)) false)))

(defn sun-near "The sun whose edge is nearest to a place, given in steps from the first sun." [x y]
  (loop [i 1 best (aget suns 0) gap (- (hypot x y) (.-reach best))]
    (if (< i (alength suns))
      (let [s (aget suns i) d (- (hypot (- x (.-x s)) (- y (.-y s))) (.-reach s))]
        (if (< d gap) (recur (inc i) s d) (recur (inc i) best gap)))
      best)))
(defn sun-of "The sun of a square, or the nearest one." [n]
  (if (in-dark? n) (sun-near (gx n) (gy n)) (or (owner n) (aget suns 0))))
(defn centre? "Is it a sun itself?" [n] (and (not (in-dark? n)) (= 1 (js-mod n per-sun))))

;; Coordinates around the first sun, in metres.
(defn g-x [] (+ (* (gx stage) span) (.-x me)))
(defn g-y [] (+ (* (gy stage) span) (.-y me)))

(defn sun-here "The sun nearest to a spot seen from this square, or to the spirit."
  ([] (sun-here (.-x me) (.-y me)))
  ([x y] (sun-near (+ (gx stage) (/ x span)) (+ (gy stage) (/ y span)))))
(defn from-sun "How far a spot is from this sun: 0 its centre, 1 its edge." [s x y]
  (/ (hypot (- (+ (gx stage) (/ x span)) (.-x s)) (- (+ (gy stage) (/ y span)) (.-y s))) (.-reach s)))
(defn out-of "Metres from the edge of this sun out into the dark. A narrow strip along
  the edge still belongs to the sun and counts as 0: homes may stand in it." [s x y]
  (let [out (* (- (from-sun s x y) 1) (.-reach s) span)] (if (> out (:from dark-law)) out 0)))
(defn deep-at "0 at the edge, 1 in the sun." [x y] (clamp (- 1 (from-sun (sun-here x y) x y)) 0 1))
(defn deep-of [n]
  (let [s (sun-of n)] (clamp (- 1 (/ (hypot (- (gx n) (.-x s)) (- (gy n) (.-y s))) (.-reach s))) 0 1)))
(defn ring-of [d]
  (loop [i (dec (count ring-start))]
    (if (or (< i 1) (<= (nth ring-start i) d)) (max 0 i) (recur (dec i)))))

;; ---------- colours and names ----------
(def lights ["#ffda86" "#77ffe1" "#ff9bc1" "#acff8a" "#bfafff"])

(defn- colour-in "Colours the grid of a sun. Even across the two wrap seams, two squares sharing
  an edge always have distinct life. The first sun begins with five given ones." [k]
  (let [zones (.fill (js/Int8Array. (inc per-sun)) -1)
        rand (rng (+ 873690 world-offset (* k 7919)))
        zone #(aget zones %)]
    (when (zero? k)
      (doseq [[i n] (map-indexed vector [1 (tile 1 0) (tile 0 1) (tile 0 -1) (tile -1 0)])]
        (aset zones n i)))
    (doseq [n (range 1 (inc per-sun)) :when (neg? (zone n))]
      (let [x (gx n) y (gy n)
            taken (set (map zone [(tile (dec x) y) (tile (inc x) y) (tile x (dec y)) (tile x (inc y))]))]
        (aset zones n (loop [k (floor (* (rand) 5))]
                        (if (taken k) (recur (mod (inc k) 5)) k)))))
    zones))
(def ^:private zones #js [])
(defn zone "Which of the five kinds of life a square has. 0 is asteroids." [n]
  (if (in-dark? n)
    0
    (let [k (floor (/ (dec n) per-sun))]
      (aget (or (aget zones k) (aset zones k (colour-in k))) (+ 1 (js-mod (dec n) per-sun))))))

(def biomes ["Cinder Belt" "Glass Reef" "Rose Veil" "Seed Vault" "Violet Drift"])
(def first-names #{1 2 (tile -1 0) (tile 0 1) (tile 0 -1)})
;; A permutation of 22 × 22 × 22 syllables keeps names short and unambiguous.
(def ^:private roots (.split "Ae Al Be Cai Ce Da El Fi Ga Ha Io Ji Ka La Mi Ne Or Pa Ri Sa Tu Va" " "))
(def ^:private mid (.split "ba ce da el fi ga hi is jo ko lu mi na or pi qu ra si ta um vi ya" " "))
(def ^:private tail (.split "lia ren ras nei ora ona mir ith eth lon ala oni ari eno ena elo ion rin era ais ana eri" " "))
(defn title-of [n]
  (cond
    (in-dark? n) "The dark"
    (centre? n) (.-name (sun-of n))
    (first-names n) (biomes (zone n))
    :else (let [i (js-mod (+ (* n 3571) world-offset) 10648)]
            (str (aget roots (js-mod i 22))
                 (aget mid (js-mod (floor (/ i 22)) 22))
                 (aget tail (floor (/ i 484)))))))
(defn axis [n] (str (gx n) ", " (gy n)))

(defn waygate "Where the gate of a square is." [n]
  (if (or (in-dark? n) (centre? n))
    #js {:x 0 :y 1e6}                    ; a sun has no gate, and the dark has none
    (let [a (* n 2.39996) r (+ 665 (* (js-mod n 8) 95))]
      #js {:x (round (* (cos a) r)) :y (round (* (sin a) r))})))
(defn at-gate [] (< (distance me (waygate stage)) 94))
(defn course-end [n] #js {:x (* (- (gx n) (gx stage)) span) :y (* (- (gy n) (gy stage)) span)})

;; ---------- the planet ----------
(defn wealth [] (+ shards (.-spent home)))
(defn- old-place "Until 4.5 a square had one place for a planet." [n]
  (let [p (waygate n) k (+ 2 (* (js-mod n 3) 0.6))]
    #js {:x (round (- (* (.-x p) (cos k)) (* (.-y p) (sin k))))
         :y (round (+ (* (.-x p) (sin k)) (* (.-y p) (cos k))))}))
;; Planets go around the sun on orbits, each a tenth wider than the one inside it, as the
;; orbits of real suns keep a fixed ratio. A place is moved to the nearest orbit in its own
;; square. Only whole metres and square roots are used, so every device finds the same spot,
;; and a spot on an orbit stays where it is: a planet may be moved twice without harm.
(def orbits "Metres from the first sun, from the outside in." (vec (take 20 (iterate #(round (/ % 1.1)) 35400))))
(def ^:private shore 1700)               ; the middle of a planet keeps so far from the middle of its square
(def ^:private clear 560)                ; and so far from the gate
(defn- length [x y] (sqrt (+ (* x x) (* y y))))
(defn orbit-of "The nearest orbit to a spot given in metres from the first sun." [x y]
  (let [d (length x y)] (reduce #(if (< (abs (- d %2)) (abs (- d %1))) %2 %1) orbits)))
(defn- free-spot? [n x y]
  (let [gate (waygate n)] (and (<= (abs x) shore) (<= (abs y) shore) (>= (length (- x (.-x gate)) (- y (.-y gate))) clear))))
(defonce ^:private seats-in (js/Map.))
(defn seats "Every fortieth metre of the orbits through a square, where a planet can stand." [n]
  (or (.get seats-in n)
      (let [u (* (gx n) span) v (* (gy n) span) d (length u v) list #js []
            add (fn [x y] (when (free-spot? n x y) (.push list #js {:x x :y y})))]
        (doseq [o orbits :when (< (abs (- o d)) (* 1.5 shore)) t (range (- shore) (inc shore) 40)]
          (let [i (- (* o o) (* (+ u t) (+ u t))) j (- (* o o) (* (+ v t) (+ v t)))]
            (doseq [s [-1 1]]
              (when (pos? i) (add t (- (round (* s (sqrt i))) v)))
              (when (pos? j) (add (- (round (* s (sqrt j))) u) t)))))
        (.set seats-in n list)
        list)))
(defn on-orbit "The spot on an orbit that is nearest to this one, in the same square." [n p]
  (let [x (.-x p) y (.-y p) u (* (gx n) span) v (* (gy n) span) d (length (+ u x) (+ v y)) o (orbit-of (+ u x) (+ v y))]
    (if (and (<= (abs (- d o)) 1) (free-spot? n x y))
      p
      (let [k (/ o (max 1 d)) a (- (round (* (+ u x) k)) u) b (- (round (* (+ v y) k)) v)]
        (if (free-spot? n a b)
          #js {:x a :y b}
          (let [best (volatile! p) gap (volatile! js/Infinity)]
            (each [q (seats n)]
              (let [e (length (- (.-x q) x) (- (.-y q) y))] (when (< e @gap) (vreset! gap e) (vreset! best q))))
            #js {:x (.-x @best) :y (.-y @best)}))))))
(defn sunward-from "The side the sun stands on, seen from a spot of a square." [n p]
  (atan2 (- (+ (* (gy n) span) (.-y p))) (- (+ (* (gx n) span) (.-x p)))))

(defn places "Where planets can stand in a square: six by six, but not on its gate." [n]
  (let [gate (waygate n) at #(- (* 640 %) 1600)]
    (vec (for [j (range 6) i (range 6) :when (> (hypot (- (at i) (.-x gate)) (- (at j) (.-y gate))) 480)] [(at i) (at j)]))))
(defn newer? "Planets made since 4.8 have a longer id, and their place follows from it.
  So every device agrees on it, and older versions that pass a planet on cannot lose it." [p] (= (count (.-id p)) 16))
(defonce ^:private placed (js/Map.))
(defn place-of "Where a planet stands in its square." [p]
  (let [n (.-n p) id (.-id p) known (.get placed id)]
    (if (and known (= (.-n known) n))
      known
      (let [q (if (newer? p)
                (let [r (rng (check-sum (encode-text id))) free (places n)
                      _ (r)
                      [x y] (free (floor (* (r) (count free))))
                      aside #(round (* 220 (- (r) 0.5)))]
                  #js {:x (+ x (aside)) :y (+ y (aside))})
                (old-place n))
            q (js/Object.assign #js {:n n} (on-orbit n q))]
        (.set placed id q)
        q))))
(defn planet-at "The own planet in its square." [n] (if (= n (.-n home)) (place-of home) (old-place n)))
(defn neighbours "Your other planets in a square." [n] (.filter (js/Array.from (.values others)) #(= (.. % -p -n) n)))
(defn radius "From all the light that came to a planet, the one at home if none is named."
  ([] (radius home))
  ([p] (let [{:keys [most start more light]} size-law]
         (min most (+ start (* more (log2 (+ 1 (/ (.-shown p) light)))))))))
(defn mooring "Where the spirit rests at home." []
  (let [p (planet-at (.-n home)) r (+ (radius) 74)]
    #js {:x (+ (.-x p) (* r 0.74)) :y (- (.-y p) (* r 0.67))}))
(defn away "The planet, seen from this square." []
  (let [p (planet-at (.-n home))]
    #js {:x (+ (* (- (gx (.-n home)) (gx stage)) span) (.-x p))
         :y (+ (* (- (gy (.-n home)) (gy stage)) span) (.-y p))}))
(defn homeward "Metres to the planet, or to the middle of the home square where it still stands beside the gate." []
  (if (or (newer? home) (not= (.-x (place-of home)) (.-x (old-place (.-n home)))))
    (distance me (away))
    (hypot (+ (* (- (gx stage) (gx (.-n home))) span) (.-x me))
           (+ (* (- (gy stage) (gy (.-n home))) span) (.-y me)))))
(defn ground-of "Metres from here to the ground of the own planet." [p] (- (distance p (away)) (radius)))
(defn guarded? "Do the guards reach this spot?" [p] (< (ground-of p) (skill "guard")))

;; A planet turns like a wheel seen from above its pole, all of them the same way round. The
;; clock is the one all devices share, so a guest sees the side that the owner sees.
(defn day-of "Seconds in a day on the planets of a square: two to four minutes." [n] (+ 130 (js-mod (* n 37) 100)))

;; ---------- what the rules are asked about it ----------
;; Facts are gathered here and nowhere else, so another device can ask the same.
(defonce sky-time (fn [] (/ (js/Date.now) 1000))) ; so that everybody at Pulse sees the same flare
(defn spin-of "How far the planets of a square have turned by now." [n]
  (let [d (day-of n)] (* T (/ (js-mod (+ (sky-time) (* n 17)) d) d))))
(defn turn-of "How much of the time from one flare to the next has gone." [s]
  (let [{:keys [beat]} (.-law s)] (if (pos? beat) (/ (js-mod (sky-time) beat) beat) 0)))
(defn sunward [] (from-sun (sun-here) (.-x me) (.-y me)))
(defn pilot-fact []
  [:pilot {:load cargo :sunlight rare :health vital :armour (.-arm home) :trips (or (.-trips home) 0)}])
(defn place-fact []
  (let [s (sun-here) x (.-x me) y (.-y me)]
    [:place {:sun (from-sun s x y) :home (/ (homeward) span) :surface (ground-of me)
             :of (.-k s) :turn (turn-of s) :out (out-of s x y)}]))
(defn people-near "Other pilots who fly near you, as far as this device can see." []
  (let [n (volatile! 0) x (g-x) y (g-y) near (:near people-law)]
    (.forEach pilots #(when (and (not (.-away %)) (< (hypot (- (.-x %) x) (- (.-y %) y)) near)) (vswap! n inc)))
    @n))
(defn planet-fact [] [:planet {:light (floor (.-shown home)) :used (.-used home)}])

(defn burn "Health lost in a second at this distance from the sun."
  ([x] (burn x (.-arm home)))
  ([x a] (-> (decide [:sunshine {:seconds 0 :chance 1 :awake 1e6 :docked 0}]
                     [:pilot {:load 0 :sunlight 0 :health 1 :armour a :trips 1}]
                     [:place {:sun x :home 9 :surface 9999}])
             :burns first (:rate 0))))
(defn square-rule "How full a square is and how fast it fills again." [n]
  (let [own (if (= n (.-n home)) 1 0) depth (exact (deep-of n))] ; equally far squares are alike
    (remembered (str "square " depth " " own " " (if (= own 1) (skill "gardener") 0))
                #(let [r (decide [:square {:depth depth :own own}] (skill-fact "gardener"))]
                   {:share (-> r :filled first (:share 0)) :back (-> r :regrows first (:seconds 1e9))}))))
(defn ripe "Familiars earned that are still on their way." []
  (remembered (str "ripe " (floor (.-shown home)) " " (.-used home))
              #(-> (decide (planet-fact)) :ripe first (:steps 0))))
(defn- gate-shut? [why s at apart]
  (some #(= (:why %) why) (:shut (decide [:gate {:sun at :of (.-k s) :apart apart}] (pilot-fact)))))
(defn shut-by "Whether the way through a gate to this square stays shut, for this reason." [why n]
  (let [s (sun-of n)]
    (gate-shut? why s (- 1 (deep-of n)) (if (= (.-k s) (.-k (sun-of stage))) 0 1))))
(defn too-hot? "Does the heat reach a spot, given in metres from the first sun?" [x y]
  (let [s (sun-near (/ x span) (/ y span))]
    (gate-shut? "heat" s (/ (hypot (- (/ x span) (.-x s)) (- (/ y span) (.-y s))) (.-reach s)) 0)))

;; ---------- the view ----------
(defn sx [x] (+ cent-x (* (- x cx) view-scale)))
(defn sy [y] (+ cent-y (* (- y cy) view-scale)))
(defn spot "The place under a point of the screen." [x y]
  #js {:x (+ cx (/ (- x cent-x) view-scale)) :y (+ cy (/ (- y cent-y) view-scale))})
(defn edge "Is it outside the screen, less a margin?" [x y r] (or (< x r) (< y r) (> x (- W r)) (> y (- H r))))
(defn near "How much of a detail is left while a square shrinks from b pixels to a." [a b]
  (clamp (/ (- (* view-scale span) a) (- b a)) 0 1))

(defn free "The view is not on the spirit." [] (or loose (pos? depth)))
(defn adrift [] (or loose (> (abs depth) 0.025)))
(defn at-home [] (and (not (zero? port)) (not (adrift))))
(defn look-world "The square in the middle of the view." []
  (if (free) (adjacent (floor (+ (/ cx span) 0.5)) (floor (+ (/ cy span) 0.5))) stage))

;; Past the edge of the galaxy the view keeps opening, onto others like it.
(defn whole [] (/ (max 0.0001 (min (/ (- W 30) (* cols span)) (/ (- H 160) (* rows span)))) 3.6))
(defn deepest [] (max 0 (log (/ scale (whole)))))
(defn lens-scale [] (* scale (exp (- depth))))
(defn mix-at [z] (clamp (* (- 1 (/ z scale)) 1.45) 0 1))
(defn middle [z] (let [m (mix-at z)] (* H (+ (* (if portrait 0.56 0.565) (- 1 m)) (* 0.5 m)))))
(defn fit-home
  ([] (fit-home (radius)))
  ([r] (/ (min W (- H (if (< H 460) 120 230))) 2 (+ r 96))))
(defn docked "At rest at a planet, the own one or another." [] (or (pos? port) (some? guest)))
(defn hub-lift [] (if (< H 460) 14 34))

(defn- each-square "The squares of one sun in view, as [left right top bottom] seen from this one." [s left right top bottom visit]
  (let [n (floor (.-reach s)) u (- (.-x s) (gx stage)) v (- (.-y s) (gy stage)) base (* (.-k s) per-sun)
        right (min (+ u n) right) bottom (min (+ v n) bottom)]
    (loop [j (max (- v n) top)]
      (when (<= j bottom)
        (loop [i (max (- u n) left)]
          (when (<= i right)
            (when (<= (hypot (- i u) (- j v)) (.-reach s))
              (visit (+ base (tile (- i u) (- j v))) (* i span) (* j span)))
            (recur (inc i))))
        (recur (inc j))))))
(defn each-world
  "Visits every square in view that belongs to a sun: its number and where it lies from this one."
  [pad visit]
  (let [dx (/ (+ (/ W 2) pad) view-scale)
        dy (/ (+ (max cent-y (- H cent-y)) pad) view-scale)
        side #(round (/ % span))]
    (each [s suns] (each-square s (side (- cx dx)) (side (+ cx dx)) (side (- cy dy)) (side (+ cy dy)) visit))))
