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
            [umbra.devices :as devices :refer [hear-state hear-piece take-news]]
            [umbra.keys :refer [own-keys unproven?]]
            [umbra.lang :refer [min max round attempt put! sets!]]
            [umbra.ledger :refer [adopt-pot adopt-rows book-mark open-book rows-kept share-row]]
            [umbra.met :refer [planets file-rows]]
            [umbra.sky :refer [skies archive absorb remember save-relics]]
            [umbra.state :refer [link gone resting?]]
            [umbra.vault :refer [node node-open? open-box close-box put-in-box hurry boxes LARGE SMALL]]))

;; ---------- shelves ----------
;; 0 to 15 hold squares with their stars and relics, 16 to 19 the planets you know,
;; 20 the proof of a change of keys, 21 to 28 the promises. Those are long, so such
;; a shelf goes on in more boxes. All have one size.
(def SHELVES 29)
(def ^:private BOOK 21)
(def ^:private SQUARE 515)

(defn- squares-of [i] (.sort (.filter (arr (js/Set. (.concat (arr (.keys skies)) (arr archive)))) #(= (bit-and % 15) i)) -))
(defn- rows-of "The latest that fit." [i]
  (let [mine (.sort (.filter (arr (.values planets)) #(= (bit-and (.charCodeAt (.-a %) 0) 3) i)) #(or (- (.-t %2) (.-t %1)) (if (< (.-a %1) (.-a %2)) -1 1)))]
    (loop [n (.-length mine)]
      (let [b (encode-text (js/JSON.stringify (.slice mine 0 n)))]
        (if (> (.-length b) (- LARGE 8)) (recur (dec n)) b)))))

(defonce ^:private booked nil)           ; the promises shelf by shelf, as long as the book stays the same
(defn- book-shelves []
  (when (or (nil? booked) (not= (aget booked 0) (book-mark)) (not (identical? (aget booked 1) (open-book))))
    (let [b (open-book) rows (.sort (rows-kept) #(if (< (.-a %1) (.-a %2)) -1 1))]
      (set! booked
            #js [(book-mark) b
                 (js/Array.from #js {:length (- SHELVES BOOK)}
                                (fn [_ k]
                                  (let [mine (.map (.filter rows #(= (bit-and (.charCodeAt (.-a %) 0) 7) k)) #(share-row (.-a %))) pt (if (zero? k) (.-pt b) 0)]
                                    (when (or (pos? (.-length mine)) (pos? pt))
                                      (encode-text (js/JSON.stringify #js {:me (.-address (own-keys)) :rows mine :pot (.-pot b) :pt pt}))))))])))
  (aget booked 2))
(defn- take-promises [b]
  (let [o (js/JSON.parse (.decode plain b))]
    (when (= (.-me o) (.-address (own-keys)))
      (adopt-rows (.-rows o))
      (adopt-pot (.-pot o) (.-pt o)))))

(defn shelf-of "The bytes on a shelf, or nil if there is nothing to keep. The first says which kind it is." [i]
  (cond
    (>= i BOOK) (aget (book-shelves) (- i BOOK))
    (< i 16) (let [ns (.slice (squares-of i) 0 22)]
               (when (pos? (.-length ns))
                 (.apply joined nil
                         (.concat #js [#js [2 (.-length ns)]]
                                  (.flatMap ns (fn [n] #js [#js [(bit-shift-right n 8) (bit-and n 255) (if (.has archive n) 1 0)]
                                                            (or (.get skies n) (js/Uint8Array. 512))]))))))
    (< i 20) (let [b (rows-of (- i 16))] (when (> (.-length b) 2) (joined #js [3 (bit-shift-right (.-length b) 8) (bit-and (.-length b) 255)] b)))
    :else (let [u (or (.-u (.-k (own-keys))) "") n (count u)] (when (pos? n) (joined #js [4 (bit-shift-right n 8) (bit-and n 255)] (encode-text u))))))

(defn- mark [i] (if-let [b (shelf-of i)] (check-sum b) 0))
(defn- take-shelf "Adds what another device left. Nothing here gets lost by it." [b]
  (let [n (+ (* 256 (aget b 1)) (aget b 2)) text #(.decode plain (.slice b 3 (+ 3 n)))]
    (case (aget b 0)
      2 (do (dotimes [k (min 22 (aget b 1))]
              (let [at (+ 2 (* k SQUARE)) n (+ (* 256 (aget b at)) (aget b (inc at)))]
                (absorb n (.slice b (+ at 3) (+ at SQUARE)))
                (when (= (aget b (+ at 2)) 1) (remember n))))
            (save-relics))
      3 (when (file-rows (js/JSON.parse (text))) (take-news))
      4 (when (unproven?) (hear-piece #js [0 1 (text)]))
      nil)))

;; ---------- the boxes ----------
(defonce ^:private code "")              ; the link whose boxes are open
(defonce ^:private word nil)             ; what the flying device said last
(defonce ^:private place "")             ; the same as text, as the node has it
(defonce ^:private marks #js [])         ; the shelves as the node has them
(defonce ^:private todo (js/Set.))       ; shelves to compare
(defonce ^:private busy nil)             ; the one that is open
(defonce ^:private counted-at 0)
(defonce ^:private promised 0)           ; the mark of the book in our last word
(defonce ^:private left-at -1e6)
(defonce ^:private weight "")            ; progress, turn and shelves when it was left: such news goes at once
(defonce kept-at 0)                      ; when the node confirmed our last copy

(defn- main-box [] (.get boxes code))
(defn- text-of "All but the times that change by themselves." [o]
  (js/JSON.stringify #js [(.-p o) (.-t o) (.-k o) (.-s o) (.-m o) (.-j o) (.-q o) marks]))

(defn- hear-word "The last word of the device that flew, or news of one that flies now." [b kept]
  (if (nil? b)
    (do (set! marks (js/Array.from #js {:length SHELVES} (fn [] 0))) (set! counted-at 0))
    (when (= (aget b 0) 1)
      (let [S (js/JSON.parse (.decode plain (.slice b 1))) theirs (.-x S)]
        (when (array? theirs)
          (set! marks (js/Array.from #js {:length SHELVES} (fn [_ i] (or (aget theirs i) 0))))
          (dotimes [i SHELVES] (when (and (not (zero? (aget marks i))) (not= (aget marks i) (mark i))) (.add todo i))))
        (js-delete S "ask")
        (js-delete S "full")
        (when (and link (not= (.-d S) (.-id link)))
          (let [flying (not (resting?))]
            (hear-state S)
            ;; A copy does not fly. Whoever flew before goes on, with the higher turn.
            (when (and kept flying link (not (.-fresh link)) (resting?))
              (claim)
              (keep-link)
              (chain/show-rest))))))))

(defn- open-shelf [i]
  (let [c (str code "/" i)]
    (set! busy i)
    (when-not
     (open-box c code
               (fn [b kept]
                 (when kept
                   (when b (attempt (take-shelf b)))
                   (let [mine (shelf-of i) m (if mine (check-sum mine) 0)
                         same (and b mine (= m (check-sum (.slice b 0 (.-length mine)))))
                         done (fn [] (aset marks i m) (set! busy nil) (close-box c))]
                     (cond
                       same (done)
                       (or (nil? mine) (resting?)) (do (set! busy nil) (close-box c))
                       :else (let [out (js/Uint8Array. LARGE)]
                               (.set out mine)
                               (put! (.get boxes c) done done, lost #(do (set! busy nil) (close-box c)))
                               (put-in-box c out))))))
               nil)
      (set! busy nil))))

;; Shelves of promises: 5, page, pages, bytes here (2), mark of the whole (4), text.
(def ^:private LEAF (- LARGE 9))
(defn- four-of [n] #js [(unsigned-bit-shift-right n 24) (bit-and (bit-shift-right n 16) 255) (bit-and (bit-shift-right n 8) 255) (bit-and n 255)])
(defn- leaves-of [b]
  (let [m (four-of (check-sum b)) n (js/Math.ceil (/ (.-length b) LEAF))]
    (js/Array.from #js {:length n}
                   (fn [_ p]
                     (let [part (.slice b (* p LEAF) (* (inc p) LEAF)) out (js/Uint8Array. LARGE)]
                       (.set out (joined #js [5 p n (bit-shift-right (.-length part) 8) (bit-and (.-length part) 255)] m part))
                       out)))))
(defn- open-promises "Reads all pages, joins them with ours, and writes them again if there is more here." [i]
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
                      (when theirs (attempt (take-promises theirs)))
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
        (let [i (.. todo values next -value)] (.delete todo i) (if (< i BOOK) (open-shelf i) (open-promises i)))))))

(defn leave-soon "The page may close in a moment." []
  (when-let [box (when (and (not= code "") word (not (resting?))) (main-box))]
    (when (and (.-heard box) (not= (text-of word) place)) (leave-word) (hurry code))))

(set! chain/told-all
      (fn [o]
        (when (not= (.-q o) promised) (sets! promised (.-q o), counted-at -1e6)) ; a promise should not wait
        (set! word o)))
(set! devices/copy-note #(if (pos? kept-at) (str ". Last copy " (max 0 (round (/ (- (js/Date.now) kept-at) 6e4))) " min ago") ""))
