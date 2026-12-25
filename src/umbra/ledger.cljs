;; SPDX-License-Identifier: MPL-2.0
(ns umbra.ledger
  "Promises between two planets, and what each of them owes.

  A planet signs one kind of sheet for another planet. It holds three numbers
  that only grow: what I promised you, what of your debt you gave back, what of
  it I let go. Each of them costs the one who signs, so nobody gains by making a
  sheet up, and an old sheet is worth no more than it was. The greatest value of
  each number counts, whatever order the sheets come in.

  Every device of a planet writes on a line of its own, and the lines add up. So
  a phone and a laptop that promise something apart from each other, or a copy
  that went back to an old day, never overwrite what was said.

  Units are whole numbers and no money. How much a planet may owe is in
  rules/credit.clp, the formats are in PROTOCOL.md."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [joined encode-text random-bytes check-sum read-json save-local arr tidy]]
            [umbra.keys :refer [own own-keys keys-of address-of spell unspell four four-at head starts? same? day-key SIGNATURE KEY]]
            [umbra.lang :refer [min max floor attempt put!]]
            [umbra.lattice :refer [sha3 sign valid?]]
            [umbra.met :refer [planets]]
            [umbra.rules :refer [law decide]]
            [umbra.sky :refer [base64 from-base64]]
            [umbra.state :refer [home gone]]))

(def SHEET 128)
(def TOP 1e9)                            ; no number on a sheet is greater
(def LINES 8)                            ; devices of one planet that a pair keeps apart
(def STRANGERS "Planets that I neither trust nor promised anything, and what is kept of each: whoever flies by can be one of them." 30)
(def ROWS 120)                           ; planets that one planet deals with
(def world-mark (.slice (sha3 (encode-text (str "umbra/world/" js/WORLD))) 0 8))
(defn- today [] (floor (/ (js/Date.now) 864e5)))
(defn- seconds [] (floor (/ (js/Date.now) 1000)))

;; ---------- a sheet ----------
;; b its bytes with the signature, at which key version, line and n its place, t when;
;; p promised, s given back, f let go; P S F the same numbers of the other side as the
;; signer knew them; room how much more the other may promise, ok what the signer counts.
(def ^:private slots #js ["ver" "line" "n" "t" "p" "s" "f" "P" "S" "F" "room" "ok"])

(defn write-sheet "Signed with the day key." [to o]
  (let [m (apply joined (head 1 0) world-mark (unspell (.-address (own-keys))) (unspell to) (.map slots #(four (aget o %))))]
    (joined m (sign (day-key) m))))
(defn read-sheet "What a sheet says, or nil if it is none. The signature is not looked at here." [b]
  (when (and (= (.-length b) (+ SHEET SIGNATURE)) (starts? b (head 1 0)) (same? (.slice b 8 16) world-mark))
    (let [o #js {:b b :from (spell (.slice b 16 48)) :to (spell (.slice b 48 80))}]
      (.forEach slots (fn [k i] (aset o k (four-at b (+ 80 (* 4 i))))))
      (when (and (pos? (.-n o)) (.every (.slice slots 4) #(<= (aget o %) TOP))) o))))
(defn sheet-holds? "Did this key sign the sheet?" [o pk]
  (valid? pk (.slice (.-b o) 0 SHEET) (.slice (.-b o) SHEET)))

;; ---------- the sheets of one side ----------
(defn- first-not-zero [a b] (if (zero? a) b a))
(defn- rank "Who is ahead in one number. No two sheets tie." [k a b]
  (loop [[k & more] [k "n" "p" "s" "f" "t"]]
    (cond (nil? k) (compare (.join (.slice (.-b a) SHEET 160)) (.join (.slice (.-b b) SHEET 160)))
          (= (aget a k) (aget b k)) (recur more)
          :else (- (aget a k) (aget b k)))))
(defn gather
  "The sheets of one side and one more. A line keeps those that hold the greatest
  of a number, which is one sheet unless a copy of the device wrote there too.
  The same array comes back if there is nothing new."
  [sheets one]
  (let [line (.filter sheets #(= (.-line %) (.-line one)))
        best (js/Set. (.map #js ["n" "p" "s" "f"] (fn [k] (.reduce line #(if (pos? (rank k %2 %1)) %2 %1) one))))]
    (if (or (not (.has best one)) (.some line #(zero? (rank "n" % one)))
            (and (zero? (.-length line)) (>= (.-size (js/Set. (.map sheets #(.-line %)))) LINES)))
      sheets
      (.concat (.filter sheets #(or (not= (.-line %) (.-line one)) (.has best %))) #js [one]))))

(defn line-state "The greatest numbers on one line." [sheets line]
  (.reduce (.filter sheets #(= (.-line %) line))
           (fn [o x] (doseq [k ["n" "p" "s" "f"]] (aset o k (max (aget o k) (aget x k)))) o)
           #js {:line line :n 0 :p 0 :s 0 :f 0}))
(defn totals "The lines of one side added up." [sheets]
  (.reduce (.map (arr (js/Set. (.map sheets #(.-line %)))) #(line-state sheets %))
           (fn [o x] (doseq [k ["p" "s" "f"]] (aset o k (+ (aget o k) (aget x k)))) o)
           #js {:p 0 :s 0 :f 0}))
(defn latest "The sheet that was written last." [sheets]
  (when (pos? (.-length sheets)) (.reduce sheets #(if (pos? (rank "t" %2 %1)) %2 %1))))
(defn split-line? "Were two different sheets signed under one number, or one after another that did not know of it?" [sheets]
  (not= (.-length sheets) (.-size (js/Set. (.map sheets #(.-line %))))))

;; ---------- the book ----------
;; Address to a row. m my sheets, o theirs, k their key {v pk}, c the trust I chose and ct
;; when, e what they gave back as far as it counts, ed and et the last day and how much of
;; it counted then, ok how much of their debt I count, q since when nothing came back, h what
;; happened, w their word about me, g what I last said about them, r what others said.
(defonce ^:private whose nil)
(defonce book nil)                       ; rows, line of this device, pot and when it was chosen
(def ^:private no-one #js {})

(defn- whole [v top] (let [n (js/Number v)] (if (int? n) (min top (max 0 n)) 0)))
(defn- list-of [v f most] (.filter (.map (if (array? v) (.slice v 0 most) #js []) f) some?))
(defn- sheet-from [text] (when (string? text) (attempt (read-sheet (from-base64 text)))))

(defn new-row [address]
  #js {:a address :m #js [] :o #js [] :k nil :c 0 :ct 0 :e 0 :ed 0 :et 0 :ok 0 :q 0 :h #js [] :w "" :g 0 :r #js []})
(defn- read-row "A row from this browser, a file or a linked device. They are ours, so the signatures are taken as read." [me v]
  (attempt
   (when (unspell (.-a v))
     (let [pile (fn [list from to] (.reduce (list-of list sheet-from 64) #(if (and (= (.-from %2) from) (= (.-to %2) to)) (gather %1 %2) %1) #js []))
           pk (attempt (from-base64 (.. v -k -pk)))]
       (put! (new-row (.-a v))
             m (pile (.-m v) me (.-a v)) o (pile (.-o v) (.-a v) me)
             k (when (and pk (= (.-length pk) KEY)) #js {:v (whole (.. v -k -v) 4294967295) :pk (.. v -k -pk)})
             c (whole (.-c v) TOP) ct (whole (.-ct v) 1e14) e (whole (.-e v) TOP) ed (whole (.-ed v) 1e6) et (whole (.-et v) TOP)
             ok (whole (.-ok v) TOP) q (whole (.-q v) 1e14) g (whole (.-g v) TOP)
             h (list-of (.-h v) (fn [[t what n]] #js [(whole t 1e14) (whole what 9) (whole n TOP)]) 30)
             w (if (string? (.-w v)) (.slice (.-w v) 0 5000) "")
             r (list-of (.-r v) (fn [[a n t]] (when (unspell a) #js [a (whole n TOP) (whole t 4294967295)])) 40))))))
(defn- plain-row "The same text on every device that knows the same." [r]
  (let [pile (fn [list] (.map (.sort (.slice list) #(first-not-zero (- (.-line %1) (.-line %2)) (- (.-n %1) (.-n %2)))) #(base64 (.-b %))))]
    (js/Object.assign #js {} r #js {:m (pile (.-m r)) :o (pile (.-o r))})))

(defn owes "What they owe me, below zero what I owe them." [r]
  (let [m (totals (.-m r)) o (totals (.-o r))] (- (+ (.-p o) (.-s o) (.-f o)) (.-p m) (.-s m) (.-f m))))
(defn- later "The better known of two fields that go together." [out a b by fields]
  (let [from (if (> (aget b by) (aget a by)) b a)] (doseq [k fields] (aset out k (aget from k)))))
(defn- happened [a b]
  (let [seen (js/Set.)]
    (.slice (.sort (.filter (.concat a b) (fn [x] (let [k (.join x)] (when-not (.has seen k) (.add seen k) true)))) #(first-not-zero (- (aget %2 0) (aget %1 0)) (compare (.join %1) (.join %2)))) 0 30)))
(defn- word-time "When a word was signed." [text] (or (attempt (four-at (from-base64 text) 88)) 0))
(defn merge-row "Two devices of one planet know different things about a neighbour." [a b]
  (let [out (js/Object.assign #js {} a)
        same-day (= (.-ed a) (.-ed b))]
    (put! out m (.reduce (.-m b) gather (.-m a)) o (.reduce (.-o b) gather (.-o a)) h (happened (.-h a) (.-h b))
          e (max (.-e a) (.-e b)) g (max (.-g a) (.-g b)))
    (later out a b "ct" ["c" "ct"])
    (later out a b "ed" ["ed" "et"])
    (when same-day (set! (.-et out) (max (.-et a) (.-et b))))
    (when (or (nil? (.-k a)) (and (.-k b) (> (.-v (.-k b)) (.-v (.-k a))))) (set! (.-k out) (.-k b)))
    (when (> (word-time (.-w b)) (word-time (.-w a))) (set! (.-w out) (.-w b)))
    (let [words (js/Map.)]
      (doseq [w (.concat (.-r a) (.-r b))] (when-not (> (aget (or (.get words (aget w 0)) #js [0 0 0]) 2) (aget w 2)) (.set words (aget w 0) w)))
      (set! (.-r out) (.sort (arr (.values words)) #(compare (aget %1 0) (aget %2 0)))))
    (put! out ok (max 0 (min (max (.-ok a) (.-ok b)) (owes out))) q (max (.-q a) (.-q b)))
    out))

(defn- all-books [] (let [o (attempt (read-json "promises"))] (if (and o (object? o)) o #js {})))
(defn- plain-book [] #js {:line (.-line book) :pot (.-pot book) :pt (.-pt book) :rows (.map (arr (.values (.-rows book))) plain-row)})
(defn- read-book [me v]
  (let [rows (js/Map.)]
    (doseq [r (list-of (.-rows v) #(read-row me %) ROWS)] (.set rows (.-a r) r))
    #js {:line (let [n (whole (.-line v) 4294967295)] (if (zero? n) (four-at (random-bytes 4) 0) n))
         :pot (if (some? (.-pot v)) (whole (.-pot v) TOP) (:together (first (:trust law)))) :pt (whole (.-pt v) 1e14) :rows rows}))
;; Every planet of yours has a book of its own, because a promise is made by a planet.
(defonce ^:private opened (js/Map.))     ; those that were read since the start
(defonce ^:private holder nil)           ; another planet than the one at home, while its book is open
(defn- me [] (or holder (own-keys)))
(defn open-book "The book of the planet at home." []
  (when-let [me (me)]
    (let [name (str (.-id me) (.-address me))]
      (when-not (= whose name)
        (when-not (.has opened name) (.set opened name (read-book (.-address me) (or (aget (all-books) (.-id me)) #js {}))))
        (set! whose name)
        (set! book (.get opened name)))
      book)))
(defn in-book "Does something with the book of any planet of yours. Nil if it has no keys, so nobody could promise it anything." [id f]
  (if (= id (.-id home))
    (when (open-book) (f))
    (when-let [k (keys-of id)]
      (let [was holder]
        (set! holder #js {:id id :address (address-of k)})
        (open-book)
        (try (f) (finally (set! holder was) (open-book)))))))
(defn- save-book "False if this browser has no room, and then nothing may be said to others." []
  (set! (.-mark book) nil)
  (and (not gone)
       (let [all (all-books)]
         (aset all (.-id (me)) (plain-book))
         (save-local "promises" (js/JSON.stringify all)))))

(defn row-of "What is known about a planet, an empty row if nothing is." [address] (or (.get (.-rows (open-book)) address) (new-row address)))
(defn rows-kept [] (arr (.values (.-rows (open-book)))))
(defonce book-changed (fn []))           ; the page and the linked devices listen here
(defn- say-changed [] (when (nil? holder) (book-changed)))
(defn- stranger? [r] (and (zero? (.-c r)) (zero? (.-length (.-m r)))))
(defn keep-row "Files a row in place of the one before. False if there was no room, and then nothing has changed." [r]
  (let [rows (.-rows (open-book)) old (.get rows (.-a r))]
    (if (and (nil? old) (or (>= (.-size rows) ROWS)
                            (and (stranger? r) (>= (.-length (.filter (arr (.values rows)) stranger?)) STRANGERS))))
      false
      (do (.set rows (.-a r) r)
          (if (save-book)
            (do (say-changed) true)
            (do (if old (.set rows (.-a r) old) (.delete rows (.-a r))) false))))))

;; ---------- how far trust goes ----------
(defn word-weight "What others say about them, weighed by what those gave back to me." [r]
  (floor (.reduce (.-r r)
                  (fn [sum [a n t]]
                    (let [known (.-e (row-of a))]
                      (if (or (zero? known) (= a (.-a r))) sum
                          (+ sum (:units (first (:weighs (decide [:reference {:units n :known known :days (max 0 (/ (- (seconds) t) 86400))}]))) 0)))))
                  0)))
(defn- beyond "What they owe over all they ever gave back." [r] (max 0 (- (.-ok r) (.-e r))))
(defn dealing [r]
  (decide [:dealing {:chosen (.-c r) :earned (.-e r) :word (word-weight r) :owes (.-ok r)
                     :quiet (if (zero? (.-q r)) 0 (/ (- (js/Date.now) (.-q r)) 864e5))
                     :others (.reduce (rows-kept) #(if (= (.-a %2) (.-a r)) %1 (+ %1 (beyond %2))) 0)
                     :together (.-pot (open-book))}]))
(defn limit-of "What they may owe me in all." [r] (:units (first (:limit (dealing r))) 0))
(defn room-for "How much more they may promise now." [r] (max 0 (- (limit-of r) (max 0 (owes r)))))
(defn standing-of "What a planet is called for what it gave back, and its score." [r]
  (let [score (+ (.-e r) (word-weight r))]
    {:score score :name (:name (last (filter #(>= score (:from %)) (sort-by :from (:standing law)))))}))
(defn choices-for [r] (let [most (:most (first (:choices (dealing r))) 0)] (filter #(<= % most) (sort (map :units (:choice law))))))

(defn weigh-up "How much of their debt counts, now that something has changed. The rest is over the limit." [r]
  (let [now (owes r) was (.-ok r) ok (max 0 (min now (max was (min now (limit-of r)))))]
    (put! r ok ok q (cond (zero? ok) 0 (or (zero? was) (zero? (.-q r))) (js/Date.now) :else (.-q r)))))
(defn- note-down [r what n] (set! (.-h r) (.slice (.concat #js [#js [(js/Date.now) what n]] (.-h r)) 0 30)))

;; ---------- saying something ----------
(defn- my-line "The line of this device, or the one that rested longest if there are too many." [r]
  (let [line (.-line (open-book)) lines (arr (js/Set. (.map (.-m r) #(.-line %))))]
    (if (or (.includes lines line) (< (.-length lines) LINES))
      line
      (.-line (.reduce (.-m r) #(if (neg? (rank "t" %2 %1)) %2 %1))))))
(defn- put-down "One more sheet of mine on this line, with these numbers added. It takes the place of those before it." [r line p s f]
  (let [now (line-state (.-m r) line) others (.filter (.-m r) #(not= (.-line %) line)) o (totals (.-o r))
        t (reduce #(max %1 (.-t %2)) (seconds) (.-m r))
        next (put! now n (inc (.-n now)) t t p (+ (.-p now) p) s (+ (.-s now) s) f (+ (.-f now) f))]
    ;; What counts and how much room is left follow from the new numbers.
    (set! (.-m r) (.concat others #js [next]))
    (weigh-up r)
    (put! next ver (.-v (.-k (own-keys))) P (min TOP (.-p o)) S (min TOP (.-s o)) F (min TOP (.-f o)) room (room-for r) ok (.-ok r))
    (set! (.-m r) (.concat others #js [(read-sheet (write-sheet (.-a r) next))]))))
(defn- copy-of [r] (js/Object.assign #js {} r))
(defn- count-back "They gave back so much of what counted." [r n]
  (let [day (today) before (if (= (.-ed r) day) (.-et r) 0)
        counted (:units (first (:counts (decide [:returned {:units n :today before}]))) 0)]
    (put! r e (min TOP (+ (.-e r) counted)) ed day et (+ before counted) q (js/Date.now))))

(defn- say-units "Changes a copy of the row, signs it and keeps it. The new row, or nil if that cannot be." [address what n f]
  (let [r (copy-of (row-of address))]
    (when (and (int? n) (<= 1 n (:once (first (:trust law)))))
      (when-let [[p s l] (when (every? #(<= (+ n %) TOP) ((juxt :p :s :f) (js->clj (line-state (.-m r) (my-line r)) :keywordize-keys true))) (f r))]
        (when (pos? s) (count-back r s))
        (put-down r (my-line r) p s l)
        (note-down r what n)
        (when (keep-row r) r)))))
(defn promise-units
  "I got something from them. What they owe me goes first, as given back."
  [address n]
  (say-units address 1 n (fn [r] (let [back (max 0 (min n (owes r)))] [(- n back) back 0]))))
(defn settle-units "They gave back so much of what they owe." [address n]
  (say-units address 2 n (fn [r] (when (<= n (owes r)) [0 n 0]))))
(defn forgive-units "I let go of so much of what they owe." [address n]
  (say-units address 3 n (fn [r] (when (<= n (owes r)) [0 0 n]))))

(defn cross-out "What came over the limit goes back." [address]
  (let [r (copy-of (row-of address)) over (- (owes r) (.-ok r)) line (my-line r)]
    (when (and (pos? over) (<= (+ over (.-f (line-state (.-m r) line))) TOP))
      (put-down r line 0 0 over)
      (note-down r 3 over)
      (when (keep-row r) r))))

(defn choose-trust "How much they may owe me. True if it was kept." [address units]
  (let [r (copy-of (row-of address))]
    (put! r c units ct (js/Date.now))
    (keep-row (weigh-up r))))
(defn count-all "What came over the limit counts after all, because the player says so." [address]
  (let [r (copy-of (row-of address))]
    (when (pos? (- (owes r) (.-ok r)))
      (put! r ok (owes r) q (if (zero? (.-q r)) (js/Date.now) (.-q r)))
      (keep-row r))))
(defn choose-pot [units]
  (put! (open-book) pot units pt (js/Date.now))
  (save-book)
  (book-changed))

(defn my-sheets
  "What the other side should hold: my sheets, the last one up to date about them.
  Sheets under keys that were replaced are signed again. Nil if there was no room."
  [address]
  (let [r (weigh-up (copy-of (row-of address))) ver (.-v (.-k (own-keys))) o (totals (.-o r)) before (.-m r)]
    (doseq [line (arr (js/Set. (.map before #(.-line %))))]
      (when (.some before #(and (= (.-line %) line) (not= (.-ver %) ver))) (put-down r line 0 0 0)))
    (let [l (latest (.-m r))]
      (when-not (and l (= (.-P l) (min TOP (.-p o))) (= (.-S l) (min TOP (.-s o))) (= (.-F l) (min TOP (.-f o)))
                     (= (.-room l) (room-for r)) (= (.-ok l) (.-ok r)))
        (put-down r (my-line r) 0 0 0)))
    (when (or (identical? before (.-m r)) (keep-row r)) (.-m r))))

;; ---------- hearing something ----------
(defn- my-pk [] (.-pk (day-key)))
(defn take-sheets
  "Sheets that came from another device, with the key of the other planet and its
  version, which were proved before. Gives the row and what changed: news of
  theirs, more or less debt, and whether my own book was behind. Nil if nothing
  here is for us."
  [address key-version pk sheets]
  (let [me (.-address (own-keys)) mine-ver (.-v (.-k (own-keys)))
        r (copy-of (row-of address)) was (owes r) was-ok (.-ok r) o-was (.-o r) m-was (.-m r)
        most (if (stranger? r) 4 16)     ; sheets of theirs. An honest planet needs one for each of its devices
        fresh? (fn [list x] (not (identical? list (gather list x))))
        near? (fn [list x] (let [a (line-state list (.-line x))] (.every #js ["p" "s" "f"] #(<= (aget x %) (+ (aget a %) 1e6)))))]
    (doseq [x (.sort (.slice sheets 0 32) #(- (.-t %1) (.-t %2)))]
      (cond
        ;; What I signed myself and lost. Old keys do not count: whoever stole them could have signed it.
        (and (= (.-from x) me) (= (.-to x) address) (= (.-ver x) mine-ver) (fresh? (.-m r) x) (sheet-holds? x (my-pk)))
        (do (set! (.-m r) (gather (.-m r) x))
            (set! (.-ok r) (max (.-ok r) (.-ok x))))
        (and (= (.-from x) address) (= (.-to x) me) (= (.-ver x) key-version) (fresh? (.-o r) x) (near? (.-o r) x) (sheet-holds? x pk))
        (let [o (gather (.-o r) x)] (when (<= (.-length o) (max most (.-length (.-o r)))) (set! (.-o r) o)))))
    (let [theirs (not (identical? o-was (.-o r))) mine (not (identical? m-was (.-m r)))
          new-key (or (nil? (.-k r)) (not= (.-v (.-k r)) key-version))]
      (when new-key (set! (.-k r) #js {:v key-version :pk (base64 pk)}))
      (if-not (or theirs mine)
        (do (when (and new-key (.has (.-rows (open-book)) address)) (keep-row r))
            #js {:row r :theirs false :mine false :change 0 :counted 0})
        (do (weigh-up r)
            (let [change (- (owes r) was)]
              (when-not (zero? change) (note-down r (if (pos? change) 4 5) (js/Math.abs change)))
              (when (keep-row r)
                #js {:row r :theirs theirs :mine mine :change change :counted (- (.-ok r) was-ok)})))))))

;; ---------- a word about somebody ----------
(def REFERENCE 96)
(defn write-reference "Signed: this planet gave back so much to me." [r]
  (let [m (joined (head 6 0) world-mark (unspell (.-address (own-keys))) (unspell (.-a r)) (four (.-v (.-k (own-keys)))) (four (.-e r)) (four (seconds)) (four 0))]
    (joined m (sign (day-key) m))))
(defn read-reference [b]
  (when (and (= (.-length b) (+ REFERENCE SIGNATURE)) (starts? b (head 6 0)) (same? (.slice b 8 16) world-mark))
    #js {:b b :from (spell (.slice b 16 48)) :to (spell (.slice b 48 80)) :ver (four-at b 80) :e (four-at b 84) :t (four-at b 88)}))
(defn- reference-holds? [w pk] (valid? pk (.slice (.-b w) 0 REFERENCE) (.slice (.-b w) REFERENCE)))
(defn keep-word "What they say about me. I may show it to others." [address pk b]
  (let [w (read-reference b) r (copy-of (row-of address)) old (attempt (read-reference (from-base64 (.-w r))))]
    (when (and w (= (.-from w) address) (= (.-to w) (.-address (own-keys))) (or (nil? old) (> (.-t w) (.-t old))) (reference-holds? w pk))
      (set! (.-w r) (base64 b))
      (keep-row r))))
(defn weigh-word "What a planet that I dealt with says about the one at this address." [address b]
  (let [w (read-reference b) speaker (when w (row-of (.-from w)))]
    (when (and w (= (.-to w) address) (pos? (.-e speaker)) (.-k speaker) (= (.-v (.-k speaker)) (.-ver w)) (<= (.-t w) (+ (seconds) 86400))
               (reference-holds? w (from-base64 (.-pk (.-k speaker)))))
      (let [r (copy-of (row-of address)) old (.find (.-r r) #(= (aget % 0) (.-from w)))]
        (when (or (nil? old) (> (.-t w) (aget old 2)))
          (set! (.-r r) (.concat (.filter (.-r r) #(not= (aget % 0) (.-from w))) #js [#js [(.-from w) (.-e w) (.-t w)]]))
          (keep-row (weigh-up r)))))))

;; ---------- linked devices and files ----------
(defn row-mark [r] (check-sum (encode-text (js/JSON.stringify (plain-row r)))))
(defn book-mark "One number for the whole book." []
  (let [rows (rows-kept)]
    (when (nil? (.-mark book))
      (set! (.-mark book) (reduce (fn [h r] (bit-xor h (row-mark r))) (if (zero? (.-pt book)) 0 (check-sum (encode-text (str (.-pot book) (.-pt book))))) rows)))
    (.-mark book)))
(defn share-row [address] (plain-row (row-of address)))
(defn share-book "For a file. The line stays with this device, so a copy starts a line of its own." [id]
  (in-book id #(let [b (plain-book)] (js-delete b "line") b)))
(defn book-lists "Notes that say which rows of this planet's book are here." [id]
  (or (in-book id (fn []
                    (let [rows (.map (rows-kept) (fn [r] #js [(.slice (.-a r) 0 10) (row-mark r)])) n (max 1 (js/Math.ceil (/ (.-length rows) 35)))]
                      (js/Array.from #js {:length n} (fn [_ i] #js {:bk #js [i n (.slice rows (* i 35) (+ (* i 35) 35)) (.-pot book) (.-pt book)] :i id})))))
      #js []))
(defn adopt-rows "Rows from a linked device or from a file. Nothing gets lost, whichever is older. True if they brought news." [v]
  (let [me (.-address (me)) rows (list-of v #(read-row me %) ROWS)
        news (.filter rows (fn [r] (let [old (.get (.-rows (open-book)) (.-a r)) all (weigh-up (if old (merge-row old r) r))]
                                     (when (or (nil? old) (not= (row-mark all) (row-mark old))) (keep-row all)))))]
    (pos? (.-length news))))
(defn adopt-pot [pot pt]
  (when (> (whole pt 1e14) (.-pt (open-book))) (put! book pot (whole pot TOP) pt (whole pt 1e14)) (save-book) (say-changed) true))
(defn adopt-book "The promises of a planet, from a file." [id b]
  (when b (in-book id #(do (adopt-rows (.-rows b)) (adopt-pot (.-pot b) (.-pt b))))))
