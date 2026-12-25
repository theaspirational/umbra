;; SPDX-License-Identifier: MPL-2.0
(ns umbra.chain
  "What linked devices tell each other. They share a secret and meet on a topic
  that follows from it. Servers and strangers see blocks of random bytes there.
  (:refer-clojure :exclude [max])
  (:require [umbra.lang :refer [max]]))

  One device flies, the others rest. A counter per device tells whether one copy
  of the planet already holds everything another one did; if both flew apart,
  the later flight counts and the other copy goes to the shelf. Light never adds
  up. How devices find each other is in devices.cljs."
  (:require [umbra.base :refer [$ now encode-text plain joined random-bytes digits16 check-sum save-local arr marks check2 checked]]
            [umbra.keys :refer [link-keys]]
            [umbra.lang :refer [imul put! sets!]]
            [umbra.ledger :refer [book-mark]]
            [umbra.met :refer [met-mark guest-mark]]
            [umbra.radio :refer [connected? broadcast tune]]
            [umbra.sky :refer [skies archive absorb remember save-relics]]
            [umbra.space :refer [cols rows wealth title-of]]
            [umbra.state :refer [link gone queue home shards cargo visible coarse resting?]]))

(defonce lanes (js/Map.))                ; code to its topic and key
(defonce known (js/Set.))                ; messages heard already: both servers bring them
(defonce settling 0)                     ; since when a device that just took over waits for news
(defonce start-load 0)
(defonce last-state 0)
(defonce told "")
(defonce ^:private place-was "")

(defn token [n] (.join (.map (arr (random-bytes n)) #(.charAt marks (bit-and % 31))) ""))
(defonce nonce (token 12))               ; this window
(defn new-code "130 random bits and a check." [] (let [s (token 26)] (str s (check2 s))))
(defn read-code "The code that links devices, or \"\"." [text] (checked text 26))

(defn device-name []
  (let [agent (.-userAgent js/navigator) is? #(.includes agent %)]
    (cond (is? "iPhone") "iPhone"
          (or (is? "iPad") (and (is? "Mac") coarse)) "iPad"
          (is? "Android") "Android"
          (is? "Mac") "Mac"
          (is? "Windows") "Windows"
          (is? "CrOS") "Chromebook"
          :else "Computer")))

;; ---------- sealed messages ----------
;; 8, 1, twelve bytes that are never used again, then AES-GCM over what is said.
(defn- hear-square "Kind, square, relic, 512 bytes of stars." [b]
  (when (and link (not (.-fresh link)))
    (let [n (+ (* (aget b 1) 256) (aget b 2))]
      (when (<= 1 n (* cols rows))
        (absorb n (.slice b 4))
        (when (and (= (aget b 3) 1) (remember n)) (save-relics))))))

(defonce hear-page (fn [_]))             ; a piece of the book of promises, see devices.cljs
(defn- opener "What to do with a message on this lane. kept says that a node brought a copy." [lane]
  (^:async fn [a kept]
    (when (and (zero? (.-length a)) (.-blank lane)) ((.-blank lane) kept))
    (when (and (<= 31 (.-length a) 16000) (= (aget a 0) 8) (= (aget a 1) 1))
      (let [a (.slice a) iv (.slice a 2 14) id (.join iv)]
        (when-not (and (.has known id) (not (.-again lane)))
          (try
            (let [b (js/Uint8Array.
                     (await (.decrypt js/crypto.subtle
                                      #js {:name "AES-GCM" :iv iv :additionalData (encode-text (.-name lane))}
                                      (.-key lane) (.slice a 14))))]
              (when-not (or (and (.has known id) (not (.-again lane))) (not (identical? (.get lanes (.-code lane)) lane)))
                (.add known id)
                (when (> (.-size known) 4000) (.delete known (.. known values next -value)))
                ((.-hear lane) b kept id)))
            (catch :default _ nil)))))))

(defn ^:async open-door
  "The secret gives an address and a key, and neither gives the other. Whoever
  knows the secret may say something here, and hear gets it as bytes. more are
  fields of the lane."
  ([code hear] (open-door code hear "umbra/k1/"))
  ([code hear space] (open-door code hear space nil))
  ([code hear space more]
   (let [hash #(.digest js/crypto.subtle "SHA-256" (encode-text (str space js/WORLD "/" % "/" code)))
         topic (js/Uint8Array. (await (hash "topic")))
         name (str space js/WORLD "/" (.join (.map (.slice (arr topic) 0 16) #(digits16 %)) ""))
         raw (await (hash "key"))
         key (await (.importKey js/crypto.subtle "raw" raw "AES-GCM" false #js ["encrypt" "decrypt"]))
         lane (js/Object.assign #js {:code code :name name :key key :hear hear} more)]
     (.set lanes code lane)
     (tune name (opener lane))
     lane)))
(defn open-lane "Between linked devices: notes as JSON, and squares of stars." [code listener]
  (open-door code
             (fn [b]
               (cond
                 (= (aget b 0) 1) (listener (js/JSON.parse (.decode plain (.slice b 1))))
                 (and (= (aget b 0) 2) (= (.-length b) 516)) (hear-square b)
                 (and (= (aget b 0) 3) (= (.-length b) 516)) (hear-page b)))
             "umbra/s1/"))
(defn close-lane [code]
  (let [lane (.get lanes code)]
    (.delete lanes code)
    (when lane (tune (.-name lane)))))

(defn ^:async envelope "What everybody else sees: 8, 1, random bytes, sealed bytes." [lane body]
  (let [iv (random-bytes 12)
        box (await (.encrypt js/crypto.subtle
                             #js {:name "AES-GCM" :iv iv :additionalData (encode-text (.-name lane))}
                             (.-key lane) body))]
    (joined #js [8 1] iv (js/Uint8Array. box))))
(defn as-note "Every note has the same length, so its size tells nothing." [o size]
  (joined #js [1] (encode-text (.padEnd (js/JSON.stringify o) size))))
(defn ^:async seal "Says something on a lane. A byte array goes as it is, an object as JSON." [code body]
  (let [lane (.get lanes code)]
    (when (and lane (connected?))
      (let [e (await (envelope lane (if (instance? js/Uint8Array body) body (as-note body 1500))))]
        (.add known (.join (.slice e 2 14)))
        (broadcast e (.-name lane))))))

;; ---------- the planet they share ----------
(defn planet-now [] (js/Object.assign #js {} home #js {:shards shards}))
(defn untouched? "Nothing was gathered here yet." []
  (and (zero? (wealth)) (zero? cargo) (= (.-name home) (title-of (.-n home)))))

(defn progress "One number for all that matters about a planet."
  ([] (progress home shards))
  ([p light]
   (check-sum (encode-text (js/JSON.stringify
                            #js [(.-id p) (.-name p) (+ light (or (.-sent p) 0)) (.-spent p) (.-used p) (.-arm p) (or (.-trips p) 0) (.-grown p) (.-crew p)])))))
(defn sky-mark "One number for all stars and relics." []
  (let [h (reduce (fn [h [n sky]] (bit-xor h (imul (bit-xor (check-sum sky) n) 2654435761))) 0 (arr skies))
        h (reduce (fn [h n] (bit-xor h (imul (+ n 7) 1640531527))) h (arr archive))]
    (unsigned-bit-shift-right h 0)))

(defn keep-link [] (save-local "link" (js/JSON.stringify link)))
(defn count-up "Never the same number twice." []
  (let [id (.-id link) n (inc (max (or (.-n link) 0) (or (aget (.-vec link) id) 0)))]
    (set! (.-n link) n)
    (aset (.-vec link) id n)))

(defonce node-choice nil)                ; the node the player chose and when, see vault.cljs
(defonce told-all (fn [_]))              ; hears the same as the other devices, see stores.cljs
(defn tell
  "What this device knows: whose turn it is, and the planet, unless it is still
  to be chosen."
  ([] (tell nil))
  ([more]
   (if (or (nil? link) gone)
     (js/Promise.resolve)
     (let [o (js/Object.assign #js {:d (.-id link) :n (device-name)} more)]
       (set! last-state (now))
       (when-not (.-fresh link)
         (put! o t (.-turn link), h (.-holder link), v (.-vec link), l (.-leg link), w (.-when link), u (.-over link)
               b (if (untouched?) 1 0), s (sky-mark), p (planet-now)
               k (link-keys), m (met-mark), j (guest-mark), q (book-mark), e node-choice))
       (set! told (js/JSON.stringify #js [(.-p o) (.-t o) (.-q o)]))
       (when (and (.-p o) (not (.-bye o)) (not (resting?))) (told-all o))
       (seal (.-code link) o)))))
(defn whisper "A note without the planet." [more]
  (when (and link (not (.-fresh link)) (not gone))
    (seal (.-code link) (js/Object.assign #js {:d (.-id link) :n (device-name)} more))))
(defn hail "Asks the others to answer." [] (tell #js {:ask 1}))

(defn note "Called with every save." []
  (when (and link (not (.-fresh link)) (not (resting?)))
    (let [mark (progress) grew (not= mark (.-mark link))]
      (when (and (pos? settling) (or grew (and (> (- (now) settling) 8000) (> cargo start-load)))) (set! settling 0))
      (when (zero? settling)
        (set! (.-leg link) (.-turn link))
        (let [place (str (.-at home) mark)]
          (when (not= place place-was) (set! (.-when link) (max (js/Date.now) (inc (.-when link)))))
          (set! place-was place)))       ; hovering is not flying
      (when grew (count-up) (set! (.-mark link) mark))
      (keep-link)
      (when grew (tell)))))

(defn show-rest "The screen of a device that rests." []
  (let [r (resting?)]
    (set! (.-hidden ($ "rest")) (not r))
    (set! (.-hidden ($ "restMore")) gone)
    (set! (.-inert ($ "buttons")) (or r (not= visible "")))
    (when r
      (set! (.-textContent ($ "restNote"))
            (if gone
              "Umbra is open in another window"
              (str "Flying on your " (or (some-> (aget (.-peers link) (.-holder link)) .-name) "other device")))))))

(defn claim "This device flies now." []
  (put! link turn (max (js/Date.now) (inc (.-turn link))), holder (.-id link)))
(defn take-turn []
  (when (and link (not (.-fresh link)) (not gone))
    (claim)
    (sets! settling (now), start-load cargo)
    (keep-link)
    (show-rest)
    (hail)))

(defn share-sky [] (doseq [n (concat (arr (.keys skies)) (arr archive))] (.add queue n)))
(defn send-square "One square of the queue." []
  (let [n (.. queue values next -value)]
    (.delete queue n)
    (seal (.-code link)
          (joined #js [2 (bit-shift-right n 8) (bit-and n 255) (if (.has archive n) 1 0)]
                  (or (.get skies n) (js/Uint8Array. 512))))))
