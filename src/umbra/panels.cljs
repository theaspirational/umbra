;; SPDX-License-Identifier: MPL-2.0
(ns umbra.panels
  "The one sheet over the game. Its text is in client/shell.html.in; here it
  opens and closes. A subject says what happens to its page with opened and
  closed."
  (:require [umbra.base :refer [$]]
            [umbra.lang :refer [sets!]]
            [umbra.sky :refer [show-archive]]
            [umbra.state :refer [visible held boost-finger touches pinch slide tapped resting?]]))

(defmulti opened "Fills a page that is about to be read." identity)
(defmulti closed "Tidies up after a page." identity)
(defmethod opened :default [_])
(defmethod closed :default [_])
(defonce show-planets (fn []))           ; the planets you know, see passport.cljs
(defonce show-door (fn []))              ; who may visit, see visit.cljs
(defonce show-promises (fn []))          ; what everybody owes, see deal.cljs
(defonce open-planet (fn [_address]))    ; the page of one planet you know
(defonce open-letters (fn [_address]))   ; what you two wrote to each other, see mail.cljs
(defmethod opened "journey" [_] (show-archive) (show-planets) (show-promises) (show-door))

(defn text! [id s] (set! (.-textContent ($ id)) s))
(defn hide! [id hidden] (set! (.-hidden ($ id)) (boolean hidden)))

(defn clear-input []
  (.clear held)
  (.clear touches)
  (sets! boost-finger nil, pinch nil, slide nil, tapped nil))

(defonce refresh (fn []))                ; brings a page up to date twice a second

(defn panel "Opens a page, or without a name closes the sheet."
  ([] (panel ""))
  ([page]
   (let [before visible]
     (set! visible page)
     (clear-input)
     (hide! "shade" (= page ""))
     (set! (.-inert ($ "buttons")) (or (not= page "") (resting?)))
     (doseq [[id name] {"guide" "help" "universe" "journey" "passage" "gate" "move" "carry" "worlds" "planets" "familiars" "crew" "strengths" "siege" "tree" "skills" "deal" "deal" "post" "letters" "circle" "friends"}]
       (hide! id (not= page name)))
     (when (not= before page) (closed before))
     (hide! "back" false)
     (opened page)
     (if (= page "")
       (some-> js/document.activeElement .blur)
       (do (set! (.-scrollTop ($ "panel")) 0)
           (.focus ($ "close"))
           (refresh))))))
