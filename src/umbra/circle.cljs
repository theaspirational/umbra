;; SPDX-License-Identifier: MPL-2.0
(ns umbra.circle
  "The page Friends: your own name, and who may see it. What is kept is in
  names.cljs, how it travels in post.cljs."
  (:require [umbra.base :refer [$ some-text?]]
            [umbra.friends :refer [callsign]]
            [umbra.lang :refer [sets!]]
            [umbra.letters :refer [blocked?]]
            [umbra.met :refer [familiar-planets title-for]]
            [umbra.names :as names :refer [my-name call-myself friend? befriend owed-to]]
            [umbra.panels :refer [panel opened text! hide!]]
            [umbra.passport :refer [shown?]]
            [umbra.post :refer [post-now strangers behind-us can-write unanswered?]]
            [umbra.sound :refer [bell say-line]]
            [umbra.state :refer [online pilot-id visible resting?]]))

(defonce ^:private listed-friends "")    ; what the page shows, so that it is not built twice
(defonce ^:private no-place false)       ; the browser had no room for the last change

(defn- how-far "Where my name stands with that planet." [a]
  (let [on (friend? a) waits (owed-to a)]
    (cond
      (blocked? a) "blocked, hears nothing from you"
      (and (not on) waits) "no friend any more · your name is taken back once you are both in the game"
      (not on) "does not see your name"
      (= (my-name) "") "friend · you have no name yet"
      (nil? waits) (str "friend · sees you as " (my-name))
      (not can-write) "friend · this browser is too old to send your name"
      (or (not (shown?)) (.has strangers a)) "friend · does not know your planet yet: get close and show it, or send your card"
      (.has behind-us a) "friend · has an older version of the game, so your name waits"
      (unanswered? a) "friend · does not answer: an older game, or messages are switched off there"
      :else "friend · your name goes over once you are both in the game")))

(defn- change-friend [a on]
  (set! no-place (not (befriend a on)))
  (when-not no-place
    (post-now a)
    (bell (if on 784 392) 0.5)))
(defn add-friend "From the list of pilots nearby." [a]
  (change-friend a true)
  (say-line (cond no-place "This browser has no room for that"
                  (= (my-name) "") "Added to friends · give yourself a name under ? · Friends"
                  :else (str "Added to friends · there you are " (my-name))) 4))

(defn- friend-row [r]
  (let [a (.-a r) on (friend? a) row (js/document.createElement "div") name (js/document.createElement "b")
        about (js/document.createElement "span") button (js/document.createElement "button")]
    (set! (.-textContent name) (title-for r))
    (set! (.-textContent about) (how-far a))
    (set! (.-textContent button) (if on "Remove" "Add"))
    (.setAttribute button "aria-label" (str (if on "Remove from friends: " "Add to friends: ") (title-for r)))
    (set! (.-disabled button) (and (not on) (blocked? a)))
    (when on (set! (.-className row) "new"))
    (set! (.-onclick button) (fn [] (change-friend a (not on)) (names/names-changed)))
    (.append row name about button)
    row))

(defn show-friends "Called twice a second while the page is open, and after every change." []
  (when (= visible "friends")
    (let [all (familiar-planets) rows (.concat (.filter all #(friend? (.-a %))) (.filter all #(not (friend? (.-a %))))) mine (my-name)
          key (js/JSON.stringify #js [mine pilot-id online no-place (.map rows #(str (title-for %) (how-far (.-a %))))])]
      (when (not= key listed-friends)
        (set! listed-friends key)
        (text! "nameNote" (cond no-place "This browser has no room, so nothing has changed."
                                (= mine "") (str "Without a name you are " (callsign pilot-id) " to everybody, and somebody else at the next launch.")
                                :else (str "Friends see " mine ". Everybody else sees " (callsign pilot-id) ", and another callsign at the next launch.")))
        (hide! "noFriends" (pos? (.-length rows)))
        (.apply (.-replaceChildren ($ "friendList")) ($ "friendList") (.map rows friend-row))))))
(set! names/names-changed #(show-friends))
(defmethod opened "friends" [_]
  (sets! listed-friends "", no-place false)
  (set! (.-value ($ "myName")) (my-name))
  (text! "nameKept" "Save")
  (show-friends))

(set! (.-onsubmit ($ "myNameForm"))
      (fn [e]
        (.preventDefault e)
        (when-not (resting?)
          (let [before (my-name) changed (call-myself (.-value ($ "myName")))]
            (set! no-place (and (not changed) (not= before (names/plain-name (.-value ($ "myName"))))))
            (doseq [a (names/friends-here)] (post-now a))
            (set! (.-value ($ "myName")) (my-name))
            (text! "nameKept" (cond no-place "No room" (some-text? (my-name)) "Saved" changed "Removed" :else "Save"))
            (show-friends)))))
(set! (.-oninput ($ "myName")) #(text! "nameKept" "Save"))
(set! (.-onclick ($ "friends")) #(panel "friends"))
