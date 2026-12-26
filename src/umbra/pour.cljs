;; SPDX-License-Identifier: MPL-2.0
(ns umbra.pour
  "The tail passes over to a planet. The light itself counts at once, in one
  step (see deliver in home.cljs). What takes a few seconds is only the way it
  looks: the tail flows on along the path it was flown, winds around the planet
  and sinks into the ground light by light, and the planet swells as they land.

  Everything is in metres around the middle of the planet and follows from the
  time alone, so nothing has to be moved, saved or put right. How it is drawn is
  in paint/pour.cljs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [clamp]]
            [umbra.lang :refer [min max cos sin atan2 hypot exp ceil pow each each-back put! sets! +!]]
            [umbra.sound :refer [bell]]
            [umbra.space :refer [distance span gx gy place-of radius]]
            [umbra.state :refer [me home stage age less-motion pours track flown cargo rare]]))

;; ---------- a tail hangs on a flown path ----------
(defn hang
  "Where the lights of a tail are: xs and ys at even steps along the flown path,
  two steps for each light, the first of them 30 metres behind the head. The
  longer the path, the longer the steps, up to 14 metres."
  [head points flow]
  (let [end (dec (alength points)) n (ceil flow) last (* 2 n)
        long (loop [i end all (distance head (aget points end))]
               (if (pos? i) (recur (dec i) (+ all (distance (aget points i) (aget points (dec i))))) all))
        step (/ (min 28 (/ (max 0 (- long 40)) flow)) 2)
        xs #js [] ys #js []]
    ;; Walk back along the flown path by distance, not by recorded point, so
    ;; every light glides. Bunched up at rest, the tail unrolls in flight.
    (loop [i 0 q end u head v (aget points end) run 0 gap (distance head v)]
      (when (<= i last)
        (let [s (+ 30 (* i step))]
          (if (and (> s (+ run gap)) (pos? q))
            (let [next (aget points (dec q))]
              (recur i (dec q) v next (+ run gap) (distance v next)))
            (let [f (if (zero? gap) 1 (min 1 (/ (- s run) gap)))]
              (.push xs (+ (.-x u) (* (- (.-x v) (.-x u)) f)))
              (.push ys (+ (.-y u) (* (- (.-y v) (.-y u)) f)))
              (recur (inc i) q u v run gap))))))
    #js {:xs xs :ys ys :step step :n n}))
(defn smooth "A place on such a path, with its corners rounded." [a i]
  (/ (+ (aget a (max 0 (dec i))) (* 2 (aget a i)) (aget a (min (dec (alength a)) (inc i)))) 4))

;; ---------- the way of each light ----------
(def SINK "Seconds a light takes to dissolve in the ground." 1.5)
(def ^:private EASE 2.2)                 ; how soon the flow has its own speed

(defn flowed "Metres the tail has moved on after t seconds. It begins with the speed of the spirit." [p t]
  (let [t (max 0 t)] (- (* (.-pace p) t) (/ (* (- (.-pace p) (.-from p)) (- 1 (exp (* (- EASE) t)))) EASE))))
(defn- when-at "The second in which it has moved on so far." [p far]
  (loop [k 0 a 0 b 30]
    (if (= k 30) b (let [m (/ (+ a b) 2)] (if (< (flowed p m) far) (recur (inc k) m b) (recur (inc k) a m))))))

(defn- bow "From a to b with these slopes at the ends." [q a b sa sb]
  (let [r (- 1 q)] (+ (* r r (+ (* a (+ 1 (* 2 q))) (* sa q))) (* q q (- (* b (- 3 (* 2 q))) (* sb r))))))
(defn wind!
  "Where a light is that has gone the part q of its way around the planet, into
  spot. The way goes on in the direction of the flight, comes down without ever
  crossing the planet, and meets the ground, wherever that is by now."
  [p w q r spot]
  (let [q (clamp q 0 1)
        d (+ r (max 0 (bow q (.-high p) 0 (.-fall w) (* -1.5 (.-high p)))))
        a (+ (.-a p) (bow q 0 (.-sweep w) (.-turn w) (* 0.8 (.-sweep w))))]
    (put! spot x (* d (cos a)), y (* d (sin a)))))
(defn trace!
  "Where a light is that has s metres of the flown path before it, into spot."
  [p s spot]
  (let [xs (.-xs p) ys (.-ys p) step (.-step p) x0 (smooth xs 0) y0 (smooth ys 0)]
    (if (< s 30)
      (let [f (/ (max 0 s) 30)]
        (put! spot x (+ (.-hx p) (* (- x0 (.-hx p)) f)), y (+ (.-hy p) (* (- y0 (.-hy p)) f))))
      (let [g (if (< step 0.1) 0 (min (dec (alength xs)) (/ (- s 30) step))) i (js/Math.floor g) f (- g i) j (min (dec (alength xs)) (inc i))]
        (put! spot x (+ (* (smooth xs i) (- 1 f)) (* (smooth xs j) f)), y (+ (* (smooth ys i) (- 1 f)) (* (smooth ys j) f)))))))

(def ^:private MOST "So many may be under way at once. Light picked up beside the planet comes home piece by piece." 8)
(defn pour
  "A tail lets go of its pilot for a planet. to says where that is: its square,
  its place there and what gives its radius. ox, oy is the middle of the planet
  in the coordinates of the tail."
  [to ox oy head points flow hot load]
  (let [flow (max 1 flow) points (if (pos? (alength points)) points #js [head])
        path (hang head points flow) n (.-n path) r ((.-radius to))
        x (- (.-x head) ox) y (- (.-y head) oy) far (max 1 (hypot x y)) high (- far r)
        vx (or (.-vx head) 0) vy (or (.-vy head) 0) speed (hypot vx vy)
        ;; Which way the flight goes: along the ground, and up or down.
        [u v] (if (> speed 20) [(/ vx speed) (/ vy speed)] [(/ (- y) far) (/ x far)])
        up (/ (+ (* u x) (* v y)) far) side (/ (- (* v x) (* u y)) far)
        sense (if (neg? side) -1 1)
        apart (max (* 2 (.-step path)) 11)  ; at rest the lights are in one place, and leave it one by one
        lights #js []
        p #js {:to to :t age :load load :flow flow :gold (* flow hot) :told 0
               :hx x :hy y :a (atan2 y x) :high high :sense sense
               :xs (.map (.-xs path) #(- % ox)) :ys (.map (.-ys path) #(- % oy)) :step (.-step path)
               :from (clamp speed 130 700) :pace 0 :lights lights :end 0}]
    ;; Some 2.5 seconds for a handful, 4 for the longest tail.
    (set! (.-pace p) (/ (+ 480 (* n apart)) (+ 2 (* 1.5 (/ n 56)))))
    (dotimes [i n]
      ;; No two ways are alike, so the lights come down all around.
      (let [way (+ 280 (* 620 (js-mod (* (+ i 0.5) 0.618034) 1)))
            s (+ 30 (* i 2 (.-step path))) wait (+ 30 (* i apart))
            w #js {:s s :wait wait :way way
                   :sweep (* sense (min 5.6 (/ way (+ r (* 0.45 (max 0 high))))))
                   :turn (/ (* side way) far)
                   :fall (clamp (* up way) (* -2.9 (max 0 high)) (* 0.6 (max 0 high)))
                   :at 0}]
        (set! (.-at w) (when-at p (+ wait way)))
        (set! (.-end p) (max (.-end p) (.-at w)))
        (.push lights w)))
    (when less-motion                    ; nothing flies: the tail fades where it is, and the planet takes it in
      (each [w lights] (set! (.-at w) 0.9))
      (set! (.-end p) 0.9))
    (.push pours p)
    (when (> (.-length pours) MOST) (.shift pours))
    p))

;; ---------- the own load ----------
(defn pour-home "The load that has just been counted passes over to the own planet." [load]
  (when (pos? load)
    (let [at (place-of home) n (.-n home)
          ;; Several hundred pieces have the same number of lights as the tail had, and so has a single one.
          flow (max flown (min 3 cargo))]
      (pour #js {:n n :x (.-x at) :y (.-y at) :radius #(radius) :own (.-id home)}
            (+ (* (- (gx n) (gx stage)) span) (.-x at)) (+ (* (- (gy n) (gy stage)) span) (.-y at))
            me track flow (if (pos? cargo) (/ rare cargo) 0) load))))

(defn- own? [p] (and (some? (.. p -to -own)) (= (.. p -to -own) (.-id home))))
(defn landed "How many lights of it have come down by now." [p]
  (let [t (- age (.-t p))] (.reduce (.-lights p) (fn [n w] (if (<= (.-at w) t) (inc n) n)) 0)))
(defn in-air "Light that is counted already and still on its way down." []
  (.reduce pours (fn [sum p] (if (own? p) (+ sum (* (.-load p) (- 1 (/ (landed p) (alength (.-lights p)))))) sum)) 0))
(defn pouring? "Is light coming down on the own planet, or has it just done so?" [] (.some pours own?))

(defonce ^:private rang -9)
(defn run-pours "Each light that comes down has a note, as far as the ear can tell them apart." []
  (each-back [p pours i]
    (let [n (landed p) t (- age (.-t p))]
      (when (and (> n (.-told p)) (own? p) (> age (+ rang 0.1)))
        (let [k (js-mod n 10)]
          (bell (* 392 (pow 2 (/ (+ (aget #js [0 2 4 7 9] (js-mod k 5)) (if (> k 4) 12 0)) 12))) (if (= n (alength (.-lights p))) 1.5 0.5)))
        (sets! rang age)
        (set! (.-told p) n))
      (when (> t (+ (.-end p) SINK)) (.splice pours i 1)))))
