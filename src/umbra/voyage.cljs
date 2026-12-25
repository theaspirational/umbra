;; SPDX-License-Identifier: MPL-2.0
(ns umbra.voyage
  "The way to another sun and back. Between the suns the light on the way burns
  to keep the spirit warm, and nothing slows it down. What that costs is in
  rules/dark.clp, and what waits at each sun in rules/suns.clp."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T clamp]]
            [umbra.helm :refer [steer-to]]
            [umbra.lang :refer [min max abs cos sin asin atan2 hypot sqrt exp ceil each put! sets!]]
            [umbra.lens :refer [home-view]]
            [umbra.rules :refer [suns limits dark-law flight-law]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [span distance gx gy g-x g-y sun-here from-sun out-of planet-at]]
            [umbra.state :refer [me home stage cargo weather voyage homing moved]]))

(defn sun-spot "The middle of a sun, seen from this square." [s]
  #js {:x (* (- (.-x s) (gx stage)) span) :y (* (- (.-y s) (gy stage)) span)})
(defn home-sun "The sun the own planet belongs to." [] (aget suns 0))

;; ---------- what a stretch of dark costs ----------
(defn wind-at "0 at a sun, 1 out in the dark." [out]
  (let [{:keys [from over]} dark-law] (clamp (/ (- out from) (max 1 over)) 0 1)))
(defn- price "The light that burns on so many metres, for one who carries more than enough." [metres load]
  (let [{:keys [from over speed burns share]} dark-law
        pace (:cruise flight-law)
        slow (min (* 2 over) metres)       ; it takes a while to get up to speed, and to slow down
        t (+ (/ (max 0 (- slow from from)) (+ pace (* 0.5 speed))) (/ (- metres slow) (+ pace speed)))]
    (+ (* burns t) (* load (- 1 (exp (* -1 share t)))))))
(defn- dark-between "Metres of dark on the straight way from here to a sun." [s]
  (let [c (sun-spot s) all (distance me c) now (sun-here)
        end (* (.-reach s) span)]
    (if (identical? now s)
      (out-of s (.-x me) (.-y me))
      ;; From within a sun's disc the dark begins where this line leaves it.
      (let [o (sun-spot now) r (* (.-reach now) span)
            u (/ (- (.-x c) (.-x me)) all) v (/ (- (.-y c) (.-y me)) all)
            a (- (.-x me) (.-x o)) b (- (.-y me) (.-y o))
            along (+ (* a u) (* b v))
            inner (- (* r r) (- (+ (* a a) (* b b)) (* along along)))
            leave (if (pos? inner) (max 0 (- (sqrt inner) along)) 0)]
        (max 0 (- all end leave))))))
(defn fare "The light it takes to get to a sun from here." [s] (ceil (price (dark-between s) 0)))

;; ---------- the course ----------
(defn- no-go "How close the way may lead past a sun, in metres." [s]
  (let [{:keys [heat swell pull]} (.-law s) reach (* (.-reach s) span)]
    (max (* reach (+ (* heat (aget limits (.-arm home))) swell 0.02))
         (if (pos? pull) (* reach (max 0.35 (+ 0.15 (.-burden weather)))) 0)
         (+ (.-r s) 300))))

(defn- bend "A way that would lead closer to this spot than r goes around it: the next
  point to steer for, or nothing. From within, out says how straight it leads outward." [spot r q out]
  (let [X (- (.-x me) (.-x spot)) Y (- (.-y me) (.-y spot)) d (hypot X Y)
        to (atan2 (- (.-y q) (.-y me)) (- (.-x q) (.-x me)))
        sun (atan2 (- Y) (- X))
        k (atan2 (sin (- to sun)) (cos (- to sun)))
        half (if (> d r) (asin (/ r d)) out)]
    (when (and (< (abs k) half) (or (< d r) (> (distance me q) (sqrt (- (* d d) (* r r))))))
      (let [a (+ sun (if (neg? k) (- half) half))]
        #js {:x (+ (.-x me) (* 2500 (cos a))) :y (+ (.-y me) (* 2500 (sin a)))}))))

(defn- berth "Metres to keep from the disc of a sun on the way around it: from there on nothing slows a flight." []
  (let [{:keys [from over]} dark-law] (+ from over 200)))
(defn around
  "The way to a place bends around the heat instead of through it. In the dark it
  also goes around the discs of suns on the way, because the dark is faster."
  [q goal]
  (let [best (volatile! nil) gap (volatile! js/Infinity)
        out (> (out-of (sun-here) (.-x me) (.-y me)) 60)]
    (each [s suns]
      (let [spot (sun-spot s) d (distance me spot)
            way (or (when (and out (not (identical? s goal))) (bend spot (+ (* (.-reach s) span) (berth)) q 1.75))
                    (bend spot (no-go s) q (if (pos? (:pull (.-law s))) 2.9 1.75)))]
        (when (and way (< (- d (* (.-reach s) span)) @gap))
          (vreset! gap (- d (* (.-reach s) span)))
          (vreset! best way))))
    (or @best q)))

(defn- home-gate
  "From out in the dark, home is entered on its own side of the rim. The way
  around burns light, so a small load takes the slow way through the rings."
  [q]
  (let [s (home-sun) o (sun-spot s) r (from-sun s (.-x me) (.-y me))
        side (atan2 (- (.-y q) (.-y o)) (- (.-x q) (.-x o)))
        a (- side (atan2 (- (.-y me) (.-y o)) (- (.-x me) (.-x o))))
        apart (abs (atan2 (sin a) (cos a)))
        edge (+ (* (.-reach s) span) (berth))]
    (when (and (> r 1.004) (> apart 0.3)
               (< (price (+ (* apart edge) (max 0 (- (* r (.-reach s) span) edge))) cargo) (* 0.5 cargo)))
      #js {:x (+ (.-x o) (* edge 1.02 (cos side))) :y (+ (.-y o) (* edge 1.02 (sin side)))})))

(defn way-to "The next point on the way home, to a sun, or to any other spot." [goal q]
  (cond
    (= goal :home) (if-let [gate (home-gate q)] (around gate nil) (around q (home-sun)))
    (some? (.-reach goal)) (around q goal)
    :else (around q (sun-here (.-x q) (.-y q)))))

(defn landing "Where a flight to a sun ends: a little way in, on this side." [s]
  (let [c (sun-spot s) d (max 1 (distance me c)) in (* 0.9 (.-reach s) span)]
    (if (< d in)
      #js {:x (.-x me) :y (.-y me)}
      #js {:x (+ (.-x c) (* in (/ (- (.-x me) (.-x c)) d))) :y (+ (.-y c) (* in (/ (- (.-y me) (.-y c)) d)))})))

(defonce ^:private dared nil)           ; the sun a flight with too little light has already stopped for
(defn think-twice
  "A flight to a sun with too little light stops once at the edge of the dark.
  Another tap on the map goes on all the same." []
  (let [s (sun-here) at (from-sun s (.-x me) (.-y me))]
    (when (< at 0.8) (set! dared nil))
    (when (and homing (.-reach homing) (not (identical? homing s)) (not (identical? homing dared))
               (< (* (- 1 at) (.-reach s) span) 700) (< cargo (fare homing)))
      (say-line (str "Gather ✦ " (fare homing) " first, or you freeze out there") 4.5)
      (bell 165 0.5)
      (sets! dared homing, voyage nil)
      (steer-to #js {:x (+ (.-x me) (* 0.6 (.-vx me))) :y (+ (.-y me) (* 0.6 (.-vy me)))}))))

(defn embark "Sets out for a sun that was tapped." [s]
  (home-view)
  (when-not (< (from-sun s (.-x me) (.-y me)) 1)
    (let [n (fare s)]
      (steer-to (landing s))
      (sets! homing s, voyage s, moved true)
      (say-line (if (zero? (.-k s))
                  "Back to the first sun"
                  (str "To " (.-name s) " · it takes " n " light, you carry " cargo)) 4)
      (if (>= cargo n) (chord 262 #js [0 7 14] 1.2 0.12) (bell 165 0.5)))))

(defn resume "In the dark a tap is a detour: afterwards the voyage goes on." []
  (when (some? voyage)
    (cond (pos? (.-out weather)) (sets! homing voyage)
          (or (= voyage :home) (< (from-sun voyage (.-x me) (.-y me)) 1)) (set! voyage nil)))
  homing)
