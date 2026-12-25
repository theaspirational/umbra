;; SPDX-License-Identifier: MPL-2.0
(ns umbra.gravity
  "What a planet does to those who fly by. It is solid, so the way leads around
  it, and it pulls: falling home is quick, and leaving takes a little longer.
  Whoever hovers has strength enough to stay. How hard it pulls is in
  rules/planet.clp."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.lang :refer [min max abs hypot each sets! put! +! -!]]
            [umbra.neighbours :refer [looks from-here]]
            [umbra.rules :refer [law size-law]]
            [umbra.sky :as sky]
            [umbra.space :refer [span gx gy away radius place-of]]
            [umbra.state :refer [me home others stage]]
            [umbra.voyage :refer [bend]]))

(defn- close? "Is it this square or one next to it?" [n]
  (and (<= (abs (- (gx n) (gx stage))) 1) (<= (abs (- (gy n) (gy stage))) 1)))
(defn bodies "The planets around here, as #js {x y r}, seen from this square." []
  (let [list #js []]
    (when (close? (.-n home)) (let [q (away)] (.push list #js {:x (.-x q) :y (.-y q) :r (radius)})))
    (.forEach others
              (fn [o]
                (let [p (.-p o) n (.-n p)]
                  (when (close? n)
                    (let [q (place-of p)]
                      (.push list #js {:x (+ (* (- (gx n) (gx stage)) span) (.-x q)) :y (+ (* (- (gy n) (gy stage)) span) (.-y q)) :r (radius p)}))))))
    (.forEach looks (fn [l] (when (close? (.-n l)) (let [q (from-here l)] (.push list #js {:x (.-x q) :y (.-y q) :r (.-r l)})))))
    list))

;; ---------- solid ground ----------
(defn- lift "Moves a point that is nearer to the middle of a planet than r out to there." [p b r]
  (let [x (- (.-x p) (.-x b)) y (- (.-y p) (.-y b)) d (hypot x y)]
    (when (< d r)
      (let [u (if (zero? d) 1 (/ x d)) v (if (zero? d) 0 (/ y d))]
        (put! p x (+ (.-x b) (* u r)), y (+ (.-y b) (* v r)))
        #js [u v]))))
(defn stand-off "Whatever flies does not get into a planet: it slides along the ground." [p b gap]
  (when-let [out (lift p b (+ (.-r b) gap))]
    (let [u (aget out 0) v (aget out 1) in (min 0 (+ (* (.-vx p) u) (* (.-vy p) v)))]
      (-! (.-vx p) (* in u))
      (-! (.-vy p) (* in v)))))
(defn slip-by "The same for computer pilots, who keep their speed and so come around quickly." [p b gap]
  (when-let [out (lift p b (+ (.-r b) gap))]
    (let [u (aget out 0) v (aget out 1) speed (hypot (.-vx p) (.-vy p))
          side (if (neg? (- (* (.-vy p) u) (* (.-vx p) v))) -1 1)]
      (when (neg? (+ (* (.-vx p) u) (* (.-vy p) v)))
        (put! p vx (* side speed (- v)), vy (* side speed u))))))
(defn outside "Nobody can aim at a spot inside a planet." [q b] (lift q b (+ (.-r b) 44)))
(defn skirt "The next point to steer for on the way to a spot: around the planet that is in between." [near q]
  (or (.reduce near (fn [way b] (or way (bend b (+ (.-r b) 40) q 1.75))) nil) q))

(set! sky/uncovered
      (fn [n p]
        (let [far (+ (:most size-law) 110)]
          (each [b (bodies)] (lift p b far))
          p)))

;; ---------- weight ----------
(defn lure "Metres a second that the planets around add to a flight, across and down." [near]
  (let [{:keys [ground least]} (first (:weight law)) x (volatile! 0) y (volatile! 0)]
    (each [b near]
      (let [u (- (.-x b) (.-x me)) v (- (.-y b) (.-y me)) r (.-r b) d (max r (hypot u v))
            pull (- (/ (* ground r r r) (* d d)) least)]
        (when (pos? pull)
          (vreset! x (+ @x (/ (* pull u) d)))
          (vreset! y (+ @y (/ (* pull v) d))))))
    #js [@x @y]))
