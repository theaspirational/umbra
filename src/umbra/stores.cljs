;; SPDX-License-Identifier: MPL-2.0
(ns umbra.stores
  "What linked devices leave for each other at a node, so that they need not be
  open together: the last word of the device that flew, with the whole planet,
  and shelves with everything that is too long for it.

  A copy is read before it is replaced. It joins in like a word from a device
  that is open (devices.cljs), so the same rules decide which flight goes on."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [now arr check-sum encode-text joined plain]]
            [umbra.chain :as chain :refer [lanes as-note planet-now claim keep-link]]
            [umbra.devices :as devices :refer [hear-state take-news]]
            [umbra.estate :refer [hear-estate]]
            [umbra.keys :refer [adopt-keys keys-of link-keys own-keys]]
            [umbra.lang :refer [min max round attempt put! sets!]]
            [umbra.ledger :refer [adopt-book share-book]]
            [umbra.letters :refer [adopt-drawer share-letters some-letters?]]
            [umbra.met :refer [file-rows rows-now]]
            [umbra.names :refer [adopt-names share-names]]
            [umbra.sky :refer [old-stars archive hold-stars remember save-relics]]
            [umbra.state :refer [home others link gone resting?]]
            [umbra.vault :refer [node node-open? open-box close-box put-in-box hurry boxes LARGE SMALL]]))

;; ---------- shelves ----------
;; 0 to 15 hold squares with their relics, and the stars of 4.17 and earlier. 16 to 23 hold your planets, each
;; with its keys, the planets it knows and its promises. 24 to 27 hold private messages,
;; which editions before them do not know. 28 holds names and friends, since 4.20. A long
;; shelf goes on in more boxes, and all boxes have one size.
(def SHELVES 29)
(def ^:private NAMES 28)
(def ^:private MAIL 24)
(def ^:private PLANETS 16)
(def ^:private SQUARE 515)

(defn- squares-of [i] (.sort (.filter (arr (js/Set. (.concat (arr (.keys old-stars)) (arr archive)))) #(= (bit-and % 15) i)) -))
(defn- by-address [rows] (.sort (.slice rows) #(if (< (.-a %1) (.-a %2)) -1 1)))
(defn- planet-file "All of one planet but the light of the one at home, which is in the word. The same text wherever the same is known." [id]
  (let [r (.get others id) k (keys-of id) b (share-book id)]
    (when b (set! (.-rows b) (by-address (.-rows b))))
    #js {:i id
         :o (if r #js {:p (.-p r) :v (.sort (js/Object.entries (.-v r))) :u (.sort (js/Object.entries (.-u r))) :w (.-w r)} nil)
         :k (when k (js/Object.assign (link-keys id) #js {:u (or (.-u k) "")}))
         :f (by-address (if r (.-f r) (rows-now)))
         :b b}))
(defn- take-planet [o]
  (let [id (.-i o) r (.-o o)]
    (when r (hear-estate #js {:o #js {:p (.-p r) :v (js/Object.fromEntries (.-v r)) :u (js/Object.fromEntries (.-u r)) :w (.-w r)}}))
    (when (or (= id (.-id home)) (.has others id))
      (when (.-k o) (adopt-keys id (.-k o) false) (own-keys))
      (if (= id (.-id home)) (file-rows (.-f o)) (hear-estate #js {:f (.-f o) :i id}))
      (adopt-book id (.-b o)))))
(defn- take-mail [b] (doseq [o (js/JSON.parse (.decode plain b))] (when (or (= (.-i o) (.-id home)) (.has others (.-i o))) (adopt-drawer (.-i o) (.-l o)))))

(defn- ids-here [] (.sort (.concat #js [(.-id home)] (arr (.keys others)))))
(defn- take-names [b] (doseq [[id v] (js/JSON.parse (.decode plain b))] (adopt-names id v)))
(defn shelf-of "The bytes on a shelf, or nil if there is nothing to keep." [i]
  (cond
    (= i NAMES)
    (let [all (.filter (.map (ids-here) (fn [id] #js [id (share-names id)])) #(some? (aget % 1)))] (when (pos? (.-length all)) (encode-text (js/JSON.stringify all))))
    (< i PLANETS)
    (let [ns (squares-of i)]
      (when (pos? (.-length ns))
        (.apply joined nil (.flatMap ns (fn [n] #js [#js [(bit-shift-right n 8) (bit-and n 255) (if (.has archive n) 1 0)]
                                                     (or (.get old-stars n) (js/Uint8Array. 512))])))))
    :else
    (let [mail (>= i MAIL) place (if mail (- i MAIL) (- i PLANETS))
          ids (.filter (ids-here) #(and (= (bit-and (check-sum (encode-text %)) (if mail 3 7)) place) (or (not mail) (some-letters? %))))]
      (when (pos? (.-length ids)) (encode-text (js/JSON.stringify (.map ids (if mail (fn [id] #js {:i id :l (share-letters id)}) planet-file))))))))

(defn- mark [i] (if-let [b (shelf-of i)] (check-sum b) 0))
(defn- take-squares "Adds what another device left. Nothing here gets lost by it." [b]
  (dotimes [k (/ (.-length b) SQUARE)]
    (let [at (* k SQUARE) n (+ (* 256 (aget b at)) (aget b (inc at)))]
      (when (<= 1 n 9999)
        (hold-stars n (.slice b (+ at 3) (+ at SQUARE)))
        (when (= (aget b (+ at 2)) 1) (remember n)))))
  (save-relics))
(defn- take-planets [b]
  (doseq [o (js/JSON.parse (.decode plain b))] (attempt (take-planet o)))
  (take-news))

;; ---------- the boxes ----------
(defonce ^:private code "")              ; the link whose boxes are open
(defonce ^:private word nil)             ; what the flying device said last
(defonce ^:private place "")             ; the same as text, as the node has it
(defonce ^:private marks #js [])         ; the shelves as the node has them
(defonce ^:private todo (js/Set.))       ; shelves to compare
(defonce ^:private busy nil)             ; the one that is open
(defonce ^:private counted-at 0)
(defonce ^:private counted "")           ; the marks of planets and promises in our last word
(defonce ^:private left-at -1e6)
(defonce ^:private weight "")            ; progress, turn and shelves when it was left: such news goes at once
(defonce kept-at 0)                      ; when the node confirmed our last copy

(defn- main-box [] (.get boxes code))
(defn- text-of "All but the times that change by themselves." [o]
  (js/JSON.stringify #js [(.-p o) (.-t o) (.-k o) (.-s o) (.-m o) (.-j o) (.-q o) (.-e o) (.-g o) (.-nk o) (.-up o) marks]))

(defn- hear-word "The last word of the device that flew, or news of one that flies now." [b kept]
  (if (nil? b)
    (do (set! marks (js/Array.from #js {:length SHELVES} (fn [] 0))) (set! counted-at 0))
    (when (= (aget b 0) 1)
      (let [S (js/JSON.parse (.decode plain (.slice b 1))) theirs (.-x S)]
        (when (array? theirs)
          (set! marks (js/Array.from #js {:length SHELVES} (fn [_ i] (or (aget theirs i) 0))))
          (dotimes [i SHELVES] (when (and (not (zero? (aget marks i))) (not= (aget marks i) (mark i))) (.add todo i))))
        ;; Nobody waits for an answer, and the shelves have the rest.
        (when kept (doseq [k ["ask" "full" "m" "j" "q" "e" "g" "nk"]] (js-delete S k)))
        (when (and link (not= (.-d S) (.-id link)))
          (let [flying (not (resting?))]
            (hear-state S)
            ;; A copy does not fly. Whoever flew before goes on, with the higher turn.
            (when (and kept flying link (not (.-fresh link)) (resting?))
              (claim)
              (keep-link)
              (chain/show-rest))))))))

;; 5, page, pages, bytes here (2), mark of the whole (4), a part of it.
(def ^:private LEAF (- LARGE 9))
(defn- four-of [n] #js [(unsigned-bit-shift-right n 24) (bit-and (bit-shift-right n 16) 255) (bit-and (bit-shift-right n 8) 255) (bit-and n 255)])
(defn- leaves-of [b]
  (let [m (four-of (check-sum b)) n (js/Math.ceil (/ (.-length b) LEAF))]
    (js/Array.from #js {:length n}
                   (fn [_ p]
                     (let [part (.slice b (* p LEAF) (* (inc p) LEAF)) out (js/Uint8Array. LARGE)]
                       (.set out (joined #js [5 p n (bit-shift-right (.-length part) 8) (bit-and (.-length part) 255)] m part))
                       out)))))
(defn- open-shelf "Reads all pages, joins them with ours, and writes them again if there is more here." [i]
  (let [name (fn [p] (str code "/" i (if (zero? p) "" (str "/" p))))
        close (fn [p] (close-box (name p)))
        stop (fn [p] (close p) (set! busy nil))
        open (fn [p hear] (when-not (open-box (name p) code hear nil) (set! busy nil)))
        write (fn write [leaves p m]
                (open p (fn [_ kept]
                          (when kept
                            (put! (.get boxes (name p))
                                  done #(do (close p) (if (zero? p) (do (aset marks i m) (set! busy nil)) (write leaves (dec p) m)))
                                  lost #(stop p))
                            (put-in-box (name p) (aget leaves p))))))
        compare-all (fn [theirs]
                      (when theirs (attempt ((cond (< i PLANETS) take-squares (< i MAIL) take-planets (< i NAMES) take-mail :else take-names) theirs)))
                      (let [mine (shelf-of i) m (if mine (check-sum mine) 0)]
                        (cond
                          (and theirs mine (= m (check-sum theirs))) (do (aset marks i m) (set! busy nil))
                          (or (nil? mine) (resting?)) (set! busy nil)
                          ;; The first page goes last, so nobody finds it before the rest.
                          :else (let [leaves (leaves-of mine)] (if (< (.-length leaves) 200) (write leaves (dec (.-length leaves)) m) (set! busy nil))))))
        read (fn read [p parts sum]
               (open p (fn [b kept]
                         (when kept
                           (close p)
                           (let [n (when b (aget b 2)) here (when b (.join (.slice b 5 9)))]
                             (if (and b (= (aget b 0) 5) (= (aget b 1) p) (< p n 200) (or (= sum "") (= sum here)))
                               (let [parts (.concat parts #js [(.slice b 9 (+ 9 (* 256 (aget b 3)) (aget b 4)))])]
                                 (if (< (inc p) n)
                                   (read (inc p) parts here)
                                   (let [all (.apply joined nil parts)] (compare-all (when (= (.join (js/Uint8Array. (four-of (check-sum all)))) here) all)))))
                               (compare-all nil)))))))]
    (set! busy i)
    (read 0 #js [] "")))

(defn- close-all []
  (doseq [c (arr (.keys boxes))] (when (.startsWith c code) (close-box c)))
  (.clear todo)
  (sets! code "", word nil, place "", marks #js [], busy nil, weight "", left-at -1e6))

(defn- weigh [] (str (.-mark link) " " (.-turn link) (when (and (nil? busy) (zero? (.-size todo))) marks)))
(defn- leave-word []
  (let [o (js/Object.assign #js {} word #js {:x marks :a (js/Date.now)}) text (text-of o)]
    (sets! place text, left-at (now), weight (weigh))
    (put-in-box code (as-note o (- SMALL 1)))))

(defn keep-stores "Called about ten times a second." []
  (let [want (if (and link (not (.-fresh link)) (not gone) (not= node "")) (.-code link) "")]
    (when (not= want code)
      (when (not= code "") (close-all))
      (when (not= want "")
        (set! code want)
        (open-box code code hear-word #js {:done #(set! kept-at (js/Date.now)) :lost (fn [])}))))
  (when-let [box (when (and (not= code "") (node-open?)) (main-box))]
    (when (and (.-heard box) (= (.-length marks) SHELVES))
      (when-not (resting?)
        (when (> (- (now) counted-at) 45000)
          (set! counted-at (now))
          (dotimes [i SHELVES] (when (not= (mark i) (aget marks i)) (.add todo i))))
        (when (and word (nil? (.-put box)) (not= (text-of word) place)
                   (or (> (- (now) left-at) 30000) (not= weight (weigh))))
          (leave-word)))
      (when (and (nil? busy) (pos? (.-size todo)))
        (let [i (.. todo values next -value)] (.delete todo i) (open-shelf i))))))

(defn leave-soon "The page may close in a moment." []
  (when-let [box (when (and (not= code "") word (not (resting?))) (main-box))]
    (when (and (.-heard box) (not= (text-of word) place)) (leave-word) (hurry code))))

(set! chain/told-all
      (fn [o]
        (let [m (str (.-q o) " " (.-e o) " " (.-j o) " " (.-g o) " " (.-nk o))]
          (when (not= m counted) (sets! counted m, counted-at -1e6))) ; a promise should not wait
        (set! word o)))
(set! devices/copy-note #(if (pos? kept-at) (str ". Last copy " (max 0 (round (/ (- (js/Date.now) kept-at) 6e4))) " min ago") ""))
