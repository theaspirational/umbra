;; SPDX-License-Identifier: MPL-2.0
(ns umbra.radio
  "MQTT 3.1.1 over WebSocket: one clean session, QoS 0 topics, nothing retained.
  Every pilot holds both public servers at once, so no two friends can end up
  on different ones, and either server may fail. An unanswered ping means a
  dead link, also after a phone wakes up."
  (:refer-clojure :exclude [min])
  (:require [umbra.base :refer [now encode-text joined random-bytes digits16 arr]]
            [umbra.lang :refer [min pow random each put!]]))

(defonce brokers #js [#js {:url "wss://broker.emqx.io:8084/mqtt"}
                      #js {:url "wss://broker.hivemq.com:8884/mqtt"}])
;; Nodes keep sealed copies and do nothing else, so they get their own topics and
;; no others. The published game knows none. See vault.cljs.
(defonce nodes #js [])
(defn- box-topic? [topic] (.startsWith topic "umbra/b1/"))
(def channel (str "umbra/p4/" js/WORLD "/sky"))
(defonce aloud channel)                  ; the topic of the sun where this pilot is, see friends.cljs
;; Topic to listener: the open sky, and a private one while devices are linked.
(defonce wires (js/Map.))
(defonce ready (fn []))                  ; called when a server is ready to listen
(defonce linger 0)                       ; how long the line to a node stays open without a box, see post.cljs
(defonce node-up (fn []))                ; the same for a node

(defn connected? [] (.some brokers #(boolean (.-open %))))

;; ---------- packets ----------
(defn- text-field [s] (let [a (encode-text s) n (alength a)] (joined #js [(bit-shift-right n 8) (bit-and n 255)] a)))
(defn packet [head & parts]
  (let [body (apply joined parts)
        out #js [head]]
    (loop [n (alength body)]
      (let [more (bit-shift-right n 7)]
        (.push out (+ (js-mod n 128) (if (pos? more) 128 0)))
        (when (pos? more) (recur more))))
    (joined out body)))

(defn emit [b data]
  (let [ws (.-ws b)]
    (when (and ws (= (.-readyState ws) 1) (<= (.-bufferedAmount ws) 8000))
      (try (.send ws data) (catch :default _)))))
(defn broadcast "Says it on every open server."
  ([bytes] (broadcast bytes aloud))
  ([bytes topic]
   (let [p (packet 48 (text-field topic) bytes)]
     (each [b brokers] (when (.-open b) (emit b p))))))
(defn leave-at-nodes "The same with the mark that asks a server to keep it." [bytes topic]
  (let [p (packet 49 (text-field topic) bytes)]
    (each [b nodes] (when (.-open b) (emit b p)))))

(defn- lines [] (.concat brokers nodes))
(defn- topics-of [b] (.filter (arr (.keys wires)) #(= (box-topic? %) (boolean (.-keeps b)))))

(defn- enlist "Asks a server for all our topics." [b]
  (set! (.-asked b) (now))
  (emit b (apply packet 130 #js [0 1] (mapcat (fn [t] [(text-field t) #js [0]]) (topics-of b)))))

(defn- take-packet "One whole packet, a[from, to) without its length." [b head a from to]
  (case head
    ;; A busy server may confirm the subscription many seconds late, and already
    ;; passes packets on by then. So talk at once, and greet again when it confirms.
    32 (if (zero? (aget a (inc from)))
         (do (put! b open true, fail 0, ping (now)) (enlist b) (if (.-keeps b) (node-up) (ready)))
         (.close (.-ws b)))
    144 (if (zero? (aget a (+ from 2)))
          (do (set! (.-asked b) 0) (when-not (.-keeps b) (ready)))
          (.close (.-ws b)))
    ;; 49 brings a copy that was kept, maybe an empty one. Only a node may say so.
    (48 49) (when (and (> (- to from) 2) (or (= head 48) (.-keeps b)))
              (let [k (+ from 2 (* 256 (aget a from)) (aget a (inc from)))]
                (when (or (< k to) (and (= k to) (.-keeps b)))
                  (when-let [hear (.get wires (.apply js/String.fromCharCode nil (.subarray a (+ from 2) k)))]
                    (hear (.subarray a k to) (= head 49))))))
    nil))

(defn- parse "A chunk of the stream may hold several packets, or half of one." [b chunk]
  (let [over (min (or (.-skip b) 0) (alength chunk))
        chunk (if (pos? over) (.subarray chunk over) chunk)
        a (if (.-buf b) (joined (.-buf b) chunk) chunk) end (alength a)]
    (put! b buf nil, skip (- (or (.-skip b) 0) over))
    (loop [off 0]
      (when (< off end)
        (let [wait #(set! (.-buf b) (.slice a off))
              ;; The length takes up to four bytes, seven bits in each.
              [n i] (loop [i (inc off) n 0 m 1]
                      (when (< i end)
                        (let [v (aget a i) n (+ n (* (bit-and v 127) m)) m (* m 128)]
                          (if (and (>= v 128) (< m 2e6)) (recur (inc i) n m) [n (inc i)]))))]
          (cond
            (nil? n) (wait)
            ;; Nothing of ours is that long. It is passed over, for anybody may send it to everybody.
            (> n 16384) (if (<= (+ i n) end) (recur (+ i n)) (set! (.-skip b) (- (+ i n) end)))
            (> (+ i n) end) (wait)
            :else (do (take-packet b (aget a off) a i (+ i n))
                      (recur (+ i n)))))))))

;; ---------- connections ----------
(defn- drop-line "Back off up to half a minute, a little different for everyone." [b]
  (let [ws (.-ws b) fail (min 5 (inc (or (.-fail b) 0)))]
    (put! b ws nil, open false, fail fail, retry (+ (now) (* 800 (pow 2 fail)) (* (random) 900)))
    (try (when ws (.close ws)) (catch :default _))))

(defn- connect [b]
  (put! b open false, asked 0, buf nil, skip 0, due (now))
  (when-let [ws (try (js/WebSocket. (.-url b) "mqtt") (catch :default _ nil))]
    (set! (.-ws b) ws)
    (put! ws
          binaryType "arraybuffer"
          onopen (fn []
                   (when (identical? (.-ws b) ws)
                     (emit b (packet 16 (text-field "MQTT") #js [4 2 0 30]
                                     (text-field (str "um" (.join (.map (arr (random-bytes 9)) #(digits16 %)) "")))))))
          onmessage (fn [e]
                      (when (and (identical? (.-ws b) ws) (instance? js/ArrayBuffer (.-data e)))
                        (set! (.-due b) 0)
                        (parse b (js/Uint8Array. (.-data e)))))
          onclose (fn [] (when (identical? (.-ws b) ws) (drop-line b)))))
  (when-not (.-ws b) (set! (.-retry b) (+ (now) 30000))))

(defn- hang-up [b]
  (when-let [ws (.-ws b)]
    (put! b ws nil, open false)
    (.close ws)))

(defn maintain "Called all the time: opens, watches and revives both links." []
  (when (pos? (.-size wires))
    (each [b (lines)]
      (let [t (now) due (or (.-due b) 0) asked (or (.-asked b) 0) idle (and (.-keeps b) (zero? (.-length (topics-of b))))]
        (when-not idle (set! (.-used b) t))
        (cond
          (and idle (or (not (.-ws b)) (> (- t (or (.-used b) 0)) linger))) (hang-up b)
          (not (.-ws b)) (when (>= t (or (.-retry b) 0)) (connect b))
          (and (pos? due) (> (- t due) (if (and (.-open b) (zero? asked)) 6000 20000))) (drop-line b)
          (and (pos? asked) (> (- t asked) 9000)) (enlist b) ; no answer yet: ask again
          (and (.-open b) (zero? due) (> (- t (.-ping b)) 7000))
          (do (put! b due t, ping t) (emit b (js/Uint8Array. #js [192 0]))))))))

(defn reconnect "Hangs up and comes back as a new guest after so many milliseconds." [pause]
  (each [b (lines)]
    (hang-up b)
    (put! b fail 0, retry (+ (now) pause))))
(defn redial [] (each [b (lines)] (put! b fail 0, retry 0, ping 0)) (maintain))

(defn tune "Listen to one more topic, or without a listener stop." 
  ([topic] (tune topic nil))
  ([topic hear]
   (if hear (.set wires topic hear) (.delete wires topic))
   (each [b (lines)]
     (when (and (.-open b) (= (box-topic? topic) (boolean (.-keeps b))))
       (emit b (if hear
                 (packet 130 #js [0 1] (text-field topic) #js [0])
                 (packet 162 #js [0 2] (text-field topic))))))
   (cond hear (maintain) (zero? (.-size wires)) (each [b (lines)] (hang-up b)))))

(defn use-nodes "The nodes in force, by their addresses." [urls]
  (each [b nodes] (hang-up b))
  (set! nodes (.map urls (fn [url] #js {:url url :keeps true})))
  (maintain))
