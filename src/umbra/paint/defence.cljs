;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.defence
  "A wave on the planet, to be read at a glance: where it comes from and when,
  how far the guards reach, what is left of the veil and of the heart, and every
  invader. A friend's planet is drawn the same way from what its owner sends."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [PI T gold white clamp]]
            [umbra.canvas :refer [stones sans flare arc ellipse box label text-width diamond] :refer-macros [saved at path]]
            [umbra.battle :refer [gunner helpers dazed? full? foe-of trait apart-from on-weak? crack-of knot-of knot-from tail-of]]
            [umbra.crew :refer [crew-size skill]]
            [umbra.defence :refer [stand wave-line dancing]]
            [umbra.lang :refer [min max abs cos sin round each *!]]
            [umbra.rules :refer [law]]
            [umbra.space :refer [sx sy edge near away radius lights]]
            [umbra.state :refer [c W H age compact less-motion view-scale wave invaders veil fetches embers darts]]))

(def ember "#ff9658")
(let [[_ A P _ V] lights]
  (def ^:private aqua A) (def ^:private pink P) (def ^:private violet V))

(def ^:private gold-soft "#ffd27a")       ; soft: strike here
(def ^:private rose "#ff7fa8")            ; this will strike you, or the planet
(def ^:private steel "#9fc4e8")           ; hard
(defn- pulse [speed] (if less-motion 0.8 (+ 0.7 (* 0.3 (sin (* age speed))))))

(defn- struck "A flash on one that was just hit: white, gold on the weak spot, and only a glint on a shell." [q u v s]
  (when (< (- age (.-hit q)) 0.12)
    (cond (.-weakly q) (do (flare u v (* s 4) gold-soft 1) (arc u v (* s 1.5) nil "#fff3d0" 2))
          (.-dull q) (arc u v (* s 1.15) nil (str steel "dd") 1.6)
          :else (flare u v (* s 2.6) white 0.9))))

(defn- opening
  "The side from which one is soft, as a piece of a golden ring. It is brighter
  while the own spirit is there. So a player sees where to fly, without a word."
  [q u v r angle wide]
  (let [here (and (< (apart-from gunner q) 340) (on-weak? q (.-x gunner) (.-y gunner))) k (pulse 5)]
    (saved
     (*! (.-globalAlpha c) (if here 1 (* 0.62 k)))
     (arc u v (+ r 8) nil (str gold-soft (if here "66" "38")) 12 (- angle wide) (+ angle wide))
     (arc u v (+ r 15) nil gold-soft (if here 2.4 1.4) (- angle wide) (+ angle wide)))))

(defn- draw-rock
  "A stone with a tail of fire that points back the way it came, and a glowing
  bow on the side of the planet. A tougher one is bigger."
  [q u v z t]
  (let [s (max 6 (* z (cond (= (.-kind q) "boulder") 46 (.-called q) 22 :else (+ 15 (* 1.2 (.-cap q)))))) a (.-a q) l (max 26 (* z 150))
        x (* l (cos a)) y (* l (sin a))]
    (path [u v, (+ u x) (+ v y)] nil (str ember "4d") (* s 1.1))
    (path [u v, (+ u (* 0.55 x)) (+ v (* 0.55 y))] nil (str ember "99") (* s 0.6))
    (path [u v, (+ u (* 0.3 x)) (+ v (* 0.3 y))] nil "#ffe9cf" (max 1.5 (* s 0.28)))
    (flare u v (* s 3) ember 0.9)
    (at [u v (* t (.-spin q) 3)]
        (.drawImage c (aget stones (js-mod (.-i q) 12)) (- s) (- s) (* 2 s) (* 2 s)))
    (if-not (= (.-kind q) "boulder")
      (arc u v s nil "#ffd9b0" (max 1.3 (* s 0.16)) (+ a PI -1.1) (+ a PI 1.1))
      (let [b (crack-of q)]
        (at [u v b (/ s 12)]
            (flare 9 0 9 gold-soft (pulse 6))
            (path [12 -3, 6 -1, 8 2, 1 0, 4 4] nil "#fff0c2" 1.7)
            (path [12 -3, 6 -1, 8 2, 1 0] nil gold-soft 0.9))
        (opening q u v s b (.-wide (foe-of "boulder")))))
    (when (pos? (.-slow q)) (arc u v (+ s 4) nil (str violet "aa") 1.2))
    (struck q u v s)))

(defn- slowed [q u v s] (when (pos? (.-slow q)) (arc u v s nil (str violet "99") 1)))
(defn- health "How much of a tough one is left." [q u v s]
  (when (< 0 (.-hp q) (.-cap q))
    (let [w (* 0.7 s) y (+ v s 2)]
      (path [(- u w) y, (+ u w) y] nil "#ffffff38" 2.4)
      (path [(- u w) y, (+ u (* w (- (* 2 (/ (.-hp q) (.-cap q))) 1))) y] nil "#8fe3a4" 2.4))))

;; Each of these is painted with its back to the right, and turned to where it is.
(defn- draw-burr "A dry seed with hooks. When it dives, the hooks lie back and it glows." [q u v z t]
  (let [s (clamp (* z 1.6) 0.72 1.5) dives (= (.-state q) 3) green "#b9d98a" color (if dives rose green)]
    (flare u v (* 15 s) color (if dives 0.8 0.35))
    (at [u v (if dives (.-a q) (+ (.-t q) (* t 0.5))) s]
        (dotimes [i 7]
          (let [a (if dives (* (- i 3) 0.42) (* i (/ T 7))) x (cos a) y (sin a) l (if dives 15 11)]
            (path [(* 5 x) (* 5 y), (* l x) (* l y), (- (* l x) (* 3.4 y)) (+ (* l y) (* 3.4 x))] nil color 1.3)))
        (arc 0 0 5.6 "#232a18" color 1.3)
        (arc 0 0 1.8 (if dives "#ffe3ea" "#e9f7c8")))
    (slowed q u v (* 14 s))
    (struck q u v (* 9 s))))

(defn- draw-sipper "A straw in front, a sack behind. The sack swells with what it drinks." [q u v z t]
  (let [s (clamp (* z 1.4) 0.55 1.5) drinks (= (.-state q) 1) full (min 6 (.-loot q)) r (+ 6.5 (* 0.75 full)) leaves (= (.-state q) 2)]
    (flare (+ u (* 9 s (cos (.-a q)))) (+ v (* 9 s (sin (.-a q)))) (* s (+ 16 (* 2 full))) (if (pos? full) "#9dffe2" gold-soft) (* 0.6 (pulse (if drinks 9 4))))
    (at [u v (+ (.-a q) (if leaves PI 0)) s]
        (path [-16 0, -4 0] nil (if drinks "#9dffe2" "#d9c7ff") (if drinks 2.4 1.5))
        (doseq [y [-1 1]] (path [-3 (* 3 y), -8 (* 8 y), (- -12 (* 1.5 (if leaves 0 (sin (+ (* t 7) (.-t q)))))) (* 6 y)] nil "#d9c7ff" 1.2))
        (arc (+ 2 r) 0 r (if (pos? full) "#2f8f7ce0" "#5a4520e0") gold-soft 1.5)
        (ellipse -1 0 5 4 "#2a2140" "#d9c7ff" 1.2)
        (arc -3 0 1.2 "#ffffff"))
    (slowed q u v (* 15 s))
    (struck q u v (* 9 s))))

(defn- draw-shell "A plate in front that no dart gets through, and a bare glowing back." [q u v z t]
  (let [s (clamp (* z 2.2) 0.86 1.9) step (if less-motion 0 (* 1.2 (sin (+ (* t 5) (.-t q)))))]
    (opening q u v (* 15 s) (.-a q) (.-wide (foe-of "shell")))
    (at [u v (.-a q) s]
        (flare 7 0 17 gold-soft (* 0.8 (pulse 5)))
        (doseq [y [-1 1]] (path [2 (* 9 y), (+ 7 (* step y)) (* 14 y), (+ 12 (* step y)) (* 13 y)] nil steel 1.6))
        (path [-6 -11, 5 -10, 11 -4, 11 4, 5 10, -6 11] "#101a28" "#5d7d9c" 1.2)
        (arc 7 0 4 "#ffe9b0" gold-soft 1.6)
        (path [-3 -17, -11 -12, -15 0, -11 12, -3 17, -6 9, -8 0, -6 -9] "#3c5672" steel 1.5)
        (path [-9 -9, -11.5 0, -9 9] nil "#dff0ff" 1.2))
    (slowed q u v (* 20 s))
    (health q u v (* 25 s))
    (struck q u v (* 13 s))))

(defn- draw-squint "A lid that opens for a moment. While it is open it is soft, and it aims." [q u v z t]
  (let [s (clamp (* z 1.9) 0.68 1.7) open (= (.-state q) 1) front (+ (.-a q) PI)]
    (when open
      (let [l (max 60 (* z 260))]
        (.setLineDash c #js [2 5])
        (path [u v, (+ u (* l (cos front))) (+ v (* l (sin front)))] nil (str rose "aa") 1.3)
        (.setLineDash c #js []))
      (opening q u v (* 13 s) front (min 0.9 (.-wide (foe-of "squint")))))
    (flare u v (* 22 s) rose (if open 0.7 0.35))
    (at [u v (.-a q) s]
        (doseq [y [-1 1]]
          (path [4 (* 7 y), (+ 13 (if less-motion 0 (* 2 (sin (+ (* t 9) (.-t q)))))) (* 13 y), 9 (* 4 y)] (str rose "44") rose 1.1))
        (arc 0 0 10 "#2a1420" rose 1.5)
        (if open
          (do (ellipse -3 0 5.5 7.5 "#fff6dd" gold-soft 1.6) (ellipse -5 0 2.4 4.2 "#7a2440" nil 1))
          (do (path [-9 -4, -4 -1.6, -3 0, -4 1.6, -9 4] nil rose 1.6)
              (doseq [y [-5 -2 2 5]] (path [-9 y, -12.5 (* 1.35 y)] nil rose 1.1)))))
    (slowed q u v (* 15 s))
    (health q u v (* 19 s))
    (struck q u v (* 11 s))))

(defn- draw-sting [q u v z]
  (let [l (max 9 (* z 40)) x (* l (cos (.-a q))) y (* l (sin (.-a q)))]
    (path [u v, (+ u x) (+ v y)] nil (str rose "88") 3)
    (path [u v, (+ u (* 0.6 x)) (+ v (* 0.6 y))] nil "#fff0f4" 1.6)
    (flare u v 11 rose 0.9)))

(defn- draw-murk "A piece of the dark. Only two eyes and a thin edge are seen of it, until light falls on it. Then it is solid." [q u v z t]
  (let [s (clamp (* z 1.9) 0.7 1.7) lit (odd? (.-state q)) clings (> (.-state q) 1)]
    (when lit (flare u v (* 26 s) gold-soft (* 0.55 (pulse 6))))
    (at [u v (.-a q) s]
        (saved
         (*! (.-globalAlpha c) (if lit 1 0.5))
         (doseq [y [-7 0 7]]
           (let [w (if less-motion 0 (* 3 (sin (+ (* t 4) y (.-t q)))))]
             (if clings
               (path [-4 (* 0.7 y), -14 (+ y w), -19 (* 1.2 y)] nil (if lit gold-soft rose) 2)
               (path [6 (* 0.8 y), 13 (+ y w), 19 (- y w)] nil "#8f7be0" 1.6))))
         (path [-10 0, -7 -8, 2 -10, 9 -5, 7 0, 9 5, 2 10, -7 8, -10 0] (if lit "#3b2d6e" "#05030a") (if lit "#ffe9b0" "#8f7be0") (if lit 1.8 1.1)))
        (doseq [y [-3 3]] (ellipse -4.5 y 1.9 1.3 (if lit "#fff6dd" rose) nil 1)))
    (slowed q u v (* 15 s))
    (when lit (health q u v (* 19 s)))
    (struck q u v (* 11 s))))

(defn- draw-grudge "It flies at the spirit with a fuse that burns behind it. The dotted ring is how far its end reaches." [q u v z t]
  (let [s (clamp (* z 1.8) 0.7 1.6) tail (tail-of q) beat (pulse 11)]
    (saved
     (.setLineDash c #js [2 7])
     (arc u v (* z (trait "blast")) nil (str rose "55") 1)
     (.setLineDash c #js []))
    (at [u v tail s]
        (flare 15 0 15 gold-soft beat)
        (path [6 -5, 25 (* 3 beat), 6 5] (str gold-soft "aa"))
        (path [6 -2.5, 17 (* -2 beat), 6 2.5] "#fff6dd")
        (flare 0 0 19 rose 0.6)
        (arc 0 0 9 "#4a1526" rose 1.7)
        (doseq [y [-1 1]]
          (path [-8 (* 1 y), -3 (* 5.5 y)] nil "#ffe3ea" 1.7)
          (arc -4.5 (* 1.9 y) 1.2 "#ffe3ea")))
    (slowed q u v (* 13 s))
    (health q u v (* 17 s))
    (struck q u v (* 10 s))))

(defn- draw-thicket "Brambles in a ball, held together by three glowing knots. Burrs grow in it." [q u v z t]
  (let [s (clamp (* z 6.2) 1.7 5) knots (or (.-knots q) #js [1 1 1]) wide (.-wide (foe-of "thicket")) turn (knot-of q 0)]
    (flare u v (* 26 s) "#6f8f4a" 0.4)
    (at [u v turn s]
        (arc 0 0 9.5 "#141a10f0" "#4f6238" 0.8)
        (dotimes [i 6]
          (saved
           (.rotate c (* i (/ PI 6)))
           (ellipse 0 0 13 (+ 4 (* 1.6 (js-mod i 3))) nil (aget #js ["#7f9a58" "#5f7a42" "#96ad6b"] (js-mod i 3)) 0.9)
           (doseq [x [-13 13]] (path [x 0, (* 1.3 x) 1.6, x 1.4] nil "#b9d98a" 0.7)))))
    (dotimes [i 3]
      (let [a (knot-of q i) x (+ u (* 13 s (cos a))) y (+ v (* 13 s (sin a)))]
        (if (pos? (aget knots i))
          (do (flare x y (* 7 s) gold-soft (pulse 5)) (arc x y (* 2.7 s) "#ffe9b0" "#fff6dd" 1.6)
              (when (and (< (apart-from gunner q) 340) (= i (knot-from q (.-x gunner) (.-y gunner)))) (arc u v (* 19 s) nil gold-soft 2.4 (- a wide) (+ a wide))))
          (arc x y (* 2 s) "#1a1d16" "#5a5f50" 1))))
    (slowed q u v (* 20 s))
    (health q u v (* 22 s))
    (struck q u v (* 11 s))))

(defn- draw-butterfly "Warm wings. Until somebody comes for it, a gift hangs below." [q u v s heading t]
  (let [flap (if less-motion 0.8 (abs (sin (+ (* t 7) (.-t q))))) gives (zero? (.-state q))]
    (when gives (flare u v (* 34 s) "#ffe9b0" (* 0.6 (pulse 3))))
    (at [u v heading s]
        (doseq [side [-1 1]]
          (saved
           (.scale c (* side (+ 0.35 (* 0.65 flap))) 1)
           (path [1 -1, 8 -13, 17 -14, 19 -6, 11 1, 1 2] "#ff9bc1d0" "#ffe3ea" 1.1)
           (path [1 2, 11 3, 15 9, 9 15, 3 9] "#8fe9ffd0" "#e4fbff" 1)
           (arc 13 -8 2.4 "#fff3d0")
           (arc 9 8 1.6 "#fff3d0")))
        (ellipse 0 1 1.7 7 "#5b3a55" "#fff3d0" 0.8)
        (doseq [x [-1 1]] (path [(* 0.6 x) -6, (* 4 x) -12] nil "#fff3d0" 0.9)))
    (when gives
      (let [y (+ v (* s 25))]
        (path [u (+ v (* s 7)), u (- y 5)] nil "#fff3d0aa" 1)
        (diamond u y (* 4.6 s) "#fff3d0" true)
        (arc u y (* s (+ 8 (* 2 (pulse 4)))) nil "#ffe9b0" 1.4)))))

(defn- draw-dance "A planet that was held has guests: butterflies, for a while." [x y z r]
  (let [left (- dancing age)]
    (when (pos? left)
      (saved
       (*! (.-globalAlpha c) (clamp (min (* 0.5 left) (- 16 left)) 0 1))
       (dotimes [i 5]
         (let [t (if less-motion 0 age) a (+ (* i 1.257) (* t 0.35 (if (even? i) 1 -1))) d (max (+ 26 (* 5 i)) (* z (+ r 60 (* 24 (sin (+ (* t 1.1) (* i 2)))) (* 14 i))))]
           (draw-butterfly #js {:t i :state 1} (+ x (* d (cos a))) (+ y (* d (sin a))) (clamp (* z 0.9) 0.5 1) (* 0.5 (sin (+ t i))) t)))))))

(defn- draw-ember [e u v t]
  (case (.-kind e)
    "spark" (do (flare u v 9 "#ffe08a" 0.7) (diamond u v 2.7 "#ffe9b0" true))
    (let [kind (.-kind e) color (case kind "mend" "#80ffd5" "fan" "#9df6ff" "#bfafff") p (+ 11 (* 1.2 (sin (* t 5))))]
      (flare u v 30 color 0.75)
      (arc u v p "#071420e0" color 1.6)
      (at [u v]
          (case kind
            "mend" (do (path [-5 0, 5 0] nil color 2.2) (path [0 -5, 0 5] nil color 2.2))
            "fan" (doseq [x [-5 0 5]] (path [0 5, x -5] nil color 1.6))
            (do (path [-5 -3, 5 -3] nil color 1.7) (path [-3 1, 3 1] nil color 1.7) (path [-1 5, 1 5] nil color 1.7)))))))

(defn- draw-heart "One arc for each hit that the planet takes. When the last one is gone, so is what was at stake." [x y z r scene]
  (let [n (.-full (.-wave scene)) h (.-heart (.-wave scene))]
    (when (pos? n)
      (let [far (max 14 (* z (+ r 9))) step (/ T n) hurt (clamp (- 1 (* 1.6 (- age (.-fall (.-wave scene))))) 0 1) low (<= h (max 2 (* 0.25 n)))
            color (if low "#ff8a6a" "#80ffd5") beat (if (and low (not less-motion)) (+ 0.75 (* 0.25 (sin (* age 7)))) 1)]
        (when (and (pos? hurt) (pos? (.-fall (.-wave scene)))) (flare x y (* far 2) "#ff5a4a" hurt))
        (dotimes [i n]
          (let [a (+ (* i step) (/ PI -2) (* step 0.12)) b (+ (* (inc i) step) (/ PI -2) (* step -0.12))]
            (saved
             (when (< i h) (*! (.-globalAlpha c) beat))
             (arc x y far nil (if (< i h) color "#ffffff22") (if (< i h) (max 3 (* z 9)) 1.4) a b))))))))

(defn- draw-fighters "Darts, a ring of sparks around the own spirit, and stars around whoever was stung." [x y z t scene]
  (each [d (.-darts scene)]
    (let [u (+ x (* z (.-x d))) v (+ y (* z (.-y d))) k (* z 0.034)]
      (when-not (edge u v -9)
        (path [u v, (- u (* k (.-vx d))) (- v (* k (.-vy d)))] nil "#72f3ff66" 5)
        (path [u v, (- u (* k (.-vx d))) (- v (* k (.-vy d)))] nil "#eafdff" 2.2))))
  (each [s (.-shooters scene)]
    (let [u (+ x (* z (.-x s))) v (+ y (* z (.-y s))) own (identical? s gunner)]
      (when-not (edge u v -20)
        (when (full? s) (arc u v 21 nil "#ffe9b0aa" 1.4))
        (when-not own (arc u v 17 nil "#80ffd566" 1.2))
        (when (dazed? s)
          (dotimes [i 3] (let [a (+ (* t 6) (* i (/ T 3)))] (diamond (+ u (* 17 (cos a))) (+ v (* 7 (sin a)) -13) 2.4 rose true))))))))

(defn- draw-veil "One arc for each hit it takes. Those that are spent are only dotted." [x y z r t wave veil]
  (let [n (.-whole wave)]
    (when (pos? n)
      (let [far (* z (+ r 22)) step (/ T n) gap (min 0.1 (* step 0.18))]
        (when (pos? veil) (flare x y (* far 1.3) pink 0.12))
        (dotimes [i n]
          (let [a (+ (* i step) (* t 0.12) gap) b (- (+ (* (inc i) step) (* t 0.12)) gap)]
            (if (< i veil)
              (do (arc x y far nil (str pink "d8") (max 1.5 (* z 4.5)) a b)
                  (arc x y (+ far 3) nil (str pink "50") 1 a b))
              (do (.setLineDash c #js [2 6])
                  (arc x y far nil (str pink "48") 1 a b)
                  (.setLineDash c #js [])))))))))

(defn- draw-warning "Before they are in reach: from where, and in how many seconds." [x y wave]
  (let [wait (- (.-at wave) age)]
    (when (and (pos? wait) (not (.-call wave)))
      (let [a (.-from wave) i (cos a) j (sin a)
            ;; On the rim of the free part of the screen, on their side of the planet.
            far (max 70 (min (cond (pos? i) (/ (- W 34 x) i) (neg? i) (/ (- 34 x) i) :else 1e9)
                             (cond (pos? j) (/ (- H 176 y) j) (neg? j) (/ (- 124 y) j) :else 1e9)))
            u (+ x (* far i)) v (+ y (* far j))
            beat (if less-motion 0 (mod (* age 1.6) 1))]
        (flare u v 30 ember 0.35)
        (at [u v (+ a PI)]               ; they point at the planet
            (dotimes [i 3]
              (let [o (+ (* (- i 1) 9) (* beat 9))]
                (saved
                 (*! (.-globalAlpha c) (clamp (- 1.2 (/ (abs (- o 4)) 13)) 0.15 1))
                 (path [(- o 5) -7, (+ o 2) 0, (- o 5) 7] nil ember 2.3)))))
        (label (str (max 1 (round wait)) " s") u (+ v (if (> (sin a) 0.5) -22 22)) 12 ember "center" 700 true)))))

(defonce friend-scene (fn []))            ; a wave at a friend's planet, see aid.cljs
(defn- own-scene []
  (when wave
    (let [list #js [gunner]]
      (.forEach helpers #(.push list %))
      #js {:own true :p (away) :r (radius) :wave wave :foes invaders :veil veil :fetches fetches :embers embers :darts darts :shooters list
           :reach (cond (zero? (crew-size "guard")) 0 (.-call wave) (min (:edge (first (:arena law))) (skill "guard")) :else (skill "guard")) :lamps (pos? (stand "lamplighter"))})))

(defn- draw-scene [scene seen]
  (let [p (.-p scene) wave (.-wave scene) x (sx (.-x p)) y (sy (.-y p)) z view-scale r (.-r scene) t (if less-motion 0 age)]
    (saved
     (*! (.-globalAlpha c) seen)
     (when-not (edge x y (* z -2200))
       (when (pos? (.-reach scene)) (arc x y (* z (+ r (.-reach scene))) nil (str gold "3c") 1.2))
       (when (.-lamps scene)
         (.setLineDash c #js [3 8])
         (arc x y (* z (+ r (:lamps (first (:siege law))))) nil (str violet "66") 1.1)
         (.setLineDash c #js []))
       (when (.-call wave) (draw-heart x y z r scene))
       (draw-veil x y z r t wave (.-veil scene)))
     (when-not (edge x y 0) (draw-warning x y wave))
     (each [f (.-fetches scene)]
       (saved
        (*! (.-globalAlpha c) (clamp (- 1 (/ (- age (.-t f)) 0.3)) 0 1))
        (path [x y, (+ x (* z (.-x f))) (+ y (* z (.-y f)))] nil aqua 1.6)))
     (each [e (.-embers scene)] (draw-ember e (+ x (* z (.-x e))) (+ y (* z (.-y e))) t))
     (each [q (.-foes scene)]
       (let [u (+ x (* z (.-x q))) v (+ y (* z (.-y q)))]
         (when-not (edge u v (if (= (.-kind q) "thicket") -150 -60))
           (case (.-kind q)
             ("rock" "boulder") (draw-rock q u v z t)
             "burr" (draw-burr q u v z t)
             "sipper" (draw-sipper q u v z t)
             "shell" (draw-shell q u v z t)
             "squint" (draw-squint q u v z t)
             "sting" (draw-sting q u v z)
             "murk" (draw-murk q u v z t)
             "grudge" (draw-grudge q u v z t)
             "thicket" (draw-thicket q u v z t)
             "butterfly" (draw-butterfly q u v (clamp (* z 2) 0.75 1.4) (* 0.5 (sin (+ (* t 1.3) (.-t q)))) t)
             nil))))
     (draw-fighters x y z t scene))))
(defn draw-siege "The wave around the planet, and one around a friend's. The bolts of the guards come over it." []
  (let [seen (near 150 230)]
    (when (pos? seen)
      (when-let [s (own-scene)] (draw-scene s seen))
      (when (> dancing age) (let [p (away)] (saved (*! (.-globalAlpha c) seen) (draw-dance (sx (.-x p)) (sy (.-y p)) view-scale (radius)))))
      (when-let [s (friend-scene)] (draw-scene s seen)))))

(defn draw-wave-line "One line about the wave, under the top of the screen, wherever the spirit is." []
  (when-let [s (wave-line)]
    (set! (.-font c) (str "600 12px " sans))
    (let [w (+ (text-width s) 42) x (/ W 2) y (cond (< H 500) 100 compact 112 :else 130) left (- x (/ w 2))]
      (box left (- y 13) w 26 13 "#1c0f0aeb" (str ember "a0"))
      (at [(+ left 15) y (* 0.4 (if less-motion 0 age))]
          (path [-5 -1, -1 -5, 4 -3, 5 2, 0 5, -4 3] (str ember "55") ember 1.3))
      (label s (+ x 9) (+ y 0.5) 12 "#ffe6d2" "center" 600))))
