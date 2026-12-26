;; SPDX-License-Identifier: MPL-2.0
(ns umbra.estate
  "Your planets. You fly from one of them, the one at home, and the others wait.

  Light, armour, familiars, name, keys, acquaintances and promises belong to a
  planet, and none of it moves to another one. So nothing can be counted twice, whatever is saved,
  copied or linked. Stars, relics and the level they make are yours.

  Others must not see that two planets are yours. So you leave one under its
  callsign and turn up at the other one under a new one, after a silence of its
  own length. Only you can show both to the same friend."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ arr check-sum encode-text read-json save-local some-text? tidy]]
            [umbra.belt :refer [belts change-belts]]
            [umbra.chain :as chain
             :refer [tally blank-tally keep-tally holds? overrule both planet-now progress untouched? tell]]
            [umbra.copy :refer [pack-one shelve]]
            [umbra.friends :refer [slip-away take-number]]
            [umbra.home :refer [new-planet planet-of save-home save-shards tame wake enter-home unmoor] :as nest]
            [umbra.keys :refer [adopt-keys keys-of link-keys own-keys]]
            [umbra.lang :refer [min max ceil sets! put! attempt]]
            [umbra.ledger :refer [in-book book-mark book-lists]]
            [umbra.met :refer [file-rows join-rows know-only guest-mark met-mark rows-now]]
            [umbra.panels :refer [opened panel text! hide!]]
            [umbra.passport :refer [start-over]]
            [umbra.radio :refer [reconnect]]
            [umbra.sky :refer [moons]]
            [umbra.sound :refer [bell say-line]]
            [umbra.space :refer [title-of at-home]]
            [umbra.state :refer [home others age shards cargo rare vital warm hot-at woke-at shots light visible link gone resting?
                                 runner courier-load bolts along shade wave invaders veil darts embers]]))

(def MOST "Planets you can make. More than that may come from files and other devices." 12)

;; ---------- a planet that waits ----------
;; p the planet with its light, f the planets it knows, v u w its counts (see chain.cljs).
(defn counters "Another device's counts, whatever it sent." [v]
  (let [out #js {}]
    (doseq [[k n] (take 16 (js/Object.entries (or v #js {})))]
      (when (.test (js/RegExp. "^[a-z0-9]{8}$") k) (aset out k (tame n 1e12))))
    out))
(defn counts-of "The counts in a note or a file." [o]
  (let [u #js {}]
    (doseq [[k pair] (take 16 (js/Object.entries (or (.-u o) #js {})))]
      (when (and (.test (js/RegExp. "^[a-z0-9]{8}$") k) (array? pair)) (aset u k #js [(tame (aget pair 0) 1e12) (tame (aget pair 1) 1e12)])))
    #js {:v (counters (.-v o)) :u u :w (tame (.-w o) 1e14)}))
(defn- record [p counts rows] #js {:p p :v (.-v counts) :u (.-u counts) :w (.-w counts) :f (join-rows rows #js [])})
(defn read-record "From this browser, a file or a linked device. Nil if it is no planet." [o]
  (attempt (record (planet-of (.-p o)) (counts-of o) (.-f o))))
(defn- progress-of [p] (progress p (.-shards p)))

(defn save-estate
  "With an id, a move to that planet is under way: until it is over, both the planet
  that is left and the one that is reached are in the list."
  ([] (save-estate ""))
  ([to] (or gone (save-local "estate" (js/JSON.stringify #js {:to to :list (arr (.values others))})))))
(defn save-all [] (save-home) (save-shards) (save-estate))
(defn- put-aside "An older copy that is not part of a newer one goes to the shelf." [r]
  (shelve (pack-one (.-p r) {:k (keys-of (.. r -p -id))})))

(defn keep-record
  "A copy of a planet that waits, from another device or a file. Of two copies that
  flew apart the later one stays. True if it brought news."
  ([r] (keep-record r false))
  ([r from-file]
   (let [id (.. r -p -id) old (.get others id)]
     (if (nil? old)
       (do (.set others id r) true)
       (let [rows (join-rows (.-f old) (.-f r))
             newer (or (> (.-w r) (.-w old)) (and (= (.-w r) (.-w old)) (> (progress-of (.-p r)) (progress-of (.-p old)))))
             [winner loser counts]
             (cond (= (progress-of (.-p r)) (progress-of (.-p old))) [old nil (both old r)]
                   (and (holds? old r) (not (holds? r old))) [old nil old]
                   (and (holds? r old) (not (holds? old r))) [r nil r]
                   newer [r old (overrule r old)]
                   :else [old (when from-file r) (overrule old r)])]
         (when (or (nil? loser) (put-aside loser))
           (.set others id (record (.-p winner) counts rows))
           true))))))

(defn- mark-of [r]
  (let [id (.. r -p -id) k (link-keys id)]
    (check-sum (encode-text (js/JSON.stringify
                             #js [id (progress-of (.-p r)) (.sort (.map (js/Object.entries (.-v r)) #(.join % ":"))) (met-mark (.-f r))
                                  (in-book id book-mark)
                                  (when k #js [(.-g k) (.-v k) (.-t k) (.-o k)])])))))
(defn- estate-number [] (reduce (fn [h r] (bit-xor h (mark-of r))) 0 (arr (.values others))))
(set! chain/estate-mark #(estate-number))
;; Who may visit whom. Editions before 4.10 know nothing of it, so this is a number of its own.
(set! chain/guests-mark
      (fn []
        (reduce (fn [h r]
                  (let [id (.. r -p -id) k (link-keys id)]
                    (bit-xor h (guest-mark (.-f r)) (if (and k (or (not= (.-w k) "") (pos? (.-p k)))) (check-sum (encode-text (str id (.-w k) (.-l k) (.-p k)))) 0))))
                (guest-mark)
                (arr (.values others)))))

;; ---------- after a start ----------
(defn- open-estate []
  (let [o (attempt (read-json "estate")) t (attempt (read-json "tally"))]
    (.clear others)
    (doseq [r (if (and o (array? (.-list o))) (.slice (.-list o) 0 64) #js [])]
      (when-let [r (read-record r)] (.set others (.. r -p -id) r)))
    (let [id (.-id home) r (.get others id)]
      (when (and t (= (.-id t) id))
        (set! tally (js/Object.assign (blank-tally id) (counts-of t) #js {:m (.-m t)})))
      (when r
        (.delete others id)
        (cond
          ;; The page closed in the middle of a move. Whichever planet is home now, its part of the list is right.
          (and (some-text? (.-to o)) (= (progress-of (.-p r)) (progress)))
          (do (know-only (.-f r))
              (keep-tally (js/Object.assign (blank-tally id) (counts-of r) #js {:m (progress-of (.-p r))})))
          ;; An older version, which knows one planet only, brought a copy of this one home.
          (not= (progress-of (.-p r)) (progress)) (do (put-aside r) (file-rows (.-f r)))))
      ;; Whatever an older version changed counts too, but not as the latest flight.
      (let [m (progress)]
        (when (and (= (.-id tally) id) (not= (.-m tally) m))
          (let [w (.-w tally)] (chain/count-change) (set! (.-w tally) w) (keep-tally tally))))
      (when r (save-estate)))))
(set! nest/settled #(open-estate))

;; ---------- another planet comes home ----------
(defonce unheard #js [])                 ; notes for a device that flies an older copy of a planet than ours
(defn become
  "This planet is home now, and the present one waits. y are the counts that came
  along, k its keys, rows the planets it knows. chosen means a person wants exactly
  this copy. echo means that the load here is only what another device told of its
  own, so the planet that is left keeps none of it. False if there is no room to keep both. Then nothing has changed. The
  caller ends with save-all."
  [planet {:keys [k y rows chosen echo]}]
  (let [id (.-id planet) from #js {:id (.-id home) :n (.-n home)} same (= id (.-id from))
        leaves (not (or same (untouched?)))
        waiting (.get others id)
        ;; Another device left from an older copy than the one that waits here. Ours goes on, and it hears of it.
        ours (boolean (and waiting y (not chosen) (holds? waiting y) (not (holds? y waiting))))
        planet (if ours (js/Object.assign #js {} (.-p waiting)) planet)
        y (if ours waiting y)
        before (cond same tally waiting waiting :else nil)
        news (cond chosen "" y (progress-of planet) same (.-m tally) waiting (progress-of (.-p waiting)) :else nil)
        rest (or y (when-not chosen before) (blank-tally id))]
    (when leaves
      (let [p (planet-of (planet-now))]  ; a courier on its way arrives
        (when echo (put! p at 0, from 0))
        (.set others (.-id from) (record p tally (rows-now)))))
    (if-not (and (or same (save-estate id))
                 (or (nil? waiting) (= (progress-of (.-p waiting)) (progress-of planet)) (and y (holds? y waiting)) (put-aside waiting)))
      (do (when leaves (.delete others (.-id from)))
          (save-estate)
          false)
      (do
        ;; Old light must never meet the new planet, not even if the page closes now.
        (when-not same (save-local "shards" "0"))
        (adopt-keys id k chosen)
        (.delete others id)
        (when ours
          (.push unheard #js {:o #js {:p (.-p waiting) :v (.-v waiting) :u (.-u waiting) :w (.-w waiting)}}))
        (keep-tally (js/Object.assign (blank-tally id)
                                      (if (and before (not (holds? rest before))) (overrule rest before) (counts-of rest))
                                      #js {:m news}))
        (when-not same
          (take-number)
          (when leaves
            (slip-away)
            (when-not link (reconnect 2500)))
          (start-over)
          (know-only (join-rows (or rows #js []) (if waiting (.-f waiting) #js [])))
          (change-belts from planet))
        (when same (if (= (.-n from) (.-n planet)) (.delete belts (.-n planet)) (.clear belts))) ; its gardeners may be others
        (sets! cargo 0, rare 0, warm 0, hot-at 0, vital 1, woke-at age, shots #js [], shards (.-shards planet)
               runner nil, courier-load 0, bolts #js [], along 0, shade 0, wave nil, invaders #js [], veil 0, darts #js [], embers #js [])
        (js-delete planet "shards")
        (js/Object.assign home planet)
        (own-keys)
        (wake)
        true))))

(defn- shut? "From the list of your planets you go with empty hands, through a gate with whatever you carry." [gate]
  (cond
    (resting?) (do (say-line "Fly here first" 2.4) true)
    (.-siege home) (do (say-line "Not before the wave you called is over" 3) (bell 165 0.4) true)
    (and (pos? cargo) (not gate)) (do (say-line "Bring your light home first, or take a gate" 3) (bell 165 0.4) true)))

(defn travel-to
  "To another planet of yours, at once. Through a gate the load comes along. It
  belongs to the spirit and not to a planet: until the new planet is written down,
  in one piece with the load, the old one has it, and afterwards the old one has none."
  ([id] (travel-to id false))
  ([id gate]
   (when-let [r (.get others id)]
     (when-not (shut? gate)
       (save-home)
       (let [load cargo gold rare from (or (.-from home) 0)]
         (set! (.-at home) 0)
         (when (pos? load) (set! (.-from home) 0))
         (if-not (become (js/Object.assign #js {} (.-p r)) {:y r :rows (.-f r)})
           (do (set! (.-from home) from)
               (say-line "This browser has no room for that" 3)
               false)
           (do
             (when (pos? load)
               (sets! cargo (+ cargo load), rare (+ rare gold)) ; a copy from elsewhere may have stopped with a load of its own
               (set! (.-from home) (bit-or (or (.-from home) 0) from))
               (enter-home)
               (unmoor))
             (set! chain/settling 0)
             (save-all)
             (panel)
             (set! light 0.7)
             (say-line (.-name home) 2.6)
             (dotimes [i 5] (bell (* 262 (js/Math.pow 2 (/ i 4))) 1.2 (* i 0.1)))
             true)))))))

(defn make-planet "Costs nothing and starts with nothing." [name]
  (cond
    (shut? false) nil
    (>= (.-size others) (dec MOST)) (do (say-line (str MOST " planets are enough for one spirit") 3) nil)
    :else
    (let [p (new-planet name)]
      ;; From here on each planet has moons of its own.
      (when-not (.-moons home) (set! (.-moons home) (moons)))
      (put! p flew 2, met (.-met home))
      (.set others (.-id p) (record p (blank-tally "") #js []))
      (or (travel-to (.-id p)) (do (.delete others (.-id p)) nil)))))

(defn rename [name]
  (let [s (tidy (.slice (tidy name) 0 16))]
    (when (and (some-text? s) (not= s (.-name home)))
      (set! (.-name home) s)
      (save-home)
      true)))

;; ---------- what linked devices tell each other about the planets that wait ----------
(defn- in-sixes [rows] (map #(.slice rows (* % 6) (+ (* % 6) 6)) (range (ceil (/ (.-length rows) 6)))))
(defn estate-letters "Notes for the other devices, and at the end the number that should come out." []
  (to-array
   (concat
    (mapcat (fn [r]
              (let [id (.. r -p -id) k (link-keys id)]
                (concat [#js {:o #js {:p (.-p r) :v (.-v r) :u (.-u r) :w (.-w r)}}]
                        (when k [#js {:ok #js [id k]}])
                        (map (fn [rows] #js {:f rows :i id}) (in-sixes (.-f r)))
                        (book-lists id))))
            (arr (.values others)))
    [#js {:e (estate-number)}])))

(defn hear-estate "A note about a planet that waits. True if it was one." [S]
  (let [i (.-i S) news
        (cond
          (.-o S)
          (when-let [r (read-record (.-o S))]
            (if (= (.. r -p -id) (.-id home))
              ;; It is the one at home here. A copy that holds all of ours and more takes its place.
              (when (and (zero? cargo) (holds? r tally) (not (holds? tally r)) (not= (progress-of (.-p r)) (progress)))
                (when (become (.-p r) {:y r}) (save-all) true))
              (keep-record r)))
          (.-ok S)
          (let [[id k] (.-ok S)] (when (.has others id) (adopt-keys id k false)))
          (and (.-f S) (some? i) (.has others i))
          (let [r (.get others i) was (met-mark (.-f r))]
            (set! (.-f r) (join-rows (.-f r) (.-f S)))
            (not= was (met-mark (.-f r)))))]
    (when news (save-estate))
    (boolean (or (.-o S) (.-ok S) (and (.-f S) (some? i) (not= i (.-id home)))))))

;; ---------- the page ----------
(defn planet-row "A planet in a list. Without go there is no way, and word says why." [name about here? word go]
  (let [row (js/document.createElement "div") b (js/document.createElement "b") s (js/document.createElement "span")]
    (set! (.-textContent b) name)
    (set! (.-textContent s) about)
    (.append row b s)
    (if here?
      (let [i (js/document.createElement "i")] (set! (.-textContent i) "You are here") (.append row i))
      (let [button (js/document.createElement "button")]
        (set! (.-textContent button) word)
        (set! (.-disabled button) (nil? go))
        (set! (.-onclick button) go)
        (.append row button)))
    row))
(defn about-own "A planet of yours in a few words." [light arm] (str "◆ " (.toLocaleString light "en") (when (pos? arm) (str " · armour " arm))))
(defn show-estate "Your planets, the present one first." []
  (when (= visible "planets")
    (text! "ownNote" (cond (resting?) "Another device flies now."
                           (pos? cargo) "You carry light. Through any gate it comes along to another planet of yours. From here you go with empty hands."
                           :else ""))
    (.replaceChildren ($ "homeRow") (planet-row (.-name home) (about-own shards (.-arm home)) true "" nil))
    (.apply (.-replaceChildren ($ "ownList")) ($ "ownList")
            (.map (.sort (arr (.values others)) #(.localeCompare (.. %1 -p -name) (.. %2 -p -name)))
                  (fn [r] (let [p (.-p r)] (planet-row (.-name p) (about-own (.-shards p) (.-arm p)) false "Go there"
                                                               (when-not (or (pos? cargo) (.-siege home) (resting?)) #(travel-to (.-id p))))))))
    (set! (.-disabled ($ "makePlanet")) (boolean (or (pos? cargo) (.-siege home) (resting?))))))
(defmethod opened "planets" [_]
  (set! (.-value ($ "planetName")) (.-name home))
  (set! (.-value ($ "newName")) "")
  (text! "renamed" "Rename")
  (hide! "friend" (not (at-home)))
  (show-estate))

(set! (.-onsubmit ($ "nameForm"))
      (fn [e]
        (.preventDefault e)
        (when-not (resting?)
          (rename (.-value ($ "planetName")))
          (set! (.-value ($ "planetName")) (.-name home))
          (text! "renamed" "Renamed")
          (show-estate))))
(set! (.-oninput ($ "planetName")) #(text! "renamed" "Rename"))
(set! (.-onsubmit ($ "newForm")) (fn [e] (.preventDefault e) (make-planet (.-value ($ "newName")))))
(set! (.-onclick ($ "planets")) #(panel "planets"))
