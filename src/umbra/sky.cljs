;; SPDX-License-Identifier: MPL-2.0
(ns umbra.sky
  "Relics: what stays found, and the level that comes from them."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [$ T root read-json save-local rng on]]
            [umbra.lang :refer [min cos sin sqrt floor round pow imul attempt +!]]
            [umbra.rules :refer [law]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance title-of axis in-dark?]]
            [umbra.state :refer [me stage visible shots light queue link shards home others]]))

(defn base64 [bytes] (js/btoa (.join (js/Array.from bytes #(js/String.fromCharCode %)) "")))
(defn from-base64 [s] (js/Uint8Array.from (js/atob s) #(.charCodeAt % 0)))

;; ---------- linked devices with 4.17 and earlier ----------
;; There a familiar woke stars, 512 bytes of them in a square, and such a device compares
;; them in one number with the relics. So what it sends is handed back as it came, or the
;; two would send each other everything again and again. This game has no stars: it shows
;; none, counts none and writes none down. What an earlier version left here stays as it is.
(defonce old-stars (js/Map.))            ; square to its 512 bytes
(defn hold-stars "Bits only ever come on, so OR joins them in any order." [n bytes]
  (when (and (= (.-length bytes) 512) (.some bytes pos?))
    (let [here (.get old-stars n)]
      (.set old-stars n (if here (.map bytes (fn [b i] (bit-or b (aget here i)))) bytes)))))

(defn stir "The other linked devices should hear of this square." [n] (when link (.add queue n)))

;; ---------- relics ----------
(def tint ["#d5e3f5" "#79ffac" "#59dcff" "#db99ff" "#ffbc56"])
(def ^:private ranks ["Seeker" "Voyager" "Cartographer" "Navigator" "Starfarer"])
(def ^:private words ["Echo" "Seed" "Core" "Spectrum" "Key" "Eye" "Lens" "Shard"])
(def ^:private places ["Tides" "Light" "Dawn" "Mist" "Orbit" "Eternity" "Nova" "Night"])

(defonce archive (js/Set.))              ; squares whose relic was found
(defonce experience 0)
(defonce stored true)
(defonce artifact nil)                   ; the relic of this square

(defn graded [g] (let [all (:relic law)] (or (first (filter #(= g (:grade %)) all)) (first all))))
(defn level []
  (let [{:keys [most points]} (first (:levels law))]
    (min most (+ 1 (floor (sqrt (/ experience points)))))))

(defn relic "One hidden relic per square, the same for everyone." [n]
  (let [roll (rng (bit-xor 0x94af311 (imul n 0x267792bf)))
        u (roll)
        grade (or (:grade (first (filter #(< u (:below %)) (sort-by :below (:relic law))))) 0)
        word (words (floor (* (roll) 8)))
        place (places (floor (* (roll) 8)))
        a (* (roll) T)
        r (if (= n 1) 410 (+ 530 (* (roll) 900)))]
    #js {:x (round (* r (cos a))) :y (round (* r (sin a))) :grade grade :n n
         :name (str word " of " place " · " (if (< n 10) (str "0" n) n))}))

(defn remember [n]
  (if (or (not (int? n)) (< n 1) (> n 9999) (.has archive n))
    false
    (do (.add archive n)
        (+! experience (:points (graded (.-grade (relic n)))))
        true)))
(defn save-relics [] (save-local "relics" (js/JSON.stringify (js/Array.from archive))))
(defn restore-archive [] (attempt (doseq [n (read-json "relics")] (remember n))))
(restore-archive)
(on js/globalThis "storage" :relics #(when (= (.-key %) (str root "relics")) (restore-archive)))

(defn moons
  "The last eight relics found from the planet at home. An older planet has no list
  of its own, so it has the relics that no other planet of yours can show: the same
  moons on two planets would tell their owner's friends that they belong together."
  []
  (or (.-moons home)
      (let [theirs (js/Set. (.flatMap (js/Array.from (.values others)) #(or (.. % -p -moons) #js [])))]
        (.slice (.filter (js/Array.from archive) #(not (.has theirs %))) -8))))

(defn findable "The relic of this square is near and not yet found." []
  (and artifact (= (.-n artifact) stage) (not (in-dark? stage)) (not (.has archive stage)) (< (distance me artifact) 330)))

(defn show-archive []
  (let [text #(set! (.-textContent ($ %1)) %2)
        {:keys [most points]} (first (:levels law))
        n (level)
        start (* (dec n) (dec n) points)
        finish (* n n points)
        list ($ "collection")]
    (text "journeyInfo" (str (title-of stage) " · " (axis stage) "   /   " shards " light at home"))
    (text "rank" (str "Level " n " · " (ranks (min 4 (floor (/ n 2))))))
    (text "xp" (str experience (when (< n most) (str " / " finish)) " XP"))
    (set! (.. ($ "rankfill") -style -width)
          (str (if (= n most) 100 (/ (* 100 (- experience start)) (- finish start))) "%"))
    (text "count" (str "Relics · " (.-size archive) (when-not stored " · This flight only")))
    (.replaceChildren list)
    (when (zero? (.-size archive)) (text "collection" "Approach a hidden relic to collect it."))
    (doseq [i (take 40 (reverse (js/Array.from archive)))]
      (let [a (relic i) row (js/document.createElement "div") tag (js/document.createElement "span")]
        (set! (.. tag -style -color) (tint (.-grade a)))
        (set! (.-textContent tag) (:name (graded (.-grade a))))
        (set! (.-textContent row) (.-name a))
        (.append row tag)
        (.append list row)))
    (when (> (.-size archive) 40) (.append list "Showing your last 40 finds."))))

(defn salvage "Takes the relic when the spirit is on it." []
  (when-not (and artifact (= (.-n artifact) stage)) (set! artifact (relic stage)))
  (when-not (or (in-dark? stage) (.has archive stage) (> (distance me artifact) 48))
    (let [before (level)]
      (restore-archive)
      (when (remember stage)
        (stir stage)
        (when (.-moons home) (set! (.-moons home) (.slice (.concat (.-moons home) #js [stage]) -8)))
        (set! stored (save-relics))
        (let [g (.-grade artifact) {:keys [name points]} (graded g)]
          (set! light 0.28)
          (.push shots #js {:x (.-x artifact) :y (.-y artifact) :r 250 :max 1.24 :life 1.24 :col (tint g) :burst true})
          (dotimes [i 4] (bell (* 330 (pow 2 (/ i 3))) 1 (* 0.12 i)))
          (say-line (str (when (< before (level)) (str "Level " (level) " · ")) name " · +" points " XP") 4)
          (when (= visible "journey") (show-archive)))))))
