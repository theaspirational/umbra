;; SPDX-License-Identifier: MPL-2.0
(ns umbra.familiar
  "The small golden companion. It breaks asteroids, tends creatures and turns on
  raiders, all by itself."
  (:refer-clojure :exclude [min])
  (:require [umbra.battle :as battle]
            [umbra.belt :refer [belt handfuls left-by load-up cheer chip]]
            [umbra.growth :refer [earn]]
            [umbra.lang :refer [min cos sin exp floor round each each-back +! put! sets!]]
            [umbra.rules :refer [familiar-law pull-law decide]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance zone square-rule place-fact]]
            [umbra.state :refer [me wisp stage age moved less-motion cargo hunters drops sparks shots
                                 beam next-fire port novice?]]))

(defn swing "One step of the companion w around its spirit p: a damped spring." [w p q dt]
  (let [dx (- (* 49 (cos q)) (* (.-vx p) 0.076))
        dy (- (* 39 (sin q)) (* (.-vy p) 0.076))]
    (+! (.-vx w) (* (- (* (- dx (.-dx w)) 19) (* 8.4 (.-vx w))) dt))
    (+! (.-vy w) (* (- (* (- dy (.-dy w)) 19) (* 8.4 (.-vy w))) dt))
    (+! (.-dx w) (* (.-vx w) dt))
    (+! (.-dy w) (* (.-vy w) dt))
    (set! (.-x w) (+ (.-x p) (.-dx w)))
    (set! (.-y w) (+ (.-y p) (.-dy w)))))

(defn wander "Yours flies along." [dt] (swing wisp me (* age 0.61) dt))

;; ---------- work ----------
(defn strike "One hit on a raider, from the companion or from a guard at home." [q]
  (if-let [won (first (:beaten (decide [:struck {:strength (.-hp q) :loot (.-loot q)}] (place-fact))))]
    (let [gain (round (:light won)) k (min (round (:pieces won)) gain)]
      (.splice hunters (.indexOf hunters q) 1)
      (dotimes [i k]
        (.push drops #js {:n stage :x (.-x q) :y (.-y q) :vx (* 150 (cos (* i 2.4))) :vy (* 150 (sin (* i 2.4))) :start age
                          :v (+ (floor (/ gain k)) (if (< i (js-mod gain k)) 1 0))}))
      (dotimes [i 13]
        (.push sparks #js {:n stage :x (.-x q) :y (.-y q) :vx (* 220 (cos (* i 2.4))) :vy (* 220 (sin (* i 2.4))) :start age :f i}))
      (.push shots #js {:x (.-x q) :y (.-y q) :r 150 :max 0.8 :life 0.8 :col (.-col q)})
      (say-line (if (pos? (.-loot q)) "You took your light back" "Raider driven off") 2)
      (bell 330 0.8)
      (bell 494 1 0.1)
      (earn "raider" (.-cap q) "spirit"))
    (set! (.-hp q) (dec (.-hp q)))))

(defn fight-back "The familiar turns on a raider before it goes on mining." []
  (let [{:keys [reach pause]} (:fight familiar-law)
        q (let [near (volatile! nil) gap (volatile! reach)]
            (each [h hunters] (let [d (distance h me)] (when (< d @gap) (vreset! gap d) (vreset! near h))))
            @near)]
    (when q
      (sets! next-fire (+ age (/ pause battle/keen))
             beam #js {:n stage :x (.-x wisp) :y (.-y wisp) :p q :t age})
      (bell (+ 220 (* (.-hp q) 14)) 0.18)
      (strike q)
      true)))

(defn- nearest-prey [list reach]
  (let [near (volatile! nil) gap (volatile! reach)]
    (each [q list]
      (when (and (zero? (.-hp q)) (>= age (.-reset q))) (set! (.-hp q) (.-cap q)))
      (when (pos? (.-hp q))
        (let [d (distance me q)] (when (< d @gap) (vreset! gap d) (vreset! near q)))))
    @near))

(defn- work "Hits a rock, or tends a creature." [p kind]
  (set! beam #js {:n stage :x (.-x wisp) :y (.-y wisp) :p p :t age})
  (if (zero? kind)
    (do (chip p) (bell (+ 138 (* 18 (.-hp p))) 0.22))
    (let [{:keys [pieces energy]} (left-by "creature" 1 p)]
      (put! p hp 0, reset (+ age (:back (square-rule (.-n p)))), flash (+ age 1.2))
      (bell (+ 440 (* kind 110)) 1.1)
      (cheer energy)
      (doseq [[i v] (map-indexed vector (handfuls pieces))]
        (.push drops #js {:n (.-n p) :x (.-x p) :y (.-y p) :vx (* 70 (cos (* i 2.1))) :vy (* 70 (sin (* i 2.1))) :start age :v v})))))

(defn- gather "Pieces drift, come closer and are caught. Gives the light picked up." [dt]
  (let [picked (volatile! 0)]
    (each-back [q drops i]
      (let [life (- age (.-start q))]
        (cond
          (> life 38) (.splice drops i 1)
          (.-loose q) nil                ; knocked off the planet in a wave: it goes back there, see defence.cljs
          (= (.-n q) stage)
          (let [d (distance q me)
                reach (* battle/grasp (:reach (if (pos? (.-v q)) (:stolen pull-law) (:light pull-law))))
                take (and (> life 0.24) (< d reach))
                k (exp (* (- dt) (if take 8 3.1)))]
            (set! (.-vx q) (* (.-vx q) k))
            (set! (.-vy q) (* (.-vy q) k))
            (when take
              (+! (.-vx q) (* (- (.-x me) (.-x q)) dt 108))
              (+! (.-vy q) (* (- (.-y me) (.-y q)) dt 108)))
            (if (and take (< d 26))
              (do (.splice drops i 1) (vreset! picked (+ @picked (if (pos? (.-v q)) (.-v q) 1))))
              (do (+! (.-x q) (* (.-vx q) dt)) (+! (.-y q) (* (.-vy q) dt))))))))
    @picked))

(defn mining [dt]
  ;; The very first light is one that the player flew to.
  (when (and (or moved less-motion (>= age 2.1)) (not (and (pos? port) (novice?))))
    (let [list (belt stage) kind (zone stage)]
      (when (and (>= age next-fire) (not (fight-back)))
        (let [{:keys [reach pause]} (if (zero? kind) (:mine familiar-law) (:tend familiar-law))
              p (nearest-prey list reach)]
          (set! next-fire (+ age (if p pause 0.12)))
          (when p (work p kind))))
      (let [picked (gather dt)]
        (when (pos? picked)
          (load-up "light" picked)
          (bell ([660 784 880 988 1175] (js-mod cargo 5)) 0.34))))))
