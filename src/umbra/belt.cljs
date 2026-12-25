;; SPDX-License-Identifier: MPL-2.0
(ns umbra.belt
  "What there is to gather. A square is generated from its number, so everyone
  finds the same rocks and creatures in it. Every square made so far is kept:
  the whole system is 233 short lists."
  (:refer-clojure :exclude [min max abs])
  (:require [umbra.base :refer [T clamp rng]]
            [umbra.lang :refer [min max abs cos sin hypot floor round pow imul +!]]
            [umbra.rules :refer [asteroid-law size-law decide]]
            [umbra.sound :refer [bell]]
            [umbra.space :refer [span gx gy zone inside in-dark? sun-of deep-at waygate place-of neighbours square-rule first-names lights]]
            [umbra.state :refer [me home stage age world-offset cargo rare harvested home-save drops sparks bounty]]))

(defonce belts (js/Map.))

(defn- hue "A colour of the same lightness at an angle of the wheel." [a]
  (apply str "#" (for [k [0 4 2]]
                   (let [t (mod (+ k (/ a 60)) 6)]
                     (.toString (round (- 196 (* 58 (clamp (min t (- 4 t)) -1 1)))) 16)))))

(defn habitat
  "A palette, a spatial rhythm and a set of body proportions per square."
  [n]
  (let [r (rng (imul 0x34721f9 (+ n world-offset 53)))
        h (+ ([27 173 338 111 265] (zone n)) (* (- (r) 0.5) 91))
        ink (hue (+ h 31 (* (r) 86)))
        variant (floor (* (r) 5))
        lobes (+ 3 (floor (* (r) 9)))
        a (* (r) T)
        shift (* (r) T)
        stretch (+ 0.65 (* (r) 0.9))
        density (+ 62 (floor (* (r) 112)))
        wind (+ (* (r) 0.85) 0.18)]
    #js {:col (if (first-names n) (lights (zone n)) (hue h)) :ink ink
         :variant variant :lobes lobes :a a :shift shift :stretch stretch :density density :wind wind}))

(defn- creature-place
  "The five formations creatures live in, before the square is turned."
  [h r i]
  (let [stretch (.-stretch h) lobes (.-lobes h) shift (.-shift h)
        a (* T (r))
        t (- (* (r) 2) 1)
        d (+ 180 (* 1760 (r)))]
    (case (.-variant h)
      0 (let [d (+ 290 (* 1420 (abs t)))
              a (+ (/ (* (js-mod i 3) T) 3) (* d 0.003 stretch) (* (r) 0.53))]
          #js [(* d (cos a)) (* d (sin a))])
      1 #js [(* t 2020)
             (+ (* 460 (sin (+ (* t lobes) shift))) (* (- (js-mod i 4) 1.5) 799) (* (r) 260))]
      2 (let [a (/ (* (js-mod i lobes) T) lobes)
              u (+ 1110 (* 480 (sin (+ (* a 3) shift))))
              x (+ (* (cos a) u) (* 730 (- (r) 0.5)))]
          #js [x (+ (* (sin a) u) (* 730 (- (r) 0.5)))])
      3 (let [d (+ (* (inc (js-mod i 3)) 535) (* 260 (sin (* lobes a))) (* (r) 205))]
          #js [(* (cos a) d) (* (sin a) d stretch)])
      (let [x (* 1850 t)]
        #js [x (+ (* 3800 (- (r) 0.5)) (* 240 (cos (* x 0.003))))]))))

(defn- grow-belt [n]
  (let [r (rng (imul (+ n 71) 2230291))
        portal (waygate n)
        lands (.concat (if (= n (.-n home)) #js [(place-of home)] #js []) (.map (neighbours n) #(place-of (.-p %))))
        h (habitat n)
        sun (sun-of n)
        list #js []
        wide (:most size-law)            ; a planet has room to grow, so what is around it stays the same
        clear? (fn [x y gap] (>= (hypot (- x (.-x portal)) (- y (.-y portal))) gap))
        add (fn [x y radius]
              (let [{:keys [hits from step]} asteroid-law
                    cap (max 1 (+ hits (floor (/ (- radius from) step))))
                    spin (- (r) 0.5)
                    angle (* (r) T)
                    ;; Nothing lives inside a planet or the sun.
                    gone (or (.some lands #(< (hypot (- x (.-x %)) (- y (.-y %))) (+ wide 112)))
                             (< (hypot (+ (* (- (gx n) (.-x sun)) span) x) (+ (* (- (gy n) (.-y sun)) span) y)) (+ (.-r sun) 500)))]
                (.push list #js {:n n :x x :y y :r radius :i (inc (.-length list)) :cap cap :hp (if gone 0 cap)
                                 :spin spin :angle angle :reset (if gone js/Infinity 0) :flash 0 :own false})))]
    (if (zero? (zone n))
      (do
        (add 157 -64 39) (add -174 99 48) (add 71 254 32) (add -110 -252 54)
        (dotimes [i 144]
          (let [x (+ -2100 (* (+ (js-mod i 12) 0.22 (* (r) 0.56)) 350))
                y (+ -2100 (* (+ (floor (/ i 12)) 0.22 (* (r) 0.56)) 350))]
            (when (and (>= (hypot x y) 316) (clear? x y 145))
              (add x y (+ 25 (* (r) 37)))))))
      (do
        (dotimes [i (.-density h)]
          (let [p (creature-place h r i)
                x (aget p 0) y (aget p 1) a (.-a h)
                u (- (* x (cos a)) (* y (sin a)))
                v (+ (* x (sin a)) (* y (cos a)))]
            (when (and (<= (abs u) 2010) (<= (abs v) 2010) (clear? u v 130))
              (add u v (+ 23 (* (pow (r) 2) 67))))))
        ;; A few pioneers also live in the quiet pockets of each formation.
        (dotimes [_ 23]
          (let [x (- (* (r) 3900) 1950) y (- (* (r) 3900) 1950)]
            (when (> (hypot (- x (.-x portal)) (- y (.-y portal))) 140)
              (add x y (+ 27 (* 36 (r)))))))))
    (when (= n (.-n home))               ; the first light is always close by
      (dotimes [i 4]
        (let [a (+ n (* i 1.7)) d (+ wide 312 (* i 85)) land (aget lands 0)
              ;; A planet near the edge of its square has them on the inner side.
              near (fn [v step] (if (> (abs (+ v step)) 2050) (- v step) (+ v step)))]
          (add (near (.-x land) (* d (cos a))) (near (.-y land) (* d (sin a))) 36)
          (set! (.-own (aget list (dec (.-length list)))) true))))
    ;; The rim is thin and slow to refill, the heart is crowded.
    (let [keep (:share (square-rule n))
          kept (.filter list (fn [q] (let [stays (< (r) keep)] (and (or stays (.-own q)) (inside n)))))]
      (set! (.-h kept) h)
      kept)))

(defonce ^:private nothing (let [b #js []] (set! (.-h b) (habitat 1)) b))
(defn belt "The rocks or creatures of a square, an array with its habitat as h." [n]
  (or (.get belts n)
      (if (in-dark? n)
        nothing
        (let [b (grow-belt n)] (.set belts n b) b))))
(defn regrow
  "The gardeners changed, so more or less of the same square is in bloom. What
  was gathered stays gathered, also where it is out of bloom for a while."
  [n]
  (when-let [old (.get belts n)]
    (let [b (grow-belt n) was (js/Object.assign #js {} (.-was old))]
      (doseq [p old] (aset was (.-i p) p))
      (let [now (.map b #(or (aget was (.-i %)) %))]
        (set! (.-h now) (.-h b))
        (set! (.-was now) was)
        (.set belts n now)))))
(defonce ^:private gardens (js/Map.))    ; the home squares of planets you left, as they were
(defn change-belts
  "Another planet is home. Its square is richer than others, the one you leave is
  not any more. What was gathered around either of them stays gathered."
  [from to]
  (.set gardens (.-id from) #js [(.-n from) (.get belts (.-n from))])
  (doseq [p [from to]] (.delete belts (.-n p)))
  (let [[n b] (or (.get gardens (.-id to)) #js [])]
    (when (and b (= n (.-n to))) (.set belts n b))))

;; ---------- gathering ----------
(defn times-of "How many times the usual light a rock or creature holds: more in a rich place, see gatherers.cljs." [p]
  (if (and bounty (>= age (.-ripe bounty)) (.includes (.-list bounty) (or (.-of p) p))) (.-times bounty) 1))
(defn left-by "What stays when something is finished: {:pieces … :energy …}." [kind hits p]
  (or (first (:leaves (decide [:finished {:kind kind :hits hits :depth (deep-at (.-x p) (.-y p)) :of (.-k (sun-of stage)) :rich (times-of p)}]))) {:pieces 0 :energy 0}))

(defn load-up "What is caught joins the tail." [kind pieces]
  (when-let [got (first (:loads (decide [:caught {:kind kind :pieces pieces}])))]
    (+! cargo (round (:light got)))
    (+! rare (round (:sunlight got)))
    (let [k (.-k (sun-of stage))]
      (when (and (pos? k) (not (in-dark? stage))) (set! (.-from home) (bit-or (.-from home) (bit-shift-left 1 k)))))
    (set! harvested age)
    (when (zero? home-save) (set! home-save (+ age 2)))))

(defn cheer "A little energy for the spirit." [energy]
  (set! (.-energy me) (min 1 (+ (.-energy me) energy))))

(defn handfuls "How much light each piece holds: 0 stands for one. More than ten pieces go together." [pieces]
  (if (<= pieces 10)
    (repeat pieces 0)
    (map #(+ (floor (/ pieces 10)) (if (< % (js-mod pieces 10)) 1 0)) (range 10))))

(defn chip "One hit on an asteroid. The last one breaks it." [p]
  (set! (.-hp p) (dec (.-hp p)))
  (set! (.-flash p) (+ age 0.115))
  (when (zero? (.-hp p))
    (set! (.-reset p) (+ age (:back (square-rule (.-n p)))))
    (let [{:keys [pieces energy]} (left-by "asteroid" (.-cap p) p)
          r (rng (+ (* (.-n p) 991) (.-i p)))]
      (cheer energy)
      (dotimes [i 13]
        (let [a (* i 2.4) s (+ 57 (* 190 (r)))]
          (.push sparks #js {:n (.-n p) :x (.-x p) :y (.-y p) :vx (* s (cos a)) :vy (* s (sin a)) :start age :f i})))
      (doseq [[i v] (map-indexed vector (handfuls pieces))]
        (let [a (/ (* T (+ i (* (r) 0.5))) (.-cap p)) s (+ 56 (* (r) 118))]
          (.push drops #js {:n (.-n p) :x (.-x p) :y (.-y p) :vx (* (cos a) s) :vy (* (sin a) s) :start age :v v}))))
    (bell 246 1)
    (bell 494 0.9 0.1)
    (when (> (.-length sparks) 144) (.splice sparks 0 (- (.-length sparks) 144)))))
