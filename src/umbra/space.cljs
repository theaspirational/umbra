;; SPDX-License-Identifier: MPL-2.0
(ns umbra.space
  "The map. A square's number is its row-major address on a wrapped grid, 1 at
  (0,0). The playable system is the disc inside it: poor and calm at the rim,
  rich and risky toward its sun. The view of all that is at the end."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T clamp rng check-sum encode-text]]
            [umbra.crew :refer [skill skill-fact]]
            [umbra.lang :refer [min max abs cos sin hypot floor round exp log log2]]
            [umbra.rules :refer [ring-start size-law remembered decide exact]]
            [umbra.state :refer [W H me stage world-offset home shards cargo rare vital cx cy cent-x cent-y view-scale guest
                                 scale depth loose port portrait others]]))

(def span 4200)                          ; metres along a square
(def cols 19)
(def rows 19)
(def rim 8.6)                            ; the edge of the disc, in squares
(def sun-r 2500)

(defn distance [a b] (hypot (- (.-x a) (.-x b)) (- (.-y a) (.-y b))))

(defn- wrap [v n] (let [half (floor (/ n 2))] (- (mod (+ v half) n) half)))
(defn tile "The number of the square at these steps from the sun." [x y] (+ 1 (mod x cols) (* cols (mod y rows))))
(defn gx [n] (wrap (js-mod (dec n) cols) cols))
(defn gy [n] (wrap (floor (/ (dec n) cols)) rows))
(defn adjacent [x y] (tile (+ (gx stage) x) (+ (gy stage) y)))
(defn inside [n] (<= (hypot (gx n) (gy n)) rim))

;; Coordinates around the sun, in metres.
(defn g-x [] (+ (* (gx stage) span) (.-x me)))
(defn g-y [] (+ (* (gy stage) span) (.-y me)))

(defn deep-at "0 at the rim, 1 in the sun." [x y]
  (clamp (- 1 (/ (hypot (+ (gx stage) (/ x span)) (+ (gy stage) (/ y span))) rim)) 0 1))
(defn deep-of [n] (clamp (- 1 (/ (hypot (gx n) (gy n)) rim)) 0 1))
(defn ring-of [d]
  (loop [i (dec (count ring-start))]
    (if (or (< i 1) (<= (nth ring-start i) d)) (max 0 i) (recur (dec i)))))

;; ---------- colours and names ----------
(def lights ["#ffda86" "#77ffe1" "#ff9bc1" "#acff8a" "#bfafff"])

;; Seed the five starting worlds, then colour the grid once. Even across the two
;; wrap seams, two squares sharing an edge always have distinct life.
(def ^:private zones
  (let [zones (.fill (js/Int8Array. (inc (* cols rows))) -1)
        rand (rng (+ 873690 world-offset))
        zone #(aget zones %)]
    (doseq [[i n] (map-indexed vector [1 (tile 1 0) (tile 0 1) (tile 0 -1) (tile -1 0)])]
      (aset zones n i))
    (doseq [n (range 1 (inc (* cols rows))) :when (neg? (zone n))]
      (let [x (gx n) y (gy n)
            taken (set (map zone [(tile (dec x) y) (tile (inc x) y) (tile x (dec y)) (tile x (inc y))]))]
        (aset zones n (loop [k (floor (* (rand) 5))]
                        (if (taken k) (recur (mod (inc k) 5)) k)))))
    zones))
(defn zone "Which of the five kinds of life a square has. 0 is asteroids." [n] (aget zones n))

(def biomes ["Cinder Belt" "Glass Reef" "Rose Veil" "Seed Vault" "Violet Drift"])
(def first-names #{1 2 (tile -1 0) (tile 0 1) (tile 0 -1)})
;; A permutation of 22 × 22 × 22 syllables keeps names short and unambiguous.
(def ^:private roots (.split "Ae Al Be Cai Ce Da El Fi Ga Ha Io Ji Ka La Mi Ne Or Pa Ri Sa Tu Va" " "))
(def ^:private mid (.split "ba ce da el fi ga hi is jo ko lu mi na or pi qu ra si ta um vi ya" " "))
(def ^:private tail (.split "lia ren ras nei ora ona mir ith eth lon ala oni ari eno ena elo ion rin era ais ana eri" " "))
(defn title-of [n]
  (cond
    (= n 1) "The Sun"
    (first-names n) (biomes (zone n))
    :else (let [i (js-mod (+ (* n 3571) world-offset) 10648)]
            (str (aget roots (js-mod i 22))
                 (aget mid (js-mod (floor (/ i 22)) 22))
                 (aget tail (floor (/ i 484)))))))
(defn axis [n] (str (gx n) ", " (gy n)))

(defn waygate "Where the gate of a square is." [n]
  (if (= n 1)
    #js {:x 0 :y 1e6}                    ; the sun has no gate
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
                  #js {:n n :x (+ x (aside)) :y (+ y (aside))})
                (js/Object.assign (old-place n) #js {:n n}))]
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
(defn homeward "Metres to the middle of the home square, or to a newer planet itself: it may stand near an edge." []
  (if (newer? home)
    (distance me (away))
    (hypot (+ (* (- (gx stage) (gx (.-n home))) span) (.-x me))
           (+ (* (- (gy stage) (gy (.-n home))) span) (.-y me)))))
(defn ground-of "Metres from here to the ground of the own planet." [p] (- (distance p (away)) (radius)))
(defn guarded? "Do the guards reach this spot?" [p] (< (ground-of p) (skill "guard")))

;; ---------- what the rules are asked about it ----------
;; Facts are gathered here and nowhere else, so another device can ask the same.
(defn sunward [] (/ (hypot (+ (gx stage) (/ (.-x me) span)) (+ (gy stage) (/ (.-y me) span))) rim))
(defn pilot-fact []
  [:pilot {:load cargo :sunlight rare :health vital :armour (.-arm home) :trips (or (.-trips home) 0)}])
(defn place-fact []
  [:place {:sun (sunward) :home (/ (homeward) span) :surface (ground-of me)}])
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
(defn shut-by "Whether a gate stays shut, for this reason." [why sun]
  (some #(= (:why %) why) (:shut (decide [:gate {:sun sun}] (pilot-fact)))))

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
(defn whole [] (/ (max 0.0001 (min (/ (- W 30) (* cols span)) (/ (- H 160) (* rows span)))) 4.5))
(defn deepest [] (max 0 (log (/ scale (whole)))))
(defn lens-scale [] (* scale (exp (- depth))))
(defn mix-at [z] (clamp (* (- 1 (/ z scale)) 1.45) 0 1))
(defn middle [z] (let [m (mix-at z)] (* H (+ (* (if portrait 0.56 0.565) (- 1 m)) (* 0.5 m)))))
(defn fit-home
  ([] (fit-home (radius)))
  ([r] (/ (min W (- H (if (< H 460) 120 230))) 2 (+ r 96))))
(defn docked "At rest at a planet, the own one or another." [] (or (pos? port) (some? guest)))
(defn hub-lift [] (if (< H 460) 14 34))

(defn each-world
  "Visits every square in view: its number and where it lies from this one."
  [pad visit]
  (let [dx (/ (+ (/ W 2) pad) view-scale)
        dy (/ (+ (max cent-y (- H cent-y)) pad) view-scale)
        u (gx stage) v (gy stage)
        left (max (- -9 u) (round (/ (- cx dx) span)))
        right (min (- 9 u) (round (/ (+ cx dx) span)))
        bottom (min (- 9 v) (round (/ (+ cy dy) span)))]
    (loop [j (max (- -9 v) (round (/ (- cy dy) span)))]
      (when (<= j bottom)
        (loop [i left]
          (when (<= i right)
            (let [n (adjacent i j)]
              (when (inside n) (visit n (* i span) (* j span))))
            (recur (inc i))))
        (recur (inc j))))))
