;; SPDX-License-Identifier: MPL-2.0
(ns umbra.home
  "Your planet is home and wallet. Everything gathered in flight is its light:
  the balance to spend, while the planet keeps the glow of all it ever got."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [clamp rng tidy read-local save-local some-text? random-number]]
            [umbra.chain :refer [token note]]
            [umbra.helm :refer [sector arrive steer-to]]
            [umbra.lang :refer [min max abs cos sin asin atan2 hypot sqrt exp floor round pow sets! put! +! -!]]
            [umbra.lens :refer [home-view]]
            [umbra.rules :refer [law limits size-law decide]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [distance span cols rows rim inside zone gx gy g-x g-y title-of wealth planet-at radius mooring
                                 away slot-angle lights planet-fact pilot-fact fit-home hub-lift middle]]
            [umbra.state :refer [H me home stage age shards cargo rare vital warm hot-at woke-at track hunters rays shots light
                                 port homing target moved home-save saved-at gone cx cy cent-y view-scale map-mix pilots others]]))

(def titles
  {0 "Peak" 1 "Waterfall" 2 "Mushrooms" 3 "Mill" 4 "Lighthouse" 11 "Pond" 12 "Lotus" 13 "Forest" 14 "Rainbow"
   22 "Blossom" 23 "Cottage" 24 "Crystals" 33 "Meadow" 34 "World tree" 44 "Lanterns"})
(defonce born nil)                       ; the slot that grew last
(defonce born-at -9)

;; ---------- what is saved ----------
(defn tame "A whole number from 0 to top, whatever it was before."
  ([v] (tame v 1e9))
  ([v top] (let [n (floor (js/Number v))] (if (js/isNaN n) 0 (min top (max 0 n))))))
(defn- place-in "A coordinate inside a square." [v]
  (let [n (js/Number v)] (if (js/isNaN n) 0 (clamp n -2100 2100))))
(defn- square? [n] (and (js/Number.isInteger n) (pos? n) (<= n (* cols rows)) (inside n)))

(defn planet-of
  "Whatever a file, another device or an old save says becomes a planet that can
  be played. A new field of the planet has to be added here."
  [v]
  (let [at (.-at v) name (.-name v) most-steps (:most (first (:growth law)))]
    (when-not (square? (.-n v)) (throw (js/Error. "No such square")))
    #js {:id (if (.test (js/RegExp. "^[a-z0-9]{4,64}$") (.-id v)) (.-id v) (token 12))
         :n (.-n v)
         :name (let [s (tidy (.slice (js/String (or name "")) 0 16))] (if (some-text? s) s (title-of (.-n v))))
         :shards (tame (.-shards v))
         :spent (tame (.-spent v))
         :shown (tame (.-shown v))
         :grown (.map (.slice (js/Array.from (or (.-grown v) #js [])) 0 (:places size-law))
                      (fn [g] (when (and g (titles (tame (.-k g))))
                                #js {:k (tame (.-k g)) :l (max 1 (tame (.-l g) most-steps))})))
         :used (tame (.-used v) (:most (first (:steps law))))
         :flew (tame (.-flew v) 2)
         :trips (tame (.-trips v))
         :arm (tame (.-arm v) (dec (.-length limits)))
         :met (tame (.-met v) 1)
         ;; Relics found from this planet circle it as moons. Before 4.6 nobody wrote down which.
         :moons (when (array? (.-moons v)) (.slice (.filter (.-moons v) square?) -8))
         ;; Where the last flight stopped: load, square, place, sunlight, health.
         :at (if (and at (square? (aget at 1)))
               (let [health (aget at 5) health (if (nil? health) 1 (js/Number health))]
                 #js [(tame (aget at 0)) (aget at 1) (place-in (aget at 2)) (place-in (aget at 3))
                      (min (tame (aget at 4)) (tame (aget at 0)))
                      (clamp (if (js/isNaN health) 0 health) (:health (first (:waking law))) 1)])
               0)}))

(defn save-shards [] (save-local "shards" (str shards)))
(defn save-home []
  (when-not gone
    (sets! home-save 0, saved-at age)
    ;; Wherever the flight stops is where it goes on. At home there is nothing to note.
    (set! (.-at home) (if (pos? port)
                        0
                        #js [cargo stage (round (.-x me)) (round (.-y me)) rare (js/Number (.toFixed vital 2))]))
    (let [s (js/JSON.stringify (js/Object.assign #js {} home #js {:shards shards}))]
      (when-not (save-local "home" s)
        (try (set! js/window.name (str "home" s)) (catch :default _ nil))))
    (note)))
(defn save-soon [seconds] (when (zero? home-save) (set! home-save (+ age seconds))))

;; ---------- coming and going ----------
(defn enter-home "At home, at rest." []
  (sector (.-n home))
  (let [m (mooring) p (planet-at stage)]
    (arrive stage (.-x m) (.-y m))
    (set! (.-a me) -0.9)
    (set! port (.-n home))
    (home-view)
    (sets! view-scale (fit-home), map-mix 0)
    (set! cent-y (middle view-scale))
    (sets! cx (.-x p), cy (+ (.-y p) (/ (+ (- cent-y (/ H 2)) (hub-lift)) view-scale)))))

(defn wake "At home, or where the last flight stopped." []
  (let [at (.-at home)]
    (enter-home)
    (when (array? at)
      ;; Raiders are gone, and the heat waits a moment before it bites again.
      (let [[k n x y g v] at]
        (sets! cargo k, rare g, vital v)
        (arrive n x y)
        (set! (.-a me) -0.58)
        (sets! moved true, port 0)
        (home-view true)))))

(def home-squares "The quiet rim, less its very edge and the squares that hold a landmark."
  (vec (filter #(and (<= 6 (hypot (gx %) (gy %)) 8.4) (not (aget js/ATLAS %))) (range 1 (inc (* cols rows))))))
(defn new-planet
  "A planet with nothing on it. It may stand in any of these squares, but not next
  to another of yours by intention: that you can go from one to the other at
  once makes distance no trouble, and strangers find nothing that joins them."
  [name]
  (let [roll (rng (random-number))
        taken (set (map #(.. % -p -n) (.values others)))
        n (loop [] (let [n (home-squares (floor (* (roll) (count home-squares))))]
                     (if (or (= n (.-n home)) (taken n)) (recur) n)))]
    (planet-of #js {:id (token 16) :n n :name name :moons #js []})))
(defn- choose-home "A planet of one's own, from the first second." []
  (js/Object.assign home (new-planet ""))
  (js-delete home "shards")
  (set! port (.-n home))
  (save-home))
(defonce settled (fn []))                ; called when the planet at home is known, see estate.cljs

(defn settle "Opens the planet kept on this device, or finds a new one." []
  (try
    (let [s (read-local "home")
          name js/window.name
          s (cond (some-text? s) s
                  (and (string? name) (.startsWith name "home")) (.slice name 4))]
      (when (some-text? s)
        (when-let [v (js/JSON.parse s)]
          (let [v (planet-of v)]
            (set! shards (max shards (.-shards v)))
            (js-delete v "shards")
            (js/Object.assign home v)))))
    (catch :default _ nil))
  (when (zero? (.-n home)) (choose-home))
  (settled)
  (wake))

;; ---------- the load arrives, or burns ----------
(defn deliver "The rules say how much light the load is worth."
  ([] (deliver {:light cargo :health 1}))
  ([{n :light health :health}]
   (let [n (round n)]
     (sets! cargo 0, rare 0, track #js [], hunters #js [], vital (clamp health 0 1))
     (+! shards n)
     (put! home trips (inc (or (.-trips home) 0)), at 0)
     (save-shards)
     (save-home)
     (say-line (str "Home safe · +" n " light") 3.2)
     (chord 262 #js [0 4 7 12 16] 1.4 0.09))))

(defn burn-out "The load is gone, the planet and the armour are not." []
  (let [had cargo
        {:keys [load health]} (or (first (:wakes-at-home (decide [:burned-out] (pilot-fact)))) {:load 0 :health 1})]
    (set! cargo (min had (round load)))
    (sets! rare (min rare cargo), track #js [], hunters #js [], rays #js [], vital (clamp health 0.01 1), warm 0, hot-at 0)
    (set! (.-at home) 0)
    (enter-home)
    (sets! light 1, shots #js [])
    (save-home)
    (let [lost (- had cargo)]
      (say-line (if (pos? lost) (str "Burned out · " lost " light lost to the sun") "Burned out · you wake at home") 4))
    (dotimes [i 5] (bell (/ 392 (pow 2 (/ i 3))) 1.2 (* i 0.12)))))

;; ---------- light is spent, or grows ----------
(defn forge "The next armour, if there is light enough." []
  (when (pos? port)
    (let [{[made] :armour-made [short] :armour-short} (decide [:purse {:light shards}] (pilot-fact))]
      (cond
        made (let [{:keys [price level]} made]
               (-! shards price)
               (put! home spent (+ (.-spent home) price), arm level)
               (save-shards)
               (save-home)
               (set! light 0.5)
               (.push shots #js {:x (.-x me) :y (.-y me) :r 150 :max 1.1 :life 1.1 :col "#ffbe71"})
               (say-line (str "Armour " level " · you can go closer to the sun") 3.4)
               (chord 196 #js [0 7 12 16 19] 1.5 0.1))
        short (do (bell 165 0.3)
                  (say-line (str "Armour needs " (:price short) " light · you have " shards) 2.4))))))

(defn grown-count [] (.-length (.filter (.-grown home) boolean)))
(defn full? [g] (and g (>= (.-l g) (:most (first (:growth law))))))

(defn- next-surprise "All fifteen appear before any repeats." []
  (let [n (grown-count)
        r (rng (+ (* (.-n home) 7919) (floor (/ n 15))))
        deck (.sort (to-array (keys titles)) -)]
    (loop [j 14]
      (when (pos? j)
        (let [k (floor (* (r) (inc j))) card (aget deck j)]
          (aset deck j (aget deck k))
          (aset deck k card)
          (recur (dec j)))))
    (aget deck (js-mod n 15))))

(defn grow-at "Growing costs nothing: every load brought home ripens the planet." [i]
  (let [g (aget (.-grown home) i)
        then (:level (first (:grows (decide (planet-fact) [:tend {:level (if g (.-l g) 0)}]))))]
    (if-not then
      (when g (say-line (titles (.-k g)) 1.6))
      (let [g (if g
                (put! g l then)
                (aset (.-grown home) i #js {:k (next-surprise) :l then}))
            p (planet-at stage) a (slot-angle i) r (radius)]
        (set! (.-used home) (inc (.-used home)))
        (sets! born i, born-at age)
        (say-line (str (titles (.-k g)) (when (> (.-l g) 1) (str " · " (.repeat "✦" (.-l g))))) 2.2)
        (.push shots #js {:x (+ (.-x p) (* (cos a) r)) :y (+ (.-y p) (* (sin a) r)) :r 130 :max 1 :life 1
                          :col (lights (floor (/ (.-k g) 10)))})
        (chord 330 #js [0 4 7 12] 1.3 0.09)
        (save-home)))))

;; ---------- the way home ----------
(defn head-home [] (home-view) (steer-to (away)) (set! homing :home) (bell 392 0.5))

(defn here "Where another pilot is, seen from this square." [p]
  #js {:x (- (.-x p) (* (gx stage) span)) :y (- (.-y p) (* (gy stage) span))})
(defn beside "A spot next to a pilot, on our side." [p]
  (let [q (here p) gap (distance me q) d (if (zero? gap) 1 gap)]
    #js {:x (+ (.-x q) (* (/ (- (.-x me) (.-x q)) d) 70)) :y (+ (.-y q) (* (/ (- (.-y me) (.-y q)) d) 70))}))

(defn course "The way to a planet or a pilot bends around the heat instead of through it." []
  (when (nil? target) (set! homing nil))
  (when (and homing (not (keyword? homing)) (not (.has pilots (.-id homing)))) (set! homing nil))
  (when homing
    (let [q (if (keyword? homing)
              (let [q (away) m (mooring) p (planet-at (.-n home))]
                #js {:x (- (+ (.-x q) (.-x m)) (.-x p)) :y (- (+ (.-y q) (.-y m)) (.-y p))})
              (beside homing))
          X (g-x) Y (g-y) r (hypot X Y)
          safe (* (+ (aget limits (.-arm home)) 0.02) rim span)
          to (atan2 (- (.-y q) (.-y me)) (- (.-x q) (.-x me)))
          sun (atan2 (- Y) (- X))
          k (atan2 (sin (- to sun)) (cos (- to sun)))
          half (if (> r safe) (asin (/ safe r)) 1.75)]
      (set! target
            (if (and (< (abs k) half) (or (< r safe) (> (distance me q) (sqrt (- (* r r) (* safe safe))))))
              (let [a (+ sun (if (neg? k) (- half) half))]
                #js {:x (+ (.-x me) (* 2500 (cos a))) :y (+ (.-y me) (* 2500 (sin a)))})
              q)))))

(defonce ^:private tick 0)
(defonce ^:private notes 0)
(defn tend "What happens near the own planet, and saving." [dt]
  (course)
  (let [p (planet-at stage) was port r (radius)]
    (set! port (if (and (= stage (.-n home)) (nil? target) (< (distance me p) (+ r 108)) (< (hypot (.-vx me) (.-vy me)) 60)) stage 0))
    (when (and (zero? port) (zero? (.-flew home)) (> (distance me p) (+ r 240)))
      (set! (.-flew home) 1)
      (set! home-save (+ age 1)))
    (when (pos? port)
      (when (and (zero? was) (> (wealth) (+ (.-shown home) 5))) (bell 392 1.6))
      (when (< (distance me p) (+ r 64))
        (let [m (mooring) k (- 1 (exp (* (- dt) 0.9)))]
          (+! (.-x me) (* (- (.-x m) (.-x me)) k))
          (+! (.-y me) (* (- (.-y m) (.-y me)) k))))
      (let [gap (- (wealth) (.-shown home))]
        (when (pos? gap)                 ; what was gathered out there streams in and the planet swells
          (set! (.-shown home) (if (< gap 0.3) (wealth) (+ (.-shown home) (* gap (- 1 (exp (* (- dt) 0.9)))))))
          (save-soon 1.5)
          (when (and (> age tick) (> gap 1))
            (set! tick (+ age 0.09))
            (set! notes (inc notes))
            (when (zero? (js-mod notes 3)) (bell (* 392 (pow 2 (/ (* (js-mod (/ notes 3) 5) 2) 12))) 0.5)))))))
  ;; Android may close a page without a word, so a flight is noted every two seconds.
  (when (or (and (pos? home-save) (> age home-save))
            (and (zero? port) (> (- age saved-at) 2))
            (and (pos? port) (array? (.-at home))))
    (save-home)))
