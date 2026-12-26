;; SPDX-License-Identifier: MPL-2.0
(ns umbra.travel
  "Gates and where they lead, and the short way home."
  (:refer-clojure :exclude [max])
  (:require [umbra.base :refer [$ arr clamp]]
            [umbra.estate :refer [about-own planet-row travel-to]]
            [umbra.flight :refer [jump]]
            [umbra.helm :refer [stop steer-to]]
            [umbra.home :refer [enter-home head-home unmoor]]
            [umbra.lang :refer [max hypot pow sets!]]
            [umbra.lens :refer [home-view]]
            [umbra.met :refer [familiar-planets title-for]]
            [umbra.neighbours :refer [looks land-beside name-of how-old]]
            [umbra.panels :refer [panel text! hide!]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance inside centre? sun-of sx sy edge span waygate at-gate title-of shut-by
                                 planet-at mooring]]
            [umbra.state :refer [me home others shards port guest stage visible cargo light shots view-scale pending-gate beyond rejoin]]
            [umbra.visit :refer [look-at!]]
            [umbra.voyage :refer [fare home-sun]]))

(defn gate-code [n] (.padStart (str n) 4 "0"))
(defn gate-size [] (clamp view-scale 0.28 1.65))
(defn hit-gate [x y]
  (let [p (waygate stage) u (sx (.-x p)) v (sy (.-y p))]
    (and (>= (* view-scale span) 132) (not (edge u v 0)) (< (hypot (- u x) (- v y)) (max 24 (* 57 (gate-size)))))))

;; ---------- where a gate leads ----------
(defn travel
  "Through the gate, or to it first. 0 only waits beside it. past takes the
  spirit to a planet, and without it the way ends at the gate n."
  ([n] (travel n nil))
  ([n past]
   (when (= visible "gate")
     (panel)
     (home-view)
     (if (and (pos? n) (at-gate))
       (if past (past) (jump n))
       (do (steer-to (waygate stage))
           (sets! pending-gate n, beyond past)
           (when (pos? n) (say-line "Approaching gate · Tap to cancel" 2)))))))

(defn come-home "To the planet at home, with whatever is on the way." []
  (enter-home)
  (unmoor)
  (sets! light 0.6, shots #js [])
  (dotimes [i 4] (bell (* 262 (pow 2 (/ i 3))) 1.2 (* i 0.1))))

(defn- ways "Everywhere this gate leads by name: [name, about, here?, word, go]." []
  (concat
   [[(.-name home) (about-own shards (.-arm home)) (pos? port) "Go home" #(travel (.-n home) come-home)]]
   (for [r (.sort (arr (.values others)) #(.localeCompare (.. %1 -p -name) (.. %2 -p -name)))
         :let [p (.-p r)]]
     [(.-name p) (about-own (.-shards p) (.-arm p)) false "Go there" #(travel (.-n p) (fn [] (travel-to (.-id p) true)))])
   (for [r (familiar-planets)
         :let [a (.-a r) l (.get looks a)]
         :when (or l (not= (.-w r) ""))]
     (cond
       (nil? l) [(title-for r) "not seen yet, its owner has to be in the game" false "Ask the way" #(look-at! a 30)]
       (shut-by "heat" (.-n l) 1) [(name-of l) "too hot there for your armour" false "Visit" nil]
       :else [(name-of l) (str "friend · " (how-old l)) (and guest (= (.-a guest) a)) "Visit"
              ;; It may be forgotten, or stand elsewhere, by the time we are at the gate.
              #(travel (.-n l) (fn [] (when-let [l (.get looks a)] (land-beside l))))]))))
(defonce ^:private listed "")            ; the list as it stands on the page
(defn show-ways "Fills the page of the gate, and touches it only when something is new." []
  (let [rows (ways) text (js/JSON.stringify (to-array (map #(to-array (take 4 %)) rows)))
        shut (count (filter #(and (= (.-w %) "") (not (.has looks (.-a %)))) (familiar-planets)))]
    (when (not= text listed)
      (set! listed text)
      (.apply (.-replaceChildren ($ "gateList")) ($ "gateList") (to-array (map #(apply planet-row %) rows))))
    (hide! "gateRest" (zero? shut))
    (text! "gateRest" (if (= shut 1)
                        "Another planet you know has not let you in yet. Its owner can send you an invitation."
                        (str shut " more planets you know have not let you in yet. Their owners can send you an invitation.")))))

(defn open-gate []
  (stop)
  (panel "gate")
  (text! "gateTitle" (title-of stage))
  (text! "gateCode" (gate-code stage))
  (text! "gateError" "")
  (text! "gateNote" "Every square has a gate with its own number.")
  (text! "copyGate" "Copy code")
  (show-ways)
  (set! (.-value ($ "gateDest")) ""))

(defn- dial "The four digits somebody typed." [text]
  (let [n (js/Number text) known (and (<= 2 n) (inside n) (not (centre? n)))]
    (cond
      (= n stage) (text! "gateError" "You are already here.")
      (or (not (.test (js/RegExp. "^[0-9]{4}$") text)) (not known)) (text! "gateError" "There is no such gate.")
      (shut-by "load" n) (text! "gateError" "You carry light. A number opens only to empty hands.")
      (shut-by "dark" n) (text! "gateError" (str "That gate is at " (.-name (sun-of n)) ". Numbers do not reach across the dark."))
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

(defn go-home "Sets out for home, or is there at once with empty hands. The view stays as far as it is: to come closer there is Find me." []
  (when (not= visible "") (panel))
  (cond
    (and (= stage (.-n home)) (< (distance me (planet-at stage)) 1500)) (do (steer-to (mooring)) (set! rejoin true))
    (pos? cargo) (do (say-line (if (= (.-k (sun-of stage)) 0)
                              "Carrying light · flying home"
                              (str "Flying home · the dark takes about " (fare (home-sun)) " light")) 3)
                  (head-home))
    :else (do (enter-home true)
              (sets! light 0.6, shots #js [])
              (dotimes [i 4] (bell (* 262 (pow 2 (/ i 3))) 1.2 (* i 0.1))))))
