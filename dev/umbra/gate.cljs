;; SPDX-License-Identifier: MPL-2.0
(ns umbra.gate
  "The page a friend opens to join a workshop. It says what joining means, keeps
  the game in a sealed frame and lets a change in only if the host signed it.
  This part is never changed from outside.

  The host says what is in force with one signed head. It names a list, the list
  names every file, the rules and single forms, all by the hash of their text.
  What is not here yet is asked for. So a friend who comes late and an undo need
  nothing special: they are a list like any other."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ now arr encode-text plain joined random-bytes digits16 tidy on]]
            [umbra.lang :refer [min max random round each put! sets!]]
            [umbra.radio :as radio]))

;; ---------- the invitation ----------
(defonce code "")                        ; the room
(defonce print-of "")                    ; the fingerprint of the host's key
(defonce down "")                        ; topics
(defonce up "")
(defonce lock nil)                       ; seals what is said in the room
(defonce me (.join (.map (arr (random-bytes 8)) #(digits16 %)) ""))
(defonce joined? false)

(def subtle (.-subtle js/crypto))
(defn- hex [bytes] (.join (.map (arr (js/Uint8Array. bytes)) #(digits16 %)) ""))
(defn- ^:async digest [bytes] (js/Uint8Array. (await (.digest subtle "SHA-256" bytes))))
(defn ^:async mark "The short hash everything goes by." [text] (hex (.slice (await (digest (encode-text text))) 0 16)))

(defn- read-invitation []
  (when-let [m (.match (str js/GATE.invite js/location.hash) (js/RegExp. "([0-9a-z]{26})\\.([0-9a-f]{32})$"))]
    (sets! code (aget m 1), print-of (aget m 2))))

;; ---------- what is known ----------
(defonce base nil)                       ; {:page :files :rules} as they came with this page
(defonce engine nil)                     ; the bytes of CLIPS
(defonce texts (js/Map.))                ; hash to text
(defonce parts (js/Map.))                ; hash to the pieces that came so far
(defonce wanted (js/Set.))
(defonce heard-part 0)
(defonce head nil)                       ; the newest the host signed
(defonce heard-host 0)
(defonce refused nil)                    ; {:n :why} the change that did not work here
(defonce call "")                        ; the name of the pilot in the game

;; What is in force in the frame: n, files (path to hash), rules and forms.
(defonce origin nil)
(defonce inside nil)
(defonce last-once 0)

(defn- unpack [text how]
  (let [bytes (.from js/Uint8Array (js/atob text) #(.charCodeAt % 0))]
    (js/Response. (.pipeThrough (.stream (js/Blob. #js [bytes])) (js/DecompressionStream. how)))))

(defn- ^:async unfold "At most three million letters come out, whatever went in." [bytes]
  (let [reader (.getReader (.pipeThrough (.stream (js/Blob. #js [bytes])) (js/DecompressionStream. "deflate")))
        out #js []]
    (loop [size 0]
      (let [r (await (.read reader))]
        (cond
          (.-done r) (.decode plain (js/Uint8Array. (await (.arrayBuffer (js/Blob. out)))))
          (> size 3e6) (do (.cancel reader) (throw (js/Error. "Too long")))
          :else (do (.push out (.-value r)) (recur (+ size (.. r -value -length)))))))))

;; ---------- what the friend sees around the game ----------
(defn- text! [id s] (set! (.-textContent ($ id)) s))
(defn- status [s] (text! "status" s))
(defonce tag-timer 0)
(defn- tag "The line under the game. It is outside the frame, so the host cannot change it."
  ([s] (tag s 0))
  ([s ms]
   (text! "news" s)
   (js/clearTimeout tag-timer)
   (when (pos? ms) (set! tag-timer (js/setTimeout #(text! "news" "") ms)))))

;; ---------- talking to the host ----------
(defn ^:async seal [bytes]
  (let [iv (random-bytes 12)
        box (await (.encrypt subtle #js {:name "AES-GCM" :iv iv :additionalData (encode-text up)} lock bytes))]
    (joined #js [9 1] iv (js/Uint8Array. box))))

(defn- missing "The numbers of the pieces that have not come yet, or all of them." [h]
  (if-let [p (.get parts h)]
    #js [h (.slice (.filter (.from js/Array #js {:length (.-count p)} (fn [_ i] i)) #(not (aget (.-got p) %))) 0 60)]
    #js [h]))

(defn ^:async report "Who is here, what is in force here and what is still needed."
  ([] (report nil))
  ([more]
   (when joined?
     (let [o (js/Object.assign #js {:g me :name (.slice (tidy (.-value ($ "name"))) 0 20) :call call
                                    :n (if inside (.-n inside) 0) :away (.-hidden js/document)}
                               (when refused #js {:bad (.slice (.-why refused) 0 600) :badn (.-n refused)})
                               (when (pos? (.-size wanted)) #js {:want (.map (.slice (arr wanted) 0 50) missing)})
                               more)]
       (radio/broadcast (await (seal (encode-text (js/JSON.stringify o)))) up)))))

;; ---------- the sealed frame ----------
(defonce frame nil)
(defonce answers (js/Map.))              ; what the frame still has to answer
(defonce orders 0)
(defonce oops-at -1e5)

(defn- await-word "What the frame says under this name, or an error after a while." [name seconds]
  (js/Promise. (fn [done fail]
                 (.set answers name done)
                 (js/setTimeout #(when (= (.get answers name) done)
                                   (.delete answers name)
                                   (fail (js/Error. "The game stopped answering")))
                                (* 1000 seconds)))))
(defn- word [name v] (when-let [done (.get answers name)] (.delete answers name) (done v)))
(defn- to-frame [message] (.postMessage (.-contentWindow frame) message "*"))

(defn- hear-frame [e]
  (when (and frame (identical? (.-source e) (.-contentWindow frame)) (object? (.-data e)))
    (let [o (.-data e)]
      (cond
        (.-hello o) (word "hello" true)
        (.-ready o) (word "ready" (str (.-ready o)))
        (.-id o) (word (.-id o) (or (.-error o) ""))
        ;; Something went wrong later, in flight. The host hears of it.
        (.-trouble o) (when (> (- (now) oops-at) 5000)
                        (set! oops-at (now))
                        (report #js {:oops (.slice (str (.-trouble o)) 0 600)}))))))

(defn- ^:async open-frame
  "allow-scripts and nothing else: the frame has an origin of its own that
  equals no other, so it sees no storage, no cookies and not this page either."
  []
  (some-> frame .remove)
  (let [f (js/document.createElement "iframe") hello (await-word "hello" 20)]
    (set! frame f)
    (.setAttribute f "sandbox" "allow-scripts")
    (.setAttribute f "allow" "autoplay")
    (.setAttribute f "title" "Umbra")
    (set! (.-srcdoc f) (.replace (.-page base) "__ROOM__" (.-world origin)))
    (.append ($ "stage") f)
    (await hello)
    (let [ready (await-word "ready" 30)]
      (to-frame #js {:boot #js {:files (.-files base) :engine engine}})
      (set! call (await ready))
      (set! inside origin)
      (.focus f))))

;; ---------- bringing a state into force ----------
(defn- form-key [f] (str (aget f 0) (aget f 1)))

(defn plan "What takes a game from one state to another." [from to]
  (let [kept (js/Set. (.map (.-forms to) form-key))
        there (js/Set. (.map (.-forms from) form-key))
        ;; A form that is gone leaves with its file, which is loaded again.
        again (js/Set. (.map (.filter (.-forms from) #(not (.has kept (form-key %)))) #(aget % 1)))
        files (.filter (.-files to) (fn [f] (or (.has again (aget f 0)) (not= (aget f 1) (.get (.-by from) (aget f 0))))))
        fresh (js/Set. (.map files #(aget % 0)))
        forms (.filter (.-forms to) #(or (.has fresh (aget % 1)) (not (.has there (form-key %)))))]
    #js {:files (.map files (fn [f] #js [(aget f 0) (.get texts (aget f 1))]))
         :rules (when (not= (.-rules from) (.-rules to)) (js/JSON.parse (.get texts (.-rules to))))
         :forms (.map forms #(.get texts (aget % 0)))
         :once #js []}))

(defn- ^:async bring "\"\" if the frame took it, or the reason." [order]
  (let [id (str "o" (set! orders (inc orders))) told (await-word id 25)]
    (to-frame (js/Object.assign order #js {:id id}))
    (try (await told) (catch :default e (.-message e)))))

(defn- ^:async go-to [to once]
  (when-not frame (await (open-frame)))
  (let [from inside
        why (await (bring (js/Object.assign (plan from to) #js {:once once})))]
    (if (= why "")
      (do (sets! inside to, refused nil) true)
      (do
        (set! refused #js {:n (.-n to) :why why})
        (let [stuck (await (bring (plan to from)))]
          (when (not= stuck "")          ; a game that cannot go back starts anew
            (set! (.-why refused) (str why "\nThen the game had to start anew: " stuck))
            (await (open-frame))
            (when (= "" (await (bring (plan origin from)))) (set! inside from))))
        false))))

(defn- state-of [n o]
  #js {:n n :files (.-files o) :by (js/Map. (.-files o)) :rules (.-rules o) :forms (.-forms o) :once (.-once o)})

(defn- need "Which of these texts are not here." [hashes] (.filter hashes #(not (.has texts %))))

(defn- ^:async step []
  (let [h head]
    (when (and joined? h (not= (.-n h) (.-n inside)) (not= (.-n h) (some-> refused .-n)))
      (.clear wanted)
      (if (not (.has texts (.-list h)))
        (.add wanted (.-list h))
        (let [to (state-of (.-n h) (js/JSON.parse (.get texts (.-list h))))
              once (.filter (.-once to) #(and (pos? last-once) (> (aget % 0) last-once)))]
          (doseq [m (need (.concat (.map (.-files to) #(aget % 1)) #js [(.-rules to)] (.map (.-forms to) #(aget % 0)) (.map once #(aget % 1))))]
            (.add wanted m))
          (cond
            (some #(not= (.get (.-by to) %) (.get (.-by origin) %)) ["cljs/core.js"])
            (do (.clear wanted)
                (set! refused #js {:n (.-n h) :why "This page came from another version of the compiler"})
                (tag "This page is too old for the host's game. Ask for a new link or file."))
            (zero? (.-size wanted))
            (let [first-time (nil? frame)
                  fine (await (go-to to (.map once #(.get texts (aget % 1)))))]
              (set! last-once (reduce #(max %1 (aget %2 0)) (max last-once 1) (.-once to)))
              (status "")
              (cond first-time (tag "You are in. The host can change the game at any moment." 8000)
                    fine (tag (str "Changed: " (.-note h)) 6000)
                    :else (tag "That change did not work here. The one before stays." 6000))))))
      (when (pos? (.-size wanted)) (set! heard-part (now)))
      (await (report)))))

(defonce busy false)
(defonce again false)
(defn ^:async advance "One step at a time, however the news come in." []
  (if busy
    (set! again true)
    (do
      (set! busy true)
      (try (await (step)) (catch :default e (js/console.error e) (tag "Something went wrong. Leave and join again.")))
      (set! busy false)
      (when again (set! again false) (await (advance))))))

;; ---------- hearing the host ----------
(defn ^:async signed-head "The words of the host, or nil. The key has to be the one in the invitation." [b]
  (let [signature (.slice b 1 65) key (.slice b 65 130) words (.slice b 130)]
    (when (and (> (.-length words) 1) (= print-of (hex (.slice (await (digest key)) 0 16))))
      (let [k (await (.importKey subtle "raw" key #js {:name "ECDSA" :namedCurve "P-256"} false #js ["verify"]))]
        (when (await (.verify subtle #js {:name "ECDSA" :hash "SHA-256"} k signature (joined (encode-text "umbra/w1/head\n") words)))
          (js/JSON.parse (.decode plain words)))))))

(defn- ^:async hear-head [b]
  (when-let [h (await (signed-head b))]
    ;; The signature holds for this room and never for a state older than the last.
    (when (and (= (.-room h) down) (js/Number.isSafeInteger (.-n h)))
      (when (>= (.-n h) (if head (.-n head) 1))
        (set! heard-host (now))
        (if (.-closed h)
          (do (set! heard-host -1e9) (tag "The host closed the workshop. You can fly on."))
          (when (or (nil? head) (> (.-n h) (.-n head)))
            (set! head h)
            (await (advance))))))))

(defn- ^:async hear-part "Hash, number, how many there are, bytes. The hash decides, so nobody needs to sign it." [b]
  (let [d (js/DataView. (.-buffer b)) h (hex (.slice b 1 17)) i (.getUint16 d 17) n (.getUint16 d 19)]
    (when (and (.has wanted h) (< i n) (<= n 300))
      (set! heard-part (now))
      (let [p (or (.get parts h) #js {:count n :got #js []})]
        (.set parts h p)
        (when (= n (.-count p))
          (aset (.-got p) i (.slice b 21))
          (when (= n (count (filter some? (.-got p))))
            (.delete parts h)
            (let [text (try (await (unfold (apply joined (.-got p)))) (catch :default _ nil))]
              (when (and text (= h (await (mark text))))
                (.set texts h text)
                (.delete wanted h)
                (when (zero? (.-size wanted)) (await (advance)))))))))))

(defonce known (js/Set.))
(defn ^:async hear [a]
  (when (and (<= 31 (.-length a) 4000) (= (aget a 0) 9) (= (aget a 1) 1))
    (let [a (.slice a) iv (.slice a 2 14) id (.join iv)]
      (when-not (.has known id)          ; both servers bring every message
        (.add known id)
        (when (> (.-size known) 4000) (.delete known (.. known values next -value)))
        (try
          (let [b (js/Uint8Array. (await (.decrypt subtle #js {:name "AES-GCM" :iv iv :additionalData (encode-text down)} lock (.slice a 14))))]
            (case (aget b 0)
              1 (await (hear-head b))
              2 (await (hear-part b))
              nil))
          (catch :default _ nil))))))

;; ---------- joining and leaving ----------
(defn- ^:async prepare "Unpacks the game that came with this page and names its texts." []
  (let [[o bytes] (await (js/Promise.all #js [(.json (unpack js/GATE.packed "deflate")) (.arrayBuffer (unpack js/GATE.engine "deflate"))]))
        files (.filter (.-files o) #(not= (aget % 0) "goog/base.js"))
        marks (await (js/Promise.all (.map files #(mark (aget % 1)))))
        rules (await (mark (.-rules o)))]
    (.forEach files (fn [f i] (.set texts (aget marks i) (aget f 1))))
    (.set texts rules (.-rules o))
    (sets! base o, engine bytes)
    (set! origin (state-of 0 #js {:files (.map files (fn [f i] #js [(aget f 0) (aget marks i)])) :rules rules :forms #js [] :once #js []}))
    (set! (.-world origin) (str "w-" (.slice (await (mark (str "umbra/w1/world/" code))) 0 12)))
    (set! inside origin)))

(defn- ^:async enter []
  (let [topic (str "umbra/w1/" (await (mark (str "umbra/w1/topic/" code))))
        key (await (digest (encode-text (str "umbra/w1/key/" code))))]
    (sets! down (str topic "/d"), up (str topic "/u"))
    (set! lock (await (.importKey subtle "raw" key "AES-GCM" false #js ["encrypt" "decrypt"])))))

(defn- ^:async join []
  (set! (.-disabled ($ "join")) true)
  (status "Looking for the host…")
  (when-not base (await (prepare)))
  (when-not lock (await (enter)))
  (set! joined? true)
  (radio/tune down #(hear %))
  (set! (.-hidden ($ "ask")) true)
  (set! (.-hidden ($ "flight")) false)
  (js/setTimeout (^:async fn [] (when (and joined? (nil? head) (nil? frame))
                                  (status "")
                                  (tag "The host is not here yet. This is the game as it came with the page.")
                                  (await (open-frame))))
                 15000))

(defn- ^:async leave []
  (await (report #js {:bye 1}))
  (set! joined? false)
  (radio/tune down)
  (some-> frame .remove)
  (sets! frame nil, head nil, inside origin, refused nil, last-once 0, heard-host 0, call "")
  (.clear wanted)
  (.clear parts)
  (tag "")
  (set! (.-disabled ($ "join")) false)
  (set! (.-hidden ($ "flight")) true)
  (set! (.-hidden ($ "ask")) false)
  (status "You left. The game and its planet are gone from this page."))

(defn- watch []
  (radio/maintain)
  (when joined?
    (when (and (pos? (.-size wanted)) (> (- (now) heard-part) 2500))
      (set! heard-part (now))
      (report))
    (when (and (pos? heard-host) (> (- (now) heard-host) 45000))
      (set! heard-host 0)
      (tag "No word from the host. You can fly on."))))

(defn start []
  (each [b radio/brokers i] (set! (.-url b) (aget js/GATE.servers i)))
  (set! radio/ready #(report))
  (read-invitation)
  (cond
    (= code "") (status "This page needs an invitation. Ask the host for the whole link, or for the file.")
    (nil? subtle) (status "This page has to be opened from an https address or as a file.")
    :else (do (text! "print" (.replace print-of (js/RegExp. "(.{4})(?=.)" "g") "$1 "))
              (set! (.-disabled ($ "join")) false)))
  (set! (.-onsubmit ($ "ask")) (fn [e] (.preventDefault e) (when-not joined? (join))))
  (set! (.-onclick ($ "leave")) #(leave))
  (on js/globalThis "message" :frame #(hear-frame %))
  (on js/globalThis "pagehide" :bye #(report #js {:bye 1}))
  (on js/document "visibilitychange" :seen #(report))
  (js/setInterval #(watch) 120)
  (js/setInterval #(report) (round (+ 9000 (* 1500 (random))))))

(start)
