;; SPDX-License-Identifier: MPL-2.0
(ns umbra.mail
  "The page Messages: whom you write with, and one conversation. What is kept is
  in letters.cljs, how it travels in post.cljs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ some-text?]]
            [umbra.lang :refer [put! sets!]]
            [umbra.letters :as letters :refer [LONGEST QUEUE letters-of letter-rows known-friend waiting-for waits? write-letter unread-in mark-read
                                               let-write quiet-planet wipe-letters allow-letters letters-on?]]
            [umbra.met :refer [familiar-planets title-for]]
            [umbra.panels :as panels :refer [panel opened closed text! hide!]]
            [umbra.passport :refer [shown?]]
            [umbra.post :as post :refer [posts strangers can-write follow-post left-at-node? post-now unanswered?]]
            [umbra.sound :refer [bell say-line]]
            [umbra.state :refer [online visible resting?]]
            [umbra.talk :refer [close-talk]]
            [umbra.vault :refer [node]]))

(defonce ^:private with nil)             ; the planet whose conversation is open
(defonce ^:private listed-mail "")       ; what the page shows, so that it is not built twice
(defonce ^:private refused "")           ; why the last message was not taken
(defonce ^:private sure-to-wipe false)
(def ^:private no-room-here "This browser has no room, so nothing has changed.")

(defn- name-for [a] (if-let [r (known-friend a)] (title-for r) "A planet"))
(defn- when-written [t]
  (let [d (js/Date. t) today (= (.toDateString d) (.toDateString (js/Date.)))]
    (.toLocaleString d "en" (if today #js {:hour "numeric" :minute "2-digit"} #js {:day "numeric" :month "short" :hour "numeric" :minute "2-digit"}))))
(defn- element [tag text] (let [e (js/document.createElement tag)] (set! (.-textContent e) text) e))

;; ---------- the list ----------
(defn- newest [r] (.at (.-m r) -1))
(defn- about [r]
  (let [n (unread-in r) l (newest r) w (.-length (waiting-for r))]
    (str (cond (= (.-q r) 2) "blocked"
               (pos? n) (str n (if (= n 1) " new message" " new messages"))
               (pos? w) (str w (if (= w 1) " message waits" " messages wait"))
               l (str "last " (when-written (aget l 1)))
               :else "")
         (when (= (.-q r) 1) " · muted"))))
(defn- show-people []
  (let [time-of (fn [a] (if-let [l (newest (letters-of a))] (aget l 1) 0))
        rows (.sort (.map (familiar-planets) (fn [p i] #js [(.-a p) (time-of (.-a p)) i])) #(let [d (- (aget %2 1) (aget %1 1))] (if (zero? d) (- (aget %1 2) (aget %2 2)) d)))]
    (hide! "noMail" (pos? (.-length rows)))
    (set! (.-checked ($ "mailOn")) (letters-on?))
    (.apply (.-replaceChildren ($ "mailList")) ($ "mailList")
            (.map rows (fn [[a]]
                         (let [r (letters-of a) row (js/document.createElement "div") button (element "button" (if (.-length (.-m r)) "Open" "Write"))]
                           (set! (.-textContent button) (if (pos? (.-length (.-m r))) "Open" "Write"))
                           (set! (.-onclick button) #(panels/open-letters a))
                           (when (pos? (unread-in r)) (set! (.-className row) "new"))
                           (.append row (element "b" (name-for a)) (element "span" (about r)) button)
                           row))))))

;; ---------- one conversation ----------
(defn- how-it-stands [r name]
  (let [n (.-length (waiting-for r)) it (if (= n 1) "It" "They")]
    (cond
      (not= refused "") refused
      (= (.-q r) 2) (str "Blocked. Nothing from " name " gets here, and your game does not say so.")
      (not can-write) "This browser is too old for private messages. An update brings what they need."
      (zero? n) (if (= (.-q r) 1) "Muted. Messages come without a sound." "")
      (not online) "Fly with others is switched off, so nothing leaves this device."
      (not (shown?)) (str name " does not know your planet yet. Get close and show it, or send your card. " it " will wait.")
      (.has strangers with) (str name " does not know your planet yet, or forgot it. Get close and show it, or send your card. " it " will wait.")
      (.has posts with) (str "On the way to " name ".")
      (unanswered? with) (str name " does not answer. Their game may be older than yours, or they let nobody write.")
      :else (str it (if (= n 1) " waits" " wait") " on this device"
                 (when (left-at-node? with) (str ", and sealed at the node, for the case that " name " uses the same one"))
                 ". " it (if (= n 1) " goes" " go") " over by " (if (= n 1) "itself" "themselves") " once you are both in the game."))))
(defn- line-of [l]
  (let [mine (= (aget l 2) 1) row (js/document.createElement "div") p (element "p" (aget l 4))]
    (set! (.-dir p) "auto")
    (when mine (set! (.-className row) "mine"))
    (.append row p (element "small" (str (when-written (aget l 1)) (when mine (if (waits? l) " · waits" " · delivered")))))
    row))
(defn- show-conversation []
  (let [r (letters-of with) name (name-for with) request (and (zero? (.-k r)) (pos? (.-length (.-m r))) (not= (.-q r) 2)) box ($ "mailLines")
        stays (< (- (or (.-scrollHeight box) 0) (or (.-scrollTop box) 0) (or (.-clientHeight box) 0)) 40)]
    (text! "mailName" name)
    (hide! "mailAsk" (not request))
    (text! "mailAskText" (str name " writes to you for the first time. Until you answer, no more than three messages get through."))
    (.apply (.-replaceChildren box) box (.map (.-m r) line-of))
    (when stays (set! (.-scrollTop box) (.-scrollHeight box)))
    (hide! "mailForm" (= (.-q r) 2))
    (text! "mailNote" (how-it-stands r name))
    (text! "mailMute" (if (= (.-q r) 1) "Unmute" "Mute"))
    (hide! "mailMute" (= (.-q r) 2))
    (text! "mailBlock" (if (= (.-q r) 2) "Unblock" "Block"))
    (text! "mailWipe" (if sure-to-wipe "Tap again: delete all" "Delete messages"))))

(defn show-mail "Called twice a second while the page is open, and after every change." []
  (when (= visible "letters")
    (let [gone-now (and with (nil? (known-friend with)))
          key (js/JSON.stringify (if (and with (not gone-now))
                                   (let [r (letters-of with)] #js [with (name-for with) (.-m r) (.-q r) (.-k r) sure-to-wipe (how-it-stands r (name-for with))])
                                   #js [(.map (familiar-planets) #(.-a %)) (.map (letter-rows) #(about %)) (letters-on?)]))]
      (when gone-now (set! with nil))
      (when (not= key listed-mail)
        (set! listed-mail key)
        (hide! "mailAll" with)
        (hide! "mailOne" (not with))
        (if with
          (do (show-conversation)
              (when-not (.-hidden js/document) (mark-read with)))
          (show-people))))))
(set! letters/letters-changed #(show-mail))

(defn- open-mail "The conversation with a planet, or without one the list." [a]
  (when-not (resting?)
    (close-talk)
    (sets! with a, listed-mail "", refused "", sure-to-wipe false)
    (follow-post a)
    (when-not (= visible "letters") (panel "letters"))
    (set! (.-value ($ "mailText")) "")
    (show-mail)
    (when a (let [box ($ "mailLines")] (set! (.-scrollTop box) (.-scrollHeight box))))))
(set! panels/open-letters #(open-mail %))
(defmethod opened "letters" [_] (show-mail))
(defmethod closed "letters" [_] (sets! with nil, listed-mail "", refused "") (follow-post nil))

(set! post/letter-came
      (fn [a n]
        (let [r (letters-of a) reading (and (= visible "letters") (= with a))]
          (when (zero? (.-q r))
            (bell 880 0.5)
            (bell 1175 0.7 0.1)
            (when-not reading
              ;; Not what they wrote: somebody may look over your shoulder.
              (say-line (if (zero? (.-k r)) (str "✉ " (name-for a) " writes to you for the first time") (str "✉ " (name-for a) " wrote to you")) 4.5)))
          (show-mail))))

(defn- send-typed []
  (let [field ($ "mailText") text (.trim (.-value field))]
    (when (some-text? text)
      (if (write-letter with text)
        (do (set! refused "")
            (set! (.-value field) "")
            (post-now with)
            (bell 587 0.4)
            (show-mail)
            (let [box ($ "mailLines")] (set! (.-scrollTop box) (.-scrollHeight box))))
        (do (set! refused (if (>= (.-length (waiting-for (letters-of with))) QUEUE)
                            (str QUEUE " messages wait already. More can follow once they are delivered.")
                            "This browser has no room for it, so it was not sent."))
            (show-mail))))))

(let [click (fn [id f] (set! (.-onclick ($ id)) f)) field ($ "mailText")
      rule (fn [level] (fn [] (set! refused (if (quiet-planet with (if (= (.-q (letters-of with)) level) 0 level)) "" no-room-here)) (show-mail)))]
  (set! (.-maxLength field) LONGEST)
  (set! (.-onsubmit ($ "mailForm")) (fn [e] (.preventDefault e) (send-typed)))
  (set! (.-onkeydown field) (fn [e] (when (and (= (.-key e) "Enter") (not (.-shiftKey e)) (not (.-isComposing e))) (.preventDefault e) (send-typed))))
  (click "mailBack" #(open-mail nil))
  (click "mailYes" #(do (let-write with) (show-mail)))
  (click "mailNo" #(do (quiet-planet with 2) (show-mail)))
  (click "mailMute" (rule 1))
  (click "mailBlock" (rule 2))
  (click "mailWipe" #(if sure-to-wipe
                       (do (sets! sure-to-wipe false, refused (if (wipe-letters with) "" no-room-here)) (show-mail))
                       (do (set! sure-to-wipe true) (show-mail))))
  (click "letters" #(open-mail nil))
  (set! (.-onchange ($ "mailOn")) #(allow-letters (.-checked ($ "mailOn")))))
