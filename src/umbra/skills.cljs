;; SPDX-License-Identifier: MPL-2.0
(ns umbra.skills
  "The page with the tree: what each skill is, what a point would add, and the bar
  where those that have to be used are put. An icon is one path, so the page and
  the bar in flight show the same one."
  (:require [clojure.string :as str]
            [umbra.arts :refer [tint-of wait-of]]
            [umbra.base :refer [$ now]]
            [umbra.growth :as growth :refer [SLOTS branches talents talent talent-no worth rank why-not points-left may-forget level experience stretch
                                             progress-up on-bar put-on-bar! learn-skill! forget-skills!]]
            [umbra.home :refer [save-home save-shards]]
            [umbra.lang :refer [round put! sets! -!]]
            [umbra.panels :refer [opened panel text! hide!]]
            [umbra.rules :refer [law]]
            [umbra.sound :refer [bell chord]]
            [umbra.state :refer [home port shards wave]]))

(def icons
  {"rockets" "M0-10C4-6 4 0 4 4H-4C-4 0-4-6 0-10ZM-4 0-8 7H-4M4 0 8 7H4M-2 7V10M2 7V10"
   "keen" "M0 9V-9M-4-5 0-9 4-5M-7 8V0M7 8V0"
   "pulse" "M-2 0A2 2 0 1 0 2 0 2 2 0 1 0-2 0M-6 0A6 6 0 1 0 6 0 6 6 0 1 0-6 0M-9.6-4A10.4 10.4 0 0 1 9.6-4M-9.6 4A10.4 10.4 0 0 0 9.6 4"
   "splinters" "M0-4V-10M3 1 9 5M-3 1-9 5M3-2 8-7M-3-2-8-7M0 5V10M-2-1 0-3 3 0 1 3-2 2Z"
   "neutron" "M-10 0H10M-10-3H-4M-10 3H-4M1-10V-4M1 4V10M5-10V-4M5 4V10M7-3 10 0 7 3"
   "slow" "M-6-9H6M-6 9H6M-5-9C-5-2 5 2 5 9M5-9C5-2-5 2-5 9"
   "haste" "M7-5A8.6 8.6 0 1 0 8.6 1M8-10V-4.6H2.6M0-4V1L3 3"
   "leap" "M-10 7H-6M-9 2H-4M-6-3H-2M0 9C1 0 4-4 9-8M4-9.4 9.6-8.6 9-3"
   "echo" "M-7-4A9 9 0 0 0-7 4M-3-6A13 13 0 0 0-3 6M2-8A17 17 0 0 0 2 8M8-10A21 21 0 0 0 8 10"
   "stasis" "M0-10 8.7-5V5L0 10-8.7 5V-5ZM-2.6-4V4M2.6-4V4"
   "shield" "M-9.5 0A9.5 9.5 0 1 0 9.5 0 9.5 9.5 0 1 0-9.5 0M-5.5-2A6 6 0 0 1-1-6M-3.5 4 0-4 3.5 4 0 2.4Z"
   "grasp" "M-8-8V1A8 8 0 0 0 8 1V-8H4V1A4 4 0 0 1-4 1V-8ZM-8-4H-4M4-4H8"
   "mend" "M0 9C-12 1-9-8-4-8-1-8 0-5 0-4 0-5 1-8 4-8 9-8 12 1 0 9ZM0-3V4M-3.5.5H3.5"
   "roots" "M0-10V10M0 0C-1 5-5 6-8 9M0 0C1 5 5 6 8 9M-5-8 0-3 5-8"
   "swarm" "M-2.4-6A2.4 2.4 0 1 0 2.4-6 2.4 2.4 0 1 0-2.4-6M-9 4A2.4 2.4 0 1 0-4.2 4 2.4 2.4 0 1 0-9 4M4.2 4A2.4 2.4 0 1 0 9 4 2.4 2.4 0 1 0 4.2 4M-5.5-5A9 9 0 0 0-8.8-.5M5.5-5A9 9 0 0 1 8.8-.5M-3 8.4A9 9 0 0 0 3 8.4"})

(defn title-of-skill [name] (:title (talent name) name))
(defn- percent [v] (str (round (* 100 v)) "%"))
(defn- says "What a skill does with this rank, in a sentence or two." [name n]
  (let [w #(worth name % n) s #(str (/ (round (* 10 (w %))) 10) " s")]
    (case name
      "rockets" (let [k (w "count")] (str (if (= k 1) "A rocket seeks" (str k " rockets seek")) " the nearest enemy and " (if (= k 1) "bursts" "burst") " among them. Each strikes like " (round (w "darts")) " darts."))
      "keen" (str "Your darts strike " (percent (w "share")) " harder, and your companion shoots faster at whoever comes near.")
      "pulse" (str "For " (s "seconds") " rings run out from you and strike everything within " (round (w "reach")) " m, twice a second.")
      "splinters" (str "Whatever you break bursts, and strikes all that is near it like " (w "darts") " darts.")
      "neutron" (str "For " (s "seconds") " a beam goes through everything on its line, and no shell stops it. It turns to the nearest enemy.")
      "slow" (str "For " (s "seconds") " all enemies keep only " (percent (w "pace")) " of their pace. You keep yours.")
      "haste" (str "Every skill is ready again " (percent (w "share")) " sooner.")
      "leap" (str "At once " (round (w "far")) " m further, the way you fly. For a moment nothing touches you.")
      "echo" (str "Skills that last, and the gifts you catch, last " (percent (w "share")) " longer.")
      "stasis" (str "Around the nearest enemy time stands still for " (s "seconds") ", within " (round (w "reach")) " m.")
      "shield" (str "For " (s "seconds") " nothing stings you, and no raider touches your light.")
      "grasp" (str "Light, sparks and gifts come to you from " (percent (w "share")) " further away.")
      "mend" (str "Gives back " (percent (w "health")) " of your glow. In a wave you called it also mends " (w "heart") " pieces of your planet's heart.")
      "roots" (str "In a wave you call, your planet's heart has " (w "heart") " more " (if (= 1 (w "heart")) "piece." "pieces."))
      "swarm" (str (w "count") " golden wisps circle you for " (s "seconds") " and shoot whatever comes near.")
      "")))

;; ---------- the page ----------
(defonce ^:private chosen "rockets")     ; the skill that is explained
(defonce ^:private sure false)           ; taking all points back was asked for once
(defonce ^:private sure-at 0)
(defonce ^:private nodes {})             ; name to its button on the tree
(defonce ^:private slots [])
(declare show-tree)

(defn icon [name] (str "<svg viewBox=\"-13 -13 26 26\" aria-hidden=\"true\"><path d=\"" (icons name) "\"/></svg>"))
(def ^:private ROW 66)                   ; pixels between two tiers
(defn- place-x "The middle of a skill, in parts of the width." [t] (/ (+ (* 2 (.indexOf (to-array (map :name (branches))) (:branch t))) (:side t) 0.5) (* 2 (count (branches)))))
(defn- place-y [t] (+ 27 (* ROW (dec (:tier t)))))

(defonce ^:private built-for nil)        ; the rules that the page was drawn from
(defn- build-tree "Whenever the rules are new: a button for every skill, and lines from each to the one it follows from." []
  (let [tree ($ "treeGrid") lines (js/document.createElement "div") height (* ROW (apply max (map :tier (talents)))) heads ($ "treeHeads")]
    (set! built-for law)
    (.replaceChildren tree)
    (.replaceChildren ($ "treeBar"))
    (.replaceChildren heads)
    (set! (.. tree -style -height) (str height "px"))
    (set! (.. heads -style -gridTemplateColumns) (str "repeat(" (count (branches)) ",1fr)"))
    (doseq [{:keys [title tint]} (branches)]
      (let [e (js/document.createElement "span")] (set! (.-textContent e) title) (set! (.. e -style -color) tint) (.append heads e)))
    (set! (.-className lines) "lines")
    (set! (.-innerHTML lines)
          (str "<svg viewBox=\"0 0 600 " height "\" preserveAspectRatio=\"none\" aria-hidden=\"true\">"
               (str/join (for [t (talents) :let [from (talent (:after t))] :when from]
                           (str "<path id=\"to-" (:name t) "\" d=\"M" (* 600 (place-x from)) " " (place-y from) "L" (* 600 (place-x t)) " " (place-y t) "\"/>")))
               "</svg>"))
    (.append tree lines)
    (set! nodes
          (into {} (for [{:keys [name] :as t} (talents)]
                     (let [b (js/document.createElement "button")]
                       (put! b className "skill" innerHTML (str (icon name) "<i></i>") onclick #(do (sets! chosen name, sure false) (bell 523 0.3) (show-tree)))
                       (js/Object.assign (.-style b) #js {:left (str (* 100 (place-x t)) "%") :top (str (place-y t) "px")})
                       (.setProperty (.-style b) "--tint" (tint-of name))
                       (.append tree b)
                       [name b]))))
    (set! slots
          (vec (for [i (range SLOTS)]
                 (let [b (js/document.createElement "button")]
                   (put! b className "place" onclick
                         #(let [[t] (aget (on-bar) i)]
                            (if (and (pos? (rank chosen)) (pos? (:wait (talent chosen))) (not= (:name t) chosen))
                              (do (put-on-bar! chosen i) (bell 659 0.5))
                              (when t (set! chosen (:name t)) (bell 523 0.3)))
                            (show-tree)))
                   (.append ($ "treeBar") b)
                   b))))))

(defn- in-the-way "Why it cannot be learned now, in words." [[why need] t]
  (case why
    "full" "Fully learned"
    "after" (str "Learn " (title-of-skill (:after t)) " first")
    "above" (str need (if (= need 1) " more point" " more points") " higher up in this branch first")
    "points" (if (= need 1) "Your next level brings a point" (str need " points are missing"))
    "Not yet"))
(defn- cost [t] (str (:price t) (if (= 1 (:price t)) " point" " points")))
(defn- show-skill "The one that is chosen." []
  (let [t (talent chosen) n (rank chosen) why (why-not chosen) active (pos? (:wait t)) full (= n (:most t))]
    (text! "skillName" (title-of-skill chosen))
    (set! (.. ($ "skillName") -style -color) (tint-of chosen))
    (text! "skillRank" (str (if (pos? n) (str "Rank " n " of " (:most t)) (str (:most t) " ranks")) (if active (str " · ready again after " (round (wait-of t)) " s") " · works by itself")))
    (text! "skillNow" (says chosen (max n 1)))
    (text! "skillNext" (if (or full (zero? n)) "" (str "Next rank: " (says chosen (inc n)))))
    (text! "learnSkill" (cond why (in-the-way why t) (zero? n) (str "Learn · " (cost t)) :else (str "One rank more · " (cost t))))
    (set! (.-disabled ($ "learnSkill")) (some? why))
    (text! "barNote" (cond (and (pos? n) active) (str "Tap a place, and " (title-of-skill chosen) " goes there. In flight you tap it on this bar, or press 1 to 4.")
                           active "A skill that you use goes on this bar. In flight you tap it there, or press 1 to 4."
                           :else "This one needs no place on the bar."))))

(defn show-tree []
  (when-not (identical? law built-for) (build-tree))
  (let [n (level) left (points-left) [_ to] (stretch)]
    (text! "treeNote" (str "Level " n " · " (experience) (when (< (progress-up) 1) (str " of " to)) " XP"))
    (text! "treePoints" (cond (zero? left) "" (= left 1) "1 point to spend" :else (str left " points to spend")))
    (set! (.. ($ "treeFill") -style -width) (str (* 100 (progress-up)) "%"))
    (doseq [{:keys [name most wait] :as t} (talents)]
      (let [b (nodes name) n (rank name) why (why-not name) line ($ (str "to-" name))]
        (set! (.-className b) (str "skill" (when (zero? wait) " still") (cond (pos? n) " known" (nil? why) "" :else " shut") (when (nil? why) " open") (when (= name chosen) " chosen")))
        (when-let [mark (.-lastChild b)] (set! (.-textContent mark) (str n "/" most)))
        (.setAttribute b "aria-label" (str (title-of-skill name) ", " (if (pos? n) (str "rank " n " of " most) "not learned") (when (nil? why) ", can be learned")))
        (when line (set! (.. line -style -stroke) (if (pos? n) (tint-of name) "")))))
    (doseq [[i b] (map-indexed vector slots)]
      (let [[t] (aget (on-bar) i) name (:name t)]
        (set! (.-innerHTML b) (if t (icon name) (str (inc i))))
        (.setProperty (.-style b) "--tint" (if t (tint-of name) "#a7d4fa66"))
        (set! (.-className b) (str "place" (when t " known") (when (and t (= name chosen)) " chosen")))
        (.setAttribute b "aria-label" (str "Place " (inc i) ": " (if t (title-of-skill name) "free")))))
    (show-skill)
    (let [none (not-any? #(pos? (rank (:name %))) (talents)) {:keys [price why]} (may-forget (pos? port) wave shards)]
      (hide! "forget" none)
      (set! (.-disabled ($ "forget")) (nil? price))
      (text! "forget" (cond (= why "wave") "Not while a wave is here" (= why "away") "Take all points back, at home" (= why "light") "Not enough light to take the points back" why "Not now"
                            sure "Tap again: all skills are forgotten" :else (str "Take all points back" (when (pos? price) (str " · ◆ " price))))))))

(defmethod opened "skills" [_]
  (set! sure false)
  ;; Whoever comes with a point sees something to spend it on.
  (when (and (zero? (rank chosen)) (pos? (points-left)) (some? (why-not chosen)))
    (when-let [t (some #(when (nil? (why-not (:name %))) %) (talents))] (set! chosen (:name t))))
  (show-tree))
(set! (.-onclick ($ "learnSkill")) (fn [] (when (learn-skill! chosen) (chord 523 #js [0 4 7 12] 1.1 0.06)) (show-tree)))
(set! (.-onclick ($ "forget"))
      (fn []
        (cond (not sure) (sets! sure true, sure-at (now))
              (> (- (now) sure-at) 600)
              (when-let [price (:price (may-forget (pos? port) wave shards))]
                (when (pos? price) (-! shards price) (put! home spent (+ (.-spent home) price)) (save-shards) (save-home))
                (forget-skills!)
                (set! sure false)
                (bell 196 1.2)))
        (show-tree)))
(set! (.-onclick ($ "skills")) #(panel "skills"))
