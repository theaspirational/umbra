;; SPDX-License-Identifier: MPL-2.0
(ns umbra.pack
  "In a workshop everyone meets the same raiders. A raider still goes after the
  pilot whose light drew it, and that pilot's game moves it. The others see it
  where it is, and their familiars help to beat it.

  The published game has none of this: there raiders are your own. So nothing in
  src/ knows of it. Three functions of the game get something added while they
  run, again after every change of them."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [now arr encode-text plain]]
            [umbra.familiar :as familiar]
            [umbra.friends :refer [apart HEAR callsign]]
            [umbra.lang :refer [min cos sin floor round exp each each-back put! sets! +!]]
            [umbra.paint.spirit :as spirit]
            [umbra.radio :refer [broadcast tune connected?]]
            [umbra.road :as road]
            [umbra.rules :refer [familiar-law decide]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance g-x g-y place-fact]]
            [umbra.state :as state :refer [me wisp stage age hunters pilots pilot-id shots drops sparks beam next-fire online]]))

(def topic (str "umbra/p4/" js/WORLD "/raiders"))
(defonce theirs (js/Map.))               ; pilot to {:n :heard :list}
(defonce serial (js/Date.now))
(defonce names 0)
(defonce ^:private said-at 0)
(defonce ^:private quiet true)

(defn- corner-x [] (- (g-x) (.-x me)))   ; of this square, in metres from the sun
(defn- corner-y [] (- (g-y) (.-y me)))

(defn- say [o]
  (put! o p pilot-id, n (set! serial (inc serial)))
  (broadcast (encode-text (js/JSON.stringify o)) topic))

;; ---------- mine, for the others ----------
(defn- name-them [] (each [h hunters] (when-not (.-key h) (set! (.-key h) (set! names (inc names))))))

(defn tell "Five times a second, while somebody is near enough to see them." []
  (let [some-here (pos? (.-length hunters))]
    (when (and online (connected?) (or some-here (not quiet)) (.some (arr (.values pilots)) #(< (apart %) (* 1.5 HEAR))))
      (name-them)
      (let [X (corner-x) Y (corner-y)]
        (say #js {:r (.map hunters (fn [h] #js [(.-key h) (round (+ X (.-x h))) (round (+ Y (.-y h))) (round (.-vx h)) (round (.-vy h))
                                                (.-hp h) (.-speed h) (.-loot h)]))}))
      (set! quiet (not some-here)))))

(defn- scatter "Light and sparks where a raider was beaten." [x y light]
  (let [k (min 12 light)]
    (dotimes [i k]
      (.push drops #js {:n stage :x x :y y :vx (* 150 (cos (* i 2.4))) :vy (* 150 (sin (* i 2.4))) :start age
                        :v (+ (floor (/ light k)) (if (< i (js-mod light k)) 1 0))}))
    (dotimes [i 13]
      (.push sparks #js {:n stage :x x :y y :vx (* 220 (cos (* i 2.4))) :vy (* 220 (sin (* i 2.4))) :start age :f i}))
    (.push shots #js {:x x :y y :r 150 :max 0.8 :life 0.8 :col "#ff5f6d"})
    (bell 330 0.8)
    (bell 494 1 0.1)))

(defn- struck "A friend's familiar hit one of mine." [key by]
  (when-let [h (.find hunters #(= (.-key %) key))]
    (if-let [won (first (:beaten (decide [:struck {:strength (.-hp h) :loot (.-loot h)}] (place-fact))))]
      (let [prize (- (round (:light won)) (.-loot h))]
        (.splice hunters (.indexOf hunters h) 1)
        (scatter (.-x h) (.-y h) (.-loot h)) ; my light comes back to me, the prize goes to the friend
        (say-line (str (callsign by) " drove the raider off") 2.4)
        (say #js {:to by :won prize :x (round (+ (corner-x) (.-x h))) :y (round (+ (corner-y) (.-y h)))}))
      (set! (.-hp h) (dec (.-hp h))))))

;; ---------- theirs, for me ----------
(defn- number-list? [r] (and (js/Array.isArray r) (= 8 (.-length r)) (.every r #(js/Number.isFinite %))))

(defn- take-list [t rows]
  (let [was (js/Map. (.map (.-list t) (fn [h] #js [(.-key h) h])))]
    (set! (.-list t)
          (.map (.filter (.slice rows 0 6) number-list?)
                (fn [r]
                  (let [[key X Y vx vy hp speed loot] (arr r)
                        h (or (.get was key) #js {:key key :X X :Y Y :a 0 :trail #js [] :col "#ff5f6d" :id key :name "Raider" :gold 0 :t 0})]
                    (put! h tX X, tY Y, vx vx, vy vy, hp hp, speed speed, loot loot)
                    h))))))

(defn hear [bytes]
  (let [o (try (js/JSON.parse (.decode plain bytes)) (catch :default _ nil))]
    (when (and o (js/Number.isSafeInteger (.-p o)) (js/Number.isSafeInteger (.-n o)) (not= (.-p o) pilot-id))
      (let [t (or (.get theirs (.-p o)) #js {:n 0 :list #js []})]
        (when (and (> (.-n o) (.-n t)) (or (.has theirs (.-p o)) (< (.-size theirs) 40)))
          (put! t n (.-n o), heard (now))
          (.set theirs (.-p o) t)
          (cond
            (js/Array.isArray (.-r o)) (take-list t (.-r o))
            (not= (.-to o) pilot-id) nil
            (js/Number.isSafeInteger (.-hit o)) (struck (.-hit o) (.-p o))
            (and (js/Number.isFinite (.-won o)) (js/Number.isFinite (.-x o)) (js/Number.isFinite (.-y o)))
            (do (say-line (str "You helped " (callsign (.-p o))) 2.4)
                (scatter (- (.-x o) (corner-x)) (- (.-y o) (corner-y)) (min 99 (round (.-won o)))))))))))

(defonce ^:private square 0)
(defn- all [] (.flatMap (arr (.values theirs)) #(.-list %)))

(defn step "They glide on between two messages, like other pilots do." [dt]
  (let [X (corner-x) Y (corner-y) k (- 1 (exp (* (- dt) 9)))]
    (.forEach theirs (fn [t p] (when (> (- (now) (.-heard t)) 1500) (.delete theirs p))))
    (each [h (all)]
      (+! (.-tX h) (* (.-vx h) dt))
      (+! (.-tY h) (* (.-vy h) dt))
      (+! (.-X h) (* (- (.-tX h) (.-X h)) k))
      (+! (.-Y h) (* (- (.-tY h) (.-Y h)) k))
      (put! h x (- (.-X h) X), y (- (.-Y h) Y), a (js/Math.atan2 (.-vy h) (.-vx h)))
      (when (not= square stage) (set! (.. h -trail -length) 0)))
    (set! square stage)))

(defn- draw [f]
  (let [mine hunters]
    (set! state/hunters (all))
    (try (f) (finally (set! state/hunters mine)))))

(defn- help "My familiar strikes at the nearest raider of a friend." []
  (let [{:keys [reach pause]} (:fight familiar-law)
        [p h] (reduce (fn [best [p t]]
                        (reduce (fn [[_ b :as best] h] (if (and (< (distance h me) reach) (or (nil? b) (< (distance h me) (distance b me)))) [p h] best))
                                best (.-list t)))
                      [0 nil] (arr theirs))]
    (when h
      (sets! state/next-fire (+ age pause), state/beam #js {:n stage :x (.-x wisp) :y (.-y wisp) :p h :t age})
      (bell (+ 220 (* (.-hp h) 14)) 0.18)
      (say #js {:to p :hit (.-key h)})
      true)))

;; ---------- into the game ----------
(defn- marked [f] (set! (.-pack f) true) f)
(defn blend "Also after one of these three was replaced." []
  (when-not (.-pack road/hunt) (let [f road/hunt] (set! road/hunt (marked (fn [dt] (f dt) (step dt))))))
  (when-not (.-pack familiar/fight-back) (let [f familiar/fight-back] (set! familiar/fight-back (marked (fn [] (or (f) (help)))))))
  (when-not (.-pack spirit/draw-hunters) (let [f spirit/draw-hunters] (set! spirit/draw-hunters (marked (fn [] (f) (draw f)))))))

(defonce ^:private beat nil)
(defn start []
  (tune topic #(hear %))
  (when-not beat
    (set! beat (js/setInterval (fn [] (blend) (when (> (- (now) said-at) 190) (set! said-at (now)) (tell))) 50))))
