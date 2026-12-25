;; SPDX-License-Identifier: MPL-2.0
(ns umbra.devices
  "Your devices: how they link, which of two planets goes on, the copy in a
  file, and the page where all of that is shown."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ now arr read-local save-local read-json plain some-text? tidy on root encode-text joined random-bytes]]
            [umbra.belt :refer [belts]]
            [umbra.chain :as chain
             :refer [lanes known open-lane close-lane seal tell whisper hail take-turn claim count-up keep-link progress sky-mark share-sky
                     send-square show-rest planet-now untouched? new-code read-code token nonce device-name settling start-load
                     last-state told]]
            [umbra.copy :refer [pack unpack shelf shelved pack-spare unpack-spare]]
            [umbra.friends :refer [announce take-number]]
            [umbra.home :refer [planet-of tame wake save-home save-shards]]
            [umbra.keys :refer [own own-keys adopt-keys unproven? renew forget-spare mark-shown]]
            [umbra.lang :refer [min max round sets! put! attempt ceil]]
            [umbra.ledger :refer [book open-book rows-kept row-mark book-mark share-row adopt-rows adopt-pot]]
            [umbra.met :refer [planets file-rows met-mark guest-mark read-card read-invitation]]
            [umbra.panels :refer [panel opened closed text! hide! clear-input]]
            [umbra.passport :refer [announce-change show-met open-card]]
            [umbra.qr :refer [draw-code]]
            [umbra.radio :refer [connected?]]
            [umbra.sky :refer [skies archive absorb remember save-relics sky-file? merge-snapshot]]
            [umbra.sound :refer [bell chord say-line]]
            [umbra.space :refer [wealth]]
            [umbra.state :refer [home age shards cargo rare vital warm hot-at woke-at shots light target homing runner
                                 visible coarse link gone queue resting?]]
            [umbra.talk :refer [close-talk]]
            [umbra.vault :refer [node choose-node read-node node-open?]]
            [umbra.visit :refer [my-card]]))

(defonce other-file (fn [_text] false))  ; a promise in a file, see deal.cljs
(defonce offer nil)                      ; a planet that may take the place of this one
(defonce choice nil)                     ; the same from a device that is being linked
(defonce pair nil)                       ; a code that waits for the other device
(defonce ^:private answered -1e5)
(defonce ^:private asked-proof -1e5)
(defonce ^:private proof nil)            ; pieces of the proof of a key change, as they come in
(defonce ^:private letters #js [])       ; notes that wait for their turn
(defonce ^:private spare nil)            ; a spare key from a file
(defonce ^:private spare-out false)      ; it was saved to a file a moment ago
(defonce ^:private sure false)           ; new keys were asked for once
(defonce ^:private knocking nil)
(defonce copy-note (fn [] ""))            ; when the node got our last copy, see stores.cljs
(declare carry show-node show-chain leave settle-with move-in join)

(def ^:private no-room "There is no room here to keep your present planet, so ")

;; ---------- one planet takes the place of another ----------
(defn become "The planet of a file, the shelf or another device moves in, with its keys if they came along." [planet k chosen]
  (let [n (.-n home)]
    (adopt-keys (.-id planet) k chosen)
    ;; Two planets under one callsign would tell a friend of both that they belong together.
    (when (not= (.-id planet) (.-id home)) (take-number))
    (sets! cargo 0, rare 0, warm 0, hot-at 0, vital 1, woke-at age, shots #js [], runner nil, shards (.-shards planet))
    (js-delete planet "shards")
    (js/Object.assign home planet)
    (when (not= (.-n home) n) (.clear belts))
    (.delete belts (.-n home))           ; its gardeners may be others
    (own-keys)
    (wake)))

(defn move-in "The present planet goes to the shelf first, or nothing happens at all." []
  (if (.-chain offer)
    (settle-with choice true)
    (let [o offer
          others (.filter (shelf) #(not= % (.-text o)))]
      (if-not (if (untouched?) (do (save-local "shelf" (js/JSON.stringify others)) true) (shelved others))
        (do (set! offer nil)
            (carry "This browser has no room to keep your present planet, so nothing has changed."))
        (do
          (when (and link (not (.-fresh link)) (not gone)) ; linked devices follow
            (take-turn)
            (set! chain/settling 0))
          (become (.-planet o) (.-keys o) true)
          (file-rows (.-friends o))
          (when-let [b (.-promises o)] (adopt-rows (.-rows b)) (adopt-pot (.-pot b) (.-pt b)))
          (doseq [n (.-relics o)] (remember n))
          (doseq [[n sky] (.-stars o)] (absorb n sky))
          (save-relics)
          (save-home)
          (save-shards)
          (when link (share-sky))
          (set! offer nil)
          (panel)
          (set! light 0.7)
          (say-line (str (.-name home) " is here") 3)
          (chord 262 #js [0 4 7 12 16] 1.4 0.09))))))

(defn propose [o] (set! offer o) (if (untouched?) (move-in) (carry)))

;; ---------- the page ----------
(defn- describe [id p when-saved]
  (let [at (.-at p)]
    (text! id (str (.-name p) "\n✦ " (+ (.-shards p) (.-spent p)) " light gathered, " (.-shards p) " left\nArmour " (.-arm p)
                   " · " (inc (.-used p)) (if (pos? (.-used p)) " familiars" " familiar")
                   (when (array? at) (str "\n" (aget at 0) " light on the way"))
                   when-saved))))

(defn- shelf-button [text]
  (attempt
   (let [o (unpack text) p (.-planet o) b (js/document.createElement "button")]
     (set! (.-textContent b) (str "Bring back " (.-name p) " · ✦ " (+ (.-shards p) (.-spent p))))
     (set! (.-onclick b) #(propose o))
     b)))

(defn- show-keys "What this device can do about lost keys." []
  (let [none (= (.-s (.-k (own-keys))) "")]
    (hide! "spareOut" none)
    (hide! "spareGone" (not none))
    (text! "spareOut" (if spare-out "The file is safe. Remove the key here" "Take the spare key out"))
    (text! "newKeys" (if sure "Tap again: old copies lose their word" "Give new keys"))
    (set! (.-disabled ($ "newKeys")) (and none (nil? spare)))))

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
       (text! "after" (if linking
                        "Both devices will play the planet you choose. The other one waits on the shelf of its device. Stars and relics add up."
                        "Your present planet will wait on this screen and can come back. Stars and relics add up."))
       (describe "mine" (planet-now) "")
       (describe "theirs" p (when-not linking
                              (str "\nSaved " (.toLocaleString (js/Date. (.-saved offer)) "en" #js {:dateStyle "medium" :timeStyle "short"}))))
       (hide! "older" (or linking (>= (+ (.-shards p) (.-spent p)) (wealth))))))
   (show-keys)
   (show-node)
   (.apply (.-replaceChildren ($ "shelf")) ($ "shelf") (.filter (.map (shelf) #(shelf-button %)) some?))
   (show-chain)))

(defn ^:async receive "A file somebody opened or dropped here." [file]
  (when file
    (try
      (when (> (.-size file) 6e6) (throw (js/Error.)))
      (let [a (js/Uint8Array. (await (.arrayBuffer file)))]
        (if (sky-file? a)
          (carry (str "Stars added · " (merge-snapshot a)))
          (let [text (.decode plain a) o (unpack-spare text)]
            (cond
              (other-file text) nil
              (nil? o) (propose (unpack text))
              (= (.-g o) (.-g (.-k (own-keys))))
              (do (set! spare (.-s o))
                  (carry "Here is the spare key. If a device was lost, choose Give new keys."))
              :else (carry (str "This spare key belongs to another planet: " (tidy (.slice (js/String (.-name o)) 0 16))))))))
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
    (dotimes [i (ceil (/ (.-length rows) 5))] (.push letters #js {:f (.slice rows (* i 5) (+ (* i 5) 5))}))))
(defn- share-proof "The proof of a key change, in pieces that look like any other note." []
  (let [u (.-u (.-k (own-keys))) n (ceil (/ (count u) 900))]
    (dotimes [i n] (.push letters #js {:c #js [i n (.slice u (* i 900) (+ (* i 900) 900))]}))))
(defn hear-piece [[i n text]]
  (when (and (int? i) (int? n) (<= 0 i) (< i n 20) (string? text) (unproven?))
    (when-not (and proof (= (.-length proof) n)) (set! proof (js/Array. n)))
    (aset proof i text)
    (when (= (.-length (.filter proof some?)) n)
      (let [k (js/Object.assign #js {} (.-k (own-keys)) #js {:u (.join proof "")})]
        (set! proof nil)
        (adopt-keys (.-id home) k false)))))
(defn- hear-keys "Two linked devices settle on the same keys for their planet." [S]
  (when (and (.-k S) (= (.-id (.-p S)) (.-id home)))
    (when (adopt-keys (.-id home) (.-k S) false) (own-keys))))
(defn take-news "The list of planets you know has grown." [] (show-met))
;; Promises are too long for a note, so they travel in pieces that look like a square of stars.
(defonce ^:private pieces-out #js [])
(defonce ^:private pieces-in (js/Map.))
(defonce ^:private list-in nil)
(defonce ^:private listed-at -1e5)
(defn- share-list "Which rows of the book are here, so that the others send what differs." []
  (when (> (- (now) listed-at) 6000)
    (set! listed-at (now))
    (let [rows (.map (rows-kept) (fn [r] #js [(.slice (.-a r) 0 10) (row-mark r)])) n (max 1 (ceil (/ (.-length rows) 35)))]
      (dotimes [i n] (.push letters #js {:bk #js [i n (.slice rows (* i 35) (+ (* i 35) 35)) (.-pot (open-book)) (.-pt book)]})))))
(defn- share-page "One row of the book in pieces of 512 bytes." [r]
  (let [text (encode-text (js/JSON.stringify #js {:me (.-address (own-keys)) :row (share-row (.-a r))})) n (ceil (/ (.-length text) 512)) mark (aget (random-bytes 1) 0)]
    (when (< n 256)
      (dotimes [i n]
        (let [b (js/Uint8Array. 516)]
          (.set b #js [3 mark i n])
          (.set b (.subarray text (* i 512) (* (inc i) 512)) 4)
          (.push pieces-out b))))))
(defn- hear-list [[i n rows pot pt]]
  (when (and (int? i) (int? n) (<= 0 i) (< i n 8) (array? rows))
    (adopt-pot pot pt)
    (when-not (and list-in (= (.-length list-in) n)) (set! list-in (js/Array. n)))
    (aset list-in i rows)
    (when (= n (.-length (.filter list-in some?)))
      (let [theirs (js/Map. (.flat list-in))]
        (set! list-in nil)
        (when (zero? (.-length pieces-out))
          (doseq [r (rows-kept)] (when (not= (.get theirs (.slice (.-a r) 0 10)) (row-mark r)) (share-page r))))
        (share-list)))))
(set! chain/hear-page
      (fn [b]
        (when (and link (not (.-fresh link)) (not gone))
          (let [mark (aget b 1) i (aget b 2) n (aget b 3) old (.get pieces-in mark) all (if (and old (= (.-length old) n)) old (js/Array. n))]
            (.set pieces-in mark all)
            (when (< i n) (aset all i (.slice b 4)))
            (when (= n (.-length (.filter all some?)))
              (.delete pieces-in mark)
              (attempt (let [o (js/JSON.parse (.replace (.decode plain (apply joined all)) (js/RegExp. "\\u0000+$") ""))]
                         (when (= (.-me o) (.-address (own-keys))) (adopt-rows #js [(.-row o)])))))))))
(defn- hear-note "What comes without a planet." [S]
  (when (array? (.-bk S)) (hear-list (.-bk S)))
  (when (.-f S) (when (file-rows (.-f S)) (show-met)))
  (when (.-c S) (hear-piece (.-c S)))
  (when (and (.-need S) (zero? (.-length letters)) (not= (.-u (.-k (own-keys))) "")) (share-proof)))

(defn- answer [S]
  (when (>= (- (now) answered) 400)
    (set! answered (now))
    (let [differ (not= (.-s S) (sky-mark))]
      (tell #js {:full (if differ 1 0)})
      (when differ (share-sky)))))

(defn- counters "Another device's counts, whatever it sent." [v]
  (let [out #js {}]
    (doseq [[k n] (take 16 (js/Object.entries v))]
      (when (.test (js/RegExp. "^[a-z0-9]{8}$") k) (aset out k (tame n 1e12))))
    out))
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
          overruled (and over (< (aget over 0) own) (<= own (aget over 1)) (> own (or (.-safe link) -1)))]
      (cond
        take (put! link vec theirs, over (or (.-u S) #js {}), safe (count-of theirs id))
        apart (doseq [k ids]
                (let [a (count-of theirs k) b (count-of (.-vec link) k)]
                  (when (> a b) (aset (.-over link) k #js [b a]) (aset (.-vec link) k a)))))
      (let [other (and take (or apart overruled loaded (not= (.-id p) (.-id home)))
                       (not= (progress p (.-shards p)) (progress)))]
        (if (and other (not (shelved (shelf))))
          (leave (str no-room "this device has left."))
          (do
            (when take
              (become p (.-k S) false)
              (put! link leg l, when w, mark (progress))
              (set! chain/settling 0)
              (save-home)
              (save-shards)
              (cond other (say-line "Your other flight was later · this planet is on the shelf" 5)
                    (not (resting?)) (say-line (str "Caught up with " (.-name (aget (.-peers link) (.-d S)))) 2.4)))
            (when (and (resting?) (not was)) (give-up))
            (keep-link)
            (show-rest)
            (show-chain)
            (hear-keys S)
            (when (and (or (and (some? (.-m S)) (not= (.-m S) (met-mark)))
                           (and (some? (.-j S)) (not= (.-j S) (guest-mark))))
                       (zero? (.-length letters)))
              (share-met))
            (when (and (some? (.-q S)) (not= (.-q S) (book-mark)) (zero? (.-length pieces-out))) (share-list))
            (when (or (.-ask S) (and less (not take))) (answer S))
            (when (and (pos? (.-full S)) (not= (.-s S) (sky-mark))) (share-sky))))))))

(defn end-pair [] (when pair (close-lane (.-code pair)) (set! pair nil) (show-chain)))

(defn hear-state [S]
  (let [from (.-d S)]
    (when (and link (not gone) (string? from) (not= from (.-id link)) (.test (js/RegExp. "^[a-z0-9]{8}$") from))
      (if (.-bye S)
        (do (js-delete (.-peers link) from) (keep-link) (show-chain))
        (do
          (when (and (array? (.-e S)) (choose-node (read-node (aget (.-e S) 0)) (tame (aget (.-e S) 1) (js/Date.now)))) (show-node))
          (when (or (< (count (js/Object.keys (.-peers link))) 16) (aget (.-peers link) from))
            (aset (.-peers link) from #js {:name (.slice (tidy (js/String (.-n S))) 0 12)
                                           :at (if (.-z S) (min (js/Date.now) (tame (.-z S) 1e14)) (js/Date.now))}))
          (when (and pair (= (.-guest pair) from)) (end-pair))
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
    (when (and (not (.-fresh link)) (unproven?) (> (- (now) asked-proof) 5000))
      (set! asked-proof (now))
      (whisper #js {:need 1}))
    (cond (.-fresh link) nil
          (pos? (.-length letters)) (whisper (.shift letters))
          (pos? (.-length pieces-out)) (seal (.-code link) (.shift pieces-out))
          (pos? (.-size queue)) (send-square))
    (let [silent (- (now) last-state)]
      (cond
        (.-fresh link) (when (> silent 2500) (hail))
        (and (not (resting?)) (not (.-hidden js/document)) (> silent 1e4))
        (do (set! chain/last-state (now))
            (save-home)
            (when (not= told (js/JSON.stringify #js [(planet-now) (.-turn link) (book-mark)])) (tell)))))))

;; ---------- linking ----------
(defn settle-with "The choice is made: this planet goes on, or theirs." [S theirs]
  (sets! choice nil, offer nil)
  (if (and theirs (not (shelved (shelf))))
    (leave (str no-room "nothing has changed."))
    (let [other (not (untouched?))]
      (js-delete link "fresh")
      (put! link vec (.-v S), turn (tame (.-t S) 1e14), holder (js/String (.-h S)))
      (if theirs
        (do (become (.-p S) (.-k S) false) (save-shards) (set! (.-over link) (or (.-u S) #js {})))
        (do (set! (.-over link) #js {})
            (doseq [[k n] (js/Object.entries (.-v S))] (aset (.-over link) k #js [-1 n]))
            (count-up)))
      (put! link mark (progress), leg (tame (.-l S) 1e14), when (if theirs (tame (.-w S) 1e14) (js/Date.now)))
      (claim)
      (set! (.-safe link) (count-of (.-vec link) (.-id link)))
      (keep-link)
      (save-home)
      (panel)
      (share-sky)
      (hail)
      (set! light 0.7)
      (say-line (str "Linked · " (.-name home) (when (and theirs other) " · the other planet is on the shelf")) 4)
      (bell 523 0.8)
      (bell 784 1.2 0.12))))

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
   (.clear pieces-in)
   (sets! letters #js [], proof nil, pieces-out #js [], list-in nil)
   (set! chain/settling 0)
   (sets! choice nil, offer nil)
   (show-rest)
   (cond (= visible "carry") (carry why)
         (not= why "") (say-line why 5))))

(defn ^:async change-keys "A device was lost: its keys stop to count." []
  (let [seed (or spare (.-s (.-k (own-keys))))]
    (set! sure false)
    (when (not= seed "")
      ;; The lost device may be linked, so the link goes first.
      (when (or link pair) (await (leave)))
      (let [done (attempt (renew seed))]
        (when done (set! spare nil) (announce-change))
        (carry (if done
                 (str (.-name home) " has new keys. Link your other devices again and save a new copy. Pilots who know your planet will not believe the old keys.")
                 "This is not the spare key of your planet. Nothing has changed."))))))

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
        (and (not link) (untouched?)) (join code)
        link (do (panel "carry") (carry "This device is linked already. Leave first, then open the code again."))
        :else (do (panel "carry")
                  (set! (.-value ($ "joinCode")) code)
                  (carry "A code to link this device was opened. Tap Link if it is yours."))))))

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
  (sets! offer nil, spare nil, spare-out false, sure false)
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
  (click "pack" #(hand (js/File. #js [(pack (arr skies))]
                                 (str "umbra-planet-" (.slice (.toISOString (js/Date.)) 0 10) ".txt") #js {:type "text/plain"})
                       "Planet saved to a file"))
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
