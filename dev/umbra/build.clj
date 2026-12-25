;; SPDX-License-Identifier: MPL-2.0
(ns umbra.build
  "Compiles the game. Called by cljs.py, never by hand."
  (:require [cljs.analyzer :as ana]
            [cljs.build.api :as cljs]
            [clojure.java.io :as io]
            [clojure.string :as str]))

(def constants "What build.py puts in front of the compiled code."
  ["WORLD" "EDITION" "OFFSET" "TITLE" "ATLAS" "RULES" "NODE" "CLIPS"])

(defn- sources [dirs]
  (for [dir dirs f (file-seq (io/file dir)) :when (re-find #"\.clj[sc]?$" (.getName f))] f))

(defn- field-names
  "Every field and method the sources mention: (.-x p), (.. p -x -y), (.push a b),
  #js {:x 1}, (put! p x 1)."
  [text]
  (let [text (str/replace text #"(?m);.*$" "")]
    (concat (map second (re-seq #"\(\.-?([A-Za-z_][\w$]*)" text))
            (map second (re-seq #"[.\s]-([A-Za-z_][\w$]*)" text))
            (mapcat #(rest (str/split % #"\.")) (re-seq #"js/[\w$.]+" text))
            (map second (re-seq #":([A-Za-z_][\w$]*)(?=[\s}])" text))
            (mapcat (fn [[_ body]] (re-seq #"[A-Za-z_][\w$]*" body)) (re-seq #"(?s)\(put! (.*?)\)" text)))))

(defn externs
  "The compiler shortens names of fields. These keep theirs, so that a saved
  planet, a packet and the file format can never change by accident."
  [dirs constants]
  (let [names (sort (distinct (mapcat (comp field-names slurp) (sources dirs))))]
    (str "/** @externs */\n"
         (str/join (map #(str "/** @const */ var " % ";\n") constants))
         (str/join (map #(str "Object.prototype." % ";\n") names)))))

(defn live-options "Fast, readable, every function on its own: what the REPL and the reloading need." [out]
  {:main 'umbra.bench
   :optimizations :none
   :output-dir out
   :output-to (str out "/main.js")
   :source-map true
   :parallel-build true})

(defn compile-game "One file with everything the main namespace needs." [{:keys [dirs main out to constants from] :or {constants constants from dirs}}]
  (let [externs-file (io/file out "externs.js")]
    (io/make-parents externs-file)
    (spit externs-file (externs dirs constants))
    (cljs/build (apply cljs/inputs from)
                {:main main
                 :optimizations :advanced
                 :output-dir out
                 :output-to to
                 :output-wrapper true
                 :externs [(str externs-file)]
                 :language-out :es-next
                 :parallel-build false
                 :warnings {:munged-namespace false}
                 :closure-warnings {:externs-validation :off}})))

(defn -main "A warning is a mistake here, so it ends the build." [target out to]
  (let [wrong (atom 0)]
    (ana/with-warning-handlers [ana/default-warning-handler
                                (fn [type _ _] (when (ana/*cljs-warnings* type) (swap! wrong inc)))]
      (case target
        "game" (compile-game {:dirs ["src"] :main 'umbra.main :out out :to to})
        "tests" (compile-game {:dirs ["src" "tests"] :main 'umbra.door :out out :to to})
        ;; The page around the game of a friend in a workshop, with nothing of the game in it.
        "gate" (compile-game {:dirs ["src" "dev"] :from ["dev/umbra/gate.cljs"] :main 'umbra.gate :out out :to to :constants ["WORLD" "GATE"]})
        "live" (cljs/build (cljs/inputs "src" "dev") (live-options out))))
    (when (pos? @wrong) (System/exit 1)))
  (shutdown-agents))
