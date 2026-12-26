;; SPDX-License-Identifier: MPL-2.0
(ns umbra.visit
  "Visits: a planet shows itself to those its owner lets in.

  A portrait is a look (neighbours.cljs), the time and the planet's address,
  signed with the day key. So nobody else can make one, change one, or pass an
  older one for the latest to a friend who has seen that.

  To find it takes the guest key, which is no part of the address. An invitation
  link holds it, or the owner's game gives it to pilots nearby after Show my
  planet, sealed for each of them. It opens a lane where guests ask and the owner
  answers, and a box at a node, if there is one, for the time in between.
  Change the lock, and only those who get the new key see what comes next."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ now arr encode-text joined random-bytes plain read-json save-local]]
            [umbra.chain :refer [open-door close-lane lanes seal tell whisper token]]
            [umbra.keys :refer [own-keys four four-at head starts? same? unspell who key-hash day-key
                                guest-key guest-code? welcoming? admit unproven? KEY SIGNATURE]]
            [umbra.lang :refer [min max put! sets! attempt floor round]]
            [umbra.lattice :refer [sha3 sign valid?]]
            [umbra.met :refer [planets keep-guest-key file-planet card-of]]
            [umbra.neighbours :refer [looks look-of my-look keep-look sort-looks go-there name-of how-old]]
            [umbra.panels :as panels :refer [panel text! hide!]]
            [umbra.passport :as passport :refer [afford? flying? papers place say-kind shown-at shown-to show-met]]
            [umbra.sound :refer [bell say-line]]
            [umbra.state :refer [home pilots pilot-id guest homing online visible stage]]
            [umbra.vault :refer [open-box close-box put-in-box hurry boxes node LARGE]]))

(def ^:private live "umbra/v1/")
(def SPAN "Seconds: a signature stands for the present this long." 600)

;; ---------- the portrait ----------
;; 2, length, statement, signature, day key, first list, length and change of keys, zeros.
(defonce ^:private drawn nil)            ; the last one signed: text, t, w, bytes
(defonce ^:private newest 0)             ; the time of the latest that is known to be about

(defn- two [n] #js [(bit-shift-right n 8) (bit-and n 255)])
(defn- two-at [b i] (+ (* 256 (aget b i)) (aget b (inc i))))
(defn- make-portrait [text t]
  (let [mine (own-keys)
        s (joined (head 7 1) place (unspell (.-address mine)) (four (.-v (.-k mine))) (four t) (encode-text text))
        pair (day-key) p (papers) out (js/Uint8Array. LARGE)
        all (joined #js [2] (two (.-length s)) s (sign pair s) (.-pk pair) (.slice p 0 110) (two (- (.-length p) 110)) (.slice p 110))]
    (when (<= (.-length all) LARGE) (.set out all) out)))
(defn- portrait "Signed again only when the planet looks different, or a guest wants to know about now." [fresh]
  (let [text (my-look) t (floor (/ (js/Date.now) 1000)) v (.-v (.-k (own-keys)))]
    (when-not (and drawn (= (.-text drawn) text) (= (.-w drawn) (guest-key)) (= (.-v drawn) v) (= (.-id drawn) (.-id home))
                   (or (not fresh) (< (- t (.-t drawn)) SPAN)))
      (let [t (max t (inc newest))]
        (set! drawn #js {:text text :t t :w (guest-key) :v v :id (.-id home) :bytes (make-portrait text t)})
        (set! newest t)))
    drawn))

(defn read-portrait
  "The look in a portrait, if the planet with this address signed it, or nil.
  after is the time of the one known already, row what we know of the planet."
  [address b after row]
  (when (and (= (.-length b) LARGE) (= (aget b 0) 2))
    (let [n (two-at b 1) end (+ 3 n) s (.slice b 3 end) t (four-at s 52)
          pk-at (+ end SIGNATURE) g-at (+ pk-at KEY) u-at (+ g-at 112)]
      (when (and (< 56 n 1500) (starts? s (head 7 1)) (same? (.slice s 8 16) place) (same? (.slice s 16 48) (unspell address))
                 (> t after) (< t (+ (/ (js/Date.now) 1000) 86400)) (afford?))
        (let [pk (.slice b pk-at g-at) is (who (.slice b g-at (+ g-at 110)) (.slice b u-at (+ u-at (two-at b (- u-at 2)))))]
          (when (and is (= (.-address is) address) (= (four-at s 48) (.-ver is)) (>= (.-ver is) (.-v row))
                     (.some (.-days is) #(same? % (key-hash pk))) (valid? pk s (.slice b end pk-at)))
            (when-let [l (look-of address t (js/JSON.parse (.decode plain (.slice s 56))))]
              #js {:look l :ver (.-ver is)})))))))

;; ---------- our door ----------
(defonce ^:private lane "")              ; the guest key in use
(defonce ^:private asked false)
(defonce ^:private company -1e6)         ; when a guest asked last
(defonce ^:private answered -1e5)
(defonce ^:private left "")              ; what the node has, or was offered
(defonce ^:private looked-at 0)
(defonce ^:private old-keys (let [a (attempt (read-json "emptying"))] (if (array? a) a #js []))) ; their boxes have to be emptied

(defn- box-code [w] (str "guests/" w))
(defn- secret [] (.-d (.-k (own-keys)))) ; guests do not know it
(defn- mark-of [d] (str (.-text d) (.-w d) (.-v d) node))

(defn- keep-box "The portrait at the node, for the time when we are away." [w]
  (let [code (box-code w)]
    (when (> (- (now) looked-at) 2000)
      (set! looked-at (now))
      (let [d (portrait false)]
        (when (and (.-bytes d) (not= (mark-of d) left) (not (.has boxes code)))
          (open-box code (secret)
                    (fn [b kept]
                      ;; Our clock may be behind that of another device.
                      (when (and b kept (= (aget b 0) 2)) (set! newest (max newest (min (four-at b 55) (+ (/ (js/Date.now) 1000) 86400)))))
                      (let [d (portrait false) old (and b (= (aget b 0) 2) (.decode plain (.slice b 59 (+ 3 (two-at b 1)))))]
                        (cond
                          (not kept) nil
                          (and (= old (.-text d)) (= (four-at b 51) (.-v d))) (do (set! left (mark-of d)) (close-box code))
                          :else (let [d (if (<= (.-t d) newest) (do (set! drawn nil) (portrait false)) d)]
                                  (set! left (mark-of d))
                                  (put-in-box code (.-bytes d))))))
                    #js {:turns true :done #(close-box code) :lost #(close-box code)}))))))
(defn- keep-old-keys [list] (set! old-keys list) (save-local "emptying" (js/JSON.stringify list)))
(defn- empty-boxes "Whoever was a guest until now finds nothing there any more, even if the node is out of reach just now." []
  (let [w (aget old-keys 0) code (box-code w)]
    (when (and w (not= node "") (not (.has boxes code)))
      (let [done (fn [] (keep-old-keys (.filter old-keys #(not= % w))) (close-box code))]
        (open-box code (secret) (fn [b kept] (when kept (if b (put-in-box code (js/Uint8Array. 0)) (done))))
                  #js {:turns true :done done :lost done})))))

(defonce hear-helper (fn [_]))           ; a guest helps to hold a wave here, see aid.cljs
(defonce hear-battle (fn [_ _]))         ; and what the owner tells the guests of it
(defn guest-lane "The code of the lane where guests listen, or \"\"." [] (if (.has lanes lane) lane ""))
(defn guests-about? "Did a guest ask within the last minutes?" [] (< (- (now) company) 3e5))
(defn- at-lane [b]
  (case (aget b 0)
    1 (when (= (.-length b) 17) (sets! asked true, company (now)))
    (4 5) (hear-helper b)
    nil))
(defn- host "Our side, about ten times a second." []
  (when (and (pos? (.-length old-keys)) (flying?)) (empty-boxes))
  (let [w (if (and online (flying?) (welcoming?) (not (unproven?))) (guest-key) "") t (now)]
    (when (not= w lane)
      (when (not= lane "") (close-lane lane))
      (sets! lane w, asked false)
      (when (not= w "") (open-door w at-lane live)))
    (when (not= w "")
      (when (and (not= node "") (not (.includes old-keys w))) (keep-box w))
      (when (and (.has lanes w)          ; it opens a moment later
                 (or (and asked (> (- t answered) 3000))
                     (and (< (- t company) 3e5) (> (- t answered) 5000) drawn (not= (.-text drawn) (my-look)))))
        (sets! asked false, answered t)
        (when-let [b (.-bytes (portrait true))] (seal w b))))))

;; ---------- the way in ----------
(defn- ^:async shared "The key for one guest: from both halves, which alone tell nobody anything." [mine theirs address a b]
  (let [pub (await (.importKey js/crypto.subtle "raw" theirs #js {:name "ECDH" :namedCurve "P-256"} false #js []))
        bits (js/Uint8Array. (await (.deriveBits js/crypto.subtle #js {:name "ECDH" :public pub} (.-privateKey mine) 256)))]
    (await (.importKey js/crypto.subtle "raw" (sha3 (encode-text "umbra/guest/") (unspell address) a b bits) "AES-GCM" false #js ["encrypt" "decrypt"]))))
(defn- half [] (.generateKey js/crypto.subtle #js {:name "ECDH" :namedCurve "P-256"} false #js ["deriveBits"]))
(defn- ^:async open-half [pair] (js/Uint8Array. (await (.exportKey js/crypto.subtle "raw" (.-publicKey pair)))))

(defn- vow
  "Whoever listens knows the address on a card and the number of every pilot, so
  at the door anybody may use both. That is why each side first says in the open
  sky, under its own number, which half it will use at the door. If a stranger
  says so for them, their game hears it and takes another number at once. So a
  vow counts when it has stood for two seconds."
  [address open]
  (.slice (sha3 (encode-text "umbra/vow/") (unspell address) open) 0 16))
(defn- vowed? [id address open]
  (let [at (some-> (.get pilots id) .-vows (.get (.join (vow address open))))] (and at (> (- (now) at) 2000))))
(defonce ^:private our-half nil)         ; for those who were near when we showed the planet: pair, open, left vows to say, at
(defn- ^:async new-half []
  (set! our-half nil)
  (let [pair (await (half))] (set! our-half #js {:pair pair :open (await (open-half pair)) :left 3 :at -1e5})))
(defn- vow-aloud "Three times, because any packet may get lost." []
  (when (and our-half (pos? (.-left our-half)) (> (- (now) (.-at our-half)) 1200) (flying?))
    (put! our-half left (dec (.-left our-half)) at (now))
    (say-kind 11 (vow (.-address (own-keys)) (.-open our-half)))))

(defonce ^:private wishes (js/Map.))     ; address to who showed it to us, and our half
(defonce ^:private given (js/Map.))      ; pilot to how often we gave the key

(defn- ^:async let-in "A pilot who was near when we showed the planet asks for the guest key." [address b]
  (let [id (four-at b 1) theirs (.slice b 5) times (or (.get given id) 0)]
    (when (and (= address (.-address (own-keys))) (welcoming?) (not= (guest-key) "") (flying?)
               (< (- (now) shown-at) 9e4) (.has shown-to id) our-half (vowed? id address theirs) (< times 3))
      (.set given id (inc times))
      (let [mine (.-pair our-half) open (.-open our-half) iv (random-bytes 12)
            key (await (shared mine theirs address theirs open))
            box (js/Uint8Array. (await (.encrypt js/crypto.subtle #js {:name "AES-GCM" :iv iv} key (encode-text (guest-key)))))]
        (seal address (joined #js [9] (four id) open iv box))))))

(declare look-at!)
(defn- learn "We may visit from now on." [address w]
  (when (guest-code? w)
    (when (keep-guest-key address w)
      (whisper #js {:f #js [(.get planets address)]}))
    (look-at! address 30)))
(defn- ^:async take-key [address b]
  (let [wish (.get wishes address)]
    (when (and wish (.-half wish) (= (four-at b 1) pilot-id) (vowed? (.-id wish) address (.slice b 5 70)))
      (let [open (.slice b 5 70) key (await (shared (.-half wish) open address (.-open wish) open))
            w (.decode plain (await (.decrypt js/crypto.subtle #js {:name "AES-GCM" :iv (.slice b 70 82)} key (.slice b 82))))]
        (set! (.-tries wish) 9)          ; the card comes three times, one key is enough
        (learn address w)))))
(defn- door-more [address b]
  (case (aget b 0)
    8 (when (= (.-length b) 70) (.catch (let-in address b) (fn [])))
    9 (when (= (.-length b) 124) (.catch (take-key address b) (fn [])))
    nil))
(defn- wish "Somebody near showed us their planet: may we come?" [p address]
  (when-not (= address (.-address (own-keys)))
    (let [old (.get wishes address)]
      (when-not (and old (< (- (now) (.-at old)) 20000))
        (.set wishes address #js {:id (.-id p) :at (now) :ask (now) :tries 0})))))
(defn- ^:async ask-in [address w]
  (let [first-time (nil? (.-half w))]
    (put! w tries (inc (.-tries w)) ask (+ (now) (if first-time 2600 5000)))
    (when first-time
      (let [h (await (half))] (put! w open (await (open-half h)) half h)))
    (say-kind 11 (vow address (.-open w)))
    (when-not first-time (seal address (joined #js [8] (four pilot-id) (.-open w))))))
(defn- wish-on []
  (.forEach wishes
            (fn [w address]
              (let [p (.get pilots (.-id w))]
                (cond
                  (> (- (now) (.-at w)) 6e4) (.delete wishes address)
                  ;; Only a pilot who has proved the planet can let us in.
                  (and p (< (.-tries w) 7) (.-planet p) (= (.. p -planet -a) address) (.has lanes address) (>= (now) (.-ask w)))
                  (.catch (ask-in address w) (fn [])))))))

;; ---------- looking ----------
(defonce ^:private sought (js/Map.))     ; address to a lane that is open for it: w, until, ask, tries
(defonce ^:private checked-at (js/Map.)) ; when we last heard how a planet looks

(defn- note-look [address found kept]
  (let [row (.get planets address) l (.-look found) old (.get looks address) name (.-name l)]
    ;; It may bring word of new keys too, or of a new name.
    (when (or (> (.-ver found) (.-v row)) (not= name (.-n row)))
      (.set planets address (js/Object.assign #js {} row #js {:v (.-ver found)}))
      (whisper #js {:f #js [(file-planet address name (.-ver found))]}))
    (put! l live (if kept 0 (js/Date.now)))
    (keep-look l)
    (when-not old
      (bell 523 0.7) (bell 659 0.9 0.12)
      (say-line (str (name-of l) " is on your map · you may visit") 4))
    (show-met)))
(defn- hear-portrait [address b kept]
  (let [row (.get planets address) s (.get sought address) old (.get looks address)]
    (when (and row s b (zero? (.-x row)) (= (aget b 0) 2))
      (let [t (if old (.-t old) 0)]
        (if (and old (= (four-at b 55) t))
          (when-not kept (set! (.-live old) (js/Date.now)))
          (when-let [found (attempt (read-portrait address b t row))] (note-look address found kept)))
        (when (>= (.-t (or (.get looks address) #js {:t 0})) (four-at b 55))
          (.set checked-at address (now))
          (when-not kept (put! s got true, ask (+ (now) 6e4))))))))

(defn look-at! "Asks how a planet looks now, for so many seconds." [address seconds]
  (let [row (.get planets address) w (when row (.-w row)) s (.get sought address) until (+ (now) (* 1000 seconds))]
    (when (and w (not= w "") online (some? js/crypto.subtle))
      (when (and s (not= (.-w s) w)) (.delete sought address) (close-lane (.-w s)) (close-box (box-code (.-w s))))
      (if (and s (= (.-w s) w))
        (set! (.-until s) (max (.-until s) until))
        (do
          (.set sought address #js {:w w :until until :ask (+ (now) 300) :tries 0})
          (open-door w #(if (= (aget % 0) 3) (hear-battle address %) (hear-portrait address % false)) live)
          (when (not= node "") (open-box (box-code w) "" #(hear-portrait address %1 %2) nil)))))))

(defn- look-around "Our side of a visit, about ten times a second." []
  (let [t (now) there (or guest (when (and homing (.-to homing)) (.get looks (.-to homing))))]
    (when there (look-at! (.-a there) 20))
    (doseq [l (arr (.values looks))]
      (when (and (= (.-n l) stage) (> (- t (or (.get checked-at (.-a l)) -1e9)) 6e5))
        (.set checked-at (.-a l) t)
        (look-at! (.-a l) 20)))
    ;; A friend who is here is worth another look as well.
    (.forEach pilots (fn [p]
                       (when-let [r (.-planet p)]
                         (when (and (not (.-twin p)) (> (- t (or (.get checked-at (.-a r)) -1e9)) 6e5))
                           (.set checked-at (.-a r) t)
                           (look-at! (.-a r) 20)))))
    (.forEach sought
              (fn [s address]
                (cond
                  (or (> t (.-until s)) (not online)) (do (.delete sought address) (close-lane (.-w s)) (close-box (box-code (.-w s))))
                  (>= t (.-ask s)) (do (put! s tries (inc (.-tries s)) ask (+ t (if (< (.-tries s) 4) 4000 6e4)))
                                       (seal (.-w s) (joined #js [1] (random-bytes 16)))))))))

;; ---------- the page ----------
(defonce ^:private sure false)
(defn- show-door []
  (let [open (welcoming?)]
    (set! (.-checked ($ "welcome")) open)
    (hide! "newLock" (or (not open) (= (guest-key) "")))
    (text! "newLock" (if sure "Tap again: earlier guests stay outside" "Change the lock"))))
(defn- row-buttons [r]
  (if (= (.-w r) "")
    #js []
    (let [b (js/document.createElement "button") l (.get looks (.-a r))]
      (set! (.-textContent b) "Visit")
      (set! (.-title b) (if l (str "Seen " (how-old l)) "Not seen yet"))
      (set! (.-onclick b)
            (fn []
              (panel)
              (look-at! (.-a r) 30)
              (if-let [l (.get looks (.-a r))]
                (go-there l)
                (say-line "Asking for the way · its owner has to be in the game now" 4))))
      #js [b])))

(defn ready-guests "The planet is about to be shown, so there has to be a key for guests." []
  (when (and (welcoming?) (= (guest-key) "")) (admit true (token 26))))
(defn my-card "The card, with the guest key while guests are welcome." []
  (ready-guests)
  (card-of (.-address (own-keys)) (if (welcoming?) (guest-key) "")))

(defn- decide-guests [open lock]
  (let [w (guest-key)]
    (admit open lock)
    (tell)
    (set! left "")
    (when (or (not open) lock)
      (.clear given)
      (close-box (box-code w))
      (keep-old-keys (.slice (.concat old-keys (if (= w "") #js [] #js [w])) -9)))
    (when open (keep-old-keys (.filter old-keys #(not= % (guest-key)))))
    (show-door)))

(defn visits "Called about ten times a second." []
  (host)
  (vow-aloud)
  (wish-on)
  (look-around)
  (sort-looks))
(defn away-soon "The page is closing or hidden." [] (when (not= lane "") (set! looked-at 0) (when (not= node "") (keep-box lane)) (hurry (box-code lane))))

(defn- leave-door "Another planet of yours is home now. It has a door and friends of its own." []
  (when (not= lane "") (close-lane lane) (close-box (box-code lane)))
  (.forEach sought (fn [s _] (close-lane (.-w s)) (close-box (box-code (.-w s)))))
  (doseq [m [sought wishes given checked-at]] (.clear m))
  (.clear shown-to)
  (sets! lane "", asked false, company -1e6, left "", looked-at 0, drawn nil, newest 0, sure false, our-half nil, passport/shown-at -1e6))
(set! passport/shut-door #(leave-door))
(sets! passport/door-more #(door-more %1 %2), passport/hear-card #(wish %1 %2), passport/row-buttons #(row-buttons %)
       passport/hear-invitation #(learn %1 %2), passport/before-showing #(do (.clear given) (ready-guests) (.catch (new-half) (fn []))), panels/show-door #(do (set! sure false) (show-door)))
(set! (.-onchange ($ "welcome")) #(do (ready-guests) (decide-guests (.-checked ($ "welcome")) nil)))
(set! (.-onclick ($ "newLock"))
      #(if sure
         (do (set! sure false) (decide-guests true (token 26)) (say-line "New lock · show the planet again to those who may visit" 4))
         (do (set! sure true) (show-door))))
