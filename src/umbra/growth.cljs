;; SPDX-License-Identifier: MPL-2.0
(ns umbra.growth
  "Experience, the level it makes, and the skills learned with it. All of it is
  the player's, not a planet's, like relics, and others never hear of it.

  It has to come out the same on linked devices that flew apart, in any order and
  as often as they tell each other. So nothing in here is ever added up between
  two copies: every device counts the experience it earned itself, and of two
  counts of one device the higher one is right. Of each skill the higher rank
  stays, until the player takes all points back, which starts a new page that
  counts more than any older one. What is on the bar goes by the latest change.
  If two devices spent the same point, the skill further down the tree rests until
  the next level brings a point for it. So nothing is lost and nothing doubled.

  The tree is in rules/skills.clp, and so is who may learn what. What a skill does
  is in arts.cljs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [marks random-bytes arr few check-sum encode-text read-json read-local save-local root on]]
            [umbra.lang :refer [min max floor sqrt attempt sets! put! +!]]
            [umbra.rules :refer [law remembered decide]]
            [umbra.sound :refer [chord say-line]]
            [umbra.state :refer [age gone home-save]]))

(def maker "This device, in every count that devices keep of each other."
  (let [s (read-local "maker")]
    (if (and s (.test (js/RegExp. "^[a-z0-9]{8}$") s))
      s
      (let [s (.join (.map (arr (random-bytes 8)) #(.charAt marks (bit-and % 31))) "")] (save-local "maker" s) s))))
(def SLOTS "Places on the bar." 4)

;; x experience from enemies by device, e the page, r ranks by the number of a skill,
;; b the skills on the bar, t when it was last changed.
(defonce diary #js {:x #js {} :e 0 :r #js {} :b #js [0 0 0 0] :t 0})
(defonce relic-points 0)                 ; experience from relics, see sky.cljs
(defonce ^:private dirty false)
(defonce ^:private part 0)               ; experience that is less than one point yet
(defonce risen-at -99)                   ; when the last level came
(defonce changed (fn []))                ; something here is new, see arts.cljs and hud.cljs

;; ---------- experience and level ----------
(defn experience [] (+ relic-points (.reduce (js/Object.values (.-x diary)) (fn [a b] (+ a b)) 0)))
(defn- levels-law [] (first (:levels law)))
(defn level-at [points] (let [{:keys [most] each :points} (levels-law)] (min most (inc (floor (sqrt (/ points each)))))))
(defn level [] (level-at (experience)))
(defn stretch "Where this level began and where the next one begins." []
  (let [n (level) each (:points (levels-law))] [(* (dec n) (dec n) each) (* n n each)]))
(defn progress-up "How much of the way to the next level is done, from 0 to 1." []
  (let [[from to] (stretch)] (if (= (level) (:most (levels-law))) 1 (/ (- (experience) from) (- to from)))))

;; ---------- the tree ----------
(defn branches "The columns, from left to right." [] (remembered "branches" #(sort-by :place (:branch law))))
(defn talents "All skills, from the top of the tree down." []
  (remembered "talents" #(sort-by (juxt :tier :number) (:talent law))))
(defn talent [name] (some #(when (= name (:name %)) %) (talents)))
(defn talent-no [n] (some #(when (= n (:number %)) %) (talents)))
(defn worth "What a skill is good for with this rank." [name what rank]
  (let [{:keys [more] from :first} (remembered (str "worth " name " " what) (fn [] (some #(when (and (= name (:of %)) (= what (:what %))) %) (:yields law))))]
    (+ from (* more (dec rank)))))

(defn- points-in "What these ranks cost, all of them or those of some skills." [have list] (reduce + (map #(* (:price %) (have (:name %) 0)) list)))
(defn- ask-tree "What the rules say with these ranks and so many points: {:opens #{names}, :barred {name [reasons]}}." [have points]
  (let [{:keys [opens barred]}
        (apply decide [:learning {:points points :level (level)}] [:known {:name "none" :rank 1 :above 0}]
               (for [{:keys [name branch tier]} (talents)]
                 [:known {:name name :rank (have name 0) :above (points-in have (filter #(and (= branch (:branch %)) (< (:tier %) tier)) (talents)))}]))]
    {:opens (set (map :name opens)) :barred (group-by :name barred)}))

(defonce ^:private ranks nil)            ; {name rank} in force, nil if it has to be worked out
(defonce ^:private ways nil)             ; and what may be learned next
(defonce ^:private worked-for [])        ; the level and the rules they are for
(defn- forget-ranks! [] (sets! ranks nil, ways nil))
(defn- all-points [] (let [{:keys [start each]} (first (:school law))] (+ start (* each (dec (level))))))
(defn- in-force
  "The ranks that count: what was learned, one rank after the other from the top of
  the tree down, wherever the rules open the way and as far as the points go. There
  can be more learned than points only after two devices spent the same one."
  []
  (when-not (and ranks (identical? law (nth worked-for 1)))
    (set! worked-for [(level) law])
    (set! ways nil)
    (set! ranks
          (loop [have {} free (all-points)]
            (let [open (:opens (ask-tree have 1e6))
                  next (filter #(and (open (:name %)) (< (have (:name %) 0) (or (aget (.-r diary) (:number %)) 0))) (talents))
                  ;; One rank each, and then the rules are asked again.
                  [now left] (reduce (fn [[have free] t]
                                       (if (<= (:price t) free) [(update have (:name t) (fnil inc 0)) (- free (:price t))] (reduced [have -1])))
                                     [have free] next)]
              (if (or (empty? next) (neg? left)) now (recur now left))))))
  ranks)
(defn rank "How far this skill is learned, 0 if it is not." [name] ((in-force) name 0))
(defn points-left [] (max 0 (- (all-points) (points-in (in-force) (talents)))))
(defn bonus "The share a skill adds that works by itself, 0 without it." ([name] (bonus name "share")) ([name what] (let [n (rank name)] (if (pos? n) (worth name what n) 0))))
(defn why-not "What stands in the way of the next rank, as [why need], or nil." [name]
  (in-force)
  (let [{:keys [opens barred]} (or ways (set! ways (ask-tree ranks (points-left)))) all (barred name)]
    (when-not (opens name)
      (or (some (fn [why] (some #(when (= why (:why %)) [why (:need %)]) all)) ["full" "after" "above" "points"]) ["else" 0]))))

;; ---------- saving, and joining two copies ----------
(defn- whole [v most] (let [n (floor (js/Number v))] (if (js/isNaN n) 0 (max 0 (min most n)))))
(defn- entries "The fields of whatever was sent whose names look right." [o pattern]
  (.slice (.filter (js/Object.entries (if (and o (= "object" (goog/typeOf o))) o #js {})) #(.test pattern (aget % 0))) 0 64))
(defn- top-up! "Of every count the higher one." [mine theirs pattern most]
  (doseq [[k v] (entries theirs pattern)]
    (let [n (whole v most)] (when (> n (or (aget mine k) 0)) (aset mine k n)))))
(defn share-growth "What a file or another device gets, the same text wherever the same is known."
  ([] (share-growth diary))
  ([o]
   (let [sorted (fn [o] (js/Object.fromEntries (.sort (js/Object.entries (or o #js {})) #(if (< (aget %1 0) (aget %2 0)) -1 1))))]
     #js {:x (sorted (.-x o)) :e (.-e o) :r (sorted (.-r o)) :b (.-b o) :t (.-t o)})))
(defn growth-mark [] (check-sum (encode-text (js/JSON.stringify (share-growth)))))
(defn- join! [o]
  (when (and o (= "object" (goog/typeOf o)))
    (let [e (whole (.-e o) 1e6) t (whole (.-t o) 1e14) b (.map (few (.-b o) SLOTS) #(whole % 999))]
      (top-up! (.-x diary) (.-x o) (js/RegExp. "^[a-z0-9]{8}$") 1e9)
      (when (> e (.-e diary)) (put! diary e e, r #js {}))
      (when (= e (.-e diary)) (top-up! (.-r diary) (.-r o) (js/RegExp. "^[1-9]\\d{0,2}$") 99))
      (when (and (= (.-length b) SLOTS) (or (> t (.-t diary)) (and (= t (.-t diary)) (> (.join b) (.join (.-b diary))))))
        (put! diary b b, t t)))
    (forget-ranks!)))

(defn save-growth "Another window may have written since, so its part comes in first." []
  (when-not gone
    (set! dirty false)
    (attempt (join! (read-json "growth")))
    (save-local "growth" (js/JSON.stringify (share-growth)))))
(defn keep-growth "Called with every save of the planet." [] (when dirty (save-growth)))
(defn adopt-growth "From a linked device or a file. Says whether it brought news." [o]
  (let [was (growth-mark) before (level)]
    (join! o)
    (when (not= was (growth-mark))
      (save-growth)
      (changed)
      (when (> (level) before) (set! risen-at age))
      true)))
(attempt (join! (read-json "growth")))
(on js/globalThis "storage" :growth #(when (= (.-key %) (str root "growth")) (attempt (join! (read-json "growth")))))

;; ---------- it grows ----------
(defn level-up! "Says so, if the level is higher than it was before." [before]
  (when (not= (level) (first worked-for)) (forget-ranks!))
  (when (> (level) before)
    (let [n (points-left)]
      (set! risen-at age)
      (say-line (str "Level " (level) (when (pos? n) (str " · " (if (= n 1) "a point" (str n " points")) " for a new skill"))) 5)
      (chord 392 #js [0 4 7 12 16 19] 1.6 0.09)
      (changed))))
(defn found! "A relic is worth so much." [points] (+! relic-points points) (forget-ranks!))
(defn earn "An enemy is beaten: what it was, how many hits it took, and by whom." [kind hits by]
  (when-let [[t] (:taught (decide [:fallen {:kind kind :hits hits :by by}]))]
    (+! part (:points t))
    (let [n (floor part) before (level)]
      (when (pos? n)
        (set! part (- part n))
        (aset (.-x diary) maker (+ n (or (aget (.-x diary) maker) 0)))
        (set! dirty true)
        (when (zero? home-save) (set! home-save (+ age 2)))
        (level-up! before)))))

;; ---------- the player decides ----------
(defn- settle! [] (forget-ranks!) (save-growth) (changed))
(defn- touch-bar! [b] (put! diary b b, t (max (js/Date.now) (inc (.-t diary)))))
(defn on-bar "The skills on the bar, each as [skill rank], or nil for a free place." []
  (.map (.-b diary) (fn [n] (when-let [t (when (pos? n) (talent-no n))] (let [r (rank (:name t))] (when (pos? r) [t r]))))))
(defn put-on-bar! "Into this place. Where it was before, it makes room for what was here." [name slot]
  (let [n (:number (talent name)) b (.slice (.-b diary)) was (.indexOf b n)]
    (when (>= was 0) (aset b was (aget b slot)))
    (aset b slot n)
    (touch-bar! b)
    (settle!)))
(defn learn-skill! "One point. A new skill that has to be used goes to a free place on the bar." [name]
  (let [t (talent name)]
    (when (nil? (why-not name))
      (let [n (inc (rank name)) free (.findIndex (on-bar) nil?)]
        (aset (.-r diary) (:number t) n)
        (when (and (= n 1) (pos? (:wait t)) (>= free 0) (not (.includes (.-b diary) (:number t))))
          (let [b (.slice (.-b diary))] (aset b free (:number t)) (touch-bar! b)))
        (settle!)
        true))))
(defn may-forget "What the rules say to taking all points back: {:price light} or {:why …}." [docked wave light]
  (let [{[back] :points-back [stay] :points-stay} (decide [:regret {:docked (if docked 1 0) :wave (if wave 1 0) :light light}])] (or back stay {:why "else"})))
(defn forget-skills! "All points come back." []
  (put! diary e (inc (.-e diary)), r #js {})
  (touch-bar! #js [0 0 0 0])
  (settle!))
