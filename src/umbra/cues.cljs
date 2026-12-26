;; SPDX-License-Identifier: MPL-2.0
(ns umbra.cues
  "One thing at a time. Whoever opens the game for the first time sees a spirit,
  a planet and one place to tap. A button comes when it is of use, and one cue
  points at the one thing that matters now, in the world itself and in a few
  words. What somebody has done once is not pointed at again. How a cue looks is
  in hud.cljs."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [$ read-local save-local]]
            [umbra.belt :refer [belt]]
            [umbra.crew :refer [crew-total idle-count]]
            [umbra.growth :refer [experience points-left]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot each sets!]]
            [umbra.rules :refer [armour pull-law]]
            [umbra.space :refer [distance span zone planet-at radius wealth next-price affordable? at-home adrift sx sy]]
            [umbra.state :refer [me home stage age target W H view-scale coarse cargo shards hunters drops courier-load runner
                                 others guest visible clean novice? link forgetful]]))

;; ---------- what this player knows ----------
(defonce learned (js/Set. (.split (or (read-local "learned") "") " ")))
(defn learn! [id]
  (when-not (.has learned id)
    (.add learned id)
    (save-local "learned" (.join (js/Array.from learned) " "))))
(defn- trips [] (or (.-trips home) 0))
(defn- knows? "Those who flew before there were cues know how to fly." [id]
  (or (.has learned id) (and (> (trips) 6) (or (= id "map") (= id "boost")))))
(defn- green? "Nobody but the first guard lives there." [] (and (= 1 (crew-total)) (zero? (.-size others))))

(defn too-early? "Whether a button has no use yet." [id]
  (case id
    "switch" (and (< (trips) 3) (zero? (.-size others)))
    "crew" (and (green?) (not (affordable?)))
    "forge" (and (zero? (.-arm home)) (or (< (trips) 2) (green?)) (< shards (aget armour 0)))
    "call" (and (< (trips) 3) (green?))
    "nest" (and (novice?) (zero? cargo) (not (adrift)) (= stage (.-n home)) (< (distance me (planet-at stage)) 1500))
    "boost" (and (novice?) (zero? (alength hunters)))
    "rise" (and (zero? (experience)) (green?))
    false))

;; ---------- what there is to point at ----------
(defn- best "The element of an array with the least gap, if it passes." [list pass? gap]
  (let [found (volatile! nil) least (volatile! js/Infinity)]
    (each [q list] (when (pass? q) (let [d (gap q)] (when (< d @least) (vreset! least d) (vreset! found q)))))
    @found))
(defn- rock "The nearest one that is whole." [from]
  (best (belt stage) #(or (pos? (.-hp %)) (>= age (.-reset %))) #(distance % from)))
(defn- something "Loose light first, then a rock." []
  (let [q (best drops #(= (.-n %) stage) #(distance % me))]
    (if (and q (< (distance q me) 700))
      (when (> (distance q me) (:reach (:light pull-law))) q) ; nearer than that it comes by itself
      (rock me))))
(defn- way-out "A place on the screen beside the planet, toward the nearest rock." []
  (let [p (planet-at stage) goal (rock p) q (or goal me) z view-scale
        a (atan2 (- (.-y q) (.-y p)) (- (.-x q) (.-x p)))
        u (abs (cos a)) v (sin a) y (sy (.-y p))
        far (min (/ (- (/ W 2) 50) (max u 0.01)) (/ (if (neg? v) (- y 150) (- H 215 y)) (max (abs v) 0.01)) (* 300 z))
        far (/ (max far (* (+ (radius) 34) z)) z)]
    #js {:x (+ (.-x p) (* far (cos a))) :y (+ (.-y p) (* far v)) :goal goal}))

(defn- arriving? "On the last stretch home, with the light delivered already." []
  (and target (= stage (.-n home)) (< (distance target (planet-at stage)) (+ (radius) 110))))
(defn- due "The one thing worth pointing at: its name, a few words, and a button, a place or a gesture." []
  (cond
    (or (adrift) guest) nil
    (at-home)
    (let [idle (idle-count) n (trips)]
      (cond
        (pos? cargo) nil
        (pos? idle) ["job" (if (= idle 1) "A familiar waits for a job" (str idle " familiars wait for a job")) "crew"]
        (> (- (wealth) (.-shown home)) 0.5) nil ; watch the planet grow first
        (and (affordable?) (not (.-siege home)) (or (green?) (not (knows? "hire")))) [(if (green?) "first" "hire") (str "A new familiar for " (next-price) " light") "crew"]
        (and (pos? (points-left)) (not (knows? "skills"))) ["skills" "A new skill waits for you" "rise"]
        (green?) ["fly" (if (zero? n) (if coarse "Tap space to fly" "Click space to fly") "More light brings a familiar") (way-out)]
        (and (zero? (.-arm home)) (>= shards (aget armour 0)) (not (knows? "armour"))) ["armour" "Armour lets you nearer the sun" "forge"]
        (and (> n 1) (not (knows? "map"))) ["map" (if coarse "Pinch to zoom out" "Scroll to zoom out") :pinch]
        (and (pos? (.-arm home)) (zero? (or (.-suns home) 0)) (not (knows? "suns"))) ["suns" "Zoom out: there are other suns to fly to" :pinch]
        (and forgetful (> n 3) (nil? link) (not (knows? "safari"))) ["safari" "Safari may forget your planet · see ?" "help"]))
    (and (pos? cargo) (not (knows? "boost")) (.some hunters #(and (zero? (.-loot %)) (< (distance % me) 1100)))) ["boost" "Hold to get away" "boost"]
    (and (green?) (>= (+ shards cargo) (next-price))) ["home" "Now take it home" "nest"]
    (and (green?) (not (arriving?))) (when-let [q (something)] ["gather" (when (zero? cargo) (if (zero? (zone stage)) "Rocks hold light" "Creatures hold light")) q])
    (and (pos? courier-load) (nil? runner) (not (knows? "courier"))) ["courier" "A courier takes a part home" "send"]
    (and (false? (.-hidden ($ "chat"))) (not (knows? "chat"))) ["chat" "Somebody is near · say hello" "chat"]))

;; ---------- the one in force ----------
(defonce ^:private lead nil)             ; the place beside the planet, while it is pointed at
(defn led "A tap there goes all the way to the light it stands for." [x y]
  (when (and lead (.-goal lead) (at-home) (< (hypot (- x (sx (.-x lead))) (- y (sy (.-y lead)))) 44))
    (.-goal lead)))
(defonce ^:private present "")
(defonce ^:private since 0)
(defonce ^:private shown #js {})         ; how often each was seen for a while
(def ^:private patient "These come back until they are done. The others give up after a few times." #{"fly" "gather" "home" "first" "job" "boost"})

(defn- watch "What the player does by hand teaches the same." []
  (let [size (* view-scale span)]
    (when (< size 60) (learn! "map"))
    (when (and (< size 14) (pos? (.-arm home))) (learn! "suns"))
    (when (and (.-boost me) (pos? (alength hunters))) (learn! "boost"))
    (when (= visible "carry") (learn! "safari"))
    (when (= visible "skills") (learn! "skills"))
    (when runner (learn! "courier"))))

(defn cue
  "Called once a frame: what to point at now, how strongly to ring it and how
  strongly to show the words, both from 0 to 1. Or nothing."
  []
  (watch)
  (let [[id text spot] (when (and (= visible "") (not clean)) (due)) id (or id "")]
    (when (not= id present)
      (when (and (not= present "") (> (- age since) 4))
        (aset shown present (inc (or (aget shown present) 0)))
        (when (and (not (patient present)) (>= (aget shown present) 3)) (learn! present)))
      (sets! present id, since age))
    (set! lead (when (= id "fly") spot))
    (when (not= id "")
      (let [t (- age since (case id "fly" 0.6 "gather" 1.5 "boost" 0 0.8))
            u (if (patient id) (mod t 24) t)
            ramp (fn [t from to] (max 0 (min 1 (* 2 (- t from)) (* 1.4 (- to t)))))]
        (when (pos? t)
          {:id id :text text :spot spot
           :ring (if (patient id) (min 1 (* 2 t)) (ramp t 0 22))
           :words (if text (ramp u 0 9) 0)})))))
