;; SPDX-License-Identifier: MPL-2.0
(ns umbra.battle
  "How spirits fight around a planet. A spirit aims and shoots by itself, so one
  finger is enough: hold it on the screen, and the spirit follows. What the
  finger decides is the place: near enough to hit, off the way of a sting, and
  over the sparks that beaten ones leave. Enough sparks make a burst.

  The same steps run for the own spirit, for friends who came to help, and on the
  screen of a friend, where they only show what the owner's device decides. All
  places are metres from the middle of the planet. Numbers are in rules/siege.clp."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.lang :refer [min max cos sin atan2 hypot exp random each each-back +! put! sets!]]
            [umbra.rules :refer [law remembered]]
            [umbra.sound :refer [bell]]
            [umbra.state :refer [me age wave invaders darts embers boons shots]]))

(defn darts-law [] (first (:darts law)))
(defn burst-law [] (first (:burst law)))
(defn foe-of "What a kind of invader is like." [kind]
  (remembered (str "foe " kind) (fn [] (clj->js (or (some #(when (= (:kind %) kind) %) (:foe law)) {:speed 80 :blow 1 :sparks 0 :size 26})))))
;; What the skills of this player add, see arts.cljs.
(defonce keen 1)                         ; own darts strike so many times as hard
(defonce grasp 1)                        ; and light, sparks and gifts come from so many times as far
(defonce lasting 1)                      ; and what a gift does lasts so many times as long
(defonce on-spark (fn [_n]))             ; a spark was caught
(defonce on-break (fn [_q _how]))
(defn gentle? [q] (= (.-kind q) "comet"))
(defn slow! [_q _pace _seconds])
(defonce lent 1)                         ; hits of one dart, see dart-hits
(defn dart-hits "The more familiars a planet has, the more light it lends to those who fight for it." [crew]
  (let [{:keys [hits per]} (darts-law)] (+ hits (/ crew per))))
(defn boon-worth [kind] (or (some #(when (= (:kind %) kind) (:worth %)) (:boon law)) 0))

;; ---------- who shoots ----------
;; ready: when the next dart may go. dazed and safe: until when. charge: sparks for a burst.
(defn shooter [id] #js {:id id :x 1e6 :y 1e6 :ready 0 :dazed 0 :safe 0 :charge 0 :bursts 0})
(defonce gunner (shooter 0))             ; the own spirit
(defonce helpers (js/Map.))              ; pilots who came to help here, see aid.cljs
(defn place-gunner "The own spirit, seen from the middle p of a planet." [p]
  (put! gunner x (- (.-x me) (.-x p)), y (- (.-y me) (.-y p))))
(defn each-gunner [visit]
  (visit gunner)
  (.forEach helpers (fn [h _] (visit h))))
(defn apart-from [s q] (hypot (- (.-x q) (.-x s)) (- (.-y q) (.-y s))))
(defn dazed? [s] (< age (.-dazed s)))

(defonce ^:private rang 0)
(defn shoot "The nearest one in reach, a little ahead of where it is now." [s foes list]
  (when (and (>= age (.-ready s)) (not (dazed? s)))
    (let [{:keys [reach pause speed]} (darts-law) near (volatile! nil) best (volatile! reach)]
      (each [q foes] (let [d (apart-from s q)] (when (and (< d @best) (not (.-far q))) (vreset! best d) (vreset! near q))))
      (when-let [q @near]
        (set! (.-ready s) (+ age pause))
        (let [t (/ @best speed)
              a (atan2 (- (+ (.-y q) (* t (or (.-vy q) 0))) (.-y s)) (- (+ (.-x q) (* t (or (.-vx q) 0))) (.-x s)))]
          (doseq [turn (if (< age (.-fan boons)) [0 0.17 -0.17] [0])]
            (.push list #js {:x (.-x s) :y (.-y s) :vx (* speed (cos (+ a turn))) :vy (* speed (sin (+ a turn)))
                             :end (+ age (/ (* 1.15 reach) speed)) :id (.-id s)}))
          (when (and (identical? s gunner) (> age (+ rang 0.19)))
            (set! rang age)
            (bell 1180 0.07)))))))

(defn fly-darts "What a dart touches is struck, and the dart is gone." [list foes strike dt]
  (each-back [d list i]
    (+! (.-x d) (* dt (.-vx d)))
    (+! (.-y d) (* dt (.-vy d)))
    (if (> age (.-end d))
      (.splice list i 1)
      (when-let [q (.find foes #(and (not (.-far %)) (< (apart-from d %) (.-size (foe-of (.-kind %))))))]
        (.splice list i 1)
        (strike q (if (= (.-id d) 0) (* lent keen) lent))))))

(defn- rough? "Would it hurt a spirit in its way?" [q]
  (case (.-kind q) ("sting" "rock" "boulder" "queen") true "moth" (= (.-state q) 3) false))
(defn bruise "A sting, or one that falls, dazes a spirit that it meets. Nothing worse happens so near home." [s foes strike]
  (when (> age (.-safe s))
    (when-let [q (.find foes #(and (rough? %) (< (apart-from s %) (+ 10 (* 0.6 (.-size (foe-of (.-kind %))))))))]
      (let [{:keys [daze safe]} (darts-law)]
        (put! s dazed (+ age daze), safe (+ age safe))
        (when (identical? s gunner) (bell 110 0.5) (bell 92 0.7 0.07))
        (strike q lent)))))

;; ---------- sparks, gifts, the burst ----------
(defn full? "Is there light enough for a burst?" [s] (>= (.-charge s) (:sparks (burst-law))))
(defn charge! "So many sparks more." [s n] (set! (.-charge s) (min (:sparks (burst-law)) (+ (.-charge s) n))))
(defn drip "A burst comes back by itself, only slowly." [dt]
  (let [n (* dt (:drip (burst-law)))] (each-gunner #(charge! % n))))
(defn take-spark "A spark is caught. It is for everybody who fights here, so nobody has to race a friend for it." [n]
  (on-spark n)
  (each-gunner #(charge! % n)))

(defn drop-ember [q kind n]
  (dotimes [i n]
    (let [a (+ (* i 2.4) (* (random) 1.4)) v (+ 26 (* 34 (random)))]
      (.push embers #js {:x (.-x q) :y (.-y q) :vx (* v (cos a)) :vy (* v (sin a)) :t age :kind kind})))
  (when (> (.-length embers) 60) (.splice embers 0 (- (.-length embers) 60))))

(defn drift-embers "They drift, and come to a spirit that is close. catch gets each one that is caught." [catch dt]
  (let [k (exp (* -0.9 dt))]
    (each-back [e embers i]
      (put! e vx (* k (.-vx e)), vy (* k (.-vy e)))
      (+! (.-x e) (* dt (.-vx e)))
      (+! (.-y e) (* dt (.-vy e)))
      (let [taken (volatile! false)]
        (each-gunner
         (fn [s]
           (let [d (apart-from s e)]
             (cond (< d 34) (vreset! taken true)
                   (< d (if (identical? s gunner) (* 150 grasp) 150)) (let [v (/ (* dt 420) d)] (+! (.-x e) (* v (- (.-x s) (.-x e)))) (+! (.-y e) (* v (- (.-y s) (.-y e)))))))))
        (cond @taken (do (.splice embers i 1) (catch (.-kind e)))
              (> (- age (.-t e)) (if (= (.-kind e) "spark") 9 15)) (.splice embers i 1))))))

(defn flash-at "Rings around a place near the planet p." [p q r color]
  (.push shots #js {:x (+ (.-x p) (.-x q)) :y (+ (.-y p) (.-y q)) :r r :max 0.8 :life 0.8 :col color :burst (> r 300)}))

(defn set-off "All that is near this spirit is struck at once, around the planet p. False if there is too little light." [p s foes strike]
  (when (and (full? s) (not (dazed? s)))
    (let [{:keys [reach darts]} (burst-law)]
      (put! s charge 0, bursts (bit-and (inc (.-bursts s)) 7))
      (each-back [q foes _] (when (and (not (.-far q)) (< (apart-from s q) reach)) (strike q (if (= (.-kind q) "comet") 0 (* lent darts)))))
      (flash-at p s reach "#9df6ff")
      (bell 196 1.1) (bell 392 1 0.05) (bell 784 0.9 0.1)
      true)))

(defn volley "One step of everybody who shoots here." [foes strike dt]
  (each-gunner (fn [s] (shoot s foes darts) (bruise s foes strike)))
  (fly-darts darts foes strike dt))
