;; SPDX-License-Identifier: MPL-2.0
(ns umbra.touch
  "Fingers and the mouse. A tap flies, a drag looks around, two fingers or a
  double tap that slides zoom. Taps that open something wait a moment,
  because a second touch in the same place would make them a zoom."
  (:refer-clojure :exclude [max abs])
  (:require [umbra.base :refer [now clamp on]]
            [umbra.crew :refer [crew-total]]
            [umbra.cues :refer [led]]
            [umbra.helm :refer [fly-to steer-to]]
            [umbra.lang :refer [max abs sin cos atan2 hypot log sets! put!]]
            [umbra.lens :refer [home-view set-depth]]
            [umbra.paint.crew :refer [in-orbit?]]
            [umbra.panels :refer [panel]]
            [umbra.sky :refer [artifact findable]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [span distance sx sy spot free docked planet-at mooring radius]]
            [umbra.state :refer [canvas H home stage port taps view-scale visible touches dragged multi pinch slide tapped
                                 want target homing guest pending-gate novice? resting? fighting loose]]
            [umbra.travel :refer [hit-gate open-gate]]))


(defn- hit-planet "The planet itself opens its page, the familiars around it theirs. The space above and below is free to fly to." [x y]
  (when (= stage (.-n home))
    (let [p (planet-at stage) z view-scale u (/ (- x (sx (.-x p))) z) v (/ (- y (sy (.-y p))) z) d (hypot u v) r (radius)]
      (if (or (zero? port) (free))
        (when (and (>= (* z span) 200) (<= d (max (/ 24 z) (+ r 26))))
          #(do (home-view) (steer-to (mooring)) (bell 392 0.5)))
        (cond
          (and (findable) (< (hypot (- (sx (.-x artifact)) x) (- (sy (.-y artifact)) y)) 26)) nil
          (<= d (+ r 6)) (if (novice?)
                           #(do (say-line "Your planet · bring it light") (bell 392 0.8))
                           #(panel "planets"))
          (and (> (crew-total) 1) (in-orbit? r u v)) #(panel "crew"))))))

(defn touched "What a tap here would open or start. Empty space is a point to fly to." [x y]
  (or (some #(when (< (hypot (- x (.-x %)) (- y (.-y %))) (.-r %)) (.-f %)) taps)
      (hit-planet x y)
      (when (hit-gate x y) open-gate)))
(defn- outward "A tap close to the planet at rest means away from it, or the spirit would only be drawn back." [q]
  (let [p (or guest (planet-at stage)) d (distance p q) far (+ (if guest (.-r guest) (radius)) 230)]
    (if (< 0 d far)
      #js {:x (+ (.-x p) (* (/ far d) (- (.-x q) (.-x p)))) :y (+ (.-y p) (* (/ far d) (- (.-y q) (.-y p))))}
      q)))
(defn aim [x y] (if-let [act (touched x y)] (act) (fly-to (spot x y))))

(defn- tap
  "Flying to a point starts at once: a second touch in the same place takes it
  back and turns into a zoom slide."
  [x y]
  (let [t (now)
        act (or (touched x y)
                (when (docked) (let [p (or (led x y) (outward (spot x y)))] #(fly-to p))))]
    (set! tapped #js {:x x :y y :t t :act act :target target :homing homing :gate pending-gate})
    (when-not act (fly-to (spot x y)))))

(defn- two "The middle of two fingers and how far apart they are." []
  (let [[a b] (js/Array.from (.values touches))]
    #js {:x (/ (+ (.-x a) (.-x b)) 2) :y (/ (+ (.-y a) (.-y b)) 2)
         :d (max 9 (hypot (- (.-x a) (.-x b)) (- (.-y a) (.-y b))))}))

(defn- lead-on "In a fight the spirit follows the finger, from the first touch on." [x y]
  (steer-to (spot x y))
  (sets! tapped nil, slide nil))
(defn- leading? "One finger leads the spirit, as long as the view is the one of the fight." [] (and fighting (not loose) (< (.-size touches) 2) (not multi)))

(defn start-touch [e]
  (when-not (or (not= (.-button e) 0) (not= visible "") (resting?))
    (let [id (.-pointerId e) x (.-clientX e) y (.-clientY e) before tapped]
      (.setPointerCapture canvas id)
      (when (zero? (.-size touches)) (sets! dragged false, multi false))
      (.set touches id #js {:x x :y y :sx x :sy y})
      (set! tapped nil)
      (cond
        (>= (.-size touches) 2) (sets! dragged true, multi true, slide nil, pinch (two))
        (leading?) (lead-on x y)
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
        (leading?) (do (set! dragged true) (lead-on x y))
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
      (when-not (or fighting (not= visible "") (not= (.-type e) "pointerup") (pos? (.-size touches)) dragged)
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

;; Two fingers on the trackpad of a Mac. Other browsers send a wheel with Ctrl, Safari
;; has events of its own and would zoom the page, which nothing in the game can undo.
(defonce ^:private stretch 1)
(defn- trackpad [e]
  (.preventDefault e)
  (when (and (= visible "") (not (resting?)) (zero? (.-size touches)))
    (when (= (.-type e) "gesturechange")
      (set-depth (+ want (* 2.18 (log (/ stretch (.-scale e))))) (.-clientX e) (.-clientY e)))
    (set! stretch (.-scale e))))
(doseq [event ["gesturestart" "gesturechange"]] (on js/document event :trackpad #(trackpad %)))
