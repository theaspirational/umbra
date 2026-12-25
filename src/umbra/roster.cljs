;; SPDX-License-Identifier: MPL-2.0
(ns umbra.roster
  "The page where the familiars of the planet get their jobs."
  (:require [umbra.base :refer [$]]
            [umbra.chores :refer [employ share-out]]
            [umbra.crew :refer [jobs crew-size escort-size crew-total idle-count skill power-of]]
            [umbra.lang :refer [round put!]]
            [umbra.paint.crew :refer [colour-of]]
            [umbra.panels :refer [opened text! hide!]]
            [umbra.rules :refer [law]]
            [umbra.space :refer [span at-home square-rule]]
            [umbra.state :refer [home]]))

(defn- km [m] (str (.toFixed (/ m 1000) 1) " km"))
(defn- does "What the team does now, or would do with the first one." [job]
  (let [n (crew-size job) p (if (pos? n) (skill job) (power-of job 1))]
    (case job
      "guard" (str "Shoot raiders within " (round p) " m of the planet. "
                   (let [e (escort-size)] (if (pos? e) (str e (if (= e 1) " flies" " fly") " along with you.") "Every fifth flies along with you.")))
      "courier" (str "One tap on the road, and they take up to " (round (- p 0.5)) " light home. Once a trip, not near the sun.")
      "lamplighter" (str "No new raider shows up within " (km (* span (+ p (:safe (first (:gang law)))))) " of home.")
      "gardener" (str "The home square has " (round (/ (* 100 p) (- (:share (square-rule (.-n home))) (skill job)))) "% more to gather.")
      "weaver" (str "Shade for each trip: " (round p) " s past the heat line. Less, the deeper you go."))))

(defonce ^:private rows {})
(defn- button [text title f]
  (let [b (put! (js/document.createElement "button") textContent text title title onclick f)]
    (.setAttribute b "aria-label" title)
    b))
(declare show-crew)
(defn- row [job]
  (let [box (js/document.createElement "div") text (js/document.createElement "div")
        name (js/document.createElement "b") what (js/document.createElement "small") count (js/document.createElement "output")
        title (str (.toUpperCase (subs job 0 1)) (subs job 1) "s")
        change (fn [more] (fn [] (employ job more) (show-crew)))
        less (button "−" (str "One less: " title) (change -1)) more (button "+" (str "One more: " title) (change 1))]
    (set! (.-textContent name) title)
    (set! (.. name -style -color) (colour-of job))
    (.append text name what)
    (.append box text less count more)
    {:box box :what what :count count :less less :more more :text text}))

(defn show-crew []
  (when (empty? rows)
    (set! rows (into {} (map (juxt identity row)) jobs))
    (doseq [job jobs] (.append ($ "teams") (:box (rows job)))))
  (let [idle (idle-count) all (crew-total) here (at-home)]
    (text! "crewNote" (cond (not here) "They change jobs only while you are at home."
                            (pos? idle) (str idle (if (= idle 1) " waits" " wait") " for a job. Tap a + to give one.")
                            :else "Everybody has a job. Tap − to free one, then + where you need it."))
    (text! "crewCount" (str all (if (= all 1) " familiar lives" " familiars live") " around your planet"))
    (hide! "shareOut" (or (not here) (< idle 2)))
    (doseq [job jobs :let [{:keys [box what count less more]} (rows job) n (crew-size job)]]
      (set! (.-textContent what) (does job))
      (set! (.-textContent count) n)
      (set! (.. box -style -opacity) (if (or (pos? n) (pos? idle)) 1 0.6))
      (set! (.-disabled less) (or (not here) (zero? n)))
      (set! (.-disabled more) (or (not here) (zero? idle))))))

(defmethod opened "crew" [_] (show-crew))
(set! (.-onclick ($ "shareOut")) (fn [] (share-out) (show-crew)))
