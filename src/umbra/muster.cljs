;; SPDX-License-Identifier: MPL-2.0
(ns umbra.muster
  "The page where the player calls a wave. Every strength says what it takes and
  what it brings. Where all the light is at stake, one tap only asks."
  (:require [umbra.aid :refer [call-burst]]
            [umbra.base :refer [$ now]]
            [umbra.lang :refer [floor put! sets!]]
            [umbra.panels :refer [opened closed panel text!]]
            [umbra.rules :refer [law]]
            [umbra.siege :as siege :refer [stakes record-of call-wave can-call? arena]]
            [umbra.sound :refer [bell]]
            [umbra.space :refer [in-zone?]]
            [umbra.state :refer [shards wave visible]]))

(defonce ^:private asked 0)              ; the strength that was tapped once
(defonce ^:private asked-at 0)

(defn press-burst [] (when (and (= visible "") (arena)) (or (call-burst) (set! siege/wants-burst true))))

(defn- familiars [n] (str n (if (= n 1) " familiar" " familiars")))
(defn- piece
  ([tag text] (piece tag text nil))
  ([tag text class] (put! (js/document.createElement tag) textContent text className (or class ""))))
(defn- price "What a loss takes, in one line." [{:keys [light crew]}]
  (cond (and (zero? light) (zero? crew)) "Nothing at stake"
        (zero? crew) (str "At stake: " (if (= light shards) (str "all " light " light") (str light " of " shards " light")))
        :else (str "At stake: all " light " light and " (familiars crew))))
(defn- past [level endless]
  (let [[called held longest] (record-of level)]
    (cond (zero? called) nil
          endless (str "Your record: " held (if (= held 1) " round, " " rounds, ") (floor (/ longest 60)) " min " (js-mod longest 60) " s")
          :else (str "Held " held " of " called))))

(declare show-strengths)
(defn- try-it [level heavy]
  (cond
    (and heavy (not= asked level)) (do (sets! asked level, asked-at (now)) (bell 147 0.6) (show-strengths))
    (and heavy (< (- (now) asked-at) 700)) nil ; a double tap is no answer
    :else (do (set! asked 0) (panel) (call-wave level))))

(defn- strength-row [{:keys [level name rounds fits]}]
  (let [box (js/document.createElement "div") s (stakes level) poor (:least s) endless (zero? rounds)
        heavy (and (not poor) (or (pos? (:crew s)) (and (pos? shards) (= (:light s) shards))))
        sure (= asked level)
        go (piece "button" (cond (not sure) "Call" :else "Begin") (when sure "sure"))]
    (.append box (piece "b" name)
             (piece "small" (cond poor (str "For a planet that keeps " poor " light")
                                  :else (price s)) (cond poor "" heavy "all" (pos? (:light s)) "risk"))
             (piece "small" (.join (.filter #js [(if endless "No end: nobody holds it. How long can you?" (str rounds " rounds · for about " fits " familiars"))
                                                 (when (and (not poor) (pos? (:prize s))) (str "+" (:prize s) " light"))
                                                 (past level endless)] some?) " · "))
             go)
    (.setAttribute go "aria-label" (str (.-textContent go) ": " name))
    (put! go disabled (boolean (or poor (not (in-zone?)) (not (can-call?)))) onclick #(try-it level heavy))
    (when sure
      (.append box (piece "div" (str "If the heart breaks, you lose all " (:light s) " light that this planet keeps"
                                     (when (pos? (:crew s)) (str ", and " (familiars (:crew s)) " scatter")) ". "
                                     (when endless "And it will break: this one has no end. ") "Tap Begin to call it.") "ask")))
    box))

(defn show-strengths []
  (text! "callNote" (cond wave (if (.-call wave) "This wave is not over yet." "A wave is on its way already. Call yours when it is over.")
                          (not (in-zone?)) "Come nearer to your planet first."
                          :else "Ready? Choose how strong it comes. You can lose only what is written here."))
  (.apply (.-replaceChildren ($ "mightList")) ($ "mightList") (to-array (map strength-row (sort-by :level (:might law))))))
(defmethod opened "siege" [_] (set! asked 0) (show-strengths))
(defmethod closed "siege" [_] (set! asked 0))
