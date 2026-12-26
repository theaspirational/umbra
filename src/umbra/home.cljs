;; SPDX-License-Identifier: MPL-2.0
(ns umbra.home
  "Your planet is home and wallet. Everything gathered in flight is its light:
  the balance to spend, while the planet keeps the glow of all it ever got."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [clamp few rng tidy read-local save-local some-text? random-number]]
            [umbra.chain :refer [token note]]
            [umbra.crew :refer [crew-of trades skill]]
            [umbra.growth :refer [keep-growth]]
            [umbra.helm :refer [sector arrive steer-to]]
            [umbra.lang :refer [min max hypot exp floor round pow sets! put! +! -!]]
            [umbra.lens :refer [home-view]]
            [umbra.pour :refer [pour-home in-air pouring? run-pours]]
            [umbra.rules :refer [law limits suns decide]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [distance span cols rows per-sun inside in-dark? square-at zone gx gy title-of wealth planet-at radius mooring
                                 away guarded? ripe pilot-fact planet-fact fit-home hub-lift middle sx sy edge by-planet? in-zone?]]
            [umbra.state :refer [H me home stage age shards cargo rare vital warm hot-at woke-at track hunters rays shots light
                                 port homing target moved home-save saved-at gone cx cy cent-y view-scale scale map-mix map-open depth pan-x pan-y rejoin pilots others
                                 shade along voyage snug]]
            [umbra.voyage :refer [way-to landing resume think-twice]]))

;; ---------- what is saved ----------
(defn tame "A whole number from 0 to top, whatever it was before."
  ([v] (tame v 1e9))
  ([v top] (let [n (floor (js/Number v))] (if (js/isNaN n) 0 (min top (max 0 n))))))
(defn- place-in "A coordinate inside a square." [v]
  (let [n (js/Number v)] (if (js/isNaN n) 0 (clamp n -2100 2100))))
(defn- square? "Can a planet be there?" [n] (and (js/Number.isInteger n) (pos? n) (<= n per-sun) (inside n)))
(defn- stop? "Can a flight have stopped there?" [n]
  (and (js/Number.isInteger n) (pos? n) (< n 2e6)
       (or (inside n) (and (in-dark? n) (= n (square-at (gx n) (gy n))) (< (hypot (gx n) (gy n)) 99)))))

(defn- siege-of
  "l its strength, k the round, h what is left of the heart and f all of it, b when
  it was called, t seconds so far, g light, c familiars and p the prize at stake."
  [v]
  (let [level (if v (tame (.-l v)) 0) might (some #(when (= (:level %) level) %) (:might law))]
    (when might
      (let [full (max 1 (tame (.-f v) 99))]
        #js {:l level :k (max 1 (min (tame (.-k v) 999) (if (pos? (:rounds might)) (:rounds might) 999)))
             :h (max 1 (tame (.-h v) full)) :f full :b (tame (.-b v) 4e9) :t (tame (.-t v) 1e6)
             :g (tame (.-g v)) :c (tame (.-c v) 99) :p (min (:prize might) (tame (.-p v)))}))))

(defn planet-of
  "Whatever a file, another device or an old save says becomes a planet that can
  be played. A new field of the planet has to be added here."
  [v]
  (let [at (.-at v) name (.-name v)
        used (tame (.-used v) (:most (first (:steps law))))
        ;; Until 4.20 familiars came by themselves: those that were still on their way are here now.
        used (if (.-shop v) used (+ used (ripe (+ (tame (.-shards v)) (tame (.-sent v)) (tame (.-spent v))) used)))
        strays (tame (.-strays v) (max 0 (dec used)))
        ;; What grew until 4.4 stays: twelve places, five levels each.
        grown (.map (few (.-grown v) 12)
                    (fn [g] (when (and g (trades (tame (.-k g)))) #js {:k (tame (.-k g)) :l (max 1 (tame (.-l g) 5))})))]
    (when-not (square? (.-n v)) (throw (js/Error. "No such square")))
    #js {:id (if (.test (js/RegExp. "^[a-z0-9]{4,64}$") (.-id v)) (.-id v) (token 12))
         :n (.-n v)
         :name (let [s (tidy (.slice (js/String (or name "")) 0 16))] (if (some-text? s) s (title-of (.-n v))))
         :shards (tame (+ (tame (.-shards v)) (tame (.-sent v)))) ; a courier was on its way: it has arrived
         :spent (tame (.-spent v))
         :shown (tame (.-shown v))
         :grown grown
         :used used
         :shop 1
         :crew (crew-of (.-crew v) grown (- used strays))
         :strays strays
         :called (tame (.-called v) 1)
         :sent 0
         :flew (tame (.-flew v) 2)
         :trips (tame (.-trips v))
         :arm (tame (.-arm v) (dec (.-length limits)))
         :met (tame (.-met v) 1)
         ;; Waves it met, and those of which nothing touched the ground, see defence.cljs.
         :fends (tame (.-fends v) 1e6)
         :held (min (tame (.-held v) 1e6) (tame (.-fends v) 1e6))
         ;; A called wave that is not over, and what each strength came to so far, see siege.cljs.
         :siege (siege-of (.-siege v))
         :sieges (let [list (few (.-sieges v) 6)]
                   (js/Array.from #js {:length 6} (fn [_ i] (let [r (few (aget list i) 3)] (.map #js [0 0 0] (fn [_ k] (tame (aget r k) 1e6)))))))
         ;; One bit for each sun whose light was brought home, and for those in the present load.
         :suns (tame (.-suns v) 0xfffffe)
         :from (tame (.-from v) 0xfffffe)
         ;; Relics found from this planet circle it as moons. Before 4.8 nobody wrote down which.
         :moons (when (array? (.-moons v)) (.slice (.filter (.-moons v) #(and (stop? %) (not (in-dark? %)))) -8))
         ;; Where the last flight stopped: load, square, place, sunlight, health, shade.
         :at (if (and at (stop? (aget at 1)))
               (let [health (aget at 5) health (if (nil? health) 1 (js/Number health))]
                 #js [(tame (aget at 0)) (aget at 1) (place-in (aget at 2)) (place-in (aget at 3))
                      (min (tame (aget at 4)) (tame (aget at 0)))
                      (clamp (if (js/isNaN health) 0 health) (:health (first (:waking law))) 1)
                      (tame (aget at 6) 999)])
               0)}))

(defn save-shards [] (save-local "shards" (str shards)))
(defn save-home []
  (when-not gone
    (sets! home-save 0, saved-at age)
    (keep-growth)
    ;; Wherever the flight stops is where it goes on. At home there is nothing to note.
    (set! (.-at home) (if (pos? port)
                        0
                        #js [cargo stage (round (.-x me)) (round (.-y me)) rare (js/Number (.toFixed vital 2)) (floor shade)]))
    (let [s (js/JSON.stringify (js/Object.assign #js {} home #js {:shards shards}))]
      (when-not (save-local "home" s)
        (try (set! js/window.name (str "home" s)) (catch :default _ nil))))
    (note)))
(defn save-soon [seconds] (when (zero? home-save) (set! home-save (+ age seconds))))

;; ---------- coming and going ----------
(defn- face-home "The planet in the middle at once: close to it, or from as far as the view is in flight." [close]
  (let [p (planet-at (.-n home)) fit (fit-home)]
    (home-view)
    (sets! snug close, view-scale (if close fit (min scale fit)), map-mix 0)
    (set! cent-y (middle view-scale))
    (sets! cx (.-x p), cy (+ (.-y p) (/ (+ (- cent-y (/ H 2)) (hub-lift)) view-scale)))))
(defn enter-home
  "At home, at rest. With stay the view comes no closer, and from afar it stays where it is if the planet is in it."
  ([] (enter-home false))
  ([stay]
   (let [n (.-n home) far (and stay (> depth 0.025))
         u (* (- (gx stage) (gx n)) span) v (* (- (gy stage) (gy n)) span) x (+ cx u) y (+ cy v)
         m (mooring) p (planet-at n)]
     (arrive n (.-x m) (.-y m))
     (set! (.-a me) -0.9)
     (set! port n)
     (if far
       (do (+! pan-x u) (+! pan-y v)
           (sets! map-open true, cx x, cy y, snug false)
           (when (edge (sx (.-x p)) (sy (.-y p)) 24)
             (sets! pan-x (.-x p), pan-y (.-y p), cx (.-x p), cy (.-y p))))
       (face-home (not stay))))))
(defn unmoor
  "The light that came through a gate is still on the way, until it comes off here
  as after any flight. The view is the one of a flight too, so that all of the tail is in it." []
  (when (pos? cargo)
    (face-home false)
    (sets! port 0, moved true, along 1)))

(defn wake "At home, or where the last flight stopped." []
  (let [at (.-at home)]
    (enter-home)
    (when (array? at)
      ;; Raiders are gone, and the heat waits a moment before it bites again.
      (let [[k n x y g v s] at]
        (sets! cargo k, rare g, vital v, shade s)
        (arrive n x y)
        (set! (.-a me) -0.58)
        (sets! moved true, port 0, along 1)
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
(defonce arrived (fn [_load]))           ; called when a load is home: something may have seen it, see defence.cljs
(defn deliver "The rules say how much light the load is worth."
  ([] (deliver {:light cargo :health 1}))
  ([{n :light health :health}]
   (let [n (round n) from (or (.-from home) 0) before (or (.-suns home) 0)
         of (fn [bits] #(pos? (bit-and bits (bit-shift-left 1 (.-k %)))))
         far (filter (of from) suns)
         new (remove (of before) far)]
     (pour-home n)                       ; only the look of it takes time
     (sets! cargo 0, rare 0, track #js [], vital (clamp health 0 1)
            hunters (.filter hunters guarded?)) ; the guards are not done with these
     (+! shards n)
     (set! shade (skill "weaver"))       ; the next trip begins with fresh shade and a courier
     (put! home trips (inc (or (.-trips home) 0)), at 0, called 0, from 0, suns (bit-or before from))
     (save-shards)
     (save-home)
     (say-line (cond (seq new) (str "First light from " (.-name (first new)) " · it shines above your planet now")
                     (seq far) (str "Home safe · +" n " light from " (.-name (first far)))
                     :else (str "Home safe · +" n " light"))
               (if (seq new) 5 3.2))
     (chord 262 #js [0 4 7 12 16] 1.4 0.09)
     (arrived n))))

(defn burn-out "The load is gone, the planet and the armour are not."
  ([] (burn-out "Burned out" "to the sun"))
  ([how where]
  (let [had cargo
        {:keys [load health]} (or (first (:wakes-at-home (decide [:burned-out] (pilot-fact)))) {:load 0 :health 1})]
    (set! cargo (min had (round load)))
    (sets! rare (min rare cargo), track #js [], hunters #js [], rays #js [], vital (clamp health 0.01 1), warm 0, hot-at 0)
    (put! home at 0, from 0)
    (enter-home)
    (sets! light 1, shots #js [])
    (save-home)
    (let [lost (- had cargo)]
      (say-line (if (pos? lost) (str how " · " lost " light lost " where) (str how " · you wake at home")) 4))
    (dotimes [i 5] (bell (/ 392 (pow 2 (/ i 3))) 1.2 (* i 0.12))))))

;; ---------- light is spent ----------
(defn- at-stake? "While a called wave is on, nothing can be spent." []
  (when (.-siege home) (bell 165 0.3) (say-line "Your light is at stake until the wave is over" 3) true))
(defn recruit "One more familiar, if there is light enough. It waits for a job." []
  (when (and (by-planet?) (not (at-stake?)))
    (when-let [[{price :price}] (:familiar-comes (decide [:purse {:light shards}] (planet-fact)))]
      (let [p (away)]
        (-! shards price)
        (put! home spent (+ (.-spent home) price), used (inc (.-used home)))
        (save-shards)
        (save-home)
        (.push shots #js {:x (.-x p) :y (.-y p) :r (+ (radius) 70) :max 1 :life 1 :col "#80ffd5"})
        (chord 392 #js [0 7 12] 1.2 0.07)
        true))))
(defn forge "The next armour, if there is light enough." []
  (when (and (in-zone?) (not (at-stake?)))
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

;; ---------- the way home ----------
(defn head-home "The view stays as it is." []
  (steer-to (away))
  (sets! homing :home, voyage :home, rejoin true)
  (bell 392 0.5))

(defn here "Where another pilot is, seen from this square." [p]
  #js {:x (- (.-x p) (* (gx stage) span)) :y (- (.-y p) (* (gy stage) span))})
(defn beside "A spot next to a pilot, on our side." [p]
  (let [q (here p) gap (distance me q) d (if (zero? gap) 1 gap)]
    #js {:x (+ (.-x q) (* (/ (- (.-x me) (.-x q)) d) 70)) :y (+ (.-y q) (* (/ (- (.-y me) (.-y q)) d) 70))}))

(defn course "Where to steer next, on the way to a planet, a pilot or another sun." []
  (when (nil? target) (set! homing nil))
  (when (and homing (or (and (.-id homing) (not (.has pilots (.-id homing)))) (and (.-berth homing) (nil? ((.-berth homing)))))) (set! homing nil))
  (when (nil? target) (resume))
  (think-twice)
  (when homing
    (set! target
          (way-to homing
                  (cond (= homing :home) (let [q (away) m (mooring) p (planet-at (.-n home))]
                                           #js {:x (- (+ (.-x q) (.-x m)) (.-x p)) :y (- (+ (.-y q) (.-y m)) (.-y p))})
                        (.-reach homing) (landing homing)
                        (.-berth homing) ((.-berth homing))
                        :else (beside homing))))))

(defonce ^:private tick 0)
(defonce ^:private notes 0)
(defn- swell
  "The planet grows into what was gathered: with each light of the tail that
  comes down, wherever the spirit is by then, and with the rest while it is here."
  [dt]
  (let [pouring (pouring?) gap (- (wealth) (in-air) (.-shown home))]
    (when (and (pos? gap) (or pouring (pos? port)))
      (set! (.-shown home) (+ (.-shown home) (if (< gap 0.3) gap (* gap (- 1 (exp (* (- dt) (if pouring 4 0.9))))))))
      (save-soon 1.5)
      (when (and (not pouring) (> age tick) (> gap 1)) ; a tail has notes of its own
        (set! tick (+ age 0.09))
        (set! notes (inc notes))
        (when (zero? (js-mod notes 3)) (bell (* 392 (pow 2 (/ (* (js-mod (/ notes 3) 5) 2) 12))) 0.5))))))

(defn tend "What happens near the own planet, and saving." [dt]
  (course)
  (let [p (planet-at stage) was port r (radius)]
    (set! port (if (and (= stage (.-n home)) (nil? target) (< (distance me p) (+ r 108)) (< (hypot (.-vx me) (.-vy me)) 60)) stage 0))
    (when (and (pos? port) (zero? was)) (set! snug false)) ; whoever flies in keeps the view they came with
    (run-pours)
    (when (and (zero? port) (zero? (.-flew home)) (> (distance me p) (+ r 240)))
      (set! (.-flew home) 1)
      (set! home-save (+ age 1)))
    (when (pos? port)
      (when (and (zero? was) (not (pouring?)) (> (wealth) (+ (.-shown home) 5))) (bell 392 1.6))
      (when (< (distance me p) (+ r 64))
        (let [m (mooring) k (- 1 (exp (* (- dt) 0.9)))]
          (+! (.-x me) (* (- (.-x m) (.-x me)) k))
          (+! (.-y me) (* (- (.-y m) (.-y me)) k)))))
    (swell dt)
    (when (pos? port)
      (set! (.-called home) 0)
      (set! shade (min (skill "weaver") (+ shade (* dt 0.7 (skill "weaver")))))))
  ;; Android may close a page without a word, so a flight is noted every two seconds.
  (when (or (and (pos? home-save) (> age home-save))
            (and (zero? port) (> (- age saved-at) 2))
            (and (pos? port) (array? (.-at home))))
    (save-home)))
