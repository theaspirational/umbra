;; SPDX-License-Identifier: MPL-2.0
(ns umbra.defence
  "Waves on the planet. When light comes home, rocks, shellbacks or sippers may
  set out for it, and the familiars that stayed hold them off: guards shoot,
  lamplighters slow them, the weavers' veil takes hits, gardeners hold the light
  in the ground, couriers fetch what was knocked loose. The spirit's companion
  strikes whatever comes near it. Every number and decision is in
  rules/defence.clp, how it looks is in paint/defence.cljs.

  All of them live in metres around the middle of the planet, so the watch
  goes on wherever the spirit flies. Like raiders they are on this device only."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T]]
            [umbra.battle :as battle :refer [bite on-weak? gentle? pace-of sound]]
            [umbra.crew :refer [crew-size crew-total skill]]
            [umbra.cues :refer [learned learn!]]
            [umbra.home :as nest :refer [save-home save-shards save-soon]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot log floor round random each each-back +! -! sets! put!]]
            [umbra.lens :refer [set-depth home-view]]
            [umbra.rules :refer [law familiar-law remembered decide]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [gx gy away radius place-of sun-of pilot-fact adrift]]
            [umbra.state :refer [W H me wisp home stage age port shards view-scale depth loose map-open drops sparks shots light
                                 next-fire beam wave invaders veil fetches resting?]]))

;; ---------- what each team is good for ----------
(defn stand "What a team does in a wave. The unit is in rules/defence.clp." [job]
  (let [size (crew-size job)]
    (remembered (str "stand " job " " size)
                #(-> (decide [:team {:job job :size size}]) :stand first (:power 0)))))
(defn veil-whole "Hits the weavers' veil takes in one wave." [] (round (stand "weaver")))
(defn- keep-fact [] [:keep {:light shards :crew (crew-total) :waves (or (.-fends home) 0)}])
(defn besieged? "A wave is on its way or here, and the spirit rests at home." [] (and (some? wave) (pos? port)))

;; ---------- where they are ----------
(defn spot-of "One of them as seen from this square." [q]
  (let [p (away)] #js {:x (+ (.-x p) (.-x q)) :y (+ (.-y p) (.-y q)) :hp (.-hp q)}))
(defn ground "Metres from one of them to the ground of the planet. One that is not in the field yet counts as far away." [q]
  (if (.-far q) 1e9 (- (hypot (.-x q) (.-y q)) (radius))))
(defn nearest
  "The one with the least gap under reach, or nothing. x and y are the place of
  who asks. What is hard from there is left for later."
  [reach gap x y]
  (let [found (volatile! nil) best (volatile! 1e9)]
    (each [q invaders]
      (let [d (gap q)]
        (when (and (< d reach) (not (gentle? q)))
          (let [d (if (< (bite q x y "bolt") 0.5) (+ d 400) d)]
            (when (< d @best) (vreset! best d) (vreset! found q))))))
    @found))
(defn from-spirit "Gives the gap from one of them to the spirit." []
  (let [p (away) x (- (.-x me) (.-x p)) y (- (.-y me) (.-y p))]
    #(hypot (- (.-x %) x) (- (.-y %) y))))
(defn- settle! "From its line and how far it has come to a place. A sipper sways across its line." [q]
  (let [a (.-a q) d (.-d q)
        off (* (.-sway q) (min 1 (/ (max 0 (- d (radius))) 240)) (sin (+ (.-t q) (* age 1.7))))]
    (put! q x (- (* d (cos a)) (* off (sin a))), y (+ (* d (sin a)) (* off (cos a))))))

;; ---------- a wave sets out ----------
(defonce quiet-from -1e6)                ; when the last wave was over
(defonce wave-told nil)               ; how it ended, for a few seconds: #js [text until]

(defn- alarm [] (bell 147 0.9) (bell 196 0.9 0.2) (bell 147 0.9 0.4) (bell 196 1.2 0.6))
(defn- announce []
  (let [{:keys [n rocks sippers shells]} (js->clj wave :keywordize-keys true)
        seconds (round (- (.-at wave) age))
        what (.join (to-array (for [[n one] [[rocks "rock"] [shells "shellback"] [sippers "sipper"]] :when (pos? n)] (str n " " one (if (= n 1) "" "s")))) ", ")]
    (say-line (cond (= n 1) "Rocks are heading for your planet's light"
                    :else (str "Wave " n " · " what " · " seconds " s"))
              5)
    (alarm)))

(defn muster
  "A wave sets out. All of it is on its way at once, in one long line, and the
  first is in reach of the guards when the warning is over."
  [{:keys [rocks sippers shells rock-hits sipper-hits shell-hits stake seconds]}]
  (let [n (.-n home) s (sun-of n)
        ;; They come from the side of the sun, so that the spirit can meet them
        ;; without flying out into the dark, which would freeze it.
        shells (or shells 0)
        from (+ (atan2 (- (.-y s) (gy n)) (- (.-x s) (gx n))) (* (- (random) 0.5) 1.8))
        reach (+ (radius) (skill "guard"))
        all #js []
        add (fn [kind law hits i late spread]
              (.push all #js {:kind kind :a (+ from (* (- (random) 0.5) spread))
                              :d (+ reach (* (:speed law) (+ seconds late (* i (:gap law)))))
                              :x 0 :y 0 :hp hits :cap hits :speed (:speed law) :stake stake
                              :sway (:sway law 0) :t (* (random) T) :spin (- (random) 0.5) :i (.-length all)
                              :vx 0 :vy 0 :state 0 :loot 0 :fill 0 :rate 0 :part 0 :hit -9 :slow 0}))]
    (dotimes [i rocks] (add "rock" (first (:rock law)) rock-hits i 0 0.5))
    (dotimes [i shells] (add "shell" (first (:shell law)) shell-hits i 2 1.1))
    ;; Sippers come behind the rocks, and from all over that side.
    (dotimes [i sippers] (add "sipper" (first (:sipper law)) sipper-hits i (if (pos? rocks) 3 0) 1.6))
    (each [q all] (settle! q))
    (sets! invaders all
           veil (veil-whole)
           wave-told nil
           wave #js {:n (inc (or (.-fends home) 0)) :from from :at (+ age seconds) :born age :came (+ rocks sippers shells)
                     :rocks rocks :sippers sippers :shells shells :broken 0 :through 0 :lost 0 :won 0 :whole (veil-whole) :shown false :deep 0})
    (announce)))

(defn herald "A load came home. Does a wave set out for the planet?" [load]
  (when (nil? wave)
    (when-let [[w] (:wave-comes (decide [:arrival {:light load :chance (random) :luck (random) :peace (- age quiet-from)}]
                                        (keep-fact) (pilot-fact)))]
      (muster w))))
(set! nest/arrived #(herald %))

;; ---------- light that is loose ----------
(defn ring "A circle runs outward from a place around the planet." [q r color]
  (let [p (spot-of q)] (.push shots #js {:x (.-x p) :y (.-y p) :r r :max 0.7 :life 0.7 :col color})))
(defn- scatter
  "Loose light around a place, as pieces in the square of the planet. Off the
  ground it flies outward, anywhere else to all sides."
  [q n]
  (let [p (place-of home) k (min 6 n) out (atan2 (.-y q) (.-x q)) low (< (ground q) 30)]
    (dotimes [i k]
      (let [a (if low (+ out (* (- i (/ (dec k) 2)) 0.5)) (* i 2.4)) v (if low 130 70)]
        (.push drops #js {:n (.-n home) :x (+ (.-x p) (.-x q)) :y (+ (.-y p) (.-y q)) :vx (* v (cos a)) :vy (* v (sin a))
                          :start age :v (+ (floor (/ n k)) (if (< i (js-mod n k)) 1 0)) :loose true})))))

(defonce ^:private ready 0)              ; fetches the couriers have in hand
(defn- salvage
  "Couriers fetch loose light, and so does the spirit by touching it. A piece
  that is fetched flies to the planet. What nobody fetches is gone after a while."
  [dt]
  (let [p (place-of home) r (radius) {:keys [fetch loose]} (first (:siege law)) reach (+ r fetch) near (= stage (.-n home))
        next (volatile! nil) gap (volatile! reach)]
    (set! ready (min 2 (+ ready (* dt (stand "courier")))))
    (each-back [q drops i]
      (when (.-loose q)
        (let [x (- (.-x q) (.-x p)) y (- (.-y q) (.-y p)) d (max 1 (hypot x y))]
          (cond
            (.-fetched q)
            (let [step (* dt 520)]
              (if (< d (+ r step))
                (do (.splice drops i 1)
                    (+! shards (.-v q))
                    (+! (.-won wave) (.-v q))
                    (save-shards)
                    (save-soon 1)
                    (bell ([660 784 880 988 1175] (js-mod shards 5)) 0.3))
                (put! q x (- (.-x q) (* (/ x d) step)), y (- (.-y q) (* (/ y d) step)), vx 0, vy 0)))
            (and near (< (hypot (- (.-x q) (.-x me)) (- (.-y q) (.-y me))) 70)) (set! (.-fetched q) age)
            (> (- age (.-start q)) loose) (.splice drops i 1)
            (< d @gap) (do (vreset! gap d) (vreset! next q))))))
    (when (>= ready 1)
      (when-let [q @next]
        (-! ready 1)
        (set! (.-fetched q) age)
        (.push fetches #js {:x (- (.-x q) (.-x p)) :y (- (.-y q) (.-y p)) :t age})))
    (each-back [f fetches i] (when (> (- age (.-t f)) 0.3) (.splice fetches i 1)))))

;; ---------- one is struck, or reaches the ground ----------
(defonce called-hit (fn [_q _n _x _y _how])) ; a hit in a called wave, see siege.cljs
(def ^:private ring-colours {"rock" "#ff9658" "shell" "#9fc4e8"})
(defn- shatter "The last hit breaks it, and what it held drifts loose." [q how]
  (let [i (.indexOf invaders q) p (place-of home)
        won (first (:wreck (decide [:broken {:kind (.-kind q) :hits (.-cap q) :loot (.-loot q)}])))]
    (when (>= i 0) (.splice invaders i 1))
    (when wave (+! (.-broken wave) 1))
    (scatter q (round (:light won 0)))
    (ring q 110 (or (ring-colours (.-kind q)) "#8fe3a4"))
    (dotimes [j 7]
      (.push sparks #js {:n (.-n home) :x (+ (.-x p) (.-x q)) :y (+ (.-y p) (.-y q))
                         :vx (* 150 (cos (* j 2.4))) :vy (* 150 (sin (* j 2.4))) :start age :f j}))
    (bell 247 0.7)
    (bell 494 0.8 0.08)
    (battle/on-break q how)))
(defn hurt
  "The one door for all damage, in every wave: n hits from the place x y, in metres
  from the middle of the planet, or from no side if they are nil. How is a row of
  the table of harm in rules/siege.clp."
  [q n x y how]
  (when (and wave (.includes invaders q) (not (gentle? q)))
    (let [worth (bite q x y how) weak (and (> worth 1) (on-weak? q x y))]
      (put! q hit age, weakly weak, dull (< worth 0.5))
      (sound q weak worth)
      (if (.-call wave)
        (called-hit q (* n worth) x y how)
        (do (-! (.-hp q) (* n worth))
            (when (< (.-hp q) 0.01) (shatter q how)))))))

(defn- land "It reaches the ground, or the veil before that." [q i]
  (let [said (decide [:lands {:kind (.-kind q) :stake (.-stake q) :veil veil}] (keep-fact)
                     [:stand {:job "gardener" :power (stand "gardener")}])
        gone #(.splice invaders i 1)]
    (if-let [[held] (:veil-holds said)]
      (do (set! veil (round (:left held)))
          (gone)
          (ring q 80 "#ff9bc1")
          (bell 988 0.5) (bell 1319 0.6 0.06))
      (do
        (+! (.-through wave) 1)
        (if-let [[sips] (:sipper-drinks said)]
          (do (put! q state 1, fill (round (:light sips)), rate (/ (:light sips) (max 0.1 (:seconds sips))), d (radius))
              (settle! q)
              (bell 311 0.8))
          (if (= (.-kind q) "sipper")
            (set! (.-state q) 2)         ; nothing to drink here
            (let [n (min shards (round (:light (first (:light-falls said)) 0)))]
              (gone)
              (-! shards n)
              (+! (.-lost wave) n)
              (when (pos? n) (scatter q n) (save-shards) (save-soon 1))
              (ring q 150 "#ff8058")
              (when (pos? port) (set! light 0.35))
              (bell 98 1.1) (bell 73 1.3 0.05))))))))

(defn- sip "A sipper on the ground drinks, a little at a time, and leaves when it has its fill." [q dt]
  (+! (.-part q) (* dt (.-rate q)))
  (let [n (min shards (floor (.-part q)) (- (.-fill q) (.-loot q)))]
    (when (pos? n)
      (-! (.-part q) n)
      (-! shards n)
      (+! (.-loot q) n)
      (+! (.-lost wave) n)
      (save-shards)
      (save-soon 1)))
  (when (or (>= (.-loot q) (.-fill q)) (<= shards 0)) (set! (.-state q) 2)))

(defn- fend "The spirit's own companion turns on one that is near." []
  (when (>= age next-fire)
    (let [{:keys [reach pause]} (:fight familiar-law)]
      (when-let [q (let [p (away)] (nearest reach (from-spirit) (- (.-x me) (.-x p)) (- (.-y me) (.-y p))))]
        (sets! next-fire (+ age (/ pause battle/keen))
               beam #js {:n stage :x (.-x wisp) :y (.-y wisp) :p (spot-of q) :t age})
        (bell (+ 220 (* (.-hp q) 14)) 0.18)
        (let [p (away)] (hurt q 1 (- (.-x me) (.-x p)) (- (.-y me) (.-y p)) "companion"))))))

;; ---------- the view ----------
(defonce farewell (fn [_held]))          ; tells friends who watch how it ended, see aid.cljs
(defonce call-line (fn []))              ; what the line says in a called wave, or at a friend's planet
(defn- open-view
  "Once in a wave, when the spirit rests at home and the first of them is near,
  the view opens to all that the guards can reach."
  []
  (when (and (not (.-shown wave)) (pos? port) (not (adrift)) (< (- (.-at wave) age) 5))
    (let [far (+ (radius) (max 560 (min 1300 (skill "guard"))) 50)
          z (/ (min W (- H 230)) 2 far)]
      (set! (.-shown wave) true)
      (when (< z (* 0.9 view-scale))
        (set-depth (log (/ view-scale z)))
        (set! (.-deep wave) depth)))))
(defn- close-view "Back to the spirit or the planet, unless the view was moved by hand since." []
  (when (and (pos? (.-deep wave)) (not loose) (< (abs (- depth (.-deep wave))) 0.05)) (home-view)))

;; ---------- the wave is over ----------
(defonce dancing 0)                      ; until then butterflies fly around the planet, because it was held
(defn butterflies! [] (set! dancing (+ age 16)))
(defn- finish []
  (let [{:keys [n came through lost won]} (js->clj wave :keywordize-keys true)
        bonus (round (:light (first (:clean-watch (decide [:wave-over {:came came :through through}]))) 0))
        net (- (+ won bonus) lost)
        text (str "Wave " n (if (zero? through) " held" (str " · " through " got through"))
                  (cond (pos? net) (str " · +" net " light") (neg? net) (str " · " (- net) " light lost") :else ""))]
    (farewell (zero? through))
    (when (zero? through) (butterflies!))
    (+! shards bonus)
    (put! home fends n, held (+ (or (.-held home) 0) (if (zero? through) 1 0)))
    (close-view)
    (sets! quiet-from age, wave nil, invaders #js [], veil 0, wave-told #js [text (+ age 6)])
    (save-shards)
    (save-home)
    (say-line text 4.5)
    (if (zero? through) (chord 392 #js [0 4 7 12] 1.2 0.08) (chord 196 #js [0 3 7] 1.4 0.1))))

(defn wave-line "One short line about the wave, for the top of the screen. Nothing in quiet times." []
  (cond
    (resting?) nil                       ; another device flies, and the wave is where it is
    (call-line) (call-line)
    wave (let [left (.-length invaders) wait (- (.-at wave) age)]
           (cond (pos? wait) (str "Wave " (.-n wave) " in " (max 1 (round wait)) " s")
                 (pos? left) (str "Wave " (.-n wave) " · " left " left")
                 :else (str "Wave " (.-n wave) " · loose light")))
    ;; The line at the bottom says how it ended, but not in a view that was opened.
    (and wave-told map-open (< age (aget wave-told 1))) (aget wave-told 0)))

;; ---------- one step ----------
(defonce called-step (fn [_dt]))         ; one step of a called wave, see siege.cljs
(defonce allies (fn [_dt]))              ; friends who fly here to help shoot too, see battle.cljs
(defn defend "One step of a wave, wherever the spirit is." [dt]
  (called-step dt)
  (when (and wave (not (.-call wave)))
    (open-view)
    (let [r (radius) {:keys [lamps far]} (first (:siege law)) slow (stand "lamplighter") whole dt]
      (each-back [q invaders i]
       (let [dt (* whole (pace-of q))]
        (case (.-state q)
          0 (let [lit (and (pos? slow) (< (- (.-d q) r) lamps))]
              (set! (.-slow q) (if lit 1 0))
              (-! (.-d q) (* dt (.-speed q) (if lit (- 1 slow) 1)))
              (settle! q)
              (when (<= (.-d q) (+ r (if (pos? veil) 22 0))) (land q i)))
          1 (sip q dt)
          (do (+! (.-d q) (* dt (.-speed q) 1.5))
              (settle! q)
              (when (> (- (.-d q) r) far) (.splice invaders i 1)))))))
    (when (< (- (.-at wave) age) 9) (battle/introduce invaders #(< (ground %) 1500)))
    (fend)
    (allies dt)
    (salvage dt)
    (when (or (and (zero? (.-length invaders)) (not (.some drops #(.-loose %))))
              (> (- age (.-born wave)) 300))
      (finish))))
