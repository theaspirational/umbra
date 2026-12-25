;; SPDX-License-Identifier: MPL-2.0
(ns umbra.dev
  "Changes the code of the game while it runs. dev.py starts this beside itself.

  Save a file, and the functions in it are replaced in the open page. Send a
  form from an editor or from python3 dev.py repl, and it runs there. An editor
  connects over nREPL, to the port in .nrepl-port. Nothing of this is part of
  the game."
  (:require [cljs.analyzer :as ana]
            [cljs.build.api :as cljs]
            [cljs.compiler :as comp]
            [cljs.env :as env]
            [cljs.repl :as repl]
            [cljs.vendor.clojure.data.json :as json]
            [clojure.java.io :as io]
            [clojure.main :as main]
            [clojure.string :as str]
            [umbra.build :as build]
            [umbra.nrepl :as nrepl]
            [umbra.workshop :as workshop])
  (:import (java.io BufferedReader File StringReader)
           (java.net URI)
           (java.net.http HttpClient HttpRequest HttpRequest$BodyPublishers HttpResponse$BodyHandlers)))

;; ---------- the way to the page ----------
(defonce server nil)                     ; {:port … :token …} of dev.py
(def ^:private client (delay (HttpClient/newHttpClient)))

(defn order "One order for the open page, by way of dev.py." [body]
  (let [request (-> (HttpRequest/newBuilder (URI/create (str "http://127.0.0.1:" (:port server) "/do")))
                    (.header "X-Umbra" (:token server))
                    (.POST (HttpRequest$BodyPublishers/ofString (json/write-str body)))
                    .build)]
    (json/read-str (.body (.send ^HttpClient @client request (HttpResponse$BodyHandlers/ofString))) :key-fn keyword)))

;; ---------- the compiler ----------
(def out ".dev/live")
(def options (build/live-options out))
(defonce compiler (env/default-compiler-env options))
(defonce warnings (atom {}))             ; namespace to what is wrong in it
(defonce ^:private waiting (atom #{}))   ; compiled, not yet in the page

(defn- warn [type env extra]
  (when-let [text (and (ana/*cljs-warnings* type) (ana/error-message type extra))]
    (swap! warnings update ana/*cljs-ns* (fnil conj [])
             (str (some-> ana/*cljs-file* str (str/replace (str (System/getProperty "user.dir") "/") "")) ":" (:line env) ":" (:column env) " " text))))

(defn- own-spaces "Our namespaces, each after those that it needs." []
  (let [spaces (:cljs.analyzer/namespaces @compiler)
        needs (fn [s] (filter #(str/starts-with? (str %) "umbra.") (sort (distinct (vals (:requires (spaces s)))))))
        seen (atom [])]
    ((fn visit [s] (when-not (some #{s} @seen) (run! visit (needs s)) (swap! seen conj s))) 'umbra.bench)
    @seen))

(defn- js-file [space] (str (str/replace (str space) #"[.-]" {"." "/" "-" "_"}) ".js"))
(defn- stamps [] (into {} (for [s (own-spaces)] [s (.lastModified (io/file out (js-file s)))])))

(defn- explain [e]
  (let [chain (take-while some? (iterate ex-cause e))
        {:keys [file line column]} (first (keep #(let [d (ex-data %)] (when (:line d) d)) chain))
        short #(str/replace (str %) (str (System/getProperty "user.dir") "/") "")
        [_ place text] (re-find #"^\S+ \[line (\d+)[^\]]*\] (.*)" (str (ex-message (last chain))))]
    (str (when file (str (short file) ":" (or place line) (when column (str ":" column)) " "))
         (or text (short (ex-message (last chain)))))))

(defn refresh "Compiles what changed and brings it into the page." []
  (locking compiler
    (let [before (stamps)
          wrong (try
                  (ana/with-warning-handlers [warn]
                    (reset! warnings {})
                    (cljs/build (cljs/inputs "src" "dev") options compiler)
                    ;; What was compiled in an earlier run is only known from its file.
                    (when-not (next (own-spaces))
                      (env/with-compiler-env compiler
                        (comp/with-core-cljs options #(ana/analyze-file "umbra/bench.cljs" options))))
                    nil)
                  (catch Throwable e (explain e)))
          after (stamps)
          wrong (or wrong (not-empty (str/join "\n" (mapcat val @warnings))))]
      (swap! waiting into (filter #(not= (before %) (after %)) (keys after)))
      (if wrong
        (order {:do "trouble" :text wrong})
        (let [new (filter @waiting (own-spaces))]
          (reset! waiting #{})
          (order {:do "code" :changed (map js-file new)}))))))

(defn- sources []
  (into {} (for [dir ["src" "dev"] ^File f (file-seq (io/file dir)) :when (re-find #"\.clj[sc]?$" (.getName f))]
             [(str f) (.lastModified f)])))

(defn- macros-changed "Macros live in here, and what uses them has to be compiled again." [files]
  (doseq [f files :when (and (re-find #"\.clj$" f) (str/starts-with? f "src"))] (load-file f))
  (when (some #(re-find #"\.clj$" %) files)
    (doseq [s (own-spaces)] (cljs/mark-cljs-ns-for-recompile! s out))))

(defn- watch []
  (loop [seen (sources)]
    (Thread/sleep 80)
    (let [now (sources)
          changed (keep (fn [[f t]] (when (not= t (seen f)) f)) now)]
      (when (seq changed)
        (try (macros-changed changed) (refresh)
             (catch Throwable e (order {:do "trouble" :text (explain e)}))))
      (recur now))))

;; ---------- ClojureScript for the REPL ----------
;; In a workshop a definition reaches the friends too, and so does what stands
;; in (everyone …). Anything else you try stays in your own game.
(def ^:private ^:dynamic *share* nil)    ; "kept", "once" or nothing
(defn- definition? [form] (and (seq? form) (symbol? (first form)) (str/starts-with? (name (first form)) "def")))

(defrecord Page []
  repl/IJavaScriptEnv
  (-setup [_ _])
  (-evaluate [_ _ _ js]
    (let [{:keys [ok value error stack]} (order (cond-> {:do "eval" :text js}
                                                          *share* (assoc :share *share* :file (js-file ana/*cljs-ns*))))]
      (if ok
        (do (print (:out value)) (flush) {:status :success :value (:value value)})
        {:status :exception :value (or error "?") :stacktrace stack})))
  (-load [this _ url] (repl/-evaluate this nil nil (slurp url)))
  (-tear-down [_]))

(def ^:private page (->Page))
(def ^:private wrap @#'repl/wrap-fn)
(def ^:private repl-options (assoc options :def-emits-var true))

(defn- meaning "What the compiler knows about a name in a namespace." [space sym]
  (binding [env/*compiler* compiler]
    (let [env (assoc (ana/empty-env) :ns (ana/get-namespace space))
          {:keys [name doc arglists file line column]} (try (ana/no-warn (ana/resolve-existing-var env sym)) (catch Throwable _))]
      (when line
        {:ns (namespace name) :name (clojure.core/name name) :doc doc :line line :column column
         :file (some->> file (#(or (some-> (io/resource %) str) (str (.toURI (io/file %))))))
         :arglists (when arglists (if (= 'quote (first arglists)) (second arglists) arglists))}))))

(def ^:private specials "What is done here and not in the page."
  (assoc repl/default-special-fns
         'doc (fn [_ _ [_ sym] _]
                (if-let [{:keys [ns name arglists doc]} (meaning ana/*cljs-ns* sym)]
                  (println (str ns "/" name "\n" (pr-str arglists) "\n  " doc))
                  (println "Nothing is known about" sym)))))

(defn evaluate
  "Evaluates every form of a text in the page. Calls say with each value and
  gives back the namespace at the end."
  [{:keys [code space file line column say]}]
  (locking compiler                      ; a file that was just saved comes first
    (binding [ana/*cljs-ns* space
              ana/*cljs-file* file
              ana/*unchecked-if* false
              env/*compiler* compiler
              repl/*repl-opts* repl-options
              repl/*repl-env* page]
      (ana/with-warning-handlers [(fn [type env extra]
                                    (when-let [text (and (ana/*cljs-warnings* type) (not= type :private-var-access) (ana/error-message type extra))]
                                      (binding [*out* *err*] (println (str "WARNING line " (:line env) ": " text)) (flush))))]
        (let [text (str (str/join (repeat (dec (or line 1)) "\n")) (str/join (repeat (dec (or column 1)) " ")) code)]
          (doseq [form (ana/forms-seq* (BufferedReader. (StringReader. text)) file)
                  :let [env (assoc (ana/empty-env) :ns (ana/get-namespace ana/*cljs-ns*))]]
            (if-let [special (and (seq? form) (specials (first form)))]
              (do (special page env form repl-options) (say "nil"))
              (let [everyone (and (seq? form) (= 'everyone (first form)))
                    form (if everyone (cons 'do (rest form)) form)]
                (binding [*share* (cond everyone "once" (definition? form) "kept")]
                  (say (repl/evaluate-form page env (or file "<repl>") form (wrap form) repl-options)))))))
        ana/*cljs-ns*))))

(defn cljs "What an editor sends to turn its Clojure session into one for the game." []
  (nrepl/switch! 'umbra.bench)
  (println "To quit, type: :cljs/quit"))

(defn- known-names [space start]
  (let [{:keys [defs uses requires]} (get-in @compiler [:cljs.analyzer/namespaces space])
        [_ alias] (re-find #"^([^/]+)/" start)
        own (fn [s] (keys (get-in @compiler [:cljs.analyzer/namespaces s :defs])))]
    (->> (if alias
           (map #(str alias "/" %) (own (get requires (symbol alias) (symbol alias))))
           (map str (concat (keys defs) (keys uses) (keys requires) (own 'cljs.core))))
         (filter #(str/starts-with? % start)) distinct sort (take 200))))

(defn -main []
  (let [{:keys [port token] room :workshop} (json/read-str (read-line) :key-fn keyword)]
    (alter-var-root #'server (constantly {:port port :token token}))
    ;; One file is always compiled anew. It warms Java up, and the first save feels like the tenth.
    (cljs/mark-cljs-ns-for-recompile! 'umbra.main out)
    (let [{:keys [ok error]} (try (refresh) (catch Throwable e {:error (explain e)}))
          editor (nrepl/serve {:evaluate evaluate :meaning meaning :names known-names :explain explain})]
      (order {:do "ready" :repl editor :error (when-not ok error)})
      (doto (Thread. ^Runnable watch) (.setDaemon true) .start)
      (when room (workshop/start room order))
      ;; What dev.py has for the friends. It is gone when its end of the line closes.
      (loop [] (when-let [line (read-line)] (workshop/say (json/read-str line :key-fn keyword)) (recur)))
      (Thread/sleep (if room 300 0))     ; the goodbye still goes out
      (System/exit 0))))
