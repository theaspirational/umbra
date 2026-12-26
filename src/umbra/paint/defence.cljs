;; SPDX-License-Identifier: MPL-2.0
(ns umbra.paint.defence
  "A wave on the planet, to be read at a glance: where it comes from and when,
  how far the guards reach, what is left of the veil and of the heart, and every
  invader. A friend's planet is drawn the same way from what its owner sends."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [PI T gold white clamp]]
            [umbra.canvas :refer [stones sans flare arc ellipse box label text-width diamond] :refer-macros [saved at path]]
            [umbra.battle :refer [gunner helpers dazed? full?]]
            [umbra.crew :refer [crew-size skill]]
            [umbra.defence :refer [stand wave-line]]
            [umbra.lang :refer [min max abs cos sin round each *!]]
            [umbra.rules :refer [law]]
            [umbra.space :refer [sx sy edge near away radius lights]]
            [umbra.state :refer [c W H age compact less-motion view-scale wave invaders veil fetches embers darts]]))

(def ember "#ff9658")
(def ^:private cream "#efe6cf")
(let [[_ A P _ V] lights]
  (def ^:private aqua A) (def ^:private pink P) (def ^:private violet V))

(defn- struck "A flash on one that was just hit." [q u v s]
  (when (< (- age (.-hit q)) 0.12) (flare u v (* s 2.6) white 0.9)))

(defn- draw-rock
  "A stone with a tail of fire that points back the way it came, and a glowing
  bow on the side of the planet. A tougher one is bigger."
  [q u v z t]
  (let [s (max 6 (* z (cond (= (.-kind q) "boulder") 42 (.-called q) 22 :else (+ 15 (* 1.2 (.-cap q)))))) a (.-a q) l (max 26 (* z 150))
        x (* l (cos a)) y (* l (sin a))]
    (path [u v, (+ u x) (+ v y)] nil (str ember "4d") (* s 1.1))
    (path [u v, (+ u (* 0.55 x)) (+ v (* 0.55 y))] nil (str ember "99") (* s 0.6))
    (path [u v, (+ u (* 0.3 x)) (+ v (* 0.3 y))] nil "#ffe9cf" (max 1.5 (* s 0.28)))
    (flare u v (* s 3) ember 0.9)
    (at [u v (* t (.-spin q) 3)]
        (.drawImage c (aget stones (js-mod (.-i q) 12)) (- s) (- s) (* 2 s) (* 2 s)))
    (arc u v s nil "#ffd9b0" (max 1.3 (* s 0.16)) (+ a PI -1.1) (+ a PI 1.1))
    (when (pos? (.-slow q)) (arc u v (+ s 4) nil (str violet "aa") 1.2))
    (struck q u v s)))

(defn- draw-moth "Two pairs of pale wings. On the ground they are folded, and what it drank glows on it." [q u v z t]
  (let [s (clamp (* z 1.3) (if (.-called q) 0.6 0.42) 1.5)
        drinks (= (.-state q) 1)
        flap (if drinks 0.3 (abs (sin (+ (* t 13) (.-t q)))))
        heading (+ (.-a q) (if (= (.-state q) 2) (/ PI 2) (/ PI -2)))]
    (flare u v (max 9 (* 17 s)) cream 0.5)
    (if (< z 0.09)
      (do (arc u v 2.3 cream)
          (path [(- u 4) (- v (* 3 flap)), u v, (+ u 4) (- v (* 3 flap))] nil (str cream "aa") 1))
      (at [u v heading s]
          (doseq [side [-1 1]]
            (saved
             (.scale c (* side (+ 0.3 (* 0.7 flap))) 1)
             (path [1 -2, 13 -12, 16 -2, 9 3, 1 1] (str cream "55") cream 1)
             (path [1 1, 9 4, 10 11, 4 9, 1 3] (str cream "30") (str cream "cc") 0.9)))
          (ellipse 0 0 2.2 6.5 "#2a2430" cream 0.9)
          (path [-1 -6, -4 -11] nil cream 0.8)
          (path [1 -6, 4 -11] nil cream 0.8)))
    (dotimes [i (min 6 (.-loot q))]
      (let [a (+ (* i 1.05) (* t 3)) d (max 6 (* 10 s))]
        (diamond (+ u (* d (cos a))) (+ v (* d (sin a))) 2.2 "#9dffe2" true)))
    (when (pos? (.-slow q)) (arc u v (max 6 (* 13 s)) nil (str violet "99") 1))
    (struck q u v (max 4 (* 9 s)))))

(defn- health "How much of a tough one is left." [q u v s]
  (when (< 0 (.-hp q) (.-cap q))
    (arc u v s nil "#ffffff30" 2 (- (* PI 0.75)) (- (* PI 0.25)))
    (arc u v s nil "#ffd27a" 2 (- (* PI 0.75)) (+ (- (* PI 0.75)) (* PI 0.5 (/ (.-hp q) (.-cap q)))))))

(def ^:private rose "#ff7fa8")
(defn- draw-hornet "Slender, with a bright tail that points at the planet." [q u v z t]
  (let [s (clamp (* z 1.9) 0.6 1.7) beat (abs (sin (+ (* t 19) (.-t q))))]
    (flare u v (* 24 s) rose 0.55)
    (at [u v (- (.-a q) (/ PI 2)) s]
        (doseq [side [-1 1]]
          (path [(* side 2) 2, (* side (+ 9 (* 4 beat))) (+ 10 (* 3 beat)), (* side 13) 3, (* side 3) -1] (str rose "40") (str rose "dd") 1))
        (path [0 9, 3.4 2, 2 -5, 0 -13, -2 -5, -3.4 2, 0 9] "#2a1420" rose 1.2)
        (path [-2.6 1, 2.6 1] nil "#ffd27a" 1.4)
        (path [-2 -3, 2 -3] nil "#ffd27a" 1.2)
        (flare 0 -13 7 "#ffd27a" 0.9))
    (health q u v (* 19 s))
    (struck q u v (* 11 s))))

(defn- draw-sting [q u v z]
  (let [l (max 9 (* z 40)) x (* l (cos (.-a q))) y (* l (sin (.-a q)))]
    (path [u v, (+ u x) (+ v y)] nil (str rose "88") 3)
    (path [u v, (+ u (* 0.6 x)) (+ v (* 0.6 y))] nil "#fff0f4" 1.6)
    (flare u v 11 rose 0.9)))

(defn- draw-queen "Four broad wings with an eye on each, and a crown of light." [q u v z t]
  (let [s (clamp (* z 6.4) 1.5 5) flap (+ 0.72 (* 0.28 (sin (* t 4.2)))) gold "#ffd27a"]
    (flare u v (* 34 s) gold 0.42)
    (at [u v (- (.-a q) (/ PI 2)) s]
        (doseq [side [-1 1]]
          (saved
           (.scale c (* side flap) 1)
           (path [1 3, 12 13, 22 9, 19 -1, 8 -3, 1 0] "#4a2f58e0" gold 0.7)
           (path [1 0, 12 -4, 15 -12, 7 -13, 1 -3] "#37254ce0" gold 0.6)
           (arc 14.5 5.5 3 "#120a1a" "#9df6ff" 0.7)
           (arc 14.5 5.5 1.2 "#9df6ff")
           (arc 9 -8.4 1.7 "#120a1a" (str gold "cc") 0.6)))
        (ellipse 0 0 2.6 9 "#1d1420" gold 0.8)
        (doseq [i [-1 0 1]] (path [(* i 1.2) 8, (* i 3.4) (- 14 (* 1.6 (abs i)))] nil gold 0.8) (arc (* i 3.4) (- 14.4 (* 1.6 (abs i))) 0.8 "#fff6dd")))
    (health q u v (* 25 s))
    (struck q u v (* 14 s))))

(defn- draw-comet "It passes by with a gift inside." [q u v z t]
  (let [a (js/Math.atan2 (- (.-vy q)) (- (.-vx q))) l (max 34 (* z 190)) x (* l (cos a)) y (* l (sin a))]
    (doseq [[k w alpha] [[1 5 "30"] [0.7 3.4 "66"] [0.4 2 "cc"]]]
      (path [u v, (+ u (* k x)) (+ v (* k y))] nil (str "#9df6ff" alpha) w))
    (flare u v 26 "#9df6ff" 0.9)
    (at [u v (* t 1.6)]
        (path [0 -8, 7 -2, 4 7, -4 7, -7 -2, 0 -8] "#0d3a44" "#d9fdff" 1.5)
        (diamond 0 0 3 "#fff3d0" true))
    (health q u v 14)
    (struck q u v 7)))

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
         (when-not (edge u v (if (= (.-kind q) "queen") -150 -60))
           (case (.-kind q)
             ("rock" "boulder") (draw-rock q u v z t)
             "hornet" (draw-hornet q u v z t)
             "sting" (draw-sting q u v z)
             "queen" (draw-queen q u v z t)
             "comet" (draw-comet q u v z t)
             (draw-moth q u v z t)))))
     (draw-fighters x y z t scene))))
(defn draw-siege "The wave around the planet, and one around a friend's. The bolts of the guards come over it." []
  (let [seen (near 150 230)]
    (when (pos? seen)
      (when-let [s (own-scene)] (draw-scene s seen))
      (when-let [s (friend-scene)] (draw-scene s seen)))))

(defn draw-wave-line "One line about the wave, under the top of the screen, wherever the spirit is." []
  (when-let [s (wave-line)]
    (set! (.-font c) (str "600 12px " sans))
    (let [w (+ (text-width s) 42) x (/ W 2) y (cond (< H 500) 100 compact 112 :else 130) left (- x (/ w 2))]
      (box left (- y 13) w 26 13 "#1c0f0aeb" (str ember "a0"))
      (at [(+ left 15) y (* 0.4 (if less-motion 0 age))]
          (path [-5 -1, -1 -5, 4 -3, 5 2, 0 5, -4 3] (str ember "55") ember 1.3))
      (label s (+ x 9) (+ y 0.5) 12 "#ffe6d2" "center" 600))))
