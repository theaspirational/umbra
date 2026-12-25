;; SPDX-License-Identifier: MPL-2.0
(ns umbra.deal
  "The page Promises: what one planet and yours owe each other, how far you trust
  it, and the way side by side, from a screen to a camera."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ arr]]
            [umbra.devices :as devices :refer [hand]]
            [umbra.eye :refer [read-picture]]
            [umbra.flicker :refer [picture collector collect-picture]]
            [umbra.lang :refer [min max floor round attempt put! sets!]]
            [umbra.ledger :as ledger :refer [row-of rows-kept owes totals latest split-line? room-for standing-of choices-for open-book
                                             promise-units settle-units forgive-units cross-out count-all choose-trust choose-pot]]
            [umbra.met :refer [planets title-for]]
            [umbra.panels :as panels :refer [panel opened closed text! hide!]]
            [umbra.parley :as parley :refer [talks present? waiting? calls-to acquainted deliver-sheets show-standing note-for card-note take-note]]
            [umbra.passport :as passport :refer [shown? show-met]]
            [umbra.qr :refer [draw-big]]
            [umbra.rules :refer [law]]
            [umbra.sky :refer [base64 from-base64]]
            [umbra.sound :refer [bell say-line]]
            [umbra.state :as state :refer [visible]]
            [umbra.talk :refer [close-talk]]))

(defonce ^:private line "")              ; what just happened, on the page
(defonce ^:private asked nil)            ; a promise that waits for the second tap
(defonce ^:private drawn "")             ; what the page shows, so that it is not built twice
(defonce ^:private flicker-beat nil)
(defonce ^:private camera nil)
(defonce ^:private scan 0)               ; the present scan, so that an old one ends
(declare show-deal)

(defn units "3 units, 1 unit." [n] (str n (if (= n 1) " unit" " units")))
(defn- title-of-planet [address] (let [r (.get planets address)] (if r (title-for r) "A planet")))

;; ---------- news ----------
(defn tidings "One line about sheets that came in." [address news]
  (let [name (title-of-planet address) now (owes (.-row news)) was (- now (.-change news))
        paid (min (max 0 (- was)) (max 0 (.-change news))) more (- (max 0 now) (max 0 was)) over (- more (.-counted news))]
    (cond
      (and (pos? more) (pos? over)) (str name " promised " (units more) " · " (if (pos? (.-counted news)) (str (.-counted news) " count, " over) "all") " over your limit")
      (pos? more) (str name " promised you " (units more))
      (pos? paid) (str name " crossed out " (units paid) " of your debt")
      (not (zero? (.-change news))) (str "Your promises with " name " caught up")
      :else "")))
(defn- tell-news [address news]
  (let [s (tidings address news)]
    (when (not= s "")
      (bell 659 0.7)
      (bell (if (.includes s "over your limit") 311 988) 0.9 0.12)
      (if (and (= visible "deal") (= parley/wished address)) (set! line s) (say-line (str "⌂ " s) 6)))
    (show-deal)))
(set! parley/heard-sheets #(tell-news %1 %2))
(set! parley/heard-words
      (fn [address good]
        (let [s (if good (str "Others you dealt with speak for " (title-of-planet address)) (str (title-of-planet address) " knows nobody who dealt with you"))]
          (if (= visible "deal") (set! line s) (when good (say-line s 4)))
          (show-deal))))

;; ---------- the page ----------
(defn open-deal "The page of one planet, or without one the way side by side." [address]
  (close-talk)
  (sets! parley/wished address, line "", asked nil, drawn "")
  (panel "deal"))
(set! panels/open-planet #(open-deal %))

(def ^:private happenings ["" "You promised" "They gave back" "You crossed out" "In your favour" "In their favour"])
(defn- when-was [t] (.toLocaleDateString (js/Date. t) "en" #js {:day "numeric" :month "short"}))
(defn- options "Fills a list to choose from." [id values now]
  (let [all (sort (distinct (conj (vec values) now)))]
    (.apply (.-replaceChildren ($ id)) ($ id)
            (to-array (map (fn [n] (let [o (js/document.createElement "option")] (put! o value (str n)) (set! (.-textContent o) (str n)) o)) all)))
    (set! (.-value ($ id)) (str now))))

(defn- what-to-do "The line below the buttons: the question, the news, or how things stand." [r name]
  (let [talk (.get talks (.-a r)) here (present? (.-a r))]
    (cond
      asked (str "Tap again: " (:text asked))
      (not= line "") line
      (not (shown?)) (str "Show your planet or send your card first, so that " name " knows who promises.")
      (and talk (.-unknown talk)) (str name " does not know your planet yet. Get close and show it.")
      (waiting? r) (if here (str "On its way to " name "…") (str name " has not heard this yet. It goes over when you meet, or side by side."))
      (pos? (.-length (.-o r))) (let [room (.-room (latest (.-o r)))]
                                  (str "Both of you hold the same. " (if (pos? room) (str name " lets you owe " (units room) " more.") (str name " does not let you owe more now."))))
      here (if (> (calls-to (.-a r)) 2)
             (str name " does not answer. Their game may be older than yours, or your planet is new to them.")
             (str "Asking " name "…"))
      :else (str name " is not here now. You can go on, it will hear when you meet."))))

(defn show-deal []
  (when (= visible "deal")
    (let [address parley/wished known (and address (.get planets address))]
      (hide! "dealWith" (not known))
      (hide! "dealAlone" known)
      (hide! "dealLog" (not known))
      (if-not known
        (do (text! "dealName" "Side by side") (text! "dealAlone" (if (= line "") "Meet somebody new: one shows the card, the other scans it. Then the other way round. No internet is needed." line)))
        (let [r (row-of address) name (title-of-planet address) now (owes r) over (- (max 0 now) (.-ok r)) {:keys [score name-of]} {:score (:score (standing-of r)) :name-of (:name (standing-of r))}
              speakers (.filter (.-r r) #(pos? (.-e (row-of (aget % 0)))))
              key (js/JSON.stringify #js [address name now (.-ok r) (.-c r) score (.-length speakers) (.-length (.-h r)) (what-to-do r name) (:kind asked) (split-line? (.-o r)) (.-size (open-book)) (some? (.get talks address))])]
          (when (not= key drawn)
            (set! drawn key)
            (text! "dealName" name)
            (text! "dealState" (cond (pos? (.-ok r)) (str name " owes you " (units (.-ok r)) ".")
                                     (neg? now) (str "You owe " name " " (units (- now)) ".")
                                     :else "You are even."))
            (hide! "dealOver" (not (pos? over)))
            (text! "overText" (str (units over) (if (= over 1) " is" " are") " over your limit and " (if (= over 1) "does" "do") " not count. Hand nothing over for " (if (= over 1) "it." "them.")))
            (hide! "debtRow" (not (pos? (.-ok r))))
            (text! "dealNote" (what-to-do r name))
            (options "trust" (choices-for r) (.-c r))
            (text! "standing" (str name-of
                                   (when (pos? (.-e r)) (str " · gave back " (units (.-e r)) " to you"))
                                   (when (pos? (.-length speakers)) (str " · " (.join (.map (.slice speakers 0 3) (fn [[a n]] (str (title-of-planet a) " says " n))) ", ")))
                                   (when (split-line? (.-o r)) " · two different sheets came under one number, so a copy of this planet may be in use")))
            (hide! "vouchRow" (not (and (.get talks address) (.some (rows-kept) #(and (not= (.-w %) "") (not= (.-a %) address))))))
            (.apply (.-replaceChildren ($ "dealPast")) ($ "dealPast")
                    (.map (.slice (.-h r) 0 12)
                          (fn [[t what n]]
                            (let [row (js/document.createElement "div") a (js/document.createElement "span") b (js/document.createElement "b")]
                              (set! (.-textContent a) (str (when-was t) " · " (happenings what)))
                              (set! (.-textContent b) (str n))
                              (.append row a b)
                              row))))))))))

(defn- typed "The number in the field, or nil." []
  (let [n (js/Number (.-value ($ "units"))) most (:once (first (:trust law)))]
    (if (and (int? n) (<= 1 n most)) n (do (sets! asked nil, line (str "Write a whole number from 1 to " most ".")) nil))))
(defn- twice "Asks before it signs, because a signature cannot be taken back." [kind n text f]
  (if (and asked (= (:kind asked) kind) (= (:n asked) n))
    (let [address parley/wished done (f)]
      (sets! asked nil, line (if done "" "There is no room for this here, so nothing was signed."))
      (when done
        (set! (.-value ($ "units")) "")
        (bell 523 0.7)
        (bell 784 0.9 0.1)
        (passport/mark-as-shown)
        (deliver-sheets address)))
    (sets! asked {:kind kind :n n :text text}, line ""))
  (show-deal))

(defn- owe []
  (when-let [n (typed)]
    (let [r (row-of parley/wished) name (title-of-planet parley/wished) back (min n (.-ok r)) more (- n back) l (latest (.-o r))]
      (twice "owe" n
             (str (if (pos? back) (str name " gives back " (units back) (when (pos? more) " and ")) "")
                  (when (pos? more) (str "you will owe " name " " (units more) (when (neg? (- (owes r) back)) " more")))
                  (when (and l (pos? more) (> (+ (max 0 (- (owes r))) more) (+ (max 0 (- (owes r))) (.-room l)))) (str ". That is over what " name " lets you owe"))
                  ".")
             #(promise-units parley/wished n))))
  (show-deal))
(defn- about-their-debt [kind text f]
  (when-let [n (typed)]
    (if (> n (.-ok (row-of parley/wished)))
      (sets! asked nil, line "They do not owe you that much.")
      (twice kind n (text (units n)) #(f parley/wished n))))
  (show-deal))

;; ---------- side by side ----------
(defn- quiet-side "Ends the moving code and the camera." []
  (js/clearInterval flicker-beat)
  (sets! flicker-beat nil, scan (inc scan), state/calm false)
  (when camera (.forEach (.getTracks camera) #(.stop %)) (set! camera nil))
  (put! ($ "eye") srcObject nil)
  (hide! "flick" true)
  (hide! "eye" true)
  (text! "showCode" "My code")
  (text! "scanCode" "Scan")
  (text! "sideNote" ""))

(defn- my-note [] (if parley/wished (note-for parley/wished) (card-note)))
(defn- show-code []
  (if flicker-beat
    (quiet-side)
    (do
      (quiet-side)
      (if-let [message (my-note)]
        (let [n (atom 0)
              next (fn [] (draw-big (picture message @n) ($ "flick")) (swap! n #(js-mod (inc %) 4096)))]
          (hide! "flick" false)
          (text! "showCode" "Stop")
          (text! "sideNote" "The code moves. Hold the camera of the other device still in front of it for a few seconds.")
          (next)
          (set! state/calm true)
          (set! flicker-beat (js/setInterval next 150)))
        (text! "sideNote" "There is no room for this here, so nothing was signed.")))))

(defn hear-message "What came from the other screen, or in a file. True if it was for us." [b]
  (let [got (attempt (take-note b))]
    (cond
      (or (nil? got) (.-false got)) (do (text! "sideNote" "This was no promise from Umbra, or its keys are old. Nothing has changed.") false)
      (.-own got) (do (text! "sideNote" "This is your own code. Let the other device scan it.") false)
      (.-other got) (do (text! "sideNote" "This promise is for another planet. Nothing has changed.") false)
      :else
      (let [address (.-address got) news (.-news got) s (if news (tidings address news) "")]
        (sets! parley/wished address, asked nil, drawn "", line (cond (not= s "") s news "Nothing new in it. Both of you hold the same." :else (str "You know " (title-of-planet address) " now. Let them scan your card too.")))
        (bell 659 0.7)
        (bell (if (.includes s "over your limit") 311 988) 0.9 0.12)
        (deliver-sheets address)
        true))))

(defn- ^:async scan-code []
  (if camera
    (quiet-side)
    (do
      (quiet-side)
      (let [mine scan video ($ "eye") got (collector) W 600
            canvas (put! (js/document.createElement "canvas") width W, height W)
            g (.getContext canvas "2d" #js {:willReadFrequently true})
            stream (try (await (.getUserMedia js/navigator.mediaDevices #js {:audio false :video #js {:facingMode "environment" :width #js {:ideal 1280} :height #js {:ideal 720}}}))
                        (catch :default e (if (= (.-name e) "NotAllowedError") "closed" "none")))]
        (cond
          (string? stream) (text! "sideNote" (if (= stream "closed") "The browser does not let the game use the camera. Send a file instead." "No camera here. Send a file instead."))
          (not= mine scan) (.forEach (.getTracks stream) #(.stop %))
          :else
          (let [look (fn look []
                       (when (= mine scan)
                         (let [w (.-videoWidth video) h (.-videoHeight video) size (min w h)]
                           (when (pos? size)
                             (.drawImage g video (/ (- w size) 2) (/ (- h size) 2) size size 0 0 W W)
                             (when-let [b (attempt (read-picture (.-data (.getImageData g 0 0 W W)) W W))]
                               (when-let [message (collect-picture got b)]
                                 (quiet-side)
                                 (hear-message message)
                                 (show-deal))))
                           (when (= mine scan)
                             (when (pos? (.-got got)) (text! "sideNote" (str "Reading · " (floor (* 100 (/ (.-got got) (.-k got)))) "%")))
                             (js/setTimeout look 30)))))]
            (sets! camera stream, state/calm true)
            (put! video srcObject stream)
            (hide! "eye" false)
            (text! "scanCode" "Stop")
            (text! "sideNote" "Point the camera at the moving code until it fills most of the picture.")
            (attempt (await (.play video)))
            (look)))))))

(def ^:private stamp "UMBRA-NOTE-1 ")
(defn- send-note []
  (if-let [message (my-note)]
    (hand (js/File. #js [stamp (base64 message)] "umbra-promise.txt" #js {:type "text/plain"}) "Saved to a file")
    (text! "sideNote" "There is no room for this here, so nothing was signed.")))
(set! devices/other-file
      (fn [text]
        (when (.startsWith text stamp)
          (open-deal nil)
          (hear-message (or (attempt (from-base64 (.trim (.slice text (count stamp))))) (js/Uint8Array. 1)))
          (show-deal)
          true)))

;; ---------- all of them, on the page Journey ----------
(defn show-credit []
  (when (= visible "journey")
    (let [rows (rows-kept) in (.reduce rows #(+ %1 (.-ok %2)) 0) out (.reduce rows #(+ %1 (max 0 (- (owes %2)))) 0)]
      (text! "creditCount" (str "Promises" (when (pos? in) (str " · owed to you " in)) (when (pos? out) (str " · you owe " out))))
      (options "pot" (map :units (:pot law)) (.-pot (open-book))))))
(defmethod opened "deal" [_] (quiet-side) (show-deal))
(defmethod closed "deal" [_] (quiet-side) (sets! parley/wished nil, line "", asked nil))
(set! ledger/book-changed #(do (show-deal) (show-met) (show-credit)))
(set! panels/show-promises #(show-credit))

(let [click (fn [id f] (set! (.-onclick ($ id)) f))]
  (click "owe" #(owe))
  (click "paid" #(about-their-debt "paid" (fn [n] (str "they gave you back " n ".")) settle-units))
  (click "letGo" #(about-their-debt "letGo" (fn [n] (str "you let go of " n ". Nobody owes them any more.")) forgive-units))
  (set! (.-oninput ($ "units")) #(do (sets! asked nil, line "") (show-deal)))
  (click "countOver" #(do (count-all parley/wished) (deliver-sheets parley/wished) (show-deal)))
  (click "dropOver" #(do (cross-out parley/wished) (deliver-sheets parley/wished) (show-deal)))
  (set! (.-onchange ($ "trust")) #(do (choose-trust parley/wished (js/Number (.-value ($ "trust")))) (deliver-sheets parley/wished) (show-deal)))
  (set! (.-onchange ($ "pot")) #(choose-pot (js/Number (.-value ($ "pot")))))
  (click "vouch" #(do (set! line (if (show-standing parley/wished) "Asked. They see only planets that you both dealt with." "")) (show-deal)))
  (click "showCode" #(show-code))
  (click "scanCode" #(scan-code))
  (click "sendNote" #(send-note))
  (click "sideBySide" #(open-deal nil)))
