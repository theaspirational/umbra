;; SPDX-License-Identifier: MPL-2.0
(ns umbra.touch
  "Fingers and the mouse. A tap flies, a drag looks around, two fingers or a
  double tap that slides zoom. Taps that open or grow something wait a moment,
  because a second touch in the same place would make them a zoom."
  (:refer-clojure :exclude [max abs])
  (:require [umbra.base :refer [now clamp some-text?]]
            [umbra.helm :refer [fly-to steer-to]]
            [umbra.home :refer [grow-at save-home]]
            [umbra.lang :refer [max abs sin cos atan2 hypot log sets! put!]]
            [umbra.lens :refer [home-view set-depth]]
            [umbra.sky :refer [artifact findable]]
            [umbra.sound :refer [bell]]
            [umbra.space :refer [span sx sy spot free planet-at mooring radius slots slot-angle]]
            [umbra.state :refer [canvas H home stage port taps view-scale visible touches dragged multi pinch slide tapped
                                 want target homing pending-gate resting?]]
            [umbra.travel :refer [hit-gate open-gate]]))

(defn- name-planet []
  (let [name (js/prompt "Name your planet" (.-name home))]
    (when (and (string? name) (some-text? (.trim name)))
      (set! (.-name home) (.slice (.trim name) 0 16))
      (save-home))))

(defn- slot-toward "The place on the ground in this direction, if there is one." [u v]
  (let [r (radius)]
    (loop [i 0 best nil near 1]
      (if (< i (slots))
        (let [a (- (atan2 v u) (slot-angle i))
              e (/ (* (abs (atan2 (sin a) (cos a))) r) 34)]
          (if (< e near) (recur (inc i) i e) (recur (inc i) best near)))
        best))))

(defn- hit-planet [x y]
  (when (= stage (.-n home))
    (let [p (planet-at stage) u (- x (sx (.-x p))) v (- y (sy (.-y p))) d (hypot u v) r (radius) z view-scale]
      (if (or (zero? port) (free))
        (when (and (>= (* z span) 200) (<= d (max 24 (* (+ r 26) z))))
          #(do (home-view) (steer-to (mooring)) (bell 392 0.5)))
        (when-not (or (and (findable) (< (hypot (- (sx (.-x artifact)) x) (- (sy (.-y artifact)) y)) 26))
                      (> d (* (+ r 66) z)))
          (if (< d (* r 0.5 z))
            name-planet
            (let [i (slot-toward u v)] #(when (some? i) (grow-at i)))))))))

(defn touched "What a tap here would open, grow or start. Empty space is a point to fly to." [x y]
  (or (some #(when (< (hypot (- x (.-x %)) (- y (.-y %))) (.-r %)) (.-f %)) taps)
      (hit-planet x y)
      (when (hit-gate x y) open-gate)))
(defn aim [x y] (if-let [act (touched x y)] (act) (fly-to (spot x y))))

(defn- tap
  "Flying to a point starts at once: a second touch in the same place takes it
  back and turns into a zoom slide."
  [x y]
  (let [t (now)
        act (or (touched x y)
                (when (pos? port) (let [p (spot x y)] #(fly-to p))))]
    (set! tapped #js {:x x :y y :t t :act act :target target :homing homing :gate pending-gate})
    (when-not act (fly-to (spot x y)))))

(defn- two "The middle of two fingers and how far apart they are." []
  (let [[a b] (js/Array.from (.values touches))]
    #js {:x (/ (+ (.-x a) (.-x b)) 2) :y (/ (+ (.-y a) (.-y b)) 2)
         :d (max 9 (hypot (- (.-x a) (.-x b)) (- (.-y a) (.-y b))))}))

(defn start-touch [e]
  (when-not (or (not= (.-button e) 0) (not= visible "") (resting?))
    (let [id (.-pointerId e) x (.-clientX e) y (.-clientY e) before tapped]
      (.setPointerCapture canvas id)
      (when (zero? (.-size touches)) (sets! dragged false, multi false))
      (.set touches id #js {:x x :y y :sx x :sy y})
      (set! tapped nil)
      (cond
        (>= (.-size touches) 2) (sets! dragged true, multi true, slide nil, pinch (two))
        (and before (<= (- (now) (.-t before)) 300) (<= (hypot (- x (.-x before)) (- y (.-y before))) 40))
        (do (set! slide before)
            (when-not (.-act before)
              (sets! target (.-target before), homing (.-homing before), pending-gate (.-gate before))))
        (and before (.-act before)) ((.-act before))))))

(defn move-touch [e]
  (when-let [p (.get touches (.-pointerId e))]
    (let [x (.-clientX e) y (.-clientY e) a (.-x p) b (.-y p)]
      (put! p x x, y y)
      (cond
        (>= (.-size touches) 2)
        (let [q (two)]
          (set-depth (+ want (* 2.18 (log (/ (.-d pinch) (.-d q))))) (.-x q) (.-y q) (.-x pinch) (.-y pinch))
          (set! pinch q))
        slide                            ; up comes closer, down backs away, around the touched point
        (cond dragged (set-depth (+ want (/ (* (- y b) 10) (max H 600))) (.-sx p) (.-sy p))
              (> (abs (- y (.-sy p))) 14) (set! dragged true))
        :else
        (do (when (> (hypot (- x (.-sx p)) (- y (.-sy p))) 9) (set! dragged true))
            (when (and dragged (not multi)) (set-depth want x y a b true)))))))

(defn end-touch [e]
  (let [id (.-pointerId e) p (.get touches id) s slide]
    (when p
      (.delete touches id)
      (sets! slide nil, pinch (when (>= (.-size touches) 2) (two)))
      (when-not (or (not= visible "") (not= (.-type e) "pointerup") (pos? (.-size touches)) dragged)
        (when (and s (.-act s)) ((.-act s)))
        (when (and (= visible "") (or s (< (hypot (- (.-clientX e) (.-sx p)) (- (.-clientY e) (.-sy p))) 12)))
          (tap (.-sx p) (.-sy p)))))))

(set! (.-onpointerdown canvas) #(start-touch %))
(set! (.-onpointermove canvas) #(move-touch %))
(set! (.-onpointerup canvas) #(end-touch %))
(set! (.-onpointercancel canvas) #(end-touch %))
(set! (.-onlostpointercapture canvas) #(end-touch %))
(set! (.-onwheel canvas)
      (fn [e]
        (when (= visible "")
          (.preventDefault e)
          (let [step (cond (not (zero? (or (.-deltaMode e) 0))) 0.14 (.-ctrlKey e) 0.024 :else 0.005)]
            (set-depth (+ want (clamp (* (.-deltaY e) step) -1.25 1.25)) (.-clientX e) (.-clientY e))))))
