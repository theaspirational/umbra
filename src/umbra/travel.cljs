;; SPDX-License-Identifier: MPL-2.0
(ns umbra.travel
  "Gates, and the short way home."
  (:refer-clojure :exclude [max])
  (:require [umbra.base :refer [$ clamp]]
            [umbra.flight :refer [jump]]
            [umbra.helm :refer [stop steer-to]]
            [umbra.home :refer [enter-home head-home]]
            [umbra.lang :refer [max hypot pow sets!]]
            [umbra.lens :refer [home-view]]
            [umbra.panels :refer [panel text!]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance inside centre? sun-of sx sy edge span waygate at-gate title-of shut-by
                                 planet-at mooring]]
            [umbra.state :refer [me home stage visible cargo light shots view-scale pending-gate]]
            [umbra.voyage :refer [fare home-sun]]))

(defn gate-code [n] (.padStart (str n) 4 "0"))
(defn gate-size [] (clamp view-scale 0.28 1.65))
(defn hit-gate [x y]
  (let [p (waygate stage) u (sx (.-x p)) v (sy (.-y p))]
    (and (>= (* view-scale span) 132) (not (edge u v 0)) (< (hypot (- u x) (- v y)) (max 24 (* 57 (gate-size)))))))

(defn open-gate []
  (stop)
  (if (shut-by "load" stage)
    (do (say-line "Gates stay shut while you carry light" 3) (bell 165 0.4))
    (do
      (panel "gate")
      (text! "gateTitle" (title-of stage))
      (text! "gateCode" (gate-code stage))
      (text! "gateError" "")
      (text! "gateNote" "Every square has a gate with its own number. You can pass only while you carry nothing.")
      (text! "copyGate" "Copy code")
      (set! (.-value ($ "gateDest")) ""))))

(defn travel "Through the gate, or to it first. 0 only waits beside it." [n]
  (when (= visible "gate")
    (panel)
    (home-view)
    (if (and (pos? n) (at-gate))
      (jump n)
      (do (steer-to (waygate stage))
          (set! pending-gate n)
          (when (pos? n) (say-line "Approaching gate · Tap to cancel" 2))))))

(defn- dial "The four digits somebody typed." [text]
  (let [n (js/Number text) known (and (<= 2 n) (inside n) (not (centre? n)))]
    (cond
      (= n stage) (text! "gateError" "You are already here.")
      (or (not (.test (js/RegExp. "^[0-9]{4}$") text)) (not known)) (text! "gateError" "There is no such gate.")
      (shut-by "dark" n) (text! "gateError" (str "That gate is at " (.-name (sun-of n)) ". Gates do not reach across the dark."))
      (shut-by "heat" n) (text! "gateError" "Too hot there for your armour.")
      :else (travel n))))

(set! (.-onclick ($ "moor")) #(travel 0))
(set! (.-onclick ($ "copyGate"))
      (^:async fn []
        (try (await (js/navigator.clipboard.writeText (gate-code stage)))
             (text! "copyGate" "Copied")
             (catch :default _ (text! "gateNote" "Tell your friend the four digits above.")))))
(set! (.-onsubmit ($ "gateForm"))
      (fn [e] (.preventDefault e) (dial (.trim (.-value ($ "gateDest"))))))

(defn go-home []
  (when (not= visible "") (panel))
  (cond
    (and (= stage (.-n home)) (< (distance me (planet-at stage)) 1500)) (do (home-view) (steer-to (mooring)))
    (pos? cargo) (do (say-line (if (= (.-k (sun-of stage)) 0)
                              "Carrying light · flying home"
                              (str "Flying home · the dark takes about " (fare (home-sun)) " light")) 3)
                  (head-home))
    :else (do (enter-home)
              (sets! light 0.6, shots #js [])
              (dotimes [i 4] (bell (* 262 (pow 2 (/ i 3))) 1.2 (* i 0.1))))))
