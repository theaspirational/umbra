;; SPDX-License-Identifier: MPL-2.0
(ns umbra.neighbours
  "What a planet looks like to others, and the planets of others on this map.

  A look holds only what a visitor would see: the square, the name, the size, a
  glow in five steps, who lives there, what grew, the colours of the moons. The
  exact light, the armour, the stars and the squares of the relics stay out. How
  a look travels is in visit.cljs, how it is drawn in paint/planet.cljs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [read-json save-local tidy arr clamp few]]
            [umbra.crew :refer [jobs idle-count trades]]
            [umbra.helm :refer [steer-to arrive]]
            [umbra.lang :refer [min max hypot exp pow round attempt sets! put! +!]]
            [umbra.lens :refer [home-view]]
            [umbra.met :refer [planets title-for]]
            [umbra.sky :refer [moons relic]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance span cols rows inside gx gy planet-at place-of waygate radius shut-by fit-home middle hub-lift]]
            [umbra.state :refer [H me home others stage shards cargo port guest snug homing target moved voyage pilots shots light
                                 cx cy cent-y view-scale map-mix gone]]))

(defn glow-of "Five steps from dark to bright. More would tell how much light is there." [light] (round (* 4 (min 1 (/ light 900)))))
(defn moons-of "The grades of the relics that circle the own planet." []
  (.map (moons) #(.-grade (relic %))))

(defn my-look "The own planet as a text for others. The same planet gives the same text." []
  (let [p (planet-at (.-n home)) crew #js {}]
    (doseq [job jobs] (aset crew job (or (aget (.-crew home) job) 0)))
    (js/JSON.stringify
     #js {:n (.-n home) :at #js [(.-x p) (.-y p)] :name (.-name home)
          :size (* 4 (round (/ (radius) 4))) :glow (glow-of shards)
          :crew crew :idle (idle-count)
          :grown (.map (.-grown home) #(if % #js [(.-k %) (.-l %)] 0))
          :moons (moons-of) :suns (or (.-suns home) 0)})))

(defn- whole [v low high] (let [n (round (js/Number v))] (if (js/isNaN n) low (clamp n low high))))
(defn look-of
  "Whatever a portrait says becomes a planet that can be drawn, or nil. Fields
  that later versions add are passed over."
  [address time o]
  (let [n (.-n o) [x y] (.-at o) crew #js {} left (volatile! 100)]
    (when (and (int? n) (<= 2 n (* cols rows)) (inside n))
      (doseq [job jobs]
        (let [k (whole (some-> (.-crew o) (aget job)) 0 @left)] (vswap! left - k) (aset crew job k)))
      #js {:a address :t time :o o :n n :x (whole x -2000 2000) :y (whole y -2000 2000)
           :name (tidy (.slice (js/String (or (.-name o) "")) 0 16))
           :r (whole (.-size o) 20 160)
           :life (/ (whole (.-glow o) 0 4) 4)
           :crew crew :idle (whole (.-idle o) 0 @left)
           :grown (.map (few (.-grown o) 12)
                        (fn [g] (when (and (array? g) (trades (aget g 0))) #js {:k (aget g 0) :l (whole (aget g 1) 1 5)})))
           :moons (.map (few (.-moons o) 8) #(whole % 0 4))
           :firsts (whole (.-suns o) 0 0xfffffe)})))

;; ---------- the planets of others ----------
(def ^:private MOST 60)
(defonce looks (js/Map.))                ; address to a look, as it was seen last
(defonce ^:private asleep (js/Map.))     ; looks of planets that only another planet of yours knows

(def ^:private raster (for [x (range -3 4) y (range -3 4)] #js {:x (* 560 x) :y (* 560 y)}))
(defn- settle-seats
  "Two planets may have the same square, and even the same spot in it. Your own
  stay, then the lowest address, and the rest move to the next free spot."
  []
  (let [list (.sort (arr (.values looks)) #(if (< (.-a %1) (.-a %2)) -1 1))
        taken (.map (.concat #js [home] (.map (arr (.values others)) #(.-p %))) (fn [p] (let [q (place-of p)] #js {:n (.-n p) :x (.-x q) :y (.-y q)})))]
    (doseq [l list]
      (let [o (.-at (.-o l)) x (whole (aget o 0) -2000 2000) y (whole (aget o 1) -2000 2000)
            gate (waygate (.-n l)) here (.filter taken #(= (.-n %) (.-n l)))
            wish #js {:x x :y y}
            gap (fn [p] (reduce #(min %1 (distance %2 p)) (* 1.5 (distance p gate)) here))
            seat (loop [[p & more] (cons wish (sort-by #(distance % wish) raster)) best wish most 0]
                   (cond (nil? p) best           ; more planets than fit: as far apart as can be
                         (>= (gap p) 560) p
                         (> (gap p) most) (recur more p (gap p))
                         :else (recur more best most)))]
        (put! l x (.-x seat), y (.-y seat))
        (.push taken l)))))

(defn- save-looks []
  (when-not gone
    (save-local "looks" (js/JSON.stringify (.map (.concat (arr (.values looks)) (arr (.values asleep))) (fn [l] #js {:a (.-a l) :t (.-t l) :o (.-o l)}))))))
(defn- known? [address] (let [r (.get planets address)] (and r (zero? (.-x r)))))

(defn keep-look "A planet as it is now, or was when its owner left." [l]
  (.set looks (.-a l) l)
  (when (> (.-size looks) MOST)
    (.delete looks (.-a (reduce #(if (< (.-t %2) (.-t %1)) %2 %1) (arr (.values looks))))))
  (settle-seats)
  (when (and guest (= (.-a guest) (.-a l))) (set! guest l))
  (save-looks))
(defn sort-looks "Each of your planets sees only those that it knows. What was forgotten goes." []
  (let [moved (volatile! false)]
    (doseq [[from to stay?] [[looks asleep true] [asleep looks false]]
            l (arr (.values from))
            :let [a (.-a l)]
            :when (not= stay? (boolean (known? a)))]
      (vreset! moved true)
      (.delete from a)
      (when-not (and stay? (.has planets a)) (.set to a l))
      (when (and guest (= (.-a guest) a)) (set! guest nil)))
    (when (> (.-size asleep) 200) (.delete asleep (.. asleep keys next -value)))
    (when @moved (settle-seats) (save-looks))))

(defonce ^:private settled "")
(defn- own-seats [] (str (.-id home) (.-n home) " " (.-size others)))
(defn wake-looks "The planets seen before are on the map from the start." []
  (doseq [r (attempt (vec (read-json "looks")))]
    (attempt (when-let [l (look-of (.-a r) (.-t r) (.-o r))] (.set (if (known? (.-a r)) looks asleep) (.-a l) l))))
  (set! settled (own-seats))
  (settle-seats))

(defn name-of [l] (title-for (or (.get planets (.-a l)) #js {:a (.-a l) :n (.-name l)})))

(defn how-old "How old the picture is, in a few words." [l]
  (let [m (/ (- (js/Date.now) (max (* 1000 (.-t l)) (or (.-live l) 0))) 6e4)]
    (cond (< m 3) "as it is now"
          (< m 90) (str "as it was " (round m) " min ago")
          (< m 2880) (str "as it was " (round (/ m 60)) " h ago")
          :else (str "as it was " (round (/ m 1440)) " days ago"))))

;; ---------- the way there ----------
(defn from-here "Where the planet is, seen from this square." [l]
  #js {:x (+ (* (- (gx (.-n l)) (gx stage)) span) (.-x l)) :y (+ (* (- (gy (.-n l)) (gy stage)) span) (.-y l))})
(defn berth "Where a guest rests: where the owner would." [l]
  (let [p (from-here l) r (+ (.-r l) 74)] #js {:x (+ (.-x p) (* r 0.74)) :y (- (.-y p) (* r 0.67))}))

(defn fly-there [l]
  (home-view)
  (when-not (and guest (= (.-a guest) (.-a l)))
    (let [a (.-a l)]
      (steer-to (berth l))
      ;; The planet may move while we fly, or be forgotten.
      (sets! voyage nil, homing #js {:to a :berth #(when-let [l (.get looks a)] (berth l))}, moved true)
      (say-line (str "Flying to " (name-of l)) 2)
      (bell 392 0.5))))

(defn land-beside "At rest beside the planet, at once. What the spirit carries stays with it." [l]
  (set! stage (.-n l))
  (let [p (berth l)]
    (arrive (.-n l) (.-x p) (.-y p)))
  (put! me a -0.9)
  (home-view)
  (sets! port 0, guest l, snug true, moved true, shots #js [], light 0.6)
  (sets! view-scale (fit-home (.-r l)), map-mix 0)
  (set! cent-y (middle view-scale))
  (sets! cx (.-x l), cy (+ (.-y l) (/ (+ (- cent-y (/ H 2)) (hub-lift)) view-scale)))
  (dotimes [i 4] (bell (* 294 (pow 2 (/ i 3))) 1.2 (* i 0.1))))
(defn go-there "At once for those who carry nothing, but not across the dark. With a load it is a flight, or takes a gate." [l]
  (if (or (and guest (= (.-a guest) (.-a l))) (pos? cargo) (< (distance me (from-here l)) 2500)
          (shut-by "heat" (.-n l)) (shut-by "dark" (.-n l)))
    (fly-there l)
    (land-beside l)))

(defn call-on "At rest beside the planet of somebody else, the spirit is their guest." [dt]
  (when (not= settled (own-seats))       ; another planet of yours moved in here
    (set! settled (own-seats))
    (settle-seats))
  (let [was guest
        near (when (and (nil? target) (zero? port) (< (hypot (.-vx me) (.-vy me)) 60))
               (.find (arr (.values looks)) #(and (= (.-n %) stage) (< (distance me %) (+ (.-r %) 108)))))]
    (set! guest (or near nil))
    (when near
      (when-not (and was (= (.-a was) (.-a near))) (set! snug false) (bell 392 1.4) (bell 587 1.6 0.1))
      (when (< (distance me near) (+ (.-r near) 64))
        (let [m (berth near) k (- 1 (exp (* (- dt) 0.9)))]
          (+! (.-x me) (* (- (.-x m) (.-x me)) k))
          (+! (.-y me) (* (- (.-y m) (.-y me)) k)))))))
