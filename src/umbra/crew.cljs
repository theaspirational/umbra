;; SPDX-License-Identifier: MPL-2.0
(ns umbra.crew
  "The familiars that live around the planet: how many there are, what each of
  them does, and how good that makes them. What a job is worth stands in
  rules/familiars.clp. How they look is in paint/crew.cljs, the spirit's own
  companion is in familiar.cljs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.lang :refer [min max floor each]]
            [umbra.rules :refer [remembered decide]]
            [umbra.state :refer [home]]))

(def jobs ["guard" "courier" "lamplighter" "gardener" "weaver"])

(def trades
  "Until 4.4 things grew on the planet. They stay where they are, and every level
  of theirs is a familiar with this job. Three of the fifteen things for each."
  {0 "guard" 23 "guard" 34 "guard"                          ; Peak, Cottage, World tree
   1 "courier" 3 "courier" 14 "courier"                     ; Waterfall, Mill, Rainbow
   4 "lamplighter" 24 "lamplighter" 44 "lamplighter"        ; Lighthouse, Crystals, Lanterns
   2 "gardener" 22 "gardener" 33 "gardener"                 ; Mushrooms, Blossom, Meadow
   11 "weaver" 12 "weaver" 13 "weaver"})                    ; Pond, Lotus, Forest

(defn- whole [v top] (let [n (floor (js/Number v))] (if (js/isNaN n) 0 (max 0 (min top n)))))

(defn crew-of
  "Who does what, from a save: never more familiars than have come. The first
  guard came with the planet, so there is always one more than steps were used."
  [crew grown used]
  (let [out #js {} left (volatile! (inc used))
        hire (fn [job n]
               (let [n (min n @left)]
                 (aset out job (+ (or (aget out job) 0) n))
                 (vreset! left (- @left n))))]
    (if (and crew (= "object" (goog/typeOf crew)))
      (doseq [job jobs] (hire job (whole (aget crew job) 1e4)))
      (do
        (doseq [job jobs] (hire job (if (= job "guard") 1 0)))
        (each [g grown] (when g (hire (trades (.-k g)) (.-l g))))))
    out))

(defn crew-size [job] (or (aget (.-crew home) job) 0))
(defn astray "Familiars that a lost wave scattered, see siege.cljs. They come back with the light." [] (or (.-strays home) 0))
(defn crew-total [] (- (inc (.-used home)) (astray)))
(defn idle-count "Familiars that wait for a job." []
  (max 0 (- (crew-total) (reduce + (map crew-size jobs)))))

(defn power-of "What a team of this size can do. The unit is in rules/familiars.clp." [job size]
  (remembered (str "team " job " " size)
              #(-> (decide [:team {:job job :size size}]) :skill first (:power 0))))
(defn escort-size "Guards that leave the orbit and fly along with the spirit." []
  (let [size (crew-size "guard")]
    (remembered (str "escort " size)
                #(-> (decide [:team {:job "guard" :size size}]) :escorts first (:size 0)))))
(defn skill [job] (power-of job (crew-size job)))
(defn skill-fact [job] [:skill {:job job :power (skill job)}])
