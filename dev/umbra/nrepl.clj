;; SPDX-License-Identifier: MPL-2.0
(ns umbra.nrepl
  "A small nREPL server, so that editors can connect. It speaks the documented
  protocol: https://nrepl.org/nrepl/design/overview.html

  A session starts in Clojure, as editors expect, and (umbra.dev/cljs) turns it
  into one that runs in the game."
  (:require [clojure.main :as main]
            [clojure.string :as str])
  (:import (java.io BufferedInputStream BufferedOutputStream ByteArrayOutputStream EOFException InputStream OutputStream PushbackInputStream StringReader Writer)
           (java.net InetAddress ServerSocket Socket)
           (java.util UUID)))

;; ---------- bencode ----------
(defn- until [^InputStream in end]
  (loop [s ""] (let [c (.read in)] (cond (neg? c) (throw (EOFException.)) (= c (int end)) s :else (recur (str s (char c)))))))

(defn read-message [^PushbackInputStream in]
  (let [c (.read in)]
    (case (if (neg? c) :end (char c))
      :end (throw (EOFException.))
      \i (parse-long (until in \e))
      \l (loop [v []] (let [c (.read in)] (if (= c (int \e)) v (do (.unread in c) (recur (conj v (read-message in)))))))
      \d (loop [m {}] (let [c (.read in)] (if (= c (int \e)) m (do (.unread in c) (let [k (read-message in)] (recur (assoc m (keyword k) (read-message in))))))))
      (String. (.readNBytes in (parse-long (str (char c) (until in \:)))) "UTF-8"))))

(defn- write-value [^OutputStream out v]
  (let [text #(.write out (.getBytes ^String % "UTF-8"))]
    (cond
      (integer? v) (text (str "i" v "e"))
      (map? v) (do (text "d") (doseq [[k x] (sort-by (comp name key) v) :when (some? x)] (write-value out (name k)) (write-value out x)) (text "e"))
      (coll? v) (do (text "l") (run! #(write-value out %) v) (text "e"))
      :else (let [s (if (instance? clojure.lang.Named v) (name v) (str v))]
              (text (str (alength (.getBytes ^String s "UTF-8")) ":" s))))))

;; ---------- sessions ----------
(defonce ^:private sessions (atom {}))   ; id to {:page true, :space the namespace}
(def ^:private ^:dynamic *session* nil)
(defn switch! "This session talks to the game from now on." [space] (swap! sessions update *session* assoc :page true :space space))

(defn- open-session [from]
  (let [id (str (UUID/randomUUID))]
    (swap! sessions assoc id (get @sessions from {:page false :space 'user}))
    id))

(defn- tell-writer "Everything printed goes to the editor as it comes." ^Writer [say key]
  (let [held (StringBuilder.)]
    (proxy [Writer] []
      (write ([x] (.append held (if (integer? x) (char x) x)))
             ([x from n] (.append held (if (string? x) (subs x from (+ from n)) (String. ^chars x (int from) (int n))))))
      (flush [] (when (pos? (.length held)) (say {key (str held)}) (.setLength held 0)))
      (close []))))

(defn- in-clojure [{:keys [code space say]}]
  (binding [*ns* (create-ns space)]
    (when (= space 'user) (refer-clojure))
    (let [in (clojure.lang.LineNumberingPushbackReader. (StringReader. code)) end (Object.)]
      (loop []
        (let [form (read {:eof end :read-cond :allow} in)]
          (when-not (identical? form end) (say (pr-str (eval form))) (recur)))))
    (ns-name *ns*)))

(defn- run [{:keys [evaluate explain]} {:keys [code ns file line column session]} send]
  (let [{:keys [page space] :or {space 'user}} (@sessions session)
        space (if (and ns (or page (find-ns (symbol ns)))) (symbol ns) space)
        say (fn [m] (send m))
        out (tell-writer say :out) err (tell-writer say :err)]
    (binding [*session* session, *out* out, *err* err]
      (try
        (if (and page (= (str/trim code) ":cljs/quit"))
          (do (swap! sessions update session assoc :page false :space 'user) (say {:value ":cljs/quit" :ns "user"}))
          (let [say-value (fn [v] (.flush out) (.flush err) (say {:value v :ns (str (or (:space (@sessions session)) space))}))
                end ((if page evaluate in-clojure) {:code code :space space :file file :line line :column column :say say-value})]
            ;; A form sent from a file names its namespace. Only the prompt moves the session.
            (when (and (not ns) (= page (:page (@sessions session)))) (swap! sessions update session assoc :space end))))
        (.flush out) (.flush err)
        (say {:status ["done"]})
        (catch Throwable e
          (.flush out)
          (say {:err (str (explain e) "\n")})
          (say {:ex (str (class e)) :root-ex (str (class (main/root-cause e))) :status ["eval-error"]})
          (say {:status ["done"]}))))))

;; ---------- the server ----------
(def ^:private ops [:clone :close :describe :eval :load-file :interrupt :ls-sessions :completions :complete :lookup :info :eldoc])

(defn- answer [{:keys [meaning names] :as tools} {:keys [op session prefix symbol sym ns] :as message} send]
  (let [done #(send (assoc % :status ["done"]))
        space (clojure.core/symbol (or ns (str (:space (@sessions session) 'umbra.bench))))
        about #(when-let [s (or sym symbol)] (meaning space (clojure.core/symbol s)))]
    (case op
      "clone" (done {:new-session (open-session session)})
      "close" (do (swap! sessions dissoc session) (send {:status ["done" "session-closed"]}))
      "describe" (done {:ops (into {} (map #(vector % {})) ops)
                        :versions {:clojure (assoc *clojure-version* :version-string (clojure-version)
                                                   :qualifier "") :nrepl {:major 1 :minor 3 :incremental 0 :version-string "1.3.0"}}
                        :aux {}})
      "eval" (run tools message send)
      "load-file" (run tools (assoc message :code (:file message) :file (or (:file-path message) (:file-name message))) send)
      "interrupt" (send {:status ["done" "session-idle"]})
      "ls-sessions" (done {:sessions (keys @sessions)})
      ("completions" "complete") (done {:completions (for [n (names space (or prefix symbol ""))] {:candidate n :type "var"})})
      ("lookup" "info" "eldoc")
      (if-let [{:keys [arglists] :as found} (about)]
        (done (case op
                "lookup" {:info (assoc found :arglists (str arglists) :arglists-str (str/join "\n" arglists))}
                "info" (assoc found :arglists-str (str/join "\n" arglists) :arglists nil)
                "eldoc" {:eldoc (map #(map str %) arglists) :name (:name found) :ns (:ns found) :docstring (:doc found) :type "function"}))
        (send {:status ["done" "no-info" "no-eldoc"]}))
      (send {:status ["done" "error" "unknown-op"]}))))

(defn- talk [tools ^Socket socket]
  (let [in (PushbackInputStream. (BufferedInputStream. (.getInputStream socket)))
        out (BufferedOutputStream. (.getOutputStream socket))]
    (try
      (loop []
        (let [{:keys [id session op] :as message} (read-message in)
              session (or session (when-not (= op "clone") "0"))
              send (fn [m]
                     (let [bytes (ByteArrayOutputStream.)]
                       (write-value bytes (merge {:id (or id "unknown") :session session} m))
                       (locking out (.writeTo bytes out) (.flush out))))]
          (answer tools (assoc message :session session) send)
          (recur)))
      (catch Exception _)                ; gone, or it does not speak nREPL
      (finally (.close socket)))))

(defn serve "Listens on this computer only. Gives the port." [tools]
  (swap! sessions assoc "0" {:page true :space 'umbra.bench})   ; for clients without sessions, such as dev.py
  (let [server (ServerSocket. 0 50 (InetAddress/getByName "127.0.0.1"))
        daemon (fn [f] (doto (Thread. ^Runnable f) (.setDaemon true) .start))]
    (daemon #(loop [] (let [s (.accept server)] (daemon (fn [] (talk tools s))) (recur))))
    (.getLocalPort server)))
