;; SPDX-License-Identifier: MPL-2.0
(ns umbra.aid
  "Friends help to hold a wave. Whoever may visit a planet can fly there and shoot.

  The owner's device plays the wave, all of it: who moves where, what is hit, what
  is lost. Three or four times a second it tells the guests on the lane where they
  ask for visits (visit.cljs) how things stand. A guest says only where the own
  spirit is and how many bursts it set off. Shooting needs no word, because every
  spirit aims by itself, and the owner's device lets the guest shoot from that
  place. So nothing a guest can say takes anything from the owner, and nothing a
  guest hears can take anything from the guest. Formats are in PROTOCOL.md."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.arts :as arts :refer [use-for]]
            [umbra.base :refer [arr clamp now]]
            [umbra.battle :as battle :refer [helpers gunner gentle? shooter place-gunner shoot bruise fly-darts burst-law charge! dart-hits flash-at set-off full? lent]]
            [umbra.belt :refer [load-up]]
            [umbra.chain :refer [seal]]
            [umbra.crew :refer [crew-total crew-size skill]]
            [umbra.defence :as defence :refer [hurt stand]]
            [umbra.friends :refer [called]]
            [umbra.growth :refer [earn]]
            [umbra.keys :refer [four four-at]]
            [umbra.lang :refer [min max abs atan2 cos sin hypot exp floor round each each-back sets! put! +!]]
            [umbra.met :refer [planets]]
            [umbra.lens :refer [home-view]]
            [umbra.neighbours :refer [looks from-here name-of]]
            [umbra.paint.defence :as paint]
            [umbra.passport :refer [flying?]]
            [umbra.rules :refer [law decide]]
            [umbra.siege :as siege :refer [might arena-view siege-on]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [away radius distance]]
            [umbra.state :refer [me age pilots pilot-id visible wave invaders veil embers boons darts depth resting? loose]]
            [umbra.visit :as visit :refer [guest-lane guests-about? look-at!]]))

(defn aid-law [] (first (:aid law)))
;; What an older game shows when it hears the number: rock, moth, boulder, hornet, sting,
;; queen, comet, and a rock for 7. The second row has bit 128 besides, which it does not see.
(def ^:private kinds #js ["rock" "burr" "boulder" "squint" "sting" "thicket" "butterfly" "murk"
                          "rock" "sipper" "shell" "grudge" "sting" "thicket" "butterfly" "murk"])
(defn- kind-byte [kind] (let [k (max 0 (.indexOf kinds kind))] (if (> k 7) (+ 120 k) k)))
(defn- knots-byte "The knots of a thicket that are broken, in the two places of the state and the one of the loot." [q]
  (reduce + (map #(if (pos? (aget (.-knots q) %)) 0 (aget #js [8 16 64] %)) [0 1 2])))
(def ^:private gifts #js ["spark" "fan" "hush" "mend"])
(def HEAD "Bytes of a frame before the first spirit." 24)

;; ---------- what the owner says ----------
(defonce ^:private counter 0)            ; frames of this launch, so that an old one is never taken for a new one
(defonce ^:private frame-at 0)
(defonce ^:private last-words nil)       ; how a wave ended, to be said a few times
(defn- battle-id "When the wave began, in seconds. It names the wave." []
  (or (some-> (siege-on) .-b) (.-id wave) (set! (.-id wave) (floor (/ (js/Date.now) 1000)))))

(defn frame
  "All that a guest has to see. Places are whole metres from the middle of the
  planet. How much light there is or is at stake is not in it."
  [ending]
  (let [n (min 90 (.-length invaders)) list #js [gunner] _ (.forEach helpers #(.push list %))
        m (.-length list) k (min 40 (.-length embers)) b (js/Uint8Array. (+ HEAD (* 11 m) (* 9 n) (* 5 k))) d (js/DataView. (.-buffer b))
        place (fn [at q] (.setInt16 d at (clamp (round (.-x q)) -32000 32000)) (.setInt16 d (+ at 2) (clamp (round (.-y q)) -32000 32000)))
        byte (fn [at v] (aset b at (clamp (round v) 0 255)))]
    (set! counter (inc counter))
    (byte 0 3)
    (byte 1 (+ (if (.-call wave) 1 0) (if (or (not= visible "") (resting?)) 2 0) (case ending nil 0 true 12 4)))
    (.set b (four (battle-id)) 2)
    (.setUint32 d 6 counter)
    (byte 10 (or (.-call wave) 0))
    (.setUint16 d 11 (or (.-round wave) (.-n wave)))
    (byte 13 (or (.-heart wave) 0))
    (byte 14 (or (.-full wave) 0))
    (byte 15 veil)
    (byte 16 (.-whole wave))
    (byte 17 (max 0 (- (.-at wave) age)))
    (byte 18 (+ (if (< age (.-fan boons)) 1 0) (if (< age (.-hush boons)) 2 0) (if (pos? (stand "lamplighter")) 4 0) 8)) ; 8: this game knows skills
    (byte 19 (* 10 (min 25 lent)))
    (byte 20 (/ (if (pos? (crew-size "guard")) (skill "guard") 0) 10))
    (byte 21 m) (byte 22 n) (byte 23 k)
    (each [s list i]
      (let [at (+ HEAD (* 11 i))]
        (.set b (four (if (identical? s gunner) pilot-id (.-id s))) at)
        (place (+ at 4) s)
        (byte (+ at 8) (* 10 (.-charge s)))
        (byte (+ at 9) (+ (.-bursts s) (if (battle/dazed? s) 8 0)))
        (byte (+ at 10) (* 10 (max 0 (- (.-dazed s) age))))))
    (dotimes [i n]
      (let [q (aget invaders i) at (+ HEAD (* 11 m) (* 9 i))]
        (.setUint16 d at (js-mod (.-i q) 65536))
        (byte (+ at 2) (+ (kind-byte (.-kind q)) (if (pos? (.-slow q)) 32 0)
                          (if (.-knots q) (knots-byte q) (+ (* 8 (min 3 (.-state q))) (if (pos? (.-loot q)) 64 0)))))
        (place (+ at 3) q)
        (byte (+ at 7) (js/Math.ceil (* 255 (/ (.-hp q) (max 1 (.-cap q))))))
        (byte (+ at 8) (min 255 (.-cap q)))))
    (dotimes [i k]
      (let [e (aget embers i) at (+ HEAD (* 11 m) (* 9 n) (* 5 i))]
        (byte at (max 0 (.indexOf gifts (.-kind e))))
        (place (inc at) e)))
    b))

(defn- hear-hand
  "A guest is here to help: 4, the wave, a number that grows, the pilot, a place,
  bursts so far. Anything odd is dropped. The worst that a wrong word can do is to
  help from a place where nobody is."
  [b]
  (when (and wave (= (.-length b) 18) (= (four-at b 1) (battle-id)) (not (resting?)))
    (let [d (js/DataView. (.-buffer b) (.-byteOffset b) 18) n (four-at b 5) id (four-at b 9)
          x (.getInt16 d 13) y (.getInt16 d 15) press (aget b 17) old (.get helpers id) {:keys [most near]} (aid-law)]
      (when (and (pos? id) (not= id pilot-id) (< (hypot x y) (+ (radius) near)) (or old (< (.-size helpers) most)) (or (nil? old) (> n (.-n old))))
        (let [h (or old (let [h (js/Object.assign (shooter id) #js {:x x :y y :press press :born age})] (.set helpers id h) h))]
          (put! h n n, tx x, ty y, heard (now))
          (when-not old
            (say-line (str (if-let [p (.get pilots id)] (called p) "A friend") " is here to help") 3)
            (chord 523 #js [0 4 7] 0.8 0.08))
          (when (not= press (.-press h))
            (set! (.-press h) press)
            (set! (.-wants h) true)))))))
(defn- hear-art
  "The guest used a skill: 5, the wave, a number that grows, the pilot, the number of
  the skill, its rank. It says so three times, and it counts once. The rules know
  the skill, so a guest can only choose, and no guest waits less than anybody." [b]
  (when (and wave (= (.-length b) 15) (= (four-at b 1) (battle-id)) (not (resting?)))
    (when-let [h (.get helpers (four-at b 9))]
      (when (> (four-at b 5) (or (.-art h) 0))
        (set! (.-art h) (four-at b 5))
        (use-for h (aget b 13) (aget b 14))))))
(set! visit/hear-helper #(if (= (aget % 0) 5) (hear-art %) (hear-hand %)))

(defn- near-to "A place that is told a few times a second becomes a flight." [s dt]
  (let [k (- 1 (exp (* dt -7)))]
    (+! (.-x s) (* k (- (.-tx s) (.-x s))))
    (+! (.-y s) (* k (- (.-ty s) (.-y s))))))
(defn- tend-helpers "Where they are now. Who is silent has left." [dt]
  (doseq [[id h] (arr helpers)]
    (if (> (- (now) (or (.-heard h) 1e12)) 5000)
      (.delete helpers id)
      (when (some? (.-tx h)) (near-to h dt)))
    (when (.-wants h)
      (set! (.-wants h) false)
      (set-off (away) h invaders hurt))))
(defn- side-by-side "In a wave that came by itself the helpers shoot as well. The spirit at home has its companion for that." [dt]
  (tend-helpers dt)
  (when (pos? (.-size helpers))
    (place-gunner (away))
    (set! battle/lent (dart-hits (crew-total)))
    (.forEach helpers (fn [h _] (charge! h (* dt (:drip (burst-law)))) (shoot h invaders darts) (bruise h invaders hurt)))
    (fly-darts darts invaders hurt dt)))
(sets! defence/allies #(side-by-side %)
       siege/tend-friends #(tend-helpers %)
       defence/farewell (fn [held] (when wave (set! last-words #js {:b (frame (boolean held)) :left 4}))))

(defn- tell-guests [t]
  (let [code (guest-lane)]
    (cond
      (or (= code "") (not (flying?))) nil
      last-words (when (> (- t frame-at) 300)
                   (set! frame-at t)
                   (seal code (.-b last-words))
                   (when (zero? (+! (.-left last-words) -1)) (set! last-words nil)))
      (and wave (or (pos? (.-size helpers)) (guests-about?)) (> (- t frame-at) (if (pos? (.-size helpers)) 260 1100)))
      (do (set! frame-at t) (seal code (frame nil)))))
  (when (and (nil? wave) (pos? (.-size helpers))) (.clear helpers)))

;; ---------- what a guest sees and says ----------
;; a planet, id of the wave, n last frame, heard when, foes embers darts shooters, call level …
(defonce aided nil)
(defonce ^:private ended "")             ; the last wave that was thanked for
(defonce ^:private hand-at 0)
(defonce ^:private hands 0)
(defonce ^:private presses 0)
(defonce ^:private friend-view 0)
(defonce ^:private arts-out #js [])      ; skills used here that the friend's device still has to hear of: [bytes times]

(defn- look-now [] (when aided (.get looks (.-a aided))))
(defn- gap-to [l] (- (distance me (from-here l)) (.-r l)))
(defn- kind-of "An older owner has moths in a wave that came by itself, and they drink." [mix called]
  (let [k (+ (bit-and mix 7) (if (pos? (bit-and mix 128)) 8 0))] (if (and (= k 1) (not called)) "sipper" (aget kinds k))))
(defn read-frame "A frame as an object, or nil if it is none." [b]
  (when (and (>= (.-length b) HEAD) (= (aget b 0) 3))
    (let [d (js/DataView. (.-buffer b) (.-byteOffset b) (.-length b)) m (aget b 21) n (aget b 22) k (aget b 23) flags (aget b 1)
          foes-at (+ HEAD (* 11 m)) embers-at (+ foes-at (* 9 n))]
      (when (= (.-length b) (+ embers-at (* 5 k)))
        #js {:called (pos? (bit-and flags 1)) :paused (pos? (bit-and flags 2)) :over (pos? (bit-and flags 4)) :held (pos? (bit-and flags 8))
             :id (four-at b 2) :n (four-at b 6) :level (aget b 10) :round (.getUint16 d 11) :heart (min (aget b 13) (aget b 14)) :full (min 99 (aget b 14))
             :veil (aget b 15) :whole (min 40 (aget b 16)) :wait (aget b 17) :fan (pos? (bit-and (aget b 18) 1)) :lamps (pos? (bit-and (aget b 18) 4)) :hush (pos? (bit-and (aget b 18) 2)) :skills (pos? (bit-and (aget b 18) 8))
             :lent (/ (aget b 19) 10) :reach (* 10 (aget b 20))
             :shooters (js/Array.from #js {:length m} (fn [_ i] (let [at (+ HEAD (* 11 i))]
                                                                  #js {:id (four-at b at) :x (.getInt16 d (+ at 4)) :y (.getInt16 d (+ at 6)) :charge (/ (aget b (+ at 8)) 10)
                                                                       :bursts (bit-and (aget b (+ at 9)) 7) :dazed (/ (aget b (+ at 10)) 10)})))
             :foes (js/Array.from #js {:length n} (fn [_ i] (let [at (+ foes-at (* 9 i)) mix (aget b (+ at 2)) cap (max 1 (aget b (+ at 8)))]
                                                              #js {:i (.getUint16 d at) :kind (kind-of mix (pos? (bit-and flags 1))) :state (bit-and (bit-shift-right mix 3) 3)
                                                                   :knots (when (= (bit-and mix 7) 5) (.map #js [8 16 64] #(if (pos? (bit-and mix %)) 0 1)))
                                                                   :slow (if (pos? (bit-and mix 32)) 1 0) :loot (if (pos? (bit-and mix 64)) 3 0)
                                                                   :x (.getInt16 d (+ at 3)) :y (.getInt16 d (+ at 5)) :hp (* cap (/ (aget b (+ at 7)) 255)) :cap cap})))
             :embers (js/Array.from #js {:length k} (fn [_ i] (let [at (+ embers-at (* 5 i))]
                                                                #js {:kind (or (aget gifts (aget b at)) "spark") :x (.getInt16 d (+ at 1)) :y (.getInt16 d (+ at 3)) :t age})))}))))

(defn- name-here [] (if-let [l (look-now)] (name-of l) "Your friend"))
(defn- join [address f]
  (let [l (.get looks address)]
    (set! aided #js {:a address :id (.-id f) :n 0 :foes #js [] :known (js/Map.) :embers #js [] :darts #js [] :shooters #js [] :others (js/Map.) :born age :near 0
                     :wave #js {:call (when (.-called f) (.-level f)) :fall 0}})
    (sets! friend-view 0, presses 0)
    (put! gunner charge 0, dazed 0, bursts 0)
    (say-line (str (name-of l) " is under attack · your spirit shoots, hold a finger to lead it") 6)
    (bell 147 0.9) (bell 196 0.9 0.2) (bell 294 1.4 0.4)))

(defn- take-foes "What moved since the last frame goes on moving that way." [f seconds]
  (let [was (.-known aided) known (js/Map.)]
    (set! (.-foes aided)
          (.map (.-foes f)
                (fn [q]
                  (let [old (.get was (.-i q)) old (when (and old (= (.-kind old) (.-kind q))) old) {:keys [edge]} (first (:arena law))
                        q (if old
                            (put! old vx (/ (- (.-x q) (.-sx old)) seconds), vy (/ (- (.-y q) (.-sy old)) seconds)
                                  hit (if (< (.-hp q) (.-hp old)) age (.-hit old)), sx (.-x q), sy (.-y q)
                                  x (+ (* 0.4 (.-x old)) (* 0.6 (.-x q))), y (+ (* 0.4 (.-y old)) (* 0.6 (.-y q)))
                                  hp (.-hp q), state (.-state q), slow (.-slow q), loot (.-loot q), knots (.-knots q))
                            (put! q hit -9, t (* 0.7 (.-i q)), spin (- (/ (js-mod (.-i q) 10) 10) 0.5), vx 0, vy 0, sx (.-x q), sy (.-y q), called (.-called f)))]
                    (put! q a (atan2 (.-y q) (.-x q)), far (and (.-called f) (> (hypot (.-x q) (.-y q)) (+ edge (.-r (look-now))))))
                    (.set known (.-i q) q)
                    q))))
    (.forEach was (fn [q i] (when (and (not (.has known i)) (not= (.-kind q) "sting") (< (hypot (.-x q) (.-y q)) 900))
                            (flash-at (from-here (look-now)) q 80 "#efe6cf")
                            ;; It was broken, and did not land: that teaches whoever helped.
                            (when (and (not (gentle? q)) (pos? (.-near aided)) (> (hypot (.-x q) (.-y q)) (+ (.-r (look-now)) 45)))
                              (earn (.-kind q) (.-cap q) "friend")))))
    (set! (.-known aided) known)))

(defn- take-shooters [f]
  (let [others (.-others aided) seen (js/Set.)]
    (each [s (.-shooters f)]
      (.add seen (.-id s))
      (if (= (.-id s) pilot-id)
        (do (when (not= (.-bursts s) (.-bursts gunner))
              (flash-at (from-here (look-now)) gunner (:reach (burst-law)) "#9df6ff")
              (bell 196 1.1) (bell 392 1 0.05) (bell 784 0.9 0.1))
            (when (and (pos? (.-dazed s)) (>= age (.-dazed gunner))) (bell 110 0.5) (bell 92 0.7 0.07))
            (put! gunner charge (.-charge s), bursts (.-bursts s), dazed (+ age (.-dazed s)), safe 1e12))
        (let [h (or (.get others (.-id s)) (let [h (js/Object.assign (shooter (.-id s)) #js {:x (.-x s) :y (.-y s) :bursts (.-bursts s)})] (.set others (.-id s) h) h))]
          (when (not= (.-bursts s) (.-bursts h)) (flash-at (from-here (look-now)) s (:reach (burst-law)) "#9df6ff"))
          (put! h tx (.-x s), ty (.-y s), charge (.-charge s), bursts (.-bursts s), dazed (+ age (.-dazed s))))))
    (doseq [id (arr (.keys others))] (when-not (.has seen id) (.delete others id)))
    (set! (.-shooters aided) (.concat #js [gunner] (arr (.values others))))))

(defn- thanked "The owner loses nothing by it: this light comes from the wave." [f]
  (let [key (str (.-a aided) (.-id aided)) name (name-here)
        light (when (.-held f) (:light (first (:thank-you (decide [:stood-by {:level (.-level f) :seconds (.-near aided)}])))))]
    (when (not= key ended)
      (set! ended key)
      (cond
        light (do (load-up "light" light)
                  (say-line (str name " held the wave with your help · +" light " light for you") 6)
                  (chord 262 #js [0 4 7 12 16] 1.6 0.09))
        (.-held f) (do (say-line (str name " held the wave") 4) (chord 262 #js [0 4 7 12] 1.4 0.09))
        :else (do (say-line (if (.-called f) (str "The heart of " name " broke") (str "The wave on " name " is over")) 5) (bell 165 1.2) (bell 124 1.5 0.15))))))
(defn- leave-fight []
  (when (and aided (pos? friend-view) (not loose) (< (abs (- depth friend-view)) 0.05)) (home-view))
  (sets! aided nil, friend-view 0)
  (set! (.-length arts-out) 0)
  (put! gunner safe 0, shield 0, pulse nil, ray nil)) ; at home it can be stung again

(defn- hear-frame [address b]
  (when-let [f (when (.has looks address) (read-frame b))]
    (let [l (.get looks address) near (< (gap-to l) (:near (aid-law)))]
      (when (and (nil? wave) (or (nil? aided) (and (= (.-a aided) address) (> (.-id f) (.-id aided)))) near (not (.-over f)) (not= ended (str address (.-id f)))) (join address f))
      (when (and aided (= (.-a aided) address) (= (.-id f) (.-id aided)) (> (.-n f) (.-n aided)))
        (let [w (.-wave aided) heart (.-heart f) seconds (max 0.1 (- age (or (.-t aided) (- age 0.3))))]
          (when (< heart (or (.-heart w) heart)) (set! (.-fall w) age) (bell 82 1.2) (bell 62 1.4 0.05))
          (put! w heart heart, full (.-full f), whole (.-whole f), at (+ age (.-wait f)), round (.-round f))
          (put! aided n (.-n f), heard (now), t age, veil (.-veil f), reach (.-reach f), skills (.-skills f), lamps (.-lamps f), embers (.-embers f), paused (.-paused f), left (.-length (.-foes f)))
          (set! (.-fan boons) (if (.-fan f) (+ age 1) 0))
          (take-foes f seconds)
          (take-shooters f)
          (when (.-over f) (thanked f) (leave-fight)))))))
(set! visit/hear-battle #(hear-frame %1 %2))

(defn- say-hand [t]
  (when-let [l (look-now)]
    (when (and (< (gap-to l) (:near (aid-law))) (> (- t hand-at) 240) (flying?) (not (.-paused aided)))
      (sets! hand-at t, hands (inc hands))
      (let [b (js/Uint8Array. 18) d (js/DataView. (.-buffer b)) p (from-here l)]
        (aset b 0 4)
        (.set b (four (.-id aided)) 1)
        (.set b (four hands) 5)
        (.set b (four pilot-id) 9)
        (.setInt16 d 13 (round (- (.-x me) (.-x p))))
        (.setInt16 d 15 (round (- (.-y me) (.-y p))))
        (aset b 17 (bit-and presses 255))
        (seal (.-w (.get planets (.-a l))) b)))))

(defonce ^:private art-at 0)
(defn- say-art "Three times, because any packet may get lost." [t]
  (when-let [[b n] (aget arts-out 0)]
    (when (and (> (- t art-at) 200) (look-now) (flying?))
      (set! art-at t)
      (seal (.-w (.get planets (.-a (look-now)))) b)
      (if (< n 2) (.shift arts-out) (aset arts-out 0 #js [b (dec n)])))))
(set! arts/abroad
      (fn [t n]
        (if (.-skills aided)
          (do (set! hands (inc hands))
              (.push arts-out #js [(js/Uint8Array. (.concat #js [5] (arr (four (.-id aided))) (arr (four hands)) (arr (four pilot-id)) #js [(:number t) n])) 3])
              (set! hand-at 0)           ; and from where, at once
              true)
          false)))
(set! arts/friend-foes (fn [] (when-let [l (look-now)] #js {:p (from-here l) :foes (.-foes aided)})))

(defonce ^:private asked-at 0)
(defn lend-hands "Called about ten times a second." []
  (let [t (now)]
    (tell-guests t)
    ;; Close to a planet we know, its lane stays open, so that we hear of a wave there.
    (when (> (- t asked-at) 4000)
      (set! asked-at t)
      (.forEach looks (fn [l a] (when (< (gap-to l) 3000) (look-at! a 20)))))
    (when aided
      (if (> (- t (.-heard aided)) 6000)
        (do (say-line (str "Nothing is heard from " (name-here)) 3) (leave-fight))
        (do (say-hand t) (say-art t))))))

(defn- watch-over "One step at a friend's planet: only pictures, the owner's device decides." [dt]
  (when-let [l (look-now)]
    (let [p (from-here l) gap (gap-to l) foes (.-foes aided)]
      (place-gunner p)
      (when (< gap 1100) (+! (.-near aided) dt))
      (when (and (zero? friend-view) (< gap 1100)) (arena-view p (.-r l)) (set! friend-view depth))
      (when (> gap 3500) (leave-fight))
      (when (and aided (not (.-paused aided)))
        (each [q foes]
          (+! (.-x q) (* dt (.-vx q)))
          (+! (.-y q) (* dt (.-vy q)))
          (set! (.-a q) (atan2 (.-y q) (.-x q))))
        (.forEach (.-others aided) (fn [h _] (near-to h dt)))
        (battle/introduce foes #(not (.-far %)))
        (each [s (.-shooters aided)] (shoot s foes (.-darts aided)))
        (fly-darts (.-darts aided) foes (fn [q n x y how] (let [b (battle/bite q x y how)] (put! q hit age, weakly (> b 1), dull (< b 0.5)) (battle/sound q (> b 1) b))) dt)))))
(defn call-burst "The own spirit helps a friend and wants a burst. The friend's device sets it off." []
  (when (and aided (full? gunner) (not (battle/dazed? gunner))) (set! presses (inc presses)) (set! hand-at 0) true))

(sets! siege/friend-step #(when aided (watch-over %))
       siege/friend-arena (fn [] (when-let [l (and (nil? wave) (look-now))] (when (and (pos? friend-view) (< (gap-to l) 2200)) (doto (from-here l) (aset "r" (.-r l))))))
       siege/friend-line (fn [] (when aided
                                  (let [w (.-wave aided) m (when (.-call w) (might (.-call w)))]
                                    (str (name-here) " · " (if m (str (:name m) " · round " (.-round w) (when (pos? (:rounds m)) (str " of " (:rounds m))) " · ") "a wave · ") (.-left aided) " left"))))
       paint/friend-scene (fn [] (when-let [l (look-now)]
                                   #js {:p (from-here l) :r (.-r l) :wave (.-wave aided) :foes (.-foes aided) :veil (.-veil aided) :fetches #js [] :embers (.-embers aided)
                                        :darts (.-darts aided) :shooters (.-shooters aided) :lamps (.-lamps aided) :reach (min 640 (.-reach aided))})))
