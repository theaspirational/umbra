;; SPDX-License-Identifier: MPL-2.0
(ns umbra.talk
  "The field to write a line in, and who can read it."
  (:require [umbra.base :refer [$ arr on]]
            [umbra.circle :refer [add-friend]]
            [umbra.friends :refer [called audible say mutes chat-on]]
            [umbra.lang :refer [put!]]
            [umbra.names :refer [friend?]]
            [umbra.panels :as panels :refer [clear-input hide!]]
            [umbra.state :refer [canvas visible online resting?]]))

(defonce ^:private listed "")
(defn talking? [] (false? (.-hidden ($ "talk"))))

(defn nearby "Who can hear, each with a mute button." []
  (when (talking?)
    (let [near (audible)
          muted #(.has mutes (.-id %))
          key (.join (.map near #(str (.-id %) (when (muted %) "m") (when (friend? (.-card %)) "f") (.-title %))))]
      (when (not= key listed)
        (set! listed key)
        (.apply (.-replaceChildren ($ "ears")) ($ "ears")
                (.flatMap near (fn [p]
                             (let [b (js/document.createElement "button")]
                               (set! (.-type b) "button")
                               (set! (.. b -style -color) (.-col p))
                               (set! (.-textContent b) (str (if (muted p) "Unmute " "Mute ") (called p)))
                               (set! (.-onclick b) #(do (if (muted p) (.delete mutes (.-id p)) (.add mutes (.-id p))) (nearby)))
                               (if (and (.-planet p) (not (.-twin p)))
                                 (let [more (js/document.createElement "button")]
                                   (put! more type "button", onclick #(panels/open-planet (.-card p)))
                                   (set! (.-textContent more) (str "Promises · " (.-title p)))
                                   (let [write (js/document.createElement "button")]
                                     (put! write type "button", onclick #(panels/open-letters (.-card p)))
                                     (set! (.-textContent write) (str "Write privately · " (.-title p)))
                                     (if (friend? (.-card p))
                                       #js [b write more]
                                       (let [add (js/document.createElement "button")]
                                         (put! add type "button", onclick #(do (add-friend (.-card p)) (nearby)))
                                         (set! (.-textContent add) (str "Add to friends · " (.-title p)))
                                         #js [b add write more]))))
                                 #js [b])))))))))

(defn open-talk []
  (when (and chat-on online (= visible "") (not (resting?)))
    (clear-input)
    (hide! "talk" false)
    (set! listed "")
    (nearby)
    (.focus ($ "say"))))
(defn close-talk [] (hide! "talk" true) (.blur ($ "say")))

(set! (.-onsubmit ($ "talk"))
      (fn [e]
        (.preventDefault e)
        (let [field ($ "say")]
          (cond
            (= (.trim (.-value field)) "") (close-talk)
            (say (.-value field)) (do (set! (.-value field) "") (close-talk))))))
(set! (.-onclick ($ "hush")) #(close-talk))
(on js/globalThis "pointerdown" :talk
    (fn [e] (when (and (talking?) (identical? (.-target e) canvas)) (close-talk) (.stopPropagation e)))
    true)
