;; SPDX-License-Identifier: MPL-2.0
(ns umbra.main
  "Buttons, keys, and the frame that calls everything else."
  (:refer-clojure :exclude [min])
  (:require [umbra.aid :refer [lend-hands]]
            [umbra.arts :refer [use-skill!]]
            [umbra.base :refer [$ on arr sub white save-local]]
            [umbra.circle :refer [show-friends]]
            [umbra.canvas :refer [label paint-stones] :refer-macros [saved]]
            [umbra.chores :refer [send-courier]]
            [umbra.deal :refer [show-deal]]
            [umbra.devices :refer [hand keep-up show-chain wake-link]]
            [umbra.flight :refer [flight]]
            [umbra.friends :as friends :refer [called callsign chat-on set-online sweep transmit unseen?]]
            [umbra.helm :refer [stop]]
            [umbra.home :refer [forge save-home settle]]
            [umbra.mail :refer [show-mail]]
            [umbra.post :refer [carry-letters]]
            [umbra.hud :as hud :refer [hud stat show-perf]]
            [umbra.lang :refer [min ceil round attempt sets! +!]]
            [umbra.lens :refer [home-view find-spirit resize set-depth]]
            [umbra.paint.map :refer [build-chart chart-ready? chart-row]]
            [umbra.paint.spirit :refer [dawn]]
            [umbra.paint.world :refer [world]]
            [umbra.muster :refer [press-burst]]
            [umbra.roster]
            [umbra.growth :refer [on-bar]]
            [umbra.skills]
            [umbra.panels :as panels :refer [panel clear-input text!]]
            [umbra.names :refer [my-name]]
            [umbra.neighbours :refer [wake-looks]]
            [umbra.parley :refer [converse]]
            [umbra.passport :refer [vouch]]
            [umbra.radio :refer [connected? maintain]]
            [umbra.siege :refer [can-call?]]
            [umbra.sound :refer [actx hum listen toggle-sound]]
            [umbra.space :refer [adrift at-home by-planet? deepest sx sy waygate wealth]]
            [umbra.state :refer [canvas c W H home stage age clock scale view-scale want held boost-finger hover visible low calm
                                 clean muted link online pilots pilot-id resting?]]
            [umbra.stores :refer [keep-stores leave-soon]]
            [umbra.talk :refer [open-talk close-talk nearby]]
            [umbra.touch]
            [umbra.travel :refer [go-home hit-gate open-gate show-ways]]
            [umbra.vault :refer [wake-node tend-boxes]]
            [umbra.visit :refer [visits away-soon]]))

(defonce last-frame 0)

;; ---------- the page over the game ----------
(defn- who-is-here []
  (cond
    (not online) (if link "Only your own devices hear from this one." "Offline. Nothing is sent.")
    (unseen?) "You arrive here under a new callsign. Nobody sees you for a moment."
    (connected?) (str "You are " (callsign pilot-id) (when (not= (my-name) "") (str ", and " (my-name) " to your friends")) ". "
                      (if (pos? (.-size pilots))
                        (str "Here now: " (.join (.map (.slice (arr (.values pilots)) 0 12) #(if (.-planet %) (str (called %) " (" (.-call %) ")") (.-call %))) ", ") ".")
                        "Nobody else is here right now."))
    :else "Connecting…"))
(defn info []
  (when (not= visible "") (text! "stats" stat))
  (case visible
    "carry" (show-chain)
    "deal" (show-deal)
    "letters" (show-mail)
    "friends" (show-friends)
    "gate" (show-ways)
    "help" (let [s (who-is-here)] (when (not= (.-textContent ($ "who")) s) (text! "who" s)))
    nil))
(set! panels/refresh #(info))

(defn toggle-map [] (if (adrift) (home-view) (set-depth (deepest))))

(defn ^:async share-home "A picture of the planet without buttons, to show a friend." []
  (panel)
  (set! clean true)
  (world)
  (set! clean false)
  (saved
   (set! (.-shadowColor c) "#000")
   (set! (.-shadowBlur c) 9)
   (label (.-name home) (/ W 2) (- H 100) 30 white "center" 700)
   (label (str "◆ " (wealth) " light gathered  ·  UMBRA") (/ W 2) (- H 68) 14 sub "center" 500))
  (let [blob (await (js/Promise. (fn [done] (.toBlob canvas done))))]
    (hand (js/File. #js [blob] "my-planet.png" #js {:type "image/png"}) "Picture saved")))

(defn- tap-boost "A boost from the keyboard has no finger to lift." []
  (set! boost-finger -1)
  (js/setTimeout #(when (= boost-finger -1) (set! boost-finger nil)) 420))

(defn- use-place "A place on the bar. A free one opens the tree." [i] (if (aget (on-bar) i) (use-skill! i) (panel "skills")))
(def ^:private at-once "In a fight one finger leads the spirit. A second one makes no click, so these go off when they are touched."
  #{"burst" "art1" "art2" "art3" "art4"})
(defn- press [id e]
  (case id
    "help" (panel "help")
    "audio" (toggle-sound)
    "home" (find-spirit)
    "nest" (go-home)
    "crew" (panel "crew")
    "mail" (panels/open-letters nil)
    "send" (send-courier)
    "forge" (forge)
    "switch" (panel "planets")
    "self" (panel "friends")
    "call" (panel "siege")
    "burst" (press-burst)
    "rise" (panel "skills")
    ("art1" "art2" "art3" "art4") (use-place (dec (js/Number (subs id 3))))
    "chat" (open-talk)
    "boost" (when (zero? (.-detail e)) (tap-boost)))
  (when (not= id "chat") (.blur ($ id))))
(doseq [id ["help" "audio" "boost" "home" "nest" "forge" "chat" "switch" "self" "crew" "send" "mail" "call" "burst" "rise" "art1" "art2" "art3" "art4"]]
  (let [b ($ id)]
    (set! (.-onmouseenter b) #(set! hover id))
    (set! (.-onmouseleave b) #(set! hover ""))
    (set! (.-oncontextmenu b) #(.preventDefault %))
    (if (at-once id)
      (do (set! (.-onpointerdown b) #(when (zero? (.-button %)) (.preventDefault %) (press id %)))
          (set! (.-onclick b) #(when (zero? (.-detail %)) (press id %)))) ; from the keyboard
      (set! (.-onclick b) #(press id %)))))

(let [boost ($ "boost") shade ($ "shade")
      tick (fn [id value f] (when (some? value) (set! (.-checked ($ id)) value)) (set! (.-onchange ($ id)) #(f (.-checked ($ id)))))]
  (set! (.-onpointerdown boost)
        #(when (= (.-button %) 0) (set! boost-finger (.-pointerId %)) (.setPointerCapture boost (.-pointerId %))))
  (set! (.-onlostpointercapture boost) #(set! boost-finger nil))
  (set! (.-onclick ($ "friend")) #(share-home))
  (set! (.-onclick ($ "journey")) #(panel "journey"))
  (set! (.-onclick ($ "close")) #(panel))
  (set! (.-onclick ($ "back")) #(panel))
  (set! (.-onclick shade) #(when (identical? (.-target %) shade) (panel)))
  (tick "meter" nil #(set! hud/show-perf %))
  (tick "net" online #(set-online %))
  (tick "talks" chat-on #(do (set! friends/chat-on %) (save-local "chat" (if % "1" "0"))))
  (tick "eco" nil #(do (set! low %) (resize))))

;; ---------- keys ----------
(defn- key-down [e]
  (let [code (.-code e)]
    (cond
      (identical? (.-target e) ($ "say")) (when (= code "Escape") (close-talk))
      (= code "Escape") (cond (not= visible "") (panel) (adrift) (toggle-map) :else (stop))
      (or (not= visible "") (resting?) (.-metaKey e) (.-ctrlKey e) (.-altKey e)) nil
      (= code "KeyX") (stop)
      :else
      (do
        (when (#{"ArrowUp" "ArrowDown" "ArrowRight" "ArrowLeft" "Minus" "Equal"} code) (.preventDefault e))
        (.add held code)
        (when-not (.-repeat e)
          (case code
            "KeyE" (let [p (waygate stage)] (when (hit-gate (sx (.-x p)) (sy (.-y p))) (open-gate)))
            ("Equal" "NumpadAdd") (set-depth (- want 0.86))
            ("Minus" "NumpadSubtract") (set-depth (+ want 0.86))
            "Digit0" (find-spirit)
            "KeyM" (toggle-map)
            "KeyH" (panel "help")
            "KeyG" (panel "journey")
            "KeyP" (panel "planets")
            "KeyN" (when (and (at-home) (can-call?)) (panel "siege"))
            ("Digit1" "Digit2" "Digit3" "Digit4") (use-place (dec (js/Number (subs code 5))))
            "KeyK" (panel "skills")
            "Space" (do (.preventDefault e) (press-burst))
            "KeyB" (go-home)
            "KeyV" (toggle-sound)
            "KeyL" (panels/open-letters nil)
            "KeyC" (if (by-planet?) (panel "crew") (send-courier))
            ("Enter" "KeyT") (do (.preventDefault e) (open-talk))
            "KeyF" (do (set! hud/show-perf (not show-perf)) (set! (.-checked ($ "meter")) show-perf))
            nil))))))
(on js/globalThis "keydown" :keys #(key-down %))
(on js/globalThis "keyup" :keys-up #(.delete held (.-code %)))
(let [release #(when (= (.-pointerId %) boost-finger) (set! boost-finger nil))]
  (on js/globalThis "pointerup" :boost release)
  (on js/globalThis "pointercancel" :boost-lost release))
(on js/globalThis "blur" :input #(clear-input))
(on js/globalThis "pagehide" :save #(save-home))
(on js/globalThis "resize" :size #(resize))
(on js/document "visibilitychange" :main
    (fn []
      (clear-input)
      (set! last-frame 0)
      (when (.-hidden js/document) (save-home) (away-soon) (leave-soon))
      (when (and actx (not muted)) (if (.-hidden js/document) (.suspend actx) (.resume actx)))))

;; ---------- a frame ----------
(defonce ^:private frame-count 0)
(defonce ^:private measured-at 0)

(defn- count-frame [t]
  (+! frame-count 1)
  (when (zero? measured-at) (set! measured-at t))
  (when (>= (- t measured-at) 1000)
    (set! hud/stat (str (round (/ (* frame-count 1000) (- t measured-at))) " FPS  ·  " (.-width canvas) "×" (.-height canvas)
                        "  ·  " (if js/CLIPS "CLIPS" "small engine")))
    (sets! frame-count 0, measured-at t)
    (hum)))

(defn draw [t]
  (js/requestAnimationFrame #(draw %))
  (when-not (or (.-hidden js/document) (< (- t last-frame) (cond calm 600 low 31 :else 0)))
    (let [seconds (if (zero? last-frame) 0.016 (min 0.14 (/ (- t last-frame) 1000)))
          steps (ceil (* seconds 90))]
      (sets! last-frame t, clock t)
      (count-frame t)
      (dotimes [_ steps] (flight (/ seconds steps)))
      (world)
      (hud)
      (dawn)
      (when (and (not (chart-ready?)) (> age 1)) (build-chart chart-row)))))

(defonce ^:private beat
  (js/setInterval (fn [] (maintain) (transmit) (sweep) (nearby) (vouch) (converse) (carry-letters) (visits) (lend-hands) (keep-up) (keep-stores) (tend-boxes)) 120))

(defn- stay "Asks the browser to keep the planet when space is short. Firefox would put that question to the player, so it is not asked." []
  (when (and (pos? (or (.-trips home) 0)) (not (.includes js/navigator.userAgent "Firefox")))
    (attempt (some-> js/navigator.storage .persist (.catch (fn []))))))

(defn ^:export start []
  (paint-stones)
  (resize)
  (set! view-scale scale)
  (listen)
  (settle)
  (world)
  (hud)
  (dawn)
  (set! (.-hidden ($ "issue")) true)
  (wake-looks)
  (wake-node)
  (wake-link)
  (maintain)
  (stay)
  (js/setInterval #(info) 500)
  (js/requestAnimationFrame #(draw %)))
