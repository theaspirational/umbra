;; SPDX-License-Identifier: MPL-2.0
(ns umbra.sky
  "Stars and relics: what stays found. A square has 4,096 stars in 512 bytes,
  and bit i belongs to star i forever. Stars only ever light up, so two skies
  merge with OR in any order."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [$ T encode-text root read-local read-json save-local check-sum rng on]]
            [umbra.lang :refer [min cos sin sqrt floor round pow imul attempt +!]]
            [umbra.rules :refer [law]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [distance title-of axis in-dark?]]
            [umbra.state :refer [me stage visible shots light queue link shards home others]]))

(defonce skies (js/Map.))                ; square to its 512 bytes
(defonce lit-count (js/Map.))
(defonce total-stars 0)
(defonce memory-db nil)
(defonce storage-kind "Opening…")
(def mem-key (str "umbra/m1/" js/WORLD "/"))

(defn lit? [sky i]
  (and sky (not (zero? (bit-and (aget sky (bit-shift-right i 3)) (bit-shift-left 1 (bit-and i 7)))))))

(defn- unite "Adds the stars of b to a and says how many are new." [a b]
  (loop [i 0 n 0]
    (if (= i 512)
      n
      (let [new (bit-and-not (aget b i) (aget a i))]
        (aset a i (bit-or (aget a i) new))
        (recur (inc i) (loop [left new n n]
                         (if (zero? left) n (recur (bit-and left (dec left)) (inc n)))))))))

(defn memory-note []
  (set! (.-disabled ($ "pack")) (= storage-kind "Opening…"))
  (set! (.-textContent ($ "memoryCount")) (str "✦ " (.toLocaleString total-stars "en") " stars · " (.-size skies) (if (= 1 (.-size skies)) " square" " squares")))
  (set! (.-textContent ($ "memoryMode")) storage-kind))

(declare persist-sky)
(defn absorb "Lights the stars of a square. Gives the number of new ones."
  ([n bytes] (absorb n bytes true))
  ([n bytes write]
   (if-not (and (int? n) (<= 1 n 9999) bytes (= (.-length bytes) 512))
     0
     (let [sky (or (.get skies n) (js/Uint8Array. 512))
           added (unite sky bytes)]
       (when (pos? added)
         (+! total-stars added)
         (.set skies n sky)
         (.set lit-count n (+ (or (.get lit-count n) 0) added))
         (when write (persist-sky n))
         (when (= visible "journey") (memory-note)))
       added))))

(defn base64 [bytes] (js/btoa (.join (js/Array.from bytes #(js/String.fromCharCode %)) "")))
(defn from-base64 [s] (js/Uint8Array.from (js/atob s) #(.charCodeAt % 0)))

(defn- fallback-sky [n]
  (when-not (save-local (str "m1/" n) (base64 (.get skies n)))
    (set! storage-kind "Save failed · Save a copy now")))

(defn persist-sky
  "Read, unite and write in one transaction, so edits from another tab stay."
  [n]
  (if-not memory-db
    (fallback-sky n)
    (try
      (let [tx (.transaction memory-db "skies" "readwrite")
            store (.objectStore tx "skies")
            r (.get store n)]
        (set! (.-onsuccess r) (fn [] (absorb n (.-result r) false) (.put store (.get skies n) n)))
        (set! (.-onabort tx) (fn [] (set! storage-kind "Backup storage") (fallback-sky n) (memory-note))))
      (catch :default _ (set! storage-kind "Backup storage") (fallback-sky n)))))

(defn- read-backup [key value]
  (let [prefix (str root "m1/")]
    (when (and key (.startsWith key prefix) value (= (.-length value) 684))
      (attempt (absorb (js/Number (subs key (count prefix))) (from-base64 value) false)))))
(on js/globalThis "storage" :sky #(read-backup (.-key %) (.-newValue %)))

(defn open-memory []
  (attempt (dotimes [i (.-length js/localStorage)]
             (let [k (.key js/localStorage i)]
               (when (and k (.startsWith k (str root "m1/"))) (read-backup k (.getItem js/localStorage k))))))
  (let [fallback (fn []
                   (when-not (.startsWith storage-kind "Save failed") (set! storage-kind "Browser storage"))
                   (memory-note))]
    (try
      (let [req (.open js/indexedDB mem-key 1)]
        (set! (.-onupgradeneeded req) #(.createObjectStore (.-result req) "skies"))
        (set! (.-onerror req) fallback)
        (set! (.-onsuccess req)
              (fn []
                (set! memory-db (.-result req))
                (set! (.-onversionchange memory-db) (fn [] (.close memory-db) (set! memory-db nil) (fallback)))
                (let [loaded (-> memory-db (.transaction "skies") (.objectStore "skies") .openCursor)]
                  (set! (.-onerror loaded) fallback)
                  (set! (.-onsuccess loaded)
                        (fn []
                          (if-let [cursor (.-result loaded)]
                            (do (absorb (.-key cursor) (.-value cursor) false) (.continue cursor))
                            (do (set! storage-kind "IndexedDB") (memory-note))))))
                (doseq [n (js/Array.from (.keys skies))] (persist-sky n)))))
      (catch :default _ (fallback)))))

;; Sky files of 4.1 and earlier: magic, sorted squares (number, 512 bytes), checksum.
(def magic (js/Array.from (encode-text (str mem-key "\n"))))
(defn sky-file? [a] (.every magic (fn [x i] (= x (aget a i)))))
(defn merge-snapshot [a]
  (let [v (js/DataView. (.-buffer a) (.-byteOffset a) (.-length a))
        start (count magic)
        end (- (.-length a) 4)
        bad #(throw (js/Error.))]
    (when (or (< end start) (> end (+ start (* 514 9999))) (pos? (js-mod (- end start) 514))
              (not (sky-file? a)) (not= (check-sum (.subarray a 0 end)) (.getUint32 v end)))
      (bad))
    (let [places (range start end 514) squares (mapv #(.getUint16 v %) places)]
      (when-not (and (every? #(<= 1 % 9999) squares) (or (empty? squares) (apply < squares))) (bad))
      (reduce + (map (fn [n p] (absorb n (.subarray a (+ p 2) (+ p 514)))) squares places)))))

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

(defonce uncovered (fn [_n p] p))        ; a planet may stand on a relic, see gravity.cljs
(defn salvage "Takes the relic when the spirit is on it." []
  (when-not (and artifact (= (.-n artifact) stage)) (set! artifact (uncovered stage (relic stage))))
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
