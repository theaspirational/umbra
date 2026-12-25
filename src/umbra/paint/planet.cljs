;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.planet
  "The planet. Until 4.4 fifteen things could grow on it, and where they did they
  still stand. What lives around it now is in paint/crew.cljs."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [PI T ice white rng clamp]]
            [umbra.canvas :refer [new-canvas flare arc ellipse label diamond fill! stroke! glitter]
             :refer-macros [saved at path]]
            [umbra.home :refer [head-home]]
            [umbra.crew :refer [jobs idle-count escort-size]]
            [umbra.paint.crew :refer [draw-orbits circling colour-of]]
            [umbra.lang :refer [min max abs cos sin atan2 sqrt log2 pow floor round each *! sets!]]
            [umbra.neighbours :refer [looks moons-of from-here fly-there name-of]]
            [umbra.rules :refer [suns]]
            [umbra.sky :refer [tint]]
            [umbra.space :refer [distance span near sx sy edge away radius lights zone at-home adrift wealth planet-at spin-of sunward-from]]
            [umbra.state :refer [c W H me home stage age shards less-motion compact view-scale clean taps guest along]]))

;; ---------- what grew ----------
;; 0,0 is the ground and up is negative. t is the time, sway the wind.
(let [[G A P S V] lights]
  (def ^:private amber G) (def ^:private aqua A) (def ^:private pink P) (def ^:private leaf S) (def ^:private violet V))

(defn- hill [x w h]
  (path [(- x w) 2, (- x (* w 0.3)) (* h -0.72), x (- h), (+ x (* w 0.45)) (* h -0.5), (+ x w) 2, (- x w) 2] "#1c1710" amber 1.3))
(defn- pool [w t]
  (ellipse 0 1 w 5 "#0b4a52" aqua 1.3)
  (let [k (mod (* t 0.4) 1)]             ; a ring runs outward
    (saved (*! (.-globalAlpha c) (- 1 k)) (ellipse 0 1 (* w k) (* 5 k) nil aqua 1.3))))
(defn- curve [x h sway color width]
  (doto c (.beginPath) (.moveTo x 2) (.quadraticCurveTo x (* h -0.5) (+ x sway) (- h)))
  (stroke! color width))
(defn- petals [x y r n color t]
  (dotimes [i n]
    (at [x y (+ (/ (* i T) n) (* t 0.12))]
        (ellipse 0 (* r -0.62) (* r 0.3) (* r 0.55) (str color "44") color 1)))
  (flare x y (* r 1.5) color 0.5)
  (arc x y 1.7 white))
(defn- crown [x y r color] (arc x y r (str color "30") (str color "c0") 1.1))
(defn- tree [x h r color sway]
  (path [x 2, (+ x (* sway 0.4)) (- h)] nil "#c7a27d" 2)
  (let [x (+ x (* sway 0.5))]
    (crown (- x (* 0.6 r)) (+ (- h) (* 0.3 r)) (* r 0.75) color)
    (crown (+ x (* 0.62 r)) (+ (- h) (* 0.25 r)) (* r 0.72) color)
    (crown x (- (- h) (* 0.3 r)) r color)))
(defn- grass [w h sway]
  (dotimes [i 9]
    (let [x (* (- (/ i 4) 1) w) l (* h (+ 0.6 (* 0.4 (pow (sin (* i 2.7)) 2))))]
      (doto c (.beginPath) (.moveTo x 2) (.quadraticCurveTo x (* l -0.6) (+ x sway (* (sin i) 3)) (- l)))
      (stroke! leaf 1.2))))
(defn- lamp [x y color]
  (flare x y 17 color 0.8)
  (arc x y 3.4 (str color "88") color 1.1)
  (arc x y 1.3 white))
(defn- tower [w h] (path [(- w) 2, (* w -0.6) (- h), (* w 0.6) (- h), w 2] "#17182a" (str white "cc") 1.2))

(defmulti thing "Draws what grew under this number (see trades in crew.cljs)." (fn [id _t _sway] id))
(defmethod thing :default [_ _ _])
(defmethod thing 0 [_ _ _] (hill -9 12 22) (hill 6 17 38))                       ; Peak
(defmethod thing 1 [_ t _]                                                       ; Waterfall
  (hill 0 21 42)
  (dotimes [i 4]
    (let [y (mod (+ (* t 22) (* i 10)) 40) x (+ -3 (* i 2))]
      (path [x (- y 40), x (- y 34)] nil aqua 1.4)))
  (pool 19 t))
(defmethod thing 2 [_ _ _]                                                       ; Mushrooms
  (doseq [[x h r] [[-13 15 7] [2 29 11] [15 12 6]]]
    (path [x 2, x (- h)] nil (str white "bb") 2)
    (doto c (.beginPath) (.ellipse x (- h) r (* r 0.75) 0 PI T) (.closePath))
    (fill! (str pink "44"))
    (stroke! pink 1.3)
    (flare x (- h) (* r 2) pink 0.45)))
(defmethod thing 3 [_ t sway]                                                    ; Mill
  (grass 20 9 sway)
  (tower 8 28)
  (dotimes [i 4]
    (at [0 -29 (+ (* t 0.7) (/ (* i PI) 2))]
        (path [2 0, 21 -4, 21 3, 2 0] (str leaf "33") leaf 1)))
  (arc 0 -29 1.8 white))
(defmethod thing 4 [_ t _]                                                       ; Lighthouse
  (hill 0 17 10)
  (tower 6 42)
  (at [0 -45]
      (set! (.-globalCompositeOperation c) "lighter")
      (doseq [s [0 PI]]
        (let [a (+ (* (sin (* t 0.6)) 0.7) s)
              x #(* 70 (cos %)) y #(* 70 (sin %))
              g (.createLinearGradient c 0 0 (x a) (y a))]
          (.addColorStop g 0 (str violet "99"))
          (.addColorStop g 1 (str violet "00"))
          (path [0 0, (x (- a 0.13)) (y (- a 0.13)), (x (+ a 0.13)) (y (+ a 0.13))] g))))
  (lamp 0 -45 violet))
(defmethod thing 11 [_ t _] (pool 23 t))                                         ; Pond
(defmethod thing 12 [_ t _] (pool 23 t) (petals -2 -8 12 7 pink t) (petals 14 -3 6 5 pink t)) ; Lotus
(defmethod thing 13 [_ _ sway]                                                   ; Forest
  (tree -13 24 8 leaf sway) (tree 13 21 8 aqua sway) (tree 0 36 11 leaf sway))
(defmethod thing 14 [_ t _]                                                      ; Rainbow
  (pool 22 t)
  (dotimes [i 5] (arc 0 1 (- 31 (* i 2.7)) nil (str ([pink "#ffb27d" amber leaf violet] i) "b0") 1.8 PI T))
  (flare 0 -18 34 aqua 0.25))
(defmethod thing 22 [_ t sway]                                                   ; Blossom
  (doseq [[x h] [[-14 17] [1 31] [14 21]]] (curve x h sway leaf 1.4))
  (petals (+ -14 sway) -17 7 5 pink t) (petals (+ 1 sway) -31 10 7 pink t) (petals (+ 14 sway) -21 7 6 amber t))
(defmethod thing 23 [_ t sway]                                                   ; Cottage
  (grass 22 8 sway)
  (path [-14 2, -14 -16, 14 -16, 14 2] "#1b1626" (str white "cc") 1.2)
  (path [-19 -15, 0 -32, 19 -15, -19 -15] (str pink "33") pink 1.4)
  (path [-5 2, -5 -9, 5 -9, 5 2] (str amber "aa") amber 1)
  (flare 0 -5 16 amber 0.7)
  (petals 21 -9 5 5 pink t))
(defmethod thing 24 [_ t _]                                                      ; Crystals
  (doseq [[x h a] [[-13 22 -0.3] [0 42 0] [12 28 0.28]]]
    (at [x 3 a]
        (flare 0 (* h -0.5) (* h 0.7) violet (+ 0.4 (* 0.15 (sin (+ t x)))))
        (path [-5 0, -5 (* h -0.75), 0 (- h), 5 (* h -0.75), 5 0] (str pink "33") (if (zero? x) pink violet) 1.3)
        (path [0 0, 0 (- h)] nil (str white "99") 0.8))))
(defmethod thing 33 [_ _ sway] (grass 23 20 sway))                               ; Meadow
(defmethod thing 34 [_ t sway]                                                   ; World tree
  (flare 0 -46 58 leaf 0.35)
  (path [-13 3, -4 -10, -3 -40, 3 -40, 4 -10, 13 3] "#2a1c16" "#d6b08a" 1.2)
  (doseq [[x y r] [[-15 -42 13] [15 -41 13] [0 -58 17]]] (arc (+ x (* sway 0.5)) y r (str leaf "2c") leaf 1.2))
  (dotimes [i 6]
    (lamp (+ -22 (* i 9) sway) (- -40 (* 13 (pow (sin (+ (* i 2.2) (* t 0.4))) 2)) (* (js-mod i 2) 12))
          ([violet amber pink] (js-mod i 3)))))
(defmethod thing 44 [_ t sway]                                                   ; Lanterns
  (doseq [[x h] [[-15 17] [1 33] [15 23]]]
    (curve x h sway (str violet "88") 1.4)
    (lamp (+ x sway) (+ (- (- h) 2) (* (sin (+ (* t 1.4) x)) 2)) violet)))

;; ---------- the planet ----------
(defn- slot-angle "Sunflower order." [i] (- (* i 2.39996) (/ T 4)))
(defonce ^:private grounds (js/Map.))     ; the last few, painted once
(defn- terrain "Dark seas, land in the colour of the square, and craters. A turning planet needs a face." [b n]
  (let [r (rng (+ (* n 613) 41)) color (lights (zone n)) spot (fn [far] (let [a (* T (r)) d (* far (sqrt (r)))] [(+ 256 (* d (cos a))) (+ 256 (* d (sin a)))]))]
    (set! (.-fillStyle b) "#15304c")
    (.fillRect b 0 0 512 512)
    (doseq [[tone more] [["#1f4a63" 13] ["#4a5a50" 3] ["#66705c" -7]]]
      (let [r (rng (+ (* n 613) 41))]    ; the shore, and the same land once more a little smaller
        (set! (.-fillStyle b) tone)
        (.beginPath b)
        (dotimes [_ 5]
          (let [a (* T (r)) d (* 205 (sqrt (r)))]
            (loop [i 0 x (+ 256 (* d (cos a))) y (+ 256 (* d (sin a)))]
              (when (< i 22)
                (let [w (+ 14 (* 26 (r)))]
                  (.moveTo b (+ x w more) y)
                  (.arc b x y (+ w more) 0 T)
                  (recur (inc i) (+ x (* 72 (- (r) 0.5))) (+ y (* 72 (- (r) 0.5)))))))))
        (.fill b)))
    (dotimes [_ 7] (let [[x y] (spot 220) w (+ 60 (* 60 (r)))] (flare x y w color 0.3 w b)))
    (dotimes [_ 16]
      (let [[x y] (spot 225) w (+ 5 (* 24 (r) (r)))]
        (set! (.-fillStyle b) "#00000038")
        (.beginPath b) (.arc b x y w 0 T) (.fill b)
        (set! (.-strokeStyle b) (str ice "30"))
        (set! (.-lineWidth b) 2)
        (.stroke b)))))
(defn- paint-ground "What has grown colours the ground around it, and so do the familiars that look after it." [{:keys [n grown crew]}]
  (let [key (js/JSON.stringify #js [n grown crew])]
    (when-not (.has grounds key)
      (when (> (.-size grounds) 11) (.delete grounds (.. grounds keys next -value)))
      (let [img (new-canvas 512 512) b (.getContext img "2d")]
        (.set grounds key img)
        (doto b (.beginPath) (.arc 256 256 255 0 T) (.clip))
        (terrain b n)
        (.scale b 2 2)
        (let [r (rng (+ (* n 131) 9))]
          (doseq [job jobs k (range 7)]  ; the places are the same for every planet of this square
            (let [a (* T (r)) d (* 112 (sqrt (r))) size (+ 40 (* 46 (r)))]
              (when (< (* k k) (or (aget crew job) 0))
                (flare (+ 128 (* d (cos a))) (+ 128 (* d (sin a))) (* 0.6 size) (colour-of job) 0.3 (* 0.6 size) b)))))
        (each [g grown i]
          (when g
            (let [a (slot-angle i) size (+ 64 (* (.-l g) 9))]
              (doseq [k (distinct [(floor (/ (.-k g) 10)) (js-mod (.-k g) 10)])]
                (flare (+ 128 (* (cos (+ a (* k 0.07))) 104)) (+ 128 (* (sin (+ a (* k 0.07))) 104))
                       size (lights k) (+ 0.4 (* (.-l g) 0.06)) size b)))))))
    (.get grounds key)))

;; ---------- day and night ----------
(defonce ^:private dusk nil)
(defn nightfall "The half of a disc that looks away from the sun lies in the dark. The sun stands at the angle sun." [r sun]
  (when-not dusk
    (set! dusk (new-canvas 256 256))
    (let [b (.getContext dusk "2d") g (.createRadialGradient b 214 128 20 196 128 214)]
      (doseq [[at color] [[0 "#ffe9c03c"] [0.25 "#ffe9c014"] [0.36 "#02040a00"] [0.5 "#02040a70"] [0.64 "#02040ad8"] [1 "#02040af4"]]] (.addColorStop g at color))
      (doto b (.beginPath) (.arc 128 128 127.5 0 T))
      (set! (.-fillStyle b) g)
      (.fill b)))
  (at [0 0 sun] (.drawImage c dusk (- r) (- r) (* 2 r) (* 2 r))))
(defn- daylight "1 at noon, 0 at night, for an angle on the ground." [a sun] (clamp (+ 0.5 (* 1.6 (cos (- a sun)))) 0 1))

(defn- windows "Whoever lives here has a light on at night." [n r crew idle spin sun]
  (let [q (rng (+ (* n 77) 5)) all (reduce #(+ %1 (or (aget crew %2) 0)) idle jobs) w (max 2.2 (/ 1.3 view-scale))]
    (set! (.-fillStyle c) "#ffd98a")
    (saved
     (dotimes [_ (min 60 all)]
       (let [town (floor (* (q) 7)) a (+ (* town 2.4) (* 0.5 (- (q) 0.5))) d (* r (+ 0.45 (* 0.42 (q)))) dark (- 1 (daylight (+ a spin) sun))]
         (when (> dark 0.05)
           (set! (.-globalAlpha c) dark)
           (.fillRect c (- (* d (cos (+ a spin))) (/ w 2)) (- (* d (sin (+ a spin))) (/ w 2)) w w)))))))

(defn- draw-garden [grown r t alpha spin sun]
  (each [g grown i]
    (when g
      (let [e (+ 0.72 (* (.-l g) 0.16))
            t (+ t (* i 1.9))]
        (at [0 0 (+ (slot-angle i) spin (/ PI 2))]
            (*! (.-globalAlpha c) (* alpha (+ 0.45 (* 0.55 (daylight (+ (slot-angle i) spin) sun)))))
            (.translate c 0 (- r))
            (.scale c e e)
            (thing (.-k g) t (* (sin (* t 1.1)) 2)))))))

(defn- draw-stream "The light that was brought home streams in." [r]
  (let [gap (- (wealth) (.-shown home))]
    (when (> gap 1)
      (dotimes [i (min 26 gap)]
        (let [k (mod (+ (* age 0.7) (* i 0.37)) 1) a (+ (* i 2.4) k) d (+ r (* (- 1 k) 120)) x (* (cos a) d) y (* (sin a) d)]
          (flare x y 8 "#53eabd" k)
          (diamond x y 2.4 "#80ffd5" true))))))

;; A planet is drawn from what a visitor would know of it, the own one too:
;; {:n square :r radius :sun angle :life glow :grown :crew :idle :gone :moons :firsts}.
(defn- draw-glow "What is seen of a planet that is itself just outside the screen." [{:keys [r life]}]
  (flare 0 0 (* r (+ 1.6 (* life 1.2))) ice (+ 0.25 (* life 0.45))))
(defn- draw-planet "Around the origin of the canvas." [{:keys [n r sun life grown crew idle moons firsts] :as look}]
  (let [t (if less-motion 0 age) spin (if less-motion 0 (spin-of n))]
    (draw-glow look)
    (draw-orbits r t false look)
    ;; Air catches the light on the side of the sun.
    (flare (* r 0.12 (cos sun)) (* r 0.12 (sin sun)) (* r 1.22) ice 0.5)
    (at [0 0 spin] (.drawImage c (paint-ground look) (- r) (- r) (* 2 r) (* 2 r)))
    (nightfall r sun)
    ;; The savings glow from inside.
    (flare (* r -0.28 (cos sun)) (* r -0.28 (sin sun)) (* r 0.7) "#80ffd5" (+ 0.1 (* life 0.4) (* 0.05 (sin (* t 1.3)))))
    (windows n r crew idle spin sun)
    (arc 0 0 r nil (str ice "38") 1.3)
    (arc 0 0 r nil (str ice "d0") 1.6 (- sun 1.35) (+ sun 1.35))
    (let [alpha (clamp (- (* view-scale 12) 0.6) 0 1)] (when (pos? alpha) (draw-garden grown r t alpha spin sun)))
    (draw-orbits r t true look)
    ;; First light of another sun stays in orbit, further out than the moons.
    (each [s suns k]
      (when (pos? (bit-and firsts (bit-shift-left 1 k)))
        (let [a (+ (* k 2.1) (circling r (+ r 84) t)) mx (* (cos a) (+ r 84)) my (* (sin a) (+ r 84))]
          (flare mx my 24 (.-tint s) 0.9)
          (glitter c mx my 11 (.-tint s)))))
    ;; Relics became moons.
    (each [grade moons i]
      (let [a (+ (circling r (+ r 64) t) (/ (* i T) 8)) color (tint grade)
            mx (* (cos a) (+ r 64)) my (* (sin a) (+ r 64))]
        (flare mx my 11 color 0.7)
        (arc mx my 2.6 color)))))

(defn- in-view "Draws at q, a place seen from this square, if a planet of the square n is to be seen there." [{:keys [n r] :as look} q more]
  (let [size (* view-scale span) x (sx (.-x q)) y (sy (.-y q)) own (= n stage)]
    (when-not (or (< size (if own 150 170)) (edge x y (* r -2.9 view-scale)))
      (saved
       (set! (.-globalAlpha c) (* (if own 1 (near 170 300)) (near 150 230)))
       (at [x y 0 view-scale]
           (if (edge x y (* (- (+ r 130)) view-scale)) (draw-glow look) (do (draw-planet look) (when more (more))))))
      true)))
(defn- name-under [name q r color]
  (when (>= (* view-scale span) 260)
    (label name (sx (.-x q)) (+ (sy (.-y q)) (* (+ r 62) view-scale) 10) 12 color "center" 600)))

(defn draw-home []
  (let [q (away) r (radius) here (at-home)]
    (when (in-view {:n (.-n home) :r r :sun (sunward-from (.-n home) (planet-at (.-n home))) :life (min 1 (/ shards 900)) :grown (.-grown home) :crew (.-crew home)
                                   :idle (idle-count) :gone (if (> along 0.02) (escort-size) 0) :moons (moons-of) :firsts (or (.-suns home) 0)}
                   q (when (and here (not clean)) #(draw-stream r)))
      (when-not here (name-under (.-name home) q r ice)))))

(defn draw-neighbours "The planets of others, as they were seen last." []
  (.forEach looks
            (fn [l]
              (let [q (from-here l) r (.-r l) docked (and guest (= (.-a guest) (.-a l)) (not (adrift)))]
                (when (in-view {:n (.-n l) :r r :sun (sunward-from (.-n l) l) :life (.-life l) :grown (.-grown l) :crew (.-crew l)
                                              :idle (.-idle l) :gone 0 :moons (.-moons l) :firsts (.-firsts l)}
                               q nil)
                  (when-not docked
                    (name-under (name-of l) q r white)
                    (.push taps #js {:x (sx (.-x q)) :y (sy (.-y q)) :r (max 24 (* (+ r 26) view-scale)) :f #(fly-there l)})))))))

(defn- star "On the far map a planet is a star, as bright as it is rich." [q light name]
  (let [x (sx (.-x q)) y (sy (.-y q))
        shine (+ 13 (* 9 (log2 (+ 1 (/ light 25)))))
        w (* shine (clamp (+ 0.4 (/ (* view-scale span) 30)) 0 1))]
    (when-not (edge x y (- w))
      (flare x y (* w 1.6) "#80ffd5" 0.55)
      (flare x y w ice 1)
      (glitter c x y (* w 0.4) "#e8fffb")
      (when (< (* (distance me q) view-scale) 14) (arc x y 13 nil (str ice "88") 1))
      (when name (label name x (+ y (* w 0.35) 17) 12 "#d8fff6" "center" 600))
      true)))
(defn map-home [] (star (away) shards (.-name home))) ; light kept, not light spent
(defn map-neighbours []
  (.forEach looks
            (fn [l]
              (let [q (from-here l)]
                (when (star q (* 700 (.-life l)) (when (> (* view-scale span) 22) (name-of l))) ; from afar names would cover each other
                  (.push taps #js {:x (sx (.-x q)) :y (sy (.-y q)) :r 24 :f #(fly-there l)}))))))

(defn house [x y s color]
  (at [x y 0 s]
      (path [-10 0, 0 -10, 10 0] nil color 2.2)
      (path [-7 -1, -7 9, 7 9, 7 -1] nil color 2)
      (path [-2 9, -2 3, 2 3, 2 9] nil color 1.5)))

(defn- shown-distance [d] (if (>= d 1000) (str (.toFixed (/ d 1000) 1) " km") (str (* (round (/ d 10)) 10) " m")))
(defn way-home "Home is always somewhere on the rim of the screen when it is out of sight." []
  (when-not (at-home)
    (let [q (away) x (sx (.-x q)) y (sy (.-y q)) m 30 top (if compact 92 110) bottom (- H (if compact 132 140))]
      ;; A planet of which a good piece shows needs no arrow.
      (when (and (or (< x 8) (> x (- W 8)) (< y 70) (> y (- H 90))) (edge x y (- 40 (* (radius) view-scale))))
        (let [u (/ W 2) v (/ (+ top bottom) 2) dx (- x u) dy (- y v)
              k (min (/ (- u m) (abs (if (zero? dx) 1 dx))) (/ (- bottom top) 2 (abs (if (zero? dy) 1 dy))))
              px (+ u (* dx k)) py (+ v (* dy k))]
          (at [px py (atan2 dy dx)]
              (flare 0 0 22 ice 0.55)
              (path [15 -5, 21 0, 15 5] nil ice 1.8))
          (house px py 0.8 ice)
          (label (if (adrift) (.-name home) (shown-distance (distance me q)))
                 (clamp px 38 (- W 38)) (+ py (if (> dy (abs dx)) -20 19)) 10.5 ice "center" 600 true)
          (.push taps #js {:x px :y py :r 27 :f #(head-home)}))))))
