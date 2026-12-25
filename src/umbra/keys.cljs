;; SPDX-License-Identifier: MPL-2.0
(ns umbra.keys
  "The keys of your planet. The day key speaks for it. The spare key can do one
  thing only: put a new day key in the place of the old one.

  The first list names both by their hashes, and the planet's address is the
  hash of that list. So the address never changes, nobody can choose it, and two
  planets of one person have nothing in common. Whoever holds the keys holds the
  planet. The formats are in PROTOCOL.md."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [joined marks random-bytes random-number read-json save-local]]
            [umbra.lang :refer [min max attempt floor]]
            [umbra.lattice :refer [sha3 key-pair sign valid?]]
            [umbra.sky :refer [base64 from-base64]]
            [umbra.state :refer [home]]))

(def SIGNATURE 3309)
(def KEY 1952)

;; ---------- bytes ----------
(defn four "A whole number as four bytes." [n]
  (js/Array.of (unsigned-bit-shift-right n 24) (bit-and (bit-shift-right n 16) 255) (bit-and (bit-shift-right n 8) 255) (bit-and n 255)))
(defn four-at [b i]
  (unsigned-bit-shift-right (bit-or (bit-shift-left (aget b i) 24) (bit-shift-left (aget b (+ i 1)) 16)
                                    (bit-shift-left (aget b (+ i 2)) 8) (aget b (+ i 3))) 0))
(defn head "UMB, version, kind of record, SHA3-256, ML-DSA-65, and one number more." [kind n] #js [85 77 66 1 kind 1 1 n])
(defn starts? [b with] (.every with (fn [v i] (= v (aget b i)))))
(defn same? [a b] (and (= (.-length a) (.-length b)) (.every a (fn [v i] (= v (aget b i))))))

(defn spell "32 bytes as 52 marks." [bytes]
  (.join (js/Array.from #js {:length 52}
                        (fn [_ i]
                          (let [at (* i 5) k (bit-shift-right at 3)
                                two (bit-or (bit-shift-left (aget bytes k) 8) (or (aget bytes (inc k)) 0))]
                            (.charAt marks (bit-and (bit-shift-right two (- 11 (bit-and at 7))) 31)))))
         ""))
(defn- unspelled [s]
  (when (and (string? s) (= (count s) 52))
    (let [out (js/Uint8Array. 32)]
      (dotimes [bit 256]
        (when (odd? (bit-shift-right (.indexOf marks (.charAt s (floor (/ bit 5)))) (- 4 (js-mod bit 5))))
          (let [k (bit-shift-right bit 3)] (aset out k (bit-or (aget out k) (bit-shift-right 128 (bit-and bit 7)))))))
      (when (= (spell out) s) out))))
(defonce ^:private spelled (js/Map.))    ; the way back takes longer than a hash, and strangers can ask for it
(defn unspell "The way back, or nil. Nobody may change these bytes." [s]
  (or (.get spelled s)
      (when-let [b (unspelled s)]
        (when (> (.-size spelled) 1000) (.clear spelled))
        (.set spelled s b)
        b)))

;; ---------- lists of keys ----------
(defn key-hash [pk] (sha3 (head 0 0) pk))
(def ^:private nobody (js/Uint8Array. 32))
(defn- key-list [planet ver spare day] (joined (head 2 1) planet (four ver) spare #js [1 1] day))
(defn- read-list "What a list says, or nil. Kinds of keys that later versions add are passed over." [b]
  (let [n (/ (- (.-length b) 76) 34)]
    (when (and (<= 1 n 8) (int? n) (starts? b (head 2 n)))
      #js {:planet (.slice b 8 40) :ver (four-at b 40) :spare (.slice b 44 76)
           :days (.filter (js/Array.from #js {:length n}
                                         (fn [_ i] (let [at (+ 76 (* 34 i))]
                                                     (when (and (= (aget b at) 1) (= (aget b (inc at)) 1)) (.slice b (+ at 2) (+ at 34))))))
                          boolean)})))

(defn who
  "The planet that a first list and a change of keys speak of: its address, the
  version in force and its day keys. Nil if anything is wrong. A change is a
  list, the spare key and its signature."
  [g u]
  (let [one (read-list g)]
    (when (and one (zero? (.-ver one)) (same? (.-planet one) nobody))
      (let [address (sha3 g)]
        (if (zero? (.-length u))
          #js {:address (spell address) :ver 0 :days (.-days one)}
          (let [end (- (.-length u) KEY SIGNATURE)
                two (when (pos? end) (read-list (.slice u 0 end)))]
            (when (and two (pos? (.-ver two)) (same? (.-planet two) address) (same? (.-spare two) (.-spare one))
                       (same? (key-hash (.slice u end (+ end KEY))) (.-spare one))
                       (valid? (.slice u end (+ end KEY)) (.slice u 0 end) (.slice u (+ end KEY))))
              #js {:address (spell address) :ver (.-ver two) :days (.-days two)})))))))

;; ---------- the keys of a planet, as they are kept ----------
;; g first list, d day key, s spare key or "", u change of keys or "", v version in
;; force, t when the planet was first shown to somebody, o when the spare key was
;; taken out. Bytes are Base64. Older versions of the game never touch this record.
;; w is the guest key, 26 marks or "": whoever has it may look at the planet. l is 0
;; while the door is closed to guests, p says when the owner decided that last.
(defn- born-keys []
  (let [day (random-bytes 32) spare (random-bytes 32)]
    #js {:g (base64 (key-list nobody 0 (key-hash (.-pk (key-pair spare))) (key-hash (.-pk (key-pair day)))))
         :d (base64 day) :s (base64 spare) :u "" :v 0 :t 0 :o 0 :w "" :l 1 :p 0}))

(defn- moment [v] (let [n (js/Number v)] (if (and (<= 0 n 1e14) (int? n)) n 0)))
(defn- bytes-of [s] (if (string? s) (from-base64 s) (js/Uint8Array. 0)))
(defn guest-code? [w] (and (string? w) (.test (js/RegExp. "^[0-9a-hjkmnp-tv-z]{26}$") w)))
(defn- hash-of [seed] (key-hash (.-pk (key-pair seed))))

(defn read-keys "Keys that a file, a device or this browser holds, or nil if they do not fit together." [k]
  (attempt
   (let [g (bytes-of (.-g k)) d (bytes-of (.-d k)) s (bytes-of (.-s k)) u (bytes-of (.-u k))
         one (who g u)
         v (max (.-ver one) (min (moment (.-v k)) 4294967295))]
     (when (and (= (.-length d) 32)
                ;; A linked device may know of a change before it has the proof.
                (or (> v (.-ver one)) (.some (.-days one) #(same? % (hash-of d)))))
       #js {:g (.-g k) :d (.-d k)
            :s (if (and (= (.-length s) 32) (same? (hash-of s) (.-spare (read-list g)))) (.-s k) "")
            :u (if (> v (.-ver one)) "" (or (.-u k) "")) :v v :t (moment (.-t k)) :o (moment (.-o k))
            :w (if (guest-code? (.-w k)) (.-w k) "") :l (if (= (.-l k) 0) 0 1) :p (moment (.-p k))}))))

(defn- guests-of [k] #js {:w (or (.-w k) "") :l (if (= (.-l k) 0) 0 1) :p (or (.-p k) 0)})
(defn- decided "The later word about guests counts." [k]
  (let [g (guests-of k)] (str (.padStart (str (.-p g)) 15 "0") (.-w g) (.-l g))))
(defn- merge-keys "Two records of one planet. Every device comes to the same answer." [old new chosen]
  (cond
    (nil? old) new
    (= (.-g old) (.-g new))
    (let [later (cond (not= (.-v new) (.-v old)) (if (> (.-v new) (.-v old)) new old)
                      (> (.-u new) (.-u old)) new
                      :else old)
          out (max (.-o old) (.-o new))
          shown (.filter #js [(.-t old) (.-t new)] pos?)]
      (js/Object.assign #js {} later
                        #js {:s (if (pos? out) "" (if (= (.-s old) "") (.-s new) (.-s old)))
                             :t (if (zero? (.-length shown)) 0 (reduce #(min %1 %2) shown)) :o out}
                        (guests-of (if (neg? (compare (decided new) (decided old))) old new))))
    chosen new
    ;; Two devices gave the planet keys before they heard of each other. The ones
    ;; that somebody has seen first stay.
    :else (let [rank #(str (if (zero? (.-t %)) "9" "1") (.padStart (str (.-t %)) 15 "0") (.-g %))]
            (if (neg? (compare (rank new) (rank old))) new old))))

(defonce own nil)                        ; id of the planet, its keys k, its address
(defn- kept [] (let [o (attempt (read-json "keys"))] (if (and o (object? o)) o #js {})))
(defn- keep-keys [id k]
  (let [all (kept)]
    (aset all id k)
    (save-local "keys" (js/JSON.stringify all))))

(defn own-keys "The keys of the planet at home. A planet without keys gets them here." []
  (when-not (= (.-id home) "")
    (when-not (and own (= (.-id own) (.-id home)))
      (let [id (.-id home) old (aget (kept) id) k (or (when (and old (string? (.-g old))) old) (born-keys))]
        (set! own #js {:id id :k k :address (spell (sha3 (from-base64 (.-g k))))})
        (when-not (identical? k old) (keep-keys id k))))
    own))
(defn- set-keys [id k]
  (keep-keys id k)
  (when (and own (= (.-id own) id)) (set! own #js {:id id :k k :address (.-address own)})))
(defn keys-of "The keys of one of your planets, or nil if it never had any." [id]
  (if (= id (.-id home)) (.-k (own-keys)) (let [k (aget (kept) id)] (when (and k (string? (.-g k))) k))))
(defn address-of [k] (spell (sha3 (from-base64 (.-g k)))))

(defn adopt-keys
  "Keys that came with a planet. True if they changed what was here. The person
  who opens a file has chosen; linked devices have to agree."
  [id k chosen]
  (let [new (when k (read-keys k))]
    ;; A file has to bring the proof along.
    (when (and new (or (not chosen) (zero? (.-v new)) (not= (.-u new) "")))
      (let [old (aget (kept) id)
            all (merge-keys (when (and old (string? (.-g old))) old) new chosen)]
        (when (not= (js/JSON.stringify all) (js/JSON.stringify old))
          (keep-keys id all)
          (when (and own (= (.-id own) id)) (set! own nil))
          true)))))

(defn link-keys "What linked devices tell each other. The proof of a change is long and goes on its own."
  ([] (link-keys (.-id home)))
  ([id] (when-let [k (keys-of id)] #js {:g (.-g k) :d (.-d k) :s (.-s k) :v (.-v k) :t (.-t k) :o (.-o k)
                                        :w (or (.-w k) "") :l (if (= (.-l k) 0) 0 1) :p (or (.-p k) 0)})))
(defn unproven? "The proof of the last change is still on another device."
  ([] (unproven? (.-id home)))
  ([id] (let [k (keys-of id)] (and (some? k) (pos? (.-v k)) (= (.-u k) "")))))

(defn mark-shown "Somebody is about to learn the address." []
  (let [k (.-k (own-keys))] (when (zero? (.-t k)) (set-keys (.-id home) (js/Object.assign #js {} k #js {:t (js/Date.now)})) true)))
(defn forget-spare [] (set-keys (.-id home) (js/Object.assign #js {} (.-k (own-keys)) #js {:s "" :o (js/Date.now)})))

;; ---------- who may visit ----------
(defn guest-key "The key for guests, or \"\" if there is none yet." [] (or (.-w (.-k (own-keys))) ""))
(defn welcoming? "May those who have the guest key look at the planet?" [] (not= (.-l (.-k (own-keys))) 0))
(defn admit "Opens the door to guests or closes it. A new lock leaves everyone outside who has the old key." [open lock]
  (let [k (.-k (own-keys))]
    (set-keys (.-id home) (js/Object.assign #js {} k #js {:l (if open 1 0) :p (max (inc (or (.-p k) 0)) (js/Date.now))
                                              :w (or lock (guest-key))}))))

(defn renew
  "A new day key, signed by the spare one. False if this is not the spare key. The
  version is the time in seconds. Friends of two planets must not see the same
  time on both, so a planet that waits gets an earlier one."
  [id spare]
  (let [k (keys-of id) g (from-base64 (.-g k)) pair (key-pair (from-base64 spare)) day (random-bytes 32)
        last (.-v k) time (floor (/ (js/Date.now) 1000))
        time (if (= id (.-id home)) time (- time (floor (* (min 5e6 (max 0 (- time last))) (/ (random-number) 4294967296)))))
        ver (max (inc last) time)
        sheet (key-list (sha3 g) ver (.-spare (read-list g)) (hash-of day))]
    (if-not (same? (key-hash (.-pk pair)) (.-spare (read-list g)))
      false
      (do (set-keys id (js/Object.assign #js {} k #js {:d (base64 day) :v ver :u (base64 (joined sheet (.-pk pair) (sign pair sheet)))}))
          true))))

(defonce ^:private day nil)
(defn day-key "The key pair that speaks for the planet." []
  (let [d (.-d (.-k (own-keys)))]
    (when-not (and day (= (.-d day) d)) (set! day #js {:d d :pair (key-pair (from-base64 d))}))
    (.-pair day)))
