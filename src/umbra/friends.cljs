;; SPDX-License-Identifier: MPL-2.0
(ns umbra.friends
  "Other pilots. A packet holds where a spirit is, how it moves and how it looks.
  Light, health, the planet and its name never leave the device. Anyone can send
  anything here: whatever does not fit the format of PROTOCOL.md is dropped."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [now save-local read-local arr plain tidy encode-text joined on some-text? random-number check-sum]]
            [umbra.chain :refer [hail]]
            [umbra.familiar :refer [swing]]
            [umbra.helm :refer [steer-to]]
            [umbra.home :refer [beside]]
            [umbra.lang :refer [min max abs cos sin atan2 hypot exp floor round each sets! put! +!]]
            [umbra.lens :refer [home-view]]
            [umbra.neighbours :refer [looks]]
            [umbra.pour :refer [pour]]
            [umbra.radio :as radio :refer [connected? broadcast wires channel aloud tune redial]]
            [umbra.rules :refer [suns dark-law]]
            [umbra.road :refer [follow tail-look]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [span gx gy g-x g-y lights too-hot? sun-near sun-here out-of from-sun]]
            [umbra.state :refer [me home age visible pilots pilot-id left-id online serial unseen-till homing voyage moved notice novice? resting?]]))

(def ^:private words (.split "Ash Birch Comet Dune Ember Fern Glow Heron Iris Juniper Kite Lark Moss Nova Onyx Pearl Quill Raven Sable Tide" " "))
(defn callsign [id] (str (aget words (js-mod id 20)) " " (+ 10 (js-mod (floor (/ id 20)) 90))))
(defn hue-of [id] (lights (js-mod (floor (/ id 1800)) 5)))

(def HEAR 2600)                          ; how far a voice carries
(def EAR 1500)                           ; how far a line of chat is read
(def LIMIT 160)                          ; how many pilots a device follows
(defonce parted (js/Map.))               ; last number of those who said goodbye at a sun: the slower server may bring older ones
(defn- parting "Who, and at which sun." [id k] (+ id (* k 4294967296)))
(defonce ^:private uttered (js/Map.))    ; what we said under a number, positions apart: the number to a check sum
(defonce last-said nil)
(defonce last-sent -1e5)
(defonce left false)                     ; the page is closing
(defonce ^:private renamed -1e5)
(defonce mine nil)                       ; our own last line
(defonce hear-more (fn [_ _ _]))            ; packets about planets, see passport.cljs

(defn called "The planet of a pilot who has proved it, or the callsign." [p]
  (if (.-planet p) (str (when-not (.includes (.-title p) "⌂") "⌂ ") (.-title p) (cond (.-twin p) " · a copy" (.-first p) " · new" :else "")) (.-call p)))
(defn apart "Metres to another pilot." [p] (hypot (- (.-x p) (g-x)) (- (.-y p) (g-y))))
(defn- crowd-factor "More pilots, fewer packets from each." [] (max 1 (/ (.-size pilots) 12)))

;; ---------- saying ----------
(defn unseen? "Just arrived at another planet, and not yet in the open sky." [] (< (now) unseen-till))
(defn slip-away "The pilot of one planet leaves, and nobody new appears for a while." []
  (set! unseen-till (+ (now) 20000 (* 40000 (/ (random-number) 4294967296))))
  (set! mine nil)
  (.forEach pilots #(put! % card nil, planet nil, title nil, proof 0, words nil, told false, first nil, twin nil)))
(defn self []
  (let [hidden (.-hidden js/document) still (or (not= visible "") hidden) look (tail-look)]
    #js {:X (g-x) :Y (g-y) :vx (if still 0 (.-vx me)) :vy (if still 0 (.-vy me))
         :a (atan2 (sin (.-a me)) (cos (.-a me))) :arm (.-arm home) :tail (.-tail look) :gold (.-gold look)
         :flags (+ (if (.-boost me) 1 0) (if hidden 4 0))}))

(defn header "Kind, flags, who, and a number that only grows." [bytes kind flags]
  (let [d (js/DataView. (.-buffer bytes))]
    (.setUint8 d 0 kind)
    (.setUint8 d 1 flags)
    (.setUint32 d 2 pilot-id)
    (.setUint32 d 6 (+! serial 1))
    d))
(defn utter "Says something that is no position, and remembers that it was us." [bytes]
  (.set uttered serial (check-sum bytes))
  (broadcast bytes))
(defn encode
  ([p] (encode p false))
  ([p quit]
   (let [b (js/Uint8Array. 28)]
     (doto (header b 6 (if quit 2 (.-flags p)))
       (.setInt32 10 (round (* (.-X p) 10)))
       (.setInt32 14 (round (* (.-Y p) 10)))
       (.setInt16 18 (round (* (.-vx p) 10)))
       (.setInt16 20 (round (* (.-vy p) 10)))
       (.setInt16 22 (round (* (.-a p) 1e4)))
       (.setUint8 24 (.-arm p))
       (.setUint8 25 (.-tail p))
       (.setUint8 26 (.-gold p)))
     b)))

(defn announce
  ([] (announce false))
  ([quit]
   (when (and online (if quit (some? last-said) (not (or (resting?) (unseen?)))))
     (sets! last-said (self), last-sent (now))
     (broadcast (encode last-said quit)))))

(defn greet "A server is ready to listen." []
  (set! last-sent -1e5)
  (hail))
(defonce ^:private met (some? (read-local "met")))
(defn- introduce "Said once, when the first light is home." []
  (when (and online (not met) (connected?) (not (novice?)) (<= notice 0))
    (set! met true)
    (save-local "met" "1")
    (say-line "Online · other pilots can see you" 4)))
(set! radio/ready #(greet))

;; ---------- one sky for each sun ----------
;; Pilots at different suns do not hear each other. The first sky has the topic it
;; always had. In the dark a pilot listens at the two nearest suns, so friends who
;; cross together stay together.
(defn sky-topic [k] (if (zero? k) channel (str channel "/" k)))
(declare hear)
(defonce skies-heard (js/Set.))          ; numbers of the suns this pilot listens at
(defonce speaks-at 0)                    ; the number of the sun where this pilot speaks

(defn- skies-near "The numbers of the suns to listen at. The first one is where to speak." []
  (let [x (.-x me) y (.-y me) s (sun-here) was (aget suns speaks-at)
        gap #(* (- (from-sun % x y) 1) (.-reach %))
        s (if (and was (< (gap was) (+ 0.1 (gap s)))) was s)] ; not to and fro on the border
    (if (pos? (out-of s x y))
      (.slice (.map (.sort (.slice suns) #(cond (identical? %1 s) -1 (identical? %2 s) 1 :else (- (gap %1) (gap %2)))) #(.-k %)) 0 2)
      #js [(.-k s)])))

(defn change-sky "Follows the spirit from the pilots of one sun to those of another." []
  (when online
    (let [now-near (skies-near) k (aget now-near 0)]
      (when (not= k speaks-at)
        (sets! speaks-at k, radio/aloud (sky-topic k), last-said nil, last-sent -1e5))
      (each [k now-near]
        (when-not (.has skies-heard k)
          (.add skies-heard k)
          (tune (sky-topic k) #(hear % k))))
      (doseq [k (arr skies-heard)]
        (when-not (.includes now-near k)
          (.delete skies-heard k)
          (when (and (connected?) (not (unseen?))) (broadcast (encode (self) true) (sky-topic k)))
          (tune (sky-topic k))
          (doseq [p (arr (.values pilots))] (when (= (.-sky p) k) (.delete pilots (.-id p)))))))))

(defn transmit "Speaks only when the others' guess of our flight has gone wrong." []
  (change-sky)
  (introduce)
  (when (and online (not left) (not (resting?)) (not (unseen?)) (connected?))
    (if (nil? last-said)
      (announce)
      (let [t (- (now) last-sent) p (self) o last-said f (crowd-factor) s (min (/ t 1000) 2.6)
            near (.some (arr (.values pilots)) #(< (apart %) HEAR))
            miss (hypot (- (+ (.-X o) (* (.-vx o) s)) (.-X p)) (- (+ (.-Y o) (* (.-vy o) s)) (.-Y p)))
            changed (or (not= (.-flags p) (.-flags o)) (not= (.-arm p) (.-arm o))
                        (> (abs (- (.-tail p) (.-tail o))) 2) (not= (zero? (.-tail p)) (zero? (.-tail o))))
            moving (not (and (zero? (.-vx p)) (zero? (.-vy p))))]
        (when (or (and (> t (* f (if near 240 900)))
                       (or (> miss (if near 9 90)) (and near (> (abs (sin (- (.-a p) (.-a o)))) 0.25))))
                  (and (> t (* f 900)) changed)
                  (> t (* f (if moving 2000 4000))))
          (announce))))))

;; ---------- chat: a short line above the spirit ----------
;; It crosses open servers unencrypted, and strangers write too: plain text,
;; short, few, mutable.
(defonce mutes (js/Set.))
(defonce chat-on (not= (read-local "chat") "0"))
(defonce ^:private quota 5)
(defonce ^:private heard-at 0)

(defn audible "The nearest pilots who can read a line." []
  (-> (arr (.values pilots))
      (.filter #(and (not (.-away %)) (< (apart %) EAR)))
      (.sort #(- (apart %1) (apart %2)))
      (.slice 0 6)))

(defn- listen-to [p bytes]
  (let [t (now)]
    (set! quota (min 5 (+ quota (/ (- t heard-at) 1200))))
    (set! heard-at t)
    (when (and chat-on (not (.has mutes (.-id p))) (<= (apart p) EAR) (<= (.-length bytes) 330)
               (or (nil? (.-line p)) (>= (- t (.-t (.-line p))) 900))
               (>= quota 1))
      (let [s (try (tidy (.decode plain bytes)) (catch :default _ ""))]
        (when (some-text? s)
          (set! quota (dec quota))
          (set! (.-line p) #js {:s s :t t})
          (bell 587 0.4)
          (bell 784 0.5 0.08))))))

(defn say "Says a line to pilots nearby. True if it went out." [s]
  (let [s (tidy s)]
    (if (or (= s "") (unseen?) (and mine (< (- (now) (.-t mine)) 1500)))
      false
      (let [head (js/Uint8Array. 10)]
        (set! mine #js {:s s :t (now)})
        (header head 7 0)
        (utter (joined head (encode-text s)))
        (when (zero? (.-length (audible))) (say-line "Nobody is close enough to hear" 2.4))
        true))))

;; ---------- hearing ----------
(defn- newcomer [id x y t]
  (let [p #js {:id id :x x :y y :a 0 :trail #js [] :track #js [] :said 0 :flow 0 :call (callsign id) :col (hue-of id)
               :wisp #js {:x x :y y :dx 36 :dy -24 :vx 0 :vy 0}}]
    (.set pilots id p)
    (when (and (connected?) (< (.-size pilots) 4) (not (novice?)))
      (say-line (str (.-call p) " is here") 2.4)
      (bell 659 0.5)
      (bell 988 0.6 0.15))
    (set! last-sent (min last-sent (- t 3500))) ; answer a newcomer soon
    p))

(defn take-number "Says goodbye and goes on as somebody new." []
  (when (connected?) (announce true))
  (.set parted (parting pilot-id speaks-at) serial)
  (.clear uttered)
  (sets! left-id 0, pilot-id (random-number), serial 0, last-said nil)
  (.forEach pilots #(set! (.-greeted %) false)))
(defn- new-number "Somebody speaks under our number, so we take another one. Nobody can prove
  our planet under the old number any more." [n]
  ;; Sooner than anybody lets a pilot in who was heard under two voices, see visit.cljs.
  (when (> (- (now) renamed) 2000)
    (let [quiet (< (- (now) renamed) 1e4)]
      (sets! renamed (now), serial (max serial n))
      (let [old pilot-id] (take-number) (set! left-id old))
      (when-not quiet (say-line (str "Someone copied your callsign · you are " (callsign pilot-id) " now") 4)))))

(defn- goodbye [id n k]
  (.delete pilots id)
  (.set parted (parting id k) n)
  (when (> (.-size parted) 500) (.delete parted (.. parted keys next -value))))

(defn- possible? "Can a pilot be there, as fast as that, and be heard at sun k?" [X Y speed k]
  (let [x (/ X span) y (/ Y span) s (sun-near x y)
        far (* span (hypot (- x (.-x s)) (- y (.-y s))))
        out (- far (* (.-reach s) span))]
    (and (<= (.-r s) far) (<= out (+ (:most dark-law) 900))
         (<= speed (if (pos? out) 1500 700))
         (or (= k (.-k s)) (pos? out)))))

(defn- bring "A tail that is gone all at once beside a planet we know went into it, so it does here." [p]
  (when (pos? (.-tail p))
    (when-let [l (.find (arr (.values looks))
                        #(< (hypot (- (.-x p) (* (gx (.-n %)) span) (.-x %)) (- (.-y p) (* (gy (.-n %)) span) (.-y %))) (+ (.-r %) 420)))]
      (pour #js {:n (.-n l) :x (.-x l) :y (.-y l) :radius #(.-r l)}
            (+ (* (gx (.-n l)) span) (.-x l)) (+ (* (gy (.-n l)) span) (.-y l))
            p (.-track p) (.-flow p) (/ (.-gold p) (.-tail p)) 0)
      (set! (.-flow p) 0))))
(defn- see "A packet that says where a pilot is." [a d id n k]
  (let [X (/ (.getInt32 d 10) 10) Y (/ (.getInt32 d 14) 10)
        vx (/ (.getInt16 d 18) 10) vy (/ (.getInt16 d 20) 10)
        flags (aget a 1) arm (aget a 24) tail (aget a 25) gold (aget a 26)
        t (now)]
    (when (and (possible? X Y (hypot vx vy) k) (<= arm 4) (<= tail 60) (<= gold tail))
      (when-let [p (or (.get pilots id) (when (< (.-size pilots) LIMIT) (newcomer id X Y t)))]
        (when (> (hypot (- X (.-x p)) (- Y (.-y p))) 1500)
          (put! p x X, y Y, track #js [], trail #js []))
        (when (zero? tail) (bring p))
        (put! p sky k, n n, heard t, tX X, tY Y, vx vx, vy vy, ta (/ (.getInt16 d 22) 1e4)
              boost (pos? (bit-and flags 1)), away (pos? (bit-and flags 4)), arm arm, tail tail, gold gold)))))

(defn hear "Bytes from the sky of sun k." ([a] (hear a 0)) ([a k]
  (when (and online (>= (.-length a) 11))
    (let [d (js/DataView. (.-buffer a) (.-byteOffset a) (.-length a))
          kind (aget a 0) flags (aget a 1)
          id (.getUint32 d 2) n (.getUint32 d 6)
          p (.get pilots id)]
      (when (and (= id pilot-id) (<= 6 kind 11) (or (> n serial) (and (> kind 6) (not= (.get uttered n) (check-sum a))))) (new-number n))
      (when-not (or (zero? id) (= id pilot-id) (zero? n))
        (cond
          (= kind 7) (when (and p (> n (.-said p)))
                       (set! (.-said p) n)
                       (listen-to p (.subarray a 10)))
          (<= 9 kind 11) (when (and p (> n (or (.-more p) 0)))
                                        (set! (.-more p) n)
                                        (hear-more p kind (.subarray a 10)))
          (or (not= kind 6) (not= (.-length a) 28) (> flags 7) (and p (<= n (.-n p)))) nil
          (<= n (or (.get parted (parting id k)) 0)) nil
          ;; Who says goodbye at one sun may be heard at another already.
          (pos? (bit-and flags 2)) (when (or (nil? p) (= (.-sky p) k)) (goodbye id n k))
          :else (see a d id n k)))))))

(defn sweep "Forgets those who fell silent." []
  (doseq [p (arr (.values pilots))]
    (when (> (- (now) (.-heard p)) (if (.-away p) 15e4 (* 13e3 (crowd-factor)))) (.delete pilots (.-id p)))))

(defn crowd "Each pilot glides toward where the last packet says they should be now." [dt]
  (let [k (- 1 (exp (* (- dt) 9)))]
    (.forEach pilots
              (fn [p]
                (let [s (min (/ (- (now) (.-heard p)) 1000) 2.6) turn (- (.-ta p) (.-a p))]
                  (+! (.-x p) (* (- (+ (.-tX p) (* (.-vx p) s)) (.-x p)) k))
                  (+! (.-y p) (* (- (+ (.-tY p) (* (.-vy p) s)) (.-y p)) k))
                  (+! (.-a p) (* (atan2 (sin turn) (cos turn)) k))
                  (swing (.-wisp p) p (+ (* age 0.61) (js-mod (.-id p) 7)) dt)
                  (follow (.-track p) p)
                  (+! (.-flow p) (* (- (.-tail p) (.-flow p)) (- 1 (exp (* (- dt) 2.5))))))))))

;; ---------- meeting ----------
(defn visit "Flies to a pilot, and after them if they move." [p]
  (if (too-hot? (.-x p) (.-y p))
    (do (say-line "Too hot there for your armour" 2.4) (bell 165 0.4))
    (do (home-view)
        (steer-to (beside p))
        (sets! homing p, voyage nil, moved true)
        (say-line (str "Flying to " (called p)) 2))))

(defn set-online [v]
  (when (not= v online)
    (when-not v (announce true))
    (set! online v)
    (save-local "solo" (if v "0" "1"))
    (.clear pilots)
    (set! last-said nil)
    (if v
      (do (change-sky) (redial))
      (do (doseq [k (arr skies-heard)] (tune (sky-topic k))) (.clear skies-heard)))))

(when online (.add skies-heard 0) (.set wires channel #(hear % 0)))

(on js/document "visibilitychange" :sky
    #(when-not left
       (when (connected?) (announce))
       (when-not (.-hidden js/document) (redial))))
;; A closing page turns hidden after it says goodbye, and must not say hello again.
(on js/globalThis "pagehide" :sky #(do (when (connected?) (announce true)) (set! left true)))
(on js/globalThis "pageshow" :sky #(do (sets! left false, last-sent -1e5) (redial)))
(on js/globalThis "online" :sky #(redial))
