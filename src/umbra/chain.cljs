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
  (:require [umbra.base :refer [$ now encode-text plain joined random-bytes digits16 check-sum save-local arr]]
            [umbra.lang :refer [imul put! sets!]]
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

(def ^:private marks "0123456789abcdefghjkmnpqrstvwxyz") ; no i, l, o or u to misread
(defn token [n] (.join (.map (arr (random-bytes n)) #(.charAt marks (bit-and % 31))) ""))
(defonce nonce (token 12))               ; this window
(defn- check2 [s]
  (let [h (check-sum (encode-text s))]
    (str (.charAt marks (bit-and h 31)) (.charAt marks (bit-and (bit-shift-right h 5) 31)))))
(defn new-code "130 random bits and a check." [] (let [s (token 26)] (str s (check2 s))))
(defn read-code "A code that was typed, pasted or came as the whole address. \"\" if it is none." [text]
  (let [s (-> (js/String text) (.split "#") .pop .toLowerCase
              (.replace (js/RegExp. "[^a-z0-9]" "g") "")
              (.replace (js/RegExp. "o" "g") "0")
              (.replace (js/RegExp. "[il]" "g") "1"))]
    (if (and (= (count s) 28) (= (check2 (.slice s 0 26)) (.slice s 26))) s "")))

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

(defn- opener "What to do with a message on this lane." [lane listener]
  (^:async fn [a]
    (when (and (<= 46 (.-length a) 4000) (= (aget a 0) 8) (= (aget a 1) 1))
      (let [a (.slice a) iv (.slice a 2 14) id (.join iv)]
        (when-not (.has known id)
          (try
            (let [b (js/Uint8Array.
                     (await (.decrypt js/crypto.subtle
                                      #js {:name "AES-GCM" :iv iv :additionalData (encode-text (.-name lane))}
                                      (.-key lane) (.slice a 14))))]
              (when-not (or (.has known id) (not (identical? (.get lanes (.-code lane)) lane)))
                (.add known id)
                (when (> (.-size known) 4000) (.delete known (.. known values next -value)))
                (cond
                  (= (aget b 0) 1) (listener (js/JSON.parse (.decode plain (.slice b 1))))
                  (and (= (aget b 0) 2) (= (.-length b) 516)) (hear-square b))))
            (catch :default _ nil)))))))

(defn ^:async open-lane
  "The secret gives an address and a key, and neither gives the other."
  [code listener]
  (let [hash #(.digest js/crypto.subtle "SHA-256" (encode-text (str "umbra/s1/" js/WORLD "/" % "/" code)))
        topic (js/Uint8Array. (await (hash "topic")))
        name (str "umbra/s1/" js/WORLD "/" (.join (.map (.slice (arr topic) 0 16) #(digits16 %)) ""))
        raw (await (hash "key"))
        key (await (.importKey js/crypto.subtle "raw" raw "AES-GCM" false #js ["encrypt" "decrypt"]))
        lane #js {:code code :name name :key key}]
    (.set lanes code lane)
    (tune name (opener lane listener))
    lane))
(defn close-lane [code]
  (let [lane (.get lanes code)]
    (.delete lanes code)
    (when lane (tune (.-name lane)))))

(defn ^:async seal "Says something on a lane. A byte array goes as it is, an object as JSON." [code body]
  (let [lane (.get lanes code)]
    (when (and lane (connected?))
      ;; Every note has the same length, so its size tells nothing.
      (let [body (if (instance? js/Uint8Array body)
                   body
                   (joined #js [1] (encode-text (.padEnd (js/JSON.stringify body) 1200))))
            iv (random-bytes 12)
            box (await (.encrypt js/crypto.subtle
                                 #js {:name "AES-GCM" :iv iv :additionalData (encode-text (.-name lane))}
                                 (.-key lane) body))]
        (.add known (.join iv))
        (broadcast (joined #js [8 1] iv (js/Uint8Array. box)) (.-name lane))))))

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
               b (if (untouched?) 1 0), s (sky-mark), p (planet-now)))
       (set! told (js/JSON.stringify #js [(.-p o) (.-t o)]))
       (seal (.-code link) o)))))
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
