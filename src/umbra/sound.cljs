;; SPDX-License-Identifier: MPL-2.0
(ns umbra.sound
  "A few oscillators, and the line of text that goes with them."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [$ on]]
            [umbra.lang :refer [min pow hypot each attempt sets!]]
            [umbra.state :refer [me flash notice muted]]))

(defonce actx nil)
(defonce gain nil)
(defonce thrum nil)
(defonce voice nil)

(defn say-line "Shows a line of text for a while." 
  ([text] (say-line text 2.6))
  ([text seconds] (sets! flash text, notice seconds)))

(defn bell
  ([tone] (bell tone 1 0))
  ([tone seconds] (bell tone seconds 0))
  ([tone seconds delay]
   (when (and actx (not muted) (= (.-state actx) "running"))
     (let [o (.createOscillator actx)
           a (.createGain actx)
           t (+ (.-currentTime actx) delay)]
       (set! (.. o -frequency -value) tone)
       (doto (.-gain a)
         (.setValueAtTime 0.00001 t)
         (.exponentialRampToValueAtTime 0.047 (+ t 0.052))
         (.exponentialRampToValueAtTime 0.0001 (+ t seconds)))
       (.connect o a)
       (.connect a gain)
       (.start o t)
       (.stop o (+ t seconds 0.1))))))

(defn chord "Notes one after another, as semitones above a tone."
  [tone semitones seconds gap]
  (each [n semitones i]
    (bell (* tone (pow 2 (/ n 12))) seconds (* i gap))))

(defn show-muted [] (.setAttribute ($ "audio") "aria-pressed" (str (not muted))))

(defn- start-audio []
  (let [Context (or js/window.AudioContext js/window.webkitAudioContext)] (set! actx (Context.)))
  (set! gain (.createGain actx))
  (set! (.. gain -gain -value) 0.54)
  (.connect gain (.-destination actx))
  (set! thrum (.createGain actx))
  (set! (.. thrum -gain -value) 0.03)
  (.connect thrum gain)
  (each [tone #js [55 82.41 110.12 164.81 220.21]]
    (let [o (.createOscillator actx)]
      (set! (.. o -frequency -value) tone)
      (.connect o thrum)
      (.start o)
      (when (= tone 55) (set! voice o)))))

(defn listen "Browsers let a page sound only after a touch." []
  (when-not (or muted (.-hidden js/document) (and actx (= (.-state actx) "running")))
    (try
      (when-not actx (start-audio))
      (.catch (.resume actx) (fn []))
      (catch :default _
        (set! muted true)
        (show-muted)))))

(defn toggle-sound []
  (set! muted (not muted))
  (show-muted)
  (if muted
    (when actx (.suspend actx))
    (do (listen) (bell 440) (bell 659 1.3 0.14))))

(defn hum "The engine follows the speed." []
  (when (and (not muted) thrum voice)
    (let [speed (hypot (.-vx me) (.-vy me)) t (.-currentTime actx)]
      (.setTargetAtTime (.-gain thrum) (+ 0.011 (* speed 0.000043)) t 0.36)
      (.setTargetAtTime (.-frequency voice) (+ 55 (min 55 (* speed 0.09))) t 0.3))))

(doseq [event ["pointerdown" "pointerup" "keydown" "touchend"]]
  (on js/globalThis event :sound
      (fn [e] (when-not (or (= (.-target e) ($ "audio")) (= (.-code e) "KeyV")) (listen)))
      #js {:passive true}))
