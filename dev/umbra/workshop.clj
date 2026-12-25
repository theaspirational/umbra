;; SPDX-License-Identifier: MPL-2.0
(ns umbra.workshop
  "The host's line to the friends in a workshop: the key, the seal and the two
  public message servers. What is said, and to whom, is decided in workshop.py.

  The key is made here, on the first start, and stays in .dev/workshop.json.
  Whoever has it can change the game in the friends' browsers, so it never
  goes anywhere. The invitation holds only its fingerprint. The packets are
  described in PROTOCOL.md."
  (:require [cljs.vendor.clojure.data.json :as json]
            [clojure.java.io :as io])
  (:import (java.io ByteArrayOutputStream File)
           (java.math BigInteger)
           (java.net URI)
           (java.net.http HttpClient WebSocket WebSocket$Listener)
           (java.nio ByteBuffer)
           (java.nio.file Files)
           (java.nio.file.attribute PosixFilePermissions)
           (java.security KeyFactory KeyPairGenerator MessageDigest PrivateKey SecureRandom Signature)
           (java.security.interfaces ECPublicKey)
           (java.security.spec ECGenParameterSpec PKCS8EncodedKeySpec)
           (java.time Duration)
           (java.util Arrays Base64)
           (java.util.concurrent LinkedBlockingQueue TimeUnit)
           (javax.crypto Cipher)
           (javax.crypto.spec GCMParameterSpec SecretKeySpec)))

(def ^:private ^SecureRandom dice (SecureRandom.))
(defn- random-bytes ^bytes [n] (let [a (byte-array n)] (.nextBytes dice a) a))
(defn- utf8 ^bytes [^String s] (.getBytes s "UTF-8"))
(defn- joined ^bytes [& parts]
  (let [out (ByteArrayOutputStream.)] (doseq [^bytes p parts] (.write out p 0 (alength p))) (.toByteArray out)))
(defn- hash-of ^bytes [& parts] (.digest (MessageDigest/getInstance "SHA-256") (apply joined parts)))
(defn- hex [^bytes a] (apply str (map #(format "%02x" %) a)))
(defn- to64 [^bytes a] (.encodeToString (Base64/getEncoder) a))
(defn- from64 ^bytes [^String s] (.decode (Base64/getDecoder) s))
(defn- piece ^bytes [^bytes a from to] (Arrays/copyOfRange a (int from) (int to)))

;; ---------- the key ----------
(defn- coordinate "32 bytes, whatever the number needs." [^BigInteger v]
  (let [a (.toByteArray v) n (alength a)]
    (if (> n 32) (piece a (- n 32) n) (joined (byte-array (- 32 n)) a))))

(defn- new-key []
  (let [pair (.generateKeyPair (doto (KeyPairGenerator/getInstance "EC") (.initialize (ECGenParameterSpec. "secp256r1") dice)))
        w (.getW ^ECPublicKey (.getPublic pair))]
    {:private (to64 (.getEncoded (.getPrivate pair)))
     :public (to64 (joined (byte-array [4]) (coordinate (.getAffineX w)) (coordinate (.getAffineY w))))
     ;; 130 random bits: the room, and who may speak in it.
     :code (apply str (repeatedly 26 #(nth "0123456789abcdefghjkmnpqrstvwxyz" (.nextInt dice 32))))}))

(defn- write-own "Only this user of the computer may read it, from the first byte on." [^File file text]
  (io/make-parents file)
  (Files/deleteIfExists (.toPath file))
  (try (Files/createFile (.toPath file) (into-array [(PosixFilePermissions/asFileAttribute (PosixFilePermissions/fromString "rw-------"))]))
       (catch UnsupportedOperationException _))
  (spit file text))

(defn- own-key [^File file fresh]
  (or (when (and (.isFile file) (not fresh)) (json/read-str (slurp file) :key-fn keyword))
      (let [k (new-key)] (write-own file (json/write-str k)) k)))

;; ---------- the seal ----------
(defonce ^:private room (atom nil))      ; {:signer :public :key :down :up}

(defn enter "What follows from the code of a room." [{:keys [private public code]}]
  (let [topic (str "umbra/w1/" (hex (piece (hash-of (utf8 (str "umbra/w1/topic/" code))) 0 16)))]
    (reset! room {:signer (.generatePrivate (KeyFactory/getInstance "EC") (PKCS8EncodedKeySpec. (from64 private)))
                  :public (from64 public)
                  :key (SecretKeySpec. (hash-of (utf8 (str "umbra/w1/key/" code))) "AES")
                  :down (str topic "/d")
                  :up (str topic "/u")})))

(defn- cipher ^Cipher [mode iv topic]
  (doto (Cipher/getInstance "AES/GCM/NoPadding")
    (.init (int mode) ^SecretKeySpec (:key @room) (GCMParameterSpec. 128 iv))
    (.updateAAD (utf8 topic))))
(defn- seal [topic body]
  (let [iv (random-bytes 12)] (joined (byte-array [9 1]) iv (.doFinal (cipher Cipher/ENCRYPT_MODE iv topic) ^bytes body))))
(defn- open "The words of a guest, or nil." [topic ^bytes a]
  (when (and (<= 30 (alength a) 4000) (= 9 (aget a 0)) (= 1 (aget a 1)))
    (try (.doFinal (cipher Cipher/DECRYPT_MODE (piece a 2 14) topic) (piece a 14 (alength a))) (catch Exception _))))

(defn- signed "1, the signature, the public key, then the words." [^bytes words]
  (let [s (doto (Signature/getInstance "SHA256withECDSAinP1363Format")
            (.initSign ^PrivateKey (:signer @room) dice)
            (.update (joined (utf8 "umbra/w1/head\n") words)))]
    (joined (byte-array [1]) (.sign s) (:public @room) words)))

;; ---------- MQTT 3.1.1, as in radio.cljs ----------
(defn- field [text] (let [a (utf8 text) n (alength a)] (joined (byte-array [(unchecked-byte (bit-shift-right n 8)) (unchecked-byte n)]) a)))
(defn- packet [head & parts]
  (let [^bytes body (apply joined parts)]
    (loop [n (alength body) size []]
      (let [more (bit-shift-right n 7) size (conj size (unchecked-byte (+ (bit-and n 127) (if (pos? more) 128 0))))]
        (if (pos? more) (recur more size) (joined (byte-array [(unchecked-byte head)]) (byte-array size) body))))))

(defn- split "[packets rest]: whole packets as [kind body], and what is left over." [^bytes a]
  (loop [off (int 0) found []]
    (let [[n from] (loop [i (inc off) n 0 m 1]
                     (when (< i (alength a))
                       (let [v (bit-and 255 (aget a i)) n (+ n (* m (bit-and v 127)))]
                         (if (> v 127) (recur (inc i) n (* m 128)) [n (inc i)]))))]
      (if (and n (<= (+ from n) (alength a)))
        (recur (int (+ from n)) (conj found [(bit-shift-right (bit-and 255 (aget a off)) 4) (piece a from (+ from n))]))
        [found (piece a off (alength a))]))))

(defonce ^:private lines (atom []))      ; one queue per server, of what is to be sent

(defn- hold "One server, for as long as the workshop runs. A lost line comes back by itself."
  [^HttpClient client server ^LinkedBlockingQueue queue hear tell]
  (loop [wait 1]
    (let [name (.getHost (URI/create server))
          rest-of (atom (byte-array 0)) asked (atom nil) up (atom false)
          over (promise)
          listener (reify WebSocket$Listener
                     (onOpen [_ ws] (.request ws 1))
                     (onBinary [_ ws data _last]
                       (let [chunk (byte-array (.remaining data))]
                         (.get data chunk)
                         (try
                           (let [[found left] (split (joined @rest-of chunk))]
                             (reset! rest-of left)
                             (when (> (alength ^bytes left) 100000) (deliver over "too much"))
                             (doseq [[kind ^bytes body] found]
                               (case (int kind)
                                 2 (if (zero? (aget body 1))
                                     (do (.offer queue (packet 0x82 (byte-array [0 1]) (field (:up @room)) (byte-array [0])))
                                         (reset! up true)
                                         (tell name true))
                                     (deliver over "refused"))
                                 3 (let [n (+ 2 (* 256 (bit-and 255 (aget body 0))) (bit-and 255 (aget body 1)))]
                                     (when (= (:up @room) (String. body 2 (int (- n 2)) "UTF-8"))
                                       (hear (piece body n (alength body)))))
                                 13 (reset! asked nil)
                                 nil)))
                           (catch Exception _ (deliver over "a broken packet"))))
                       (.request ws 1)
                       nil)
                     (onClose [_ _ _ _] (deliver over "closed") nil)
                     (onError [_ _ e] (deliver over (str e))))
          ^WebSocket ws (try (-> (.newWebSocketBuilder client) (.subprotocols "mqtt" (make-array String 0)) (.connectTimeout (Duration/ofSeconds 15))
                                 (.buildAsync (URI/create server) listener) (.get 20 TimeUnit/SECONDS))
                             (catch Exception _ nil))
          say (fn [^bytes a] (.get (.sendBinary ws (ByteBuffer/wrap a) true) 20 TimeUnit/SECONDS))]
      (when ws
        (try
          (.clear queue)
          (say (packet 0x10 (field "MQTT") (byte-array [4 2 0 60]) (field (str "um" (hex (random-bytes 9))))))
          (let [opened (System/nanoTime)
                seconds #(/ (- (System/nanoTime) (long %)) 1e9)]
            (loop [quiet (System/nanoTime)]
              (when-not (or (realized? over) (and @asked (> (seconds @asked) 12)) (and (not @up) (> (seconds opened) 25)))
                (let [next (when @up (.poll queue 500 TimeUnit/MILLISECONDS))]
                  (when-not @up (Thread/sleep 30))
                  (when next (say next) (Thread/sleep 12)) ; small steps, so that no server is flooded
                  (if (and @up (nil? @asked) (> (seconds quiet) 15))
                    (do (reset! asked (System/nanoTime)) (say (packet 0xc0)) (recur (System/nanoTime)))
                    (recur quiet))))))
          (catch Exception _))
        (.abort ws))
      (when @up (tell name false))
      (Thread/sleep (* 1000 (long (if @up 1 wait))))
      (recur (if @up 1 (min 30 (* 2 (long wait))))))))

(defn say "One message for all guests, as workshop.py wrote it." [{:keys [body head]}]
  (let [body (from64 body)
        p (packet 0x30 (field (:down @room)) (seal (:down @room) (if head (signed body) body)))]
    (doseq [^LinkedBlockingQueue q @lines] (.offer q p))))

(defn start
  "Opens the room. order brings a message to dev.py."
  [{:keys [servers fresh]} order]
  (let [k (own-key (io/file ".dev/workshop.json") fresh)
        heard (LinkedBlockingQueue. 2000)
        known (java.util.LinkedHashSet.)
        client (HttpClient/newHttpClient)
        run (fn [f] (doto (Thread. ^Runnable f) (.setDaemon true) .start))]
    (enter k)
    (order {:do "room" :code (:code k) :print (hex (piece (hash-of (:public @room)) 0 16))})
    (run (fn []
           (loop []
             (let [^bytes a (.take heard) id (when (> (alength a) 14) (hex (piece a 2 14)))]
               (when (and id (.add known id)) ; both servers bring every message
                 (when (> (.size known) 5000) (.remove known (first known)))
                 (when-let [^bytes words (open (:up @room) a)]
                   (try (order {:do "guest" :text (String. words "UTF-8")}) (catch Exception _)))))
             (recur))))
    (reset! lines (vec (for [server servers]
                         (let [q (LinkedBlockingQueue. 3000)]
                           (run #(hold client server q (fn [a] (.offer heard a))
                                       (fn [name up] (try (order {:do "line" :server name :up up}) (catch Exception _)))))
                           q))))))
