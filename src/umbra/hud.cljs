;; SPDX-License-Identifier: MPL-2.0
(ns umbra.hud
  "Everything that lies over the world: numbers, buttons, bubbles. The buttons
  are real ones in the page, invisible, moved under what is drawn here."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ PI T now clamp gold ice white sub dark meters]]
            [umbra.canvas :refer [flare arc box label text-width diamond stroke!] :refer-macros [saved at path]]
            [umbra.friends :refer [callsign hue-of chat-on mutes mine audible unseen?]]
            [umbra.battle :refer [gunner full? dazed? burst-law]]
            [umbra.crew :refer [crew-total idle-count]]
            [umbra.cues :refer [cue too-early?]]
            [umbra.growth :refer [SLOTS level progress-up points-left on-bar]]
            [umbra.home :refer [here]]
            [umbra.lang :refer [min max sin pow floor log10 each]]
            [umbra.letters :refer [unread any-letters?]]
            [umbra.names :refer [my-name]]
            [umbra.neighbours :refer [name-of how-old]]
            [umbra.paint.arts :refer [draw-place draw-free-place draw-level]]
            [umbra.paint.defence :refer [draw-wave-line]]
            [umbra.paint.planet :refer [house written]]
            [umbra.paint.spirit :refer [guide]]
            [umbra.paint.sun :refer [tone]]
            [umbra.radio :refer [brokers connected?]]
            [umbra.rules :refer [rings armour]]
            [umbra.siege :refer [arena can-call? siege-on]]
            [umbra.space :refer [span distance sx sy edge ring-of deep-at sun-here out-of free adrift by-planet? in-zone? look-world title-of wealth affordable?]]
            [umbra.state :refer [c W H me home age port cx cy scale view-scale compact coarse hover visible clean muted flash notice
                                 map-open cargo shards pilots pilot-id online courier-load runner weather guest novice? loose fighting]]
            [umbra.talk :refer [talking?]]))

(defonce ^:private name-end 0)            ; how wide the name at the top is
(defonce show-perf false)
(defonce stat "")                        ; frames per second, for the help page

(defonce ^:private spots #js {})          ; middle and radius of the round ones, for a cue
(defn- region "Puts a real button under a drawing." [id x y w h]
  (aset spots id #js [(+ x (/ w 2)) (+ y (/ w 2)) (/ w 2)])
  (let [b ($ id) place (str x " " y " " w " " h)]
    (when (not= (.-place b) place)
      (set! (.-place b) place)
      (js/Object.assign (.-style b) #js {:left (str x "px") :top (str y "px") :width (str w "px") :height (str h "px")}))))
(defonce ^:private came #js {})           ; when each button came into sight
(defn- hide "Says whether a button is hidden." [id hidden]
  (cond hidden (aset came id nil) (nil? (aget came id)) (aset came id age))
  (set! (.-hidden ($ id)) hidden))
(defn- ease "A button does not jump into sight, it fades in." [id draw]
  (set! (.-globalAlpha c) (clamp (* 3 (- age (or (aget came id) -9))) 0 1))
  (draw)
  (set! (.-globalAlpha c) 1))

(defn- round-button [id x y r]
  (let [h (= hover id)]
    (arc x y r (if h "#233546e8" "#08101cc9") (if h "#cffaffae" "#c4e5ff42"))
    (region id (- x r 2) (- y r 2) (+ (* 2 r) 4) (+ (* 2 r) 4))))

(defn- corner "Where the round buttons at the bottom sit: distance from the side, height, radius.
  Boost and armour are on the left, the way home, the familiars and the courier on the right." []
  (let [r (if compact 24 27)]
    [(+ (if compact 23 41) r) (- H r (cond (< H 460) 18 compact 43 :else 47)) r]))
(defn- right-corner [] (let [[side y r] (corner)] [(- W side) y r]))

;; ---------- the top of the screen ----------
(defn- who-line "Who you are to friends and to the others, and how many of them there are. A tap opens the page with your name. top is the height of the line above." [y top]
  (let [hidden (or (not online) clean (novice?) (not= visible ""))]
    (hide "self" hidden)
    (when online
      (let [on (connected?) n (.-size pilots) me (my-name)
            s (cond (unseen?) "Arriving · nobody sees you yet"
                    on (str (when (not= me "") (str me " · ")) (callsign pilot-id) " · " (if (pos? n) (str n (if (> n 1) " others" " other")) "online"))
                    (.every brokers #(> (.-fail %) 1)) "No signal"
                    :else "Connecting…")]
        (when-not hidden (region "self" (if compact 6 18) (+ top y -15) (min 230 (+ 30 (* 7 (count s)))) 32))
        (arc 4 y 3.4 (if on (hue-of pilot-id) (str sub "88")))
        (label s 15 y (if (> (count s) 32) 9 11) (if (and (not hidden) (= hover "self")) white sub) "left" 500 true)))))

(defn- own-name? "Is it the own planet whose name stands at the top?" [far] (and (not far) (by-planet?) (= (look-world) (.-n home))))
(defn- planets-button "The name of the present planet opens the list of yours." [far y]
  (let [hidden (or (not (own-name? far)) clean (not= visible "") (too-early? "switch"))]
    (hide "switch" hidden)
    (when-not hidden (region "switch" (if compact 6 18) (- y 24) (+ name-end 34) 44))))
(defn- where-line [y]
  (let [far (< (* view-scale span) 100)
        there (when (and guest (not (adrift))) guest)
        name (cond far js/TITLE (own-name? far) (.-name home) there (name-of there) :else (title-of (look-world)))
        [x v] (if (free) [cx cy] [(.-x me) (.-y me)])
        s (sun-here x v) dark (pos? (out-of s x v))
        ring (ring-of (deep-at x v))
        [part color] (cond there [(how-old there) sub]
                           (and dark (pos? (.-spent weather)) (not (free))) [(str "Your light burns · " (.toFixed (.-spent weather) 1) " a second") "#80ffd5"]
                           (and dark (pos? (.-freezes weather)) (not (free))) ["No light left · you are freezing" "#ff9a7a"]
                           dark ["Between the suns" sub]
                           (pos? (.-k s)) [(.-name s) (.-tint s)]
                           :else [(rings ring) (tone ring)])
        size (if compact 14 17)]
    (planets-button far y)
    (at [(if compact 17 30) y]
        (set! (.-font c) (str "600 " size "px DejaVu Sans, sans-serif"))
        (let [fit (min 1 (max 0.65 (/ (- W (if compact 210 326)) (max 1 (text-width name)))))]
          (set! (.-shadowColor c) "#000")
          (set! (.-shadowBlur c) 5)
          (label name 0 -8 (* size fit) white "left" 600)
          (set! name-end (* fit (text-width name)))
          (when (and (own-name? far) (not clean) (not (too-early? "switch")))
            (let [x (+ name-end 9)] (path [x -10, (+ x 4.5) -5.5, (+ x 9) -10] nil (if (= hover "switch") white ice) 1.8))))
        ;; Before the first light is home there is less to read here.
        (let [new (novice?) top (- 1 (if far 0 (written)))] ; the own planet in sight says itself how much light it keeps
          (when-not new
            (label (if far (str "◆ " (wealth) " light gathered") part)
                   0 12 (cond (< W 360) 9 compact 10 :else 11) (if far sub color) "left" 500 true)
            (set! (.-globalAlpha c) top)
            (house 5 32 0.5 ice)
            (label shards 17 32 13 ice "left" 600 true)
            (set! (.-globalAlpha c) 1))
          (when (pos? cargo)
            (let [x (if new 5 (+ 5 (* top (+ 25 (text-width shards))))) y (if new 13 32)]
              (diamond x y 4 "#80ffd5" true)
              (label cargo (+ x 10) y 13 "#80ffd5" "left" 600 true)))
          (who-line (if new 34 53) y)))))

(defn- sound-button [x y r]
  (round-button "audio" x y r)
  (at [x y 0 0.87]
      (path [-10 -3, -6 -3, -1 -8, -1 8, -6 3, -10 3, -10 -3] nil white 1.8)
      (if muted
        (do (path [4 -3, 11 4] nil white 1.8) (path [4 4, 11 -3] nil white 1.8))
        (do (arc 0 0 6 nil white 1.6 -0.84 0.84) (arc 0 0 11 nil white 1.6 -0.84 0.84)))))

(defn- chat-button [x y r]
  (let [hidden (or (not chat-on) (not online) (unseen?) (not= visible "") (talking?) (zero? (.-size pilots)) (zero? (.-length (audible))))]
    (hide "chat" hidden)
    (when-not hidden
      (ease "chat"
            (fn []
              (round-button "chat" x y r)
              (at [x y]
                  (doto c (.beginPath) (.moveTo -4 4) (.lineTo -5 9) (.lineTo 1 5) (.ellipse 0 -1 9 6.5 0 1.4 (+ 1.4 (* T 0.93))) (.closePath))
                  (stroke! white 1.7)))))))

(defn- mail-button "Private messages. It is there once somebody wrote, and says how many are new." [x y r]
  (let [n (unread) hidden (or clean (not= visible "") (talking?) (not (any-letters?)))]
    (hide "mail" hidden)
    (when-not hidden
      (ease "mail"
            (fn []
              (when (pos? n) (flare x y (* r 1.9) ice 0.5))
              (round-button "mail" x y r)
              (at [x y]
                  (path [-9 -6, 9 -6, 9 6, -9 6, -9 -6] nil (if (pos? n) ice white) 1.7)
                  (path [-9 -6, 0 1.5, 9 -6] nil (if (pos? n) ice white) 1.7)
                  (when (pos? n)
                    (arc 11 -10 8 ice)
                    (label (if (> n 9) "9+" n) 11 -9.5 10 "#051c26" "center" 700))))))))

(def ^:private arts #js ["art1" "art2" "art3" "art4"])
(defn- bar-now? "Is the level at the bottom of the screen, with the skills beside it? It is, from however far one looks." []
  (not (or clean (not= visible "") (too-early? "rise"))))
(defn- bar-place "Between the round buttons, or above them where the screen is narrow: size of a place, how much higher than the buttons, half of the badge." []
  (let [[side _ r] (corner) room (- W (* 2 (+ side r 7))) s (min 46 (/ (- room 64) 4)) b (if compact 16 18)]
    (if (< s 36)                         ; above them, and beside what stands over the right one
      (let [end (- W side 46)] [(min 46 (/ (- end 14 (* 2 b) 24) 4)) 78 b (/ (+ 12 end) 2)])
      [s 0 b (/ W 2)])))
(defn- find-me? "Is the view somewhere else than at the spirit?" [] (and (adrift) (or loose (not fighting))))
(defn- find-me-at "Between the round buttons, or above the level if that is there." []
  (if (and (bar-now?) (zero? (second (bar-place)))) (- (second (corner)) 60) (- H (if (< H 455) 38 66))))

(defn- message "The line that says what just happened." []
  (when (and (pos? notice) (or (not map-open) (in-zone?)))
    (let [w (min (- W 18) (+ (* (count flash) 8.8) 30))
          y (if compact (min (* H 0.71) (- H 154)) (* H 0.795))
          y (if (find-me?) (min y (- (if (and (bar-now?) (pos? (second (bar-place)))) (- (second (corner)) 78) (find-me-at)) 84)) y)]
      (saved
       (set! (.-globalAlpha c) (min 1 (* notice 3)))
       (box (- (/ W 2) (/ w 2)) (- y 17) w 34 17 "#05111fed" "#71dff76e")
       (label flash (/ W 2) (+ y 0.5) (if (< W 375) 12 14) white "center" 600)))))

(defn- status []
  (let [y (cond (< H 500) 27 compact 34 :else 46)
        r (if compact 17 20)
        x (- W (if compact 17 34) r)
        step (if compact 43 51)]
    (where-line y)
    (round-button "help" x y r)
    (label "?" x (+ y 0.7) 18 white "center" 600)
    (sound-button (- x step) y r)
    (chat-button x (+ y step) r)
    (mail-button (- x step) (+ y step) r)
    (message)))

;; ---------- chat bubbles ----------
(defn- wrap-line "Three rows at most. A word that is too long for a row is cut." [s width]
  (let [fits #(<= (text-width %) width)
        cut (fn [word] (if (fits word) [word]
                           (let [n (loop [n (count word)] (if (and (> n 1) (not (fits (subs word 0 n)))) (recur (dec n)) n))]
                             [(subs word 0 n) (subs word n)])))
        rows (loop [[word & more] (.split s " ") rows [] row ""]
               (cond
                 (nil? word) (if (= row "") rows (conj rows row))
                 (and (not= row "") (fits (str row " " word))) (recur more rows (str row " " word))
                 (not= row "") (recur (cons word more) (conj rows row) "")
                 :else (let [[head tail] (cut word)]
                         (if tail (recur (cons tail more) (conj rows head) "") (recur more rows head)))))]
    (to-array (if (> (count rows) 3)
                (conj (subvec rows 0 2) (str (.slice (rows 2) 0 -1) "…"))
                rows))))

(defn- bubble [p line color]
  (let [t (/ (- (now) (.-t line)) 1000) life (+ 4 (* (count (.-s line)) 0.07)) x (sx (.-x p)) y (sy (.-y p))]
    (when-not (or (> t life) (edge x y -20))
      (saved
       (set! (.-globalAlpha c) (max 0 (min 1 (* t 6) (* (- life t) 2))))
       (set! (.-font c) "500 13px -apple-system,\"Segoe UI\",sans-serif")
       (when-not (.-rows line) (set! (.-rows line) (wrap-line (.-s line) (min 210 (- W 60)))))
       (let [rows (.-rows line)
             w (+ 22 (apply js/Math.max (map text-width rows)))
             h (+ (* (.-length rows) 17) 13)
             u (clamp x (+ (/ w 2) 8) (- W (/ w 2) 8))
             v (max (+ 118 h) (- y (* 34 (max 1 (/ view-scale scale)))))
             rim (str color "aa")]
         (box (- u (/ w 2)) (- v h) w h 13 "#0a1626f2" rim)
         (path [(- x 5) (- v 0.5), x (+ v 6), (+ x 5) (- v 0.5)] "#0a1626" rim)
         (each [row rows i] (label row u (+ (- v h) 15 (* i 17)) 13 white "center" 500)))))))

(defn- bubbles []
  (when (and chat-on (= visible ""))
    (.forEach pilots (fn [p] (when (and (.-line p) (not (.has mutes (.-id p)))) (bubble (here p) (.-line p) (.-col p)))))
    (when mine (bubble me mine ice))))

;; ---------- the bottom of the screen ----------
(defn- boost-button []
  (let [[x y r] (corner) p (or (= hover "boost") (.-boost me)) energy (.-energy me) top (/ PI -2)]
    (region "boost" (- x r 4) (- y r 5) (+ (* 2 r) 8) (+ (* 2 r) 32))
    (at [x y]
        (arc 0 0 (+ r 2) (if p "#1b3444ec" "#070d19db") "#afddfc34")
        (arc 0 0 (- r 2) nil (str ice "30") 2)
        (arc 0 0 (- r 2) nil ice 2.3 top (+ top (max 0.005 (* energy T))))
        (let [color (if (< energy 0.05) "#4d5365" ice)]
          (path [-10 2, 0 -8, 10 2] nil color 2.5)
          (path [-10 10, 0 0, 10 10] nil color 2.5)))))

(defn- ruler "How long a stretch of the map is." [y]
  (let [d (pow 10 (floor (log10 (/ 105 view-scale)))) w (* d view-scale)
        k (cond (< w 21) 5 (< w 50) 2 :else 1) d (* d k) w (* w k) x (/ W 2)]
    (path [(- x (/ w 2)) (- y 3), (- x (/ w 2)) y, (+ x (/ w 2)) y, (+ x (/ w 2)) (- y 3)] nil (str sub "aa"))
    (label (if (>= d 1000) (str (/ d 1000) " km") (str d " m")) x (- y 11) 10 sub "center" 500 true)))

(defn- find-me []
  (let [x (- (/ W 2) 62) y (find-me-at)]
    (region "home" x (- y 23) 124 46)
    (at [x y]
        (box 0 -21 124 42 21 "#05171de8" (str ice "99"))
        (arc 24 0 7 nil ice 1.4)
        (arc 24 0 2 ice)
        (path [24 -10, 24 -6] nil ice 1.3)
        (path [24 6, 24 10] nil ice 1.3)
        (label "Find me" 43 0 14 white "left" 600))
    (when (> H 425) (ruler (if (and (bar-now?) (pos? (second (bar-place)))) (- (second (corner)) (second (bar-place)) 38) (- y 41))))))

(defn- skill-bar "The level in the middle at the bottom, and the skills that were put beside it." []
  (let [here (bar-now?) list (on-bar) any (and here (.some list some?))]
    (hide "rise" (not here))
    (each [id arts] (hide id (not any)))
    (when here
      (let [[_ y] (corner) [s up b middle] (bar-place) y (- y up) gap 5 wide (+ (* 2 b) (if any (* SLOTS (+ s gap)) 0) (if any 4 0)) left (- middle (/ wide 2)) x (+ left b)]
        (region "rise" (- x b 5) (- y 23) (+ (* 2 b) 9) 46)
        (ease "rise" #(do (draw-level (level) (progress-up) (points-left) x y b (= hover "rise"))
                          (label "level" x (+ y b 10) 10 (if (pos? (points-left)) "#ffd27a" sub) "center" 600 true)))
        (when any
          (dotimes [i SLOTS]
            (let [id (aget arts i) u (+ x b 9 (* i (+ s gap)) (/ s 2)) [t] (aget list i)]
              (region id (- u (/ s 2) 2) (- y (/ s 2) 4) (+ s 4) (+ s 8))
              (ease id #(if t (draw-place (:name t) u y s (= hover id)) (draw-free-place u y s (= hover id)))))))))))

(defn- pill "Between the buttons, or above them if there is no room." [text]
  (set! (.-font c) "600 14px sans-serif")
  (let [w (+ (text-width text) 34) [side y] (corner) y (cond (bar-now?) (- y 56 (second (bar-place))) (< w (- W (* 2 side) 76)) y :else (- y 70))]
    (box (- (/ W 2) (/ w 2)) (- y 18) w 36 18 "#060c18e2" "#71dff76e")
    (label text (/ W 2) (+ y 0.5) 14 white "center" 600)))

(defn- ripple "Rings that run outward from what is meant." [x y r color]
  (dotimes [i 2]
    (let [f (mod (+ (* age 0.55) (* i 0.5)) 1) alpha (.-globalAlpha c)]
      (set! (.-globalAlpha c) (* alpha (- 1 f)))
      (arc x y (+ r (* f 20)) nil color 2)
      (set! (.-globalAlpha c) alpha))))
(defn- fingers "Two of them that come together, as on a map." [x y]
  (let [f (mod (* age 0.45) 1) d (- 34 (* 24 (min 1 (* 1.6 f)))) alpha (.-globalAlpha c)]
    (set! (.-globalAlpha c) (* alpha (min 1 (* 5 f) (* 4 (- 1 f)))))
    (at [x y -0.6]
        (doseq [s [-1 1]]
          (path [(* s 40) 0, (* s (+ d 9)) 0] nil (str ice "55") 1.6)
          (arc (* s d) 0 7 (str ice "40") ice 1.6)))
    (set! (.-globalAlpha c) alpha)))

(defn- point-out "Draws the cue of the moment, see cues.cljs." []
  (when-let [{:keys [id text spot ring words]} (cue)]
    (saved
     (set! (.-globalAlpha c) ring)
     (cond
       (string? spot) (let [[x y r] (or (aget spots spot) #js [-99 -99 0])] (ripple x y r (if (= spot "forge") gold ice)))
       (= spot :pinch) (when coarse (fingers (/ W 2) (- (second (corner)) 136)))
       :else
       (let [x (sx (.-x spot)) v (sy (.-y spot))]
         (cond
           (= id "fly") (do (arc x v 5 ice) (ripple x v 7 ice))
           (edge x v 24) (guide spot "#80ffd5" (str "◆ " (meters (distance spot me))))
           :else (ripple x v (* view-scale (+ 12 (or (.-r spot) 6))) "#80ffd5")))))
    (when (and (pos? words) (or (<= notice 0) (= id "boost")))
      (saved
       (set! (.-globalAlpha c) words)
       (pill text)))))

(defn- crew-here? "Beside the own planet the familiars take the place of the way home, whatever the view." [] (and (by-planet?) (not (too-early? "crew"))))
(defn- nest-button "The way home, while you are not there." []
  (let [here (or (pos? port) (crew-here?)) hidden (or here clean (not= visible "") (too-early? "nest")) [x y r] (right-corner)]
    (hide "nest" (or here (too-early? "nest")))
    (when-not hidden
      (region "nest" (- x r 4) (- y r 5) (+ (* 2 r) 8) (+ (* 2 r) 10))
      (ease "nest"
            (fn []
              (arc x y (+ r 2) (if (= hover "nest") "#1b3444ec" "#070d19db") "#afddfc34")
              (arc x y (- r 2) nil ice 2.3)
              (house x (+ y 1) 1 ice))))))

(defn- three "Three familiars in orbit." [x y color]
  (at [x y -0.4]
      (doto c (.beginPath) (.ellipse 0 0 13 5 0 0 T))
      (stroke! (str color "88") 1.2)
      (arc 0 0 4.4 (str ice "44") ice 1.6)
      (doseq [q [0.5 2.9 4.8]] (arc (* 13 (js/Math.cos q)) (* 5 (sin q)) 2.6 color))))

(defn- crew-button "Sits where the way home is while you are there." []
  (let [hidden (or (not (crew-here?)) clean) idle (idle-count) mint? (or (pos? idle) (and (affordable?) (not (.-siege home))))]
    (hide "crew" hidden)
    (when-not hidden
      (let [[x y r] (right-corner)]
        (region "crew" (- x r 4) (- y r 5) (+ (* 2 r) 8) (+ (* 2 r) 30))
        (ease "crew"
              (fn []
              (when (pos? idle) (flare x y (* r (+ 1.75 (* 0.15 (sin (* age 3))))) "#80ffd5" 0.7))
              (arc x y (+ r 2) (if (= hover "crew") "#1b3444ec" "#070d19db") (if mint? "#80ffd5" (str ice "44")))
              (three x y (if (pos? idle) "#80ffd5" white))
              (label (if (pos? idle) (str "+" idle) (crew-total)) x (+ y r 13) 12 (if (pos? idle) "#80ffd5" sub) "center" 600 true)))))))

(defn- send-button "On the road, once a courier would come." []
  (let [load courier-load hidden (or (in-zone?) fighting clean (some? runner) (<= load 0))]
    (hide "send" hidden)
    (when-not hidden
      (let [[x y r] (right-corner) y (- y (* 2 r) 30) aqua "#77ffe1"]
        (region "send" (- x r) (- y r) (* 2 r) (+ (* 2 r) 22))
        (ease "send"
              (fn []
              (arc x y (- r 3) (if (= hover "send") "#1b3444ec" "#070d19db") (str aqua "88") 1.4)
              (at [x (- y 1)]
                  (path [-9 5, 0 -7, 9 5] nil aqua 2.2)
                  (diamond 0 6 3.4 "#80ffd5" true))
              (label (str load " home") x (+ y r 8) 11 aqua "center" 600 true)))))))

(defn- horn "Calls a wave." [x y color]
  (at [x y -0.35]
      (path [-10 2, 5 -7, 5 8, -10 3] nil color 1.8)
      (path [-10 -1, -10 6] nil color 2.4)
      (arc 4 0.5 8 nil color 1.6 -0.8 0.8)
      (arc 4 0.5 12 nil (str color "88") 1.6 -0.7 0.7)))

(defn- call-button "In the zone of the own planet: a wave that comes when you want it. While another one is here it is dim, and the page says why." []
  (let [hidden (or (not (in-zone?)) clean (not= visible "") (too-early? "call") (some? (arena))) dim (if (can-call?) "" "66")]
    (hide "call" hidden)
    (when-not hidden
      (let [[x y r] (right-corner) y (- y (* 2 r) 34)]
        (region "call" (- x r) (- y r) (* 2 r) (+ (* 2 r) 20))
        (ease "call"
              (fn []
                (arc x y (- r 2) (if (= hover "call") "#3a1f16ec" "#0f0b0ee6") (if (= dim "") "#ff965888" "#ff965844") 1.4)
                (horn x y (str "#ffb98c" dim))
                (label "Call a wave" (min x (- W 40)) (+ y r 9) 11 (str "#ffb98c" dim) "center" 600)))))))

(defn- burst-button "In a fight: the light of all the sparks at once." []
  (let [hidden (or (not (arena)) clean (not= visible ""))]
    (hide "burst" hidden)
    (when-not hidden
      (let [[x y r] (right-corner) y (- y (* 2 r) 34) r (+ r 3) ready (and (full? gunner) (not (dazed? gunner))) top (/ PI -2) gold "#ffe08a"
            part (min 1 (/ (.-charge gunner) (:sparks (burst-law))))]
        (region "burst" (- x r 4) (- y r 5) (+ (* 2 r) 8) (+ (* 2 r) 12))
        (ease "burst"
              (fn []
                (when ready (flare x y (* r (+ 2 (* 0.2 (sin (* age 5))))) gold 0.8))
                (arc x y (+ r 2) (if (= hover "burst") "#3a3216ec" "#0f0d10e6") (str gold (if ready "" "44")))
                (when (pos? part) (arc x y (- r 2) nil gold 2.6 top (+ top (* part T))))
                (at [x y (if ready (* age 0.6) 0)]
                    (dotimes [i 8]
                      (let [a (* i (/ PI 4)) l (if (even? i) 13 8.5)]
                        (path [(* 4 (js/Math.cos a)) (* 4 (sin a)), (* l (js/Math.cos a)) (* l (sin a))] nil (if ready white (str gold "99")) 2)))
                    (arc 0 0 2.6 (if ready white (str gold "99"))))))))))

(defn- shield [x y color fill]
  (at [x y] (path [0 -11, 9 -7, 8 3, 0 11, -8 3, -9 -7, 0 -11] fill color 2)))

(defn- forge-button "Sits where the boost button is while you rest at home, and above it while you fly beside the planet." []
  (let [hidden (or (not (in-zone?)) clean fighting (too-early? "forge"))]
    (hide "forge" hidden)
    (when-not hidden
      (let [[x y r] (corner) y (cond (pos? port) y (and (bar-now?) (pos? (second (bar-place)))) (- y 152) :else (- y 84)) level (.-arm home)
            price (aget armour level) enough (and price (<= price shards)) top (/ PI -2)]
        (region "forge" (- x r 4) (- y r 5) (+ (* 2 r) 8) (+ (* 2 r) 30))
        (ease "forge"
              (fn []
              (when enough (flare x y (* r (+ 1.75 (* 0.15 (sin (* age 3))))) gold 0.7))
              (arc x y (+ r 2) (if (= hover "forge") "#3a2a16ec" "#0f0d10e6") (if enough gold (str gold "44")))
              (when price (arc x y (- r 2) nil gold 2.4 top (+ top (* (min 1 (max 0.004 (/ shards price))) T))))
              (shield x y (if (or enough (not price)) gold (str gold "90")) (when-not price (str gold "33")))
              (when price (label "+" x (+ y 0.5) 14 (if enough white sub) "center" 700))
              (dotimes [i 4] (diamond (+ (- x 15) (* i 10)) (+ y r 12) 3.2 (if (< i level) gold (str gold "55")) (< i level)))
              (when price (label price x (- y r 11) 12 (if enough white sub) "center" 600 true))))))))

(defn- flight-stats []
  (when show-perf
    (let [y (- H (if compact 151 125))]
      (box (- (/ W 2) 127) (- y 14) 254 28 7 dark "#70859a80")
      (label stat (/ W 2) y 11.5 ice "center" 600 true))))

(defn hud []
  (bubbles)
  (status)
  (draw-wave-line)
  (let [off (find-me?) docked (pos? port)]
    (hide "home" (not off))
    (hide "boost" (or docked (too-early? "boost")))
    (when off (find-me))
    (when-not (or docked (too-early? "boost")) (ease "boost" boost-button)))
  (nest-button)
  (forge-button)
  (crew-button)
  (send-button)
  (call-button)
  (burst-button)
  (skill-bar)
  (point-out)
  (flight-stats))
