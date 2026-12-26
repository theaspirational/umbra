;; SPDX-License-Identifier: MPL-2.0
(ns umbra.devices
  "Your devices: how they link, which of two planets goes on, the copy in a
  file, and the page where all of that is shown."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ now arr read-local save-local read-json plain some-text? tidy on root encode-text joined random-bytes]]
            [umbra.chain :as chain
             :refer [tally blank-tally keep-tally holds? overrule both lanes known open-lane close-lane seal tell whisper hail take-turn claim count-up keep-link progress same-sky? share-sky
                     send-square show-rest planet-now untouched? new-code read-code token nonce device-name settling start-load
                     last-state told]]
            [umbra.copy :refer [pack-all pack-home unpack shelf shelved pack-spare unpack-spare]]
            [umbra.estate :refer [become counters counts-of save-all read-record keep-record estate-letters hear-estate unheard show-estate]]
            [umbra.friends :refer [announce]]
            [umbra.growth :refer [adopt-growth growth-mark share-growth]]
            [umbra.home :refer [planet-of tame save-home]]
            [umbra.keys :refer [own own-keys keys-of address-of adopt-keys unproven? renew forget-spare mark-shown]]
            [umbra.lang :refer [min max round sets! put! attempt ceil]]
            [umbra.ledger :refer [in-book rows-kept row-mark book-mark share-row book-lists adopt-rows adopt-pot adopt-book]]
            [umbra.letters :as drawer :refer [adopt-allowed adopt-drawer adopt-letters letter-lists letter-count rows-unlike]]
            [umbra.met :refer [planets file-rows met-mark read-card read-invitation]]
            [umbra.names :as names :refer [adopt-names name-notes]]
            [umbra.panels :refer [panel opened closed text! hide! clear-input]]
            [umbra.passport :refer [announce-change show-met open-card]]
            [umbra.qr :refer [draw-code]]
            [umbra.radio :refer [connected?]]
            [umbra.sky :refer [remember save-relics]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [wealth]]
            [umbra.state :refer [home others shards cargo light target homing visible coarse forgetful link gone queue resting?]]
            [umbra.talk :refer [close-talk]]
            [umbra.vault :refer [node choose-node read-node node-open?]]
            [umbra.visit :refer [my-card]]))

(defonce other-file (fn [_text] false))  ; a promise in a file, see deal.cljs
(defonce offer nil)                      ; a planet that may take the place of this one
(defonce choice nil)                     ; the same from a device that is being linked
(defonce pair nil)                       ; a code that waits for the other device
(defonce ^:private answered -1e5)
(defonce ^:private asked-proof -1e5)
(defonce ^:private proofs (js/Map.))     ; pieces of the proofs of key changes, as they come in, by planet
(defonce ^:private letters #js [])       ; notes that wait for their turn
(defonce ^:private spares (js/Map.))     ; spare keys from files, by the id of the planet
(defonce ^:private spare-out false)      ; it was saved to a file a moment ago
(defonce ^:private sure false)           ; new keys were asked for once
(defonce ^:private knocking nil)
(defonce copy-note (fn [] ""))            ; when the node got our last copy, see stores.cljs
(declare carry show-node show-chain leave settle-with move-in join)

(def ^:private no-room "There is no room here to keep your present planet, so ")

;; ---------- one planet takes the place of another ----------
(defn- replace-home
  "Another planet comes home. The present one waits among yours. If it is the same
  planet, one copy has to go: to the shelf, if aside says that it holds something
  of its own. False if there is no room, and then nothing has changed."
  [planet more aside]
  (and (or (not aside) (not= (.-id planet) (.-id home)) (shelved (shelf)))
       (become planet more)))

(defn move-in "A file or a planet from the shelf. Without room for what is here nothing happens at all." []
  (if (.-chain offer)
    (settle-with choice true)
    (let [o offer
          linked (and link (not (.-fresh link)) (not gone))
          aside (not (untouched?))]
      (set! offer nil)
      (if-not (replace-home (.-planet o) {:k (.-keys o) :y (some-> (.-counts o) counts-of) :rows (.-friends o) :chosen true} aside)
        (carry "This browser has no room to keep your present planet, so nothing has changed.")
        (do
          (save-local "shelf" (js/JSON.stringify (.filter (shelf) #(not= % (.-text o)))))
          (when linked                   ; linked devices follow
            (take-turn)
            (set! chain/settling 0))
          (file-rows (.-friends o))
          (adopt-book (.-id home) (.-promises o))
          (adopt-drawer (.-id home) (.-quiet o))
          (adopt-names (.-id home) (.-names o))
          (doseq [r (.-more o)]
            (adopt-keys (.. r -p -id) (.-k r) false)
            (when-let [record (read-record r)] (keep-record record true))
            (adopt-book (.. r -p -id) (.-b r))
            (adopt-drawer (.. r -p -id) (.-l r))
            (adopt-names (.. r -p -id) (.-m r)))
          (doseq [n (.-relics o)] (remember n))
          (save-relics)
          (adopt-growth (.-growth o))
          (save-all)
          (when link (share-sky))
          (panel)
          (set! light 0.7)
          (say-line (str (.-name home) (let [n (.-length (.-more o))] (cond (= n 1) " and another planet are here" (pos? n) (str " and " n " more planets are here") :else " is here"))) 3)
          (chord 262 #js [0 4 7 12 16] 1.4 0.09))))))

(defn propose [o] (set! offer o) (if (untouched?) (move-in) (carry)))

;; ---------- the page ----------
(defn- describe [id p when-saved]
  (let [at (.-at p)]
    (text! id (str (.-name p) "\n◆ " (+ (.-shards p) (.-spent p)) " light gathered, " (.-shards p) " left\nArmour " (.-arm p)
                   " · " (inc (.-used p)) (if (pos? (.-used p)) " familiars" " familiar")
                   (when (array? at) (str "\n" (aget at 0) " light on the way"))
                   when-saved))))

(defn- shelf-button [text]
  (attempt
   (let [o (unpack text) p (.-planet o) b (js/document.createElement "button")]
     (set! (.-textContent b) (str "Bring back " (.-name p) " · ◆ " (+ (.-shards p) (.-spent p))))
     (set! (.-onclick b) #(propose o))
     b)))

(defn- own-ids [] (.concat #js [(.-id home)] (arr (.keys others))))
(defn- spare-of "The spare key of one of your planets, or \"\" if it is not here." [id]
  (or (.get spares id) (some-> (keys-of id) .-s) ""))
(defn- show-keys "What this device can do about lost keys." []
  (let [none (= (.-s (.-k (own-keys))) "")]
    (hide! "spareOut" none)
    (hide! "spareGone" (not none))
    (text! "spareOut" (if spare-out "The file is safe. Remove the key here" "Take the spare key out"))
    (text! "newKeys" (if sure "Tap again: old copies lose their word" "Give new keys"))
    (text! "spareOf" (.-name home))
    (hide! "alone" (zero? (.-size others)))
    (set! (.-disabled ($ "newKeys")) (.every (own-ids) #(= (spare-of %) "")))))

(defn carry "Shows the page Your devices, with a line about what just happened."
  ([] (carry ""))
  ([line]
   (text! "carried" line)
   (hide! "pick" offer)
   (hide! "back" offer)
   (hide! "swap" (not offer))
   (when offer
     (let [p (.-planet offer) linking (.-chain offer)]
       (save-home)
       (text! "source" (if linking "On your other device" "In the file"))
       (text! "after" (cond
                        (= (.-id p) (.-id home)) (if linking
                                                   "Two copies of one planet. Both devices will play the one you choose, the other copy waits on this screen. Relics add up."
                                                   "A copy of the planet you have. Your present copy will wait on this screen and can come back. Relics add up.")
                        linking "You keep both planets. Choose the one to fly from now, the other one waits under Your planets. Relics add up."
                        :else "It joins your planets, and you fly from it. Your present planet waits under Your planets. Relics add up."))
       (text! "take" (cond (= (.-id p) (.-id home)) "Replace" linking "The other one" :else "Take it in"))
       (text! "keep" (if (or linking (= (.-id p) (.-id home))) "Keep mine" "Not now"))
       (describe "mine" (planet-now) "")
       (describe "theirs" p (when-not linking
                              (str (let [n (.-length (.-more offer))] (cond (= n 1) "\nand another planet" (pos? n) (str "\nand " n " more planets")))
                                   "\nSaved " (.toLocaleString (js/Date. (.-saved offer)) "en" #js {:dateStyle "medium" :timeStyle "short"}))))
       (hide! "older" (or linking (not= (.-id p) (.-id home)) (>= (+ (.-shards p) (.-spent p)) (wealth))))))
   (show-keys)
   (show-node)
   (.apply (.-replaceChildren ($ "shelf")) ($ "shelf") (.filter (.map (shelf) #(shelf-button %)) some?))
   (show-chain)))

(defn ^:async receive "A file somebody opened or dropped here." [file]
  (when file
    (try
      (when (> (.-size file) 6e6) (throw (js/Error.)))
      (let [a (js/Uint8Array. (await (.arrayBuffer file)))
            sky (= (.decode plain (.slice a 0 9)) "umbra/m1/")
            text (if sky "" (.decode plain a))
            o (unpack-spare text)]
        (cond
          sky (carry "This file holds only stars, and the game has none any more. Nothing has changed.")
          (other-file text) nil
          (nil? o) (propose (unpack text))
          (.some (own-ids) #(= (.-g o) (some-> (keys-of %) .-g)))
          (do (.set spares (.find (own-ids) #(= (.-g o) (some-> (keys-of %) .-g))) (.-s o))
              (carry "Here is the spare key. If a device was lost, choose Give new keys."))
          :else (carry (str "This spare key belongs to another planet: " (tidy (.slice (js/String (.-name o)) 0 16))))))
      (catch :default e
        (set! offer nil)
        (carry (if (:for-people (ex-data e))
                 (.-message e)
                 "This is not a planet from this game, or the file is damaged. Nothing has changed."))))))

(defn ^:async hand "The share sheet on a phone, a download elsewhere." [file done]
  (let [shared (when (and coarse js/navigator.canShare (attempt (.canShare js/navigator #js {:files #js [file]})))
                 (try (await (.share js/navigator #js {:files #js [file]})) true
                      (catch :default e (= (.-name e) "AbortError"))))]
    (when-not shared
      (let [a (js/document.createElement "a") url (js/URL.createObjectURL file)]
        (put! a href url, download (.-name file))
        (.click a)
        (js/setTimeout #(js/URL.revokeObjectURL url) 30000)
        (say-line done 3)))))

;; ---------- news from another device ----------
(defn- give-up "Someone else flies now." []
  (clear-input)
  (sets! target nil, homing nil)
  (when (connected?) (announce true))
  (close-talk)
  (show-rest))

(defn- choose "The first meeting: two planets, and one of them goes on." [S]
  (cond
    (untouched?) (settle-with S true)
    (pos? (.-b S)) (settle-with S false)
    :else (do (set! choice S)
              (if (and offer (.-chain offer))
                (set! (.-planet offer) (.-p S))
                (do (panel "carry")
                    (set! offer #js {:chain true :planet (.-p S)})
                    (carry))))))

(defn- share-met "The planets you know, a few to a note." []
  (let [rows (arr (.values planets))]
    (dotimes [i (ceil (/ (.-length rows) 6))] (.push letters #js {:f (.slice rows (* i 6) (+ (* i 6) 6)) :i (.-id home)}))))
(defonce ^:private pieces-out #js [])    ; [id bytes], a book of promises on its way
(defonce ^:private shared-at -1e5)
(defonce ^:private owed false)           ; another device has other planets, or other copies of them
(defn- share-estate "Your planets that wait, unless the other device has the same." [number]
  (when (int? number) (set! owed (not= number (chain/estate-mark))))
  (when (and owed (zero? (.-length letters)) (zero? (.-length pieces-out)) (> (- (now) shared-at) 1500))
    (sets! shared-at (now), owed false)
    (.push.apply letters letters (estate-letters))))
(defn- share-proof "The proof of a key change, in pieces that look like any other note." [id]
  (let [u (or (some-> (keys-of id) .-u) "") n (ceil (/ (count u) 900))]
    (dotimes [i n] (.push letters #js {:c #js [i n (.slice u (* i 900) (+ (* i 900) 900))] :i id}))))
(defn- hear-piece [id [i n text]]
  (when (and (int? i) (int? n) (<= 0 i) (< i n 20) (string? text) (unproven? id))
    (let [proof (.get proofs id) proof (if (and proof (= (.-length proof) n)) proof (js/Array. n))]
      (.set proofs id proof)
      (aset proof i text)
      (when (= (.-length (.filter proof some?)) n)
        (.delete proofs id)
        (adopt-keys id (js/Object.assign #js {} (keys-of id) #js {:u (.join proof "")}) false)))))
(defn- hear-keys "Two linked devices settle on the same keys for their planet." [S]
  (when (and (.-k S) (= (.-id (.-p S)) (.-id home)))
    (when (adopt-keys (.-id home) (.-k S) false) (own-keys))))
(defn- mine? [id] (or (= id (.-id home)) (.has others id)))
(defn take-news "The list of planets you know has grown." [] (show-met))
;; Promises are too long for a note, so they travel in pieces that look like a square.
(defonce ^:private pieces-in (js/Map.))
(defonce ^:private lists-in (js/Map.))   ; what others have, by planet, as it comes in
(defonce ^:private listed (js/Map.))     ; when we last said it
(defonce ^:private to-list (js/Set.))    ; planets whose list somebody waits for
(defonce ^:private said-mark nil)        ; the number of the book at home that the others heard last
(defn- on-the-way? "Is a part of this book still to be sent?" [id] (.some pieces-out #(= (aget % 0) id)))
(defn- share-list "Which rows of a planet's book are here, so that the others send what differs." [id] (.add to-list id))
(defn- send-lists "Not too often, but nobody is forgotten." []
  (doseq [id (arr to-list)]
    (when (> (- (now) (or (.get listed id) -1e5)) 6000)
      (.delete to-list id)
      (.set listed id (now))
      (.push.apply letters letters (book-lists id)))))
(defn- say-marks "Whoever has another book, or other planets, says what they have." []
  (set! said-mark (book-mark))
  (.push letters #js {:e (chain/estate-mark) :q said-mark :i (.-id home) :g (chain/letters-mark) :nk (chain/names-mark)}))
(defn- compare-books [q] (when (and (some? q) (not= q (book-mark)) (not (on-the-way? (.-id home)))) (share-list (.-id home))))
(defn- send-pages "Something about a planet, in pieces of 512 bytes." [id more]
  (let [text (encode-text (js/JSON.stringify (js/Object.assign #js {:me (address-of (keys-of id))} more))) n (ceil (/ (.-length text) 512)) mark (aget (random-bytes 1) 0)]
    (when (< n 256)
      (dotimes [i n]
        (let [b (js/Uint8Array. 516)]
          (.set b #js [3 mark i n])
          (.set b (.subarray text (* i 512) (* (inc i) 512)) 4)
          (.push pieces-out #js [id b]))))))
(defn- share-page "One row of the present book." [id r] (send-pages id #js {:row (share-row (.-a r))}))

;; Private messages go the same way. Older editions pass over the field mail.
(defonce ^:private mail-in (js/Map.))    ; lists of letters, by planet, as they come in
(defonce ^:private mail-said -1e5)       ; when we last said ours
(defonce ^:private mail-owed false)
(defn- compare-mail [g] (when (and (int? g) (not= g (chain/letters-mark))) (set! mail-owed true)))
(defn- send-mail "A long conversation goes in parts. Each part can be joined by itself." [id r]
  (dotimes [i (max 1 (ceil (/ (.-length (.-m r)) 20)))]
    (send-pages id #js {:mail (js/Object.assign #js {} r #js {:m (.slice (.-m r) (* i 20) (* (inc i) 20))} (if (zero? i) #js {} #js {:g #js [] :e #js []}))})))
(defonce ^:private mail-pause 6000)      ; grows while the devices do not come to the same
(defonce ^:private mail-last 0)
(defn- say-mail "What is here, when another device has something else." []
  (when (and mail-owed (> (- (now) mail-said) mail-pause) (zero? (.-length pieces-out)) (zero? (.-length letters)))
    (let [mine (chain/letters-mark)] (sets! mail-pause (if (= mine mail-last) (min 6e5 (* 2 mail-pause)) 6000), mail-last mine))
    (sets! mail-owed false, mail-said (now))
    (.push.apply letters letters (letter-lists))))
(defn- hear-mail-list [[id i n rows on ot]]
  (when (and (string? id) (mine? id) (int? i) (int? n) (<= 0 i) (< i n 20) (array? rows))
    (adopt-allowed id on ot)
    (let [old (.get mail-in id) all (if (and old (= (.-length old) n)) old (js/Array. n))]
      (.set mail-in id all)
      (aset all i rows)
      (when (= n (.-length (.filter all some?)))
        (.delete mail-in id)
        (let [theirs (js/Map. (.flat all)) unlike (rows-unlike id theirs)]
          (when-not (on-the-way? id) (doseq [r unlike] (send-mail id r)))
          ;; They have to hear what is missing here.
          (when (or (pos? (.-length unlike)) (> (.-size theirs) (letter-count id))) (set! mail-owed true)))))))
(set! drawer/letters-told
      (fn [id r]
        (when (and link (not (.-fresh link)) (not (resting?)) (keys-of id))
          (if r (send-mail id r) (set! mail-owed true)))))

;; Names and friends are short, so they go as notes.
(defonce ^:private names-owed false)
(defonce ^:private names-said -1e5)
(defonce ^:private names-pause 3000)     ; grows while the devices do not come to the same
(defonce ^:private names-last 0)
(defn- compare-names [n] (when (and (int? n) (not= n (chain/names-mark))) (set! names-owed true)))
(defn- say-names "All of it, and at the end the number that should come out." []
  (when (and names-owed (> (- (now) names-said) names-pause) (zero? (.-length letters)))
    (let [mine (chain/names-mark)]
      (sets! names-pause (if (= mine names-last) (min 6e5 (* 2 names-pause)) 3000), names-last mine, names-owed false, names-said (now))
      (.push.apply letters letters (.concat (name-notes nil) #js [#js {:nk mine}])))))
(set! names/names-told #(when (and link (not (.-fresh link)) (not (resting?))) (.push.apply letters letters (name-notes %))))
(defn- hear-list [id [i n rows pot pt]]
  (when (and (int? i) (int? n) (<= 0 i) (< i n 8) (array? rows))
    (in-book id #(adopt-pot pot pt))
    (let [old (.get lists-in id) all (if (and old (= (.-length old) n)) old (js/Array. n))]
      (.set lists-in id all)
      (aset all i rows)
      (when (= n (.-length (.filter all some?)))
        (.delete lists-in id)
        (when-not (on-the-way? id)
          (let [theirs (js/Map. (.flat all))]
            (in-book id #(doseq [r (rows-kept)] (when (not= (.get theirs (.slice (.-a r) 0 10)) (row-mark r)) (share-page id r))))))
        (share-list id)))))
(set! chain/hear-page
      (fn [b]
        (when (and link (not (.-fresh link)) (not gone))
          (let [mark (aget b 1) i (aget b 2) n (aget b 3) old (.get pieces-in mark) all (if (and old (= (.-length old) n)) old (js/Array. n))]
            (.set pieces-in mark all)
            (when (< i n) (aset all i (.slice b 4)))
            (when (= n (.-length (.filter all some?)))
              (.delete pieces-in mark)
              (attempt (let [o (js/JSON.parse (.replace (.decode plain (apply joined all)) (js/RegExp. "\\u0000+$") ""))
                             id (.find (own-ids) #(when-let [k (keys-of %)] (= (.-me o) (address-of k))))]
                         (when (and id (.-row o)) (in-book id (fn [] (adopt-rows #js [(.-row o)]))))
                         (when (and id (.-mail o)) (adopt-letters id (.-mail o))))))))))
(defn- hear-note "What comes without the planet at home." [S]
  (let [id (if (string? (.-i S)) (.-i S) (.-id home))
        ;; Before 4.8 a device had one list of friends for all planets. It must not join two of yours.
        clear (or (.-i S) (zero? (.-size others)))]
    (if (hear-estate S)
      (show-estate)
      (when (and (.-f S) clear) (when (file-rows (.-f S)) (show-met))))
    (when (= id (.-id home)) (compare-books (.-q S)))
    (when (and (array? (.-bk S)) clear (mine? id)) (hear-list id (.-bk S)))
    (share-estate (.-e S))
    (compare-mail (.-g S))
    (when (array? (.-gl S)) (hear-mail-list (.-gl S)))
    (when (array? (.-nm S)) (adopt-names (aget (.-nm S) 0) (.slice (.-nm S) 1)))
    (compare-names (.-nk S))
    (when (and (.-c S) (mine? id)) (hear-piece id (.-c S)))
    (when (and (.-need S) (mine? id) (zero? (.-length letters))) (share-proof id))))

(defonce ^:private asked nil)            ; what is to be answered as soon as it is not too often
(defn- answer [S]
  (if (< (- (now) answered) 400)
    (set! asked S)
    (let [differ (not (same-sky? S))]
      (sets! answered (now), asked nil)
      (tell #js {:full (if differ 1 0)})
      (when differ (share-sky)))))

(defn- count-of [counts id] (or (aget counts id) 0))

(defn- weigh
  "Two copies of a planet: is theirs newer than ours, and did both fly apart?"
  [S theirs {:keys [w l]}]
  (let [ids (into (set (js/Object.keys theirs)) (js/Object.keys (.-vec link)))
        more (some #(> (count-of theirs %) (count-of (.-vec link) %)) ids)
        less (some #(< (count-of theirs %) (count-of (.-vec link) %)) ids)
        apart (and more less)
        later (or (> w (.-when link)) (and (= w (.-when link)) (> (.-d S) (.-id link))))]
    {:ids ids :less less :apart apart
     :take (cond apart later
                 more true
                 less false
                 :else (and (or (> l (.-leg link)) (and (= l (.-leg link)) (> w (.-when link))))
                            (or (not= (.-holder link) (.-id link)) (pos? settling))))}))

(defn- count-as [counts m] (keep-tally (js/Object.assign (blank-tally (.-id home)) counts #js {:m m})))
(defn- hear-planet "Another linked device says what it knows." [S was]
  (let [p (planet-of (.-p S))
        theirs (counters (.-v S))
        loaded (and (not was) (zero? settling) (pos? cargo)) ; a load on the way is worth keeping too
        t (tame (.-t S) 1e14) w (tame (.-w S) 1e14) l (tame (.-l S) 1e14)]
    (when (or (> t (.-turn link)) (and (= t (.-turn link)) (> (.-h S) (.-holder link))))
      (put! link turn t, holder (js/String (.-h S)))
      (set! chain/settling 0))
    (let [{:keys [ids less apart take]} (weigh S theirs {:w w :l l})
          id (.-id link)
          ;; The later flight remembers which counts it overruled, so that their device
          ;; knows its own flight is not in here, even if it never hears of the argument.
          over (when (.-u S) (aget (.-u S) id))
          own (count-of (.-vec link) id)
          y (when (.-y S) (counts-of (.-y S)))
          same (= (.-id p) (.-id home))
          overruled (and over (< (aget over 0) own) (<= own (aget over 1)) (> own (or (.-safe link) -1)))]
      (cond
        take (put! link vec theirs, over (or (.-u S) #js {}), safe (count-of theirs id))
        apart (doseq [k ids]
                (let [a (count-of theirs k) b (count-of (.-vec link) k)]
                  (when (> a b) (aset (.-over link) k #js [b a]) (aset (.-vec link) k a)))))
      (let [equal (= (progress p (.-shards p)) (progress))
            other (and take same (not equal) (or apart overruled loaded (and y (not (holds? y tally)))))]
        (cond
          (not (and same y)) nil
          equal (count-as (both tally y) (progress))
          (and apart (not take)) (count-as (overrule tally y) (.-m tally)))
        (if (and take (not (replace-home p {:k (.-k S) :y y :echo (not (or loaded apart))} other)))
          (leave (str no-room "this device has left."))
          (do
            (when take
              (put! link leg l, when w, mark (progress))
              (set! chain/settling 0)
              (save-all)
              (cond other (say-line "Your other flight was later · this planet is on the shelf" 5)
                    (resting?) nil
                    (not same) (say-line (str "Your last flight was from " (.-name home)) 3)
                    :else (say-line (str "Caught up with " (.-name (aget (.-peers link) (.-d S)))) 2.4)))
            (when (and (resting?) (not was)) (give-up))
            (keep-link)
            (show-rest)
            (show-chain)
            (hear-keys S)
            (show-estate)
            (when (= (.-id p) (.-id home))
              (when (and (some? (.-m S)) (or (not= (.-m S) (met-mark)) (and (some? (.-j S)) (not= (.-j S) (chain/guests-mark)))) (zero? (.-length letters))) (share-met))
              (compare-books (.-q S)))
            (compare-mail (.-g S))
            (compare-names (.-nk S))
            ;; What guests need is not part of the older numbers.
            (share-estate (if (and (some? (.-j S)) (not= (.-j S) (chain/guests-mark))) -1 (.-e S)))
            (when (or (.-ask S) (and less (not take))) (answer S))
            (when (and (pos? (.-full S)) (not (same-sky? S))) (share-sky))))))))

(defn- hear-growth
  "Experience and skills join in like relics. If something is here that the other
  device does not have, it hears of it. One before 4.22 says nothing about them and
  passes over what it hears." [S]
  (when-let [up (.-up S)]
    (adopt-growth up)
    (when (not= (js/JSON.stringify (share-growth up)) (js/JSON.stringify (share-growth)))
      (when (zero? (.-length (.filter letters #(.-up %)))) (.push letters #js {:up (share-growth)})))))

(defn end-pair [] (when pair (close-lane (.-code pair)) (set! pair nil) (show-chain)))

(defn hear-state [S]
  (let [from (.-d S)]
    (when (and link (not gone) (string? from) (not= from (.-id link)) (.test (js/RegExp. "^[a-z0-9]{8}$") from))
      (if (.-bye S)
        (do (js-delete (.-peers link) from) (keep-link) (show-chain))
        (do
          (when (and (array? (.-r S)) (choose-node (read-node (aget (.-r S) 0)) (tame (aget (.-r S) 1) (js/Date.now)))) (show-node))
          (when (or (< (count (js/Object.keys (.-peers link))) 16) (aget (.-peers link) from))
            (aset (.-peers link) from #js {:name (.slice (tidy (js/String (.-n S))) 0 12)
                                           :at (if (.-a S) (min (js/Date.now) (tame (.-a S) 1e14)) (js/Date.now))}))
          (when (and pair (= (.-guest pair) from)) (end-pair))
          (when-not (.-fresh link) (hear-growth S))
          (if-not (.-p S)
            (do (keep-link) (show-chain) (when-not (.-fresh link) (hear-note S) (when (.-ask S) (answer S))))
            (let [was (resting?)]
              (when (and (not was) (not (.-fresh link))) (save-home))
              (if (.-fresh link)
                (choose (js/Object.assign #js {} S #js {:p (planet-of (.-p S)) :v (counters (.-v S))}))
                (hear-planet S was)))))))))

(defn keep-up "Called about ten times a second." []
  (when (and pair (> (now) (.-until pair))) (end-pair))
  (when (and link (not gone) (connected?))
    (when (and (not (.-fresh link)) (> (- (now) asked-proof) 5000))
      (set! asked-proof (now))
      (doseq [id (own-ids) :when (unproven? id)] (whisper #js {:need 1 :i id}))
      (.push.apply letters letters (.splice unheard 0)))
    (when-not (.-fresh link)
      (when (and asked (>= (- (now) answered) 400)) (answer asked))
      (send-lists)
      (say-mail)
      (say-names)
      ;; A device that rests may have signed something just before, or got a row from a third one.
      (when (and (not= said-mark (book-mark)) (zero? (.-length letters)) (zero? (.-length pieces-out))) (say-marks))
      (share-estate nil))
    (cond (.-fresh link) nil
          (pos? (.-length pieces-out))
          (do (seal (.-code link) (aget (.shift pieces-out) 1))
              ;; Whoever got it has more now, and maybe more than we have.
              (when (zero? (.-length pieces-out)) (say-marks)))
          (pos? (.-length letters)) (whisper (.shift letters))
          (pos? (.-size queue)) (send-square))
    (let [silent (- (now) last-state)]
      (cond
        (.-fresh link) (when (> silent 2500) (hail))
        (and (not (resting?)) (not (.-hidden js/document)) (> silent 1e4))
        (do (set! chain/last-state (now))
            (save-home)
            (when (not= told (js/JSON.stringify #js [(planet-now) (.-turn link) (book-mark) (chain/letters-mark) (chain/names-mark) (growth-mark)])) (tell)))))))

;; ---------- linking ----------
(defn settle-with "The choice is made: this device flies from the planet here, or from theirs." [S theirs]
  (sets! choice nil, offer nil)
  (let [p (.-p S) other (not (untouched?))
        aside (and other (not= (progress p (.-shards p)) (progress)))]
    (if (and theirs (not (replace-home p {:k (.-k S) :y (when (.-y S) (counts-of (.-y S)))} aside)))
      (leave (str no-room "nothing has changed."))
      (do
        (js-delete link "fresh")
        (adopt-growth (.-up S))
        (put! link vec (.-v S), turn (tame (.-t S) 1e14), holder (js/String (.-h S)))
        (if theirs
          (set! (.-over link) (or (.-u S) #js {}))
          (do (set! (.-over link) #js {})
              (doseq [[k n] (js/Object.entries (.-v S))] (aset (.-over link) k #js [-1 n]))
              (count-up)))
        (put! link mark (progress), leg (tame (.-l S) 1e14), when (if theirs (tame (.-w S) 1e14) (js/Date.now)))
        (claim)
        (set! (.-safe link) (count-of (.-vec link) (.-id link)))
        (keep-link)
        (save-all)
        (panel)
        (share-sky)
        (hail)
        (share-estate -1)
        (set! light 0.7)
        (say-line (str "Linked · " (.-name home) (when (and theirs other) " · your other planet is safe")) 4)
        (bell 523 0.8)
        (bell 784 1.2 0.12)))))

(defn- can-link? [] (some? js/crypto.subtle))
(def ^:private needs-https "Linking needs a secure https address.")
(defn- new-link [code id more]
  (js/Object.assign #js {:code code :id id :turn 0 :holder "" :vec #js {} :leg 0 :when 0 :mark 0 :over #js {} :peers #js {}} more))

(defn ^:async start-pair "Shows a code that works once and is not the secret itself." []
  (if-not (can-link?)
    (carry needs-https)
    (do
      (when-not link
        (set! link (new-link (new-code) (token 8) #js {:when (js/Date.now)}))
        (await (open-lane (.-code link) #(hear-state %)))
        (set! (.-mark link) (progress))
        (take-turn))
      (end-pair)
      (let [code (new-code)]
        (set! pair #js {:code code :until (+ (now) 6e5)})
        (await (open-lane code
                          (fn [m]
                            (when (and pair (= (.-code pair) code) (string? (.-hi m)) (not= (.-hi m) (.-id link)))
                              (when-not (.-guest pair) (set! (.-guest pair) (.-hi m)))
                              (when (= (.-guest pair) (.-hi m)) (seal code #js {:go (.-code link)}))))))
        (show-chain)))))

(defn ^:async join "The other side: knocks with a code until the secret comes back." [code]
  (cond
    (not (can-link?)) (carry needs-https)
    (and pair (= (.-code pair) code)) nil
    :else
    (let [id (token 8)
          knock #(seal code #js {:hi id})
          waiting? #(and pair (= (.-code pair) code))]
      (when link (await (leave)))
      (js/clearInterval knocking)
      (set! pair #js {:code code :until (+ (now) 6e5) :guestSide true})
      (panel "carry")
      (await (open-lane code
                        (^:async fn [m]
                          (let [secret (if (string? (.-go m)) (read-code (.-go m)) "")]
                            (when (and (some-text? secret) (waiting?))
                              (js/clearInterval knocking)
                              (end-pair)
                              (set! link (new-link secret id #js {:fresh 1}))
                              (keep-link)
                              (await (open-lane secret #(hear-state %)))
                              (show-chain)
                              (hail))))))
      (set! knocking (js/setInterval #(if (and (waiting?) (< (now) (.-until pair))) (knock) (js/clearInterval knocking)) 1500))
      (knock)
      (show-chain))))

(defn ^:async leave
  ([] (leave ""))
  ([why]
   (end-pair)
   (when link
     (let [old (.-code link)]
       (await (tell #js {:bye 1}))
       (set! link nil)
       (close-lane old)
       (save-local "link" "")))
   (.clear queue)
   (doseq [m [pieces-in lists-in listed to-list proofs mail-in]] (.clear m))
   (sets! letters #js [], pieces-out #js [])
   (set! chain/settling 0)
   (sets! choice nil, offer nil)
   (show-rest)
   (cond (= visible "carry") (carry why)
         (not= why "") (say-line why 5))))

(defn ^:async change-keys "A device was lost, and it held all your planets: their keys stop to count." []
  (let [ids (own-ids) name-of #(if (= % (.-id home)) (.-name home) (.. (.get others %) -p -name))]
    (set! sure false)
    (when (.some ids #(not= (spare-of %) ""))
      ;; The lost device may be linked, so the link goes first.
      (when (or link pair) (await (leave)))
      (let [done? #(and (not= (spare-of %) "") (attempt (renew % (spare-of %))))
            done (.filter ids done?) left (.filter ids #(not (.includes done %)))]
        (.clear spares)
        (when (.includes done (.-id home)) (announce-change))
        (carry (str (when (pos? (.-length done))
                      (str (.join (.map done name-of) ", ") (if (= (.-length done) 1) " has" " have")
                           " new keys. Link your other devices again and save a new copy. Pilots who know your planet will not believe the old keys."))
                    (when (pos? (.-length left))
                      (str (when (pos? (.-length done)) " ") "Nothing has changed for " (.join (.map left name-of) ", ")
                           ". Open the file with its spare key, then do this again."))))))))

(defn- take-spare-out "First into a file, and only then away from here." []
  (if spare-out
    (do (set! spare-out false)
        (forget-spare)
        (tell)
        (carry "The spare key is only in your file now. Copies of the planet that you saved before still hold it."))
    (do (hand (js/File. #js [(pack-spare (.-name home) (.-k (own-keys)))] "umbra-spare-key.txt" #js {:type "text/plain"}) "Spare key saved to a file")
        (set! spare-out true)
        (show-keys))))

(defn page-link "The address of the page the player sees, or the public one." [code]
  (let [here (attempt (let [u (js/URL. js/parent.location.href)]
                        (when (.test (js/RegExp. "^https?:$") (.-protocol u)) (str (.-origin u) (.-pathname u)))))]
    (str (or here "https://theaspirational.github.io/umbra/") "#" code)))

(defn take-hash "A scanned code opens the game with the code after #. It leaves the address at once." []
  (let [code (reduce (fn [code w]
                       (or (attempt (let [hash (.. w -location -hash) c (read-code hash) c (if (= c "") (str (read-card hash) (read-invitation hash)) c)]
                                      (when (not= c "")
                                        (.replaceState (.-history w) nil "" (str (.. w -location -pathname) (.. w -location -search)))
                                        c)))
                           code))
                     "" [js/window (.-parent js/window)])]
    (when (not= code "")
      (cond
        (>= (count code) 52) (open-card (.slice code 0 52) (.slice code 52))
        link (do (panel "carry") (carry "This device is linked already. Leave first, then open the code again."))
        :else (do (panel "carry")
                  (set! (.-value ($ "joinCode")) code)
                  (carry "A code to link this device was opened. Tap Link only if you got it from a device of your own: from then on the two share your planets, their keys and your messages."))))))

(defn show-node "What the node has, on the page Your devices." []
  (when (= visible "carry")
    (when-not (identical? js/document.activeElement ($ "nodeUrl")) (set! (.-value ($ "nodeUrl")) node))
    (text! "nodeNote" (cond (= node "") "No node. Copies go only between devices that are open."
                            (node-open?) (str "Connected to " (.-host (js/URL. node)) (copy-note))
                            :else (str "Looking for " (.-host (js/URL. node)) "…")))))

(defn- ago [t]
  (let [m (round (/ (- (js/Date.now) t) 6e4))]
    (cond (< m 2) "just now" (< m 90) (str m " min ago") (< m 2880) (str (round (/ m 60)) " h ago") :else (str (round (/ m 1440)) " days ago"))))

(defn- member-row [name state]
  (let [row (js/document.createElement "div") b (js/document.createElement "b") s (js/document.createElement "span")]
    (set! (.-textContent b) name)
    (set! (.-textContent s) state)
    (.append row b s)
    row))

(defn show-chain []
  (when (= visible "carry")
    (let [fresh (and link (.-fresh link))
          showing (and pair (not (.-guestSide pair)))
          state (fn [id at] (cond (= id (.-holder link)) "flying" at (ago at) :else "resting"))]
      (hide! "chain" (or (not link) fresh pair))
      (hide! "unlinked" link)
      (hide! "forgetful" (or (not forgetful) link))
      (hide! "leave" (not (or link pair)))
      (text! "leave" (if pair "Cancel" "Leave"))
      (.apply (.-replaceChildren ($ "members")) ($ "members")
              (to-array (when link
                          (cons (member-row (str (device-name) " (this one)") (state (.-id link) nil))
                                (map (fn [[id p]] (member-row (.-name p) (state id (.-at p)))) (js/Object.entries (.-peers link)))))))
      (hide! "pairing" (not (or pair fresh)))
      (hide! "qr" (not showing))
      (hide! "spoken" (not showing))
      (hide! "addDevice" (or pair fresh))
      (hide! "codeForm" (or pair link))
      (text! "pairNote"
             (cond (not (connected?)) "Looking for the servers…"
                   showing "Point the camera of your other device at this, or choose I have a code there. It works once, for ten minutes."
                   :else "Looking for your other device. Keep the game open on both."))
      (when (and showing (not= (.-shown ($ "spoken")) (.-code pair)))
        (set! (.-shown ($ "spoken")) (.-code pair))
        (text! "spoken" (.join (.match (.-code pair) (js/RegExp. ".{4}" "g")) " "))
        (draw-code (page-link (.-code pair)) ($ "qr"))))))

;; ---------- opening, closing, buttons ----------
(defmethod opened "carry" [_] (set! offer nil) (carry))
(defmethod closed "carry" [_]
  (sets! offer nil, spare-out false, sure false)
  (.clear spares)
  (when choice
    (set! choice nil)
    (leave "Not linked. Open Your devices to try again.")))

(defn- step-aside
  "The same game open twice on one device: the newer window goes on, this one
  stops saving."
  []
  (when-not gone
    (set! gone true)
    (end-pair)
    (when (connected?) (announce true))
    (panel)
    (show-rest)))
(on js/globalThis "storage" :open #(when (and (= (.-key %) (str root "open")) (not= (.-newValue %) nonce)) (step-aside)))

(defn ^:async wake-link "Opens the lane of a device that was linked before." []
  (save-local "open" nonce)
  (attempt (let [v (read-json "link")]
             (when (and v (not= (read-code (.-code v)) "") (.-vec v) (.-peers v)) (set! link v))))
  (when (and link (can-link?))
    (when-not (.-fresh link)
      (when (not= (.-mark link) (progress)) (count-up))
      (set! (.-mark link) (progress))
      (claim)
      (set! chain/settling (now))
      (set! chain/start-load cargo)
      (keep-link))
    (await (open-lane (.-code link) #(hear-state %))))
  (own-keys)
  (take-hash)
  (attempt (.addEventListener js/parent "hashchange" #(take-hash))))

(on js/document "visibilitychange" :devices
    (fn []
      (if (.-hidden js/document)
        (when (and link (not (resting?))) (save-home) (tell))
        (let [open (read-local "open")]
          (if (and (some-text? open) (not= open nonce)) (step-aside) (take-turn))))))
(on js/globalThis "dragover" :file #(.preventDefault %))
(on js/globalThis "drop" :file (fn [e] (.preventDefault e) (panel "carry") (receive (aget (.. e -dataTransfer -files) 0))))

(let [click (fn [id f] (set! (.-onclick ($ id)) f))]
  (click "carry" #(panel "carry"))
  (text! "pack" (if coarse "Send a copy" "Save a copy"))
  (click "pack" #(hand (js/File. #js [(pack-all)]
                                 (str "umbra-planet-" (.slice (.toISOString (js/Date.)) 0 10) ".txt") #js {:type "text/plain"})
                       "Planet saved to a file"))
  (click "packOne" #(hand (js/File. #js [(pack-home)] (str "umbra-planet-" (.slice (.toISOString (js/Date.)) 0 10) "-one.txt") #js {:type "text/plain"})
                          "Only this planet saved to a file"))
  (click "open" #(.click ($ "file")))
  (set! (.-onchange ($ "file")) (fn [e] (receive (aget (.. e -target -files) 0)) (set! (.. e -target -value) "")))
  (click "take" #(move-in))
  (click "keep" #(if (.-chain offer)
                   (settle-with choice false)
                   (do (set! offer nil) (carry "Your planet stays as it was."))))
  (click "flyHere" #(if gone (js/location.reload) (take-turn)))
  (click "restMore" #(panel "carry"))
  (click "addDevice" #(.catch (start-pair) (fn [] (carry "Linking does not work in this browser."))))
  (click "leave" #(if (and pair link (pos? (count (js/Object.keys (.-peers link)))))
                    (end-pair)
                    (leave (if pair "" "This device has left. Its planet stays here."))))
  (set! (.-onsubmit ($ "codeForm"))
        (fn [e]
          (.preventDefault e)
          (let [code (read-code (.-value ($ "joinCode")))]
            (set! (.-value ($ "joinCode")) "")
            (if (= code "") (carry "That code has a typing mistake.") (join code)))))
  (click "spoken" (^:async fn []
                    (try (await (js/navigator.clipboard.writeText (page-link (.-code pair))))
                         (text! "pairNote" "Copied.")
                         (catch :default _ nil))))
  (set! (.-onsubmit ($ "nodeForm"))
        (fn [e]
          (.preventDefault e)
          (let [typed (.trim (.-value ($ "nodeUrl"))) url (read-node typed)]
            (.blur ($ "nodeUrl"))
            (if (and (not= typed "") (= url ""))
              (text! "nodeNote" "This is no address of a node. It looks like node.example.org")
              (do (choose-node url (js/Date.now)) (tell) (show-node))))))
  (click "newKeys" #(if sure (change-keys) (do (set! sure true) (show-keys))))
  (click "spareOut" #(take-spare-out))
  (click "myCard" (^:async fn []
                    (mark-shown)
                    (tell)
                    (try (await (js/navigator.clipboard.writeText (page-link (my-card))))
                         (text! "myCard" "Card copied")
                         (catch :default _ (say-line "The browser did not let the game copy" 3))))))
