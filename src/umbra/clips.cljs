;; SPDX-License-Identifier: MPL-2.0
(ns umbra.clips
  "The first engine: CLIPS, compiled to WebAssembly (engine/clips.wasm)."
  (:require [umbra.base :refer [encode-text]]))

(def ^:private effort 2e5)

(defn- plain-error [s]
  (-> s
      (.replace (js/RegExp. "\\[[A-Z]+\\d+\\] ?" "g") "")
      (.replace (js/RegExp. "\\bMAIN::" "g") "")
      (.replace (js/RegExp. "\\n{2,}" "g") "\n")
      .trim))

(defn clips-engine "Gives the engine that lives in the memory of x." [x]
  (._initialize x)
  (let [;; A copy of the fresh memory brings the module back after a crash.
        fresh (.slice (js/Uint8Array. (.. x -memory -buffer)))
        top (.. x -__stack_pointer -value)
        put (fn [s]
              ;; Asking for room may move the memory, so its address comes first.
              (let [a (encode-text s) n (alength a) at (.buffer x n)]
                (.set (js/Uint8Array. (.. x -memory -buffer) at n) a)
                n))
        took (fn
               ([from] (let [n (- (.length x) from)]
                         (.decode (js/TextDecoder.) (js/Uint8Array. (.. x -memory -buffer) (+ (.text x) from) n))))
               ([from to] (.decode (js/TextDecoder.) (js/Uint8Array. (.. x -memory -buffer) (+ (.text x) from) (- to from)))))
        wrong #(ex-info (plain-error %) {:rules true})
        guard (fn [f]
                (try (f)
                     (catch :default e ; the stack ran out, or the memory
                       (when (:rules (ex-data e)) (throw e))
                       (let [a (js/Uint8Array. (.. x -memory -buffer))]
                         (.fill a 0)
                         (.set a fresh)
                         (set! (.. x -__stack_pointer -value) top)
                         (throw (js/Error. "The rules ran out of memory. Does something call itself?"))))))]
    (fn [text]
      (guard
       (fn []
         (let [e (.create x)]
           (when (zero? (.load x e (put text)))
             (let [s (took 0)] (.destroy x e) (throw (wrong s))))
           (let [mark (.start x e)
                 tables (js/JSON.parse (took 0))]
             #js {:tables tables
                  :ask (fn [facts most]
                         (guard
                          (fn []
                            (let [fired (.decide x e mark (put facts) most effort)
                                  from (.said x)]
                              (when (neg? fired) (throw (wrong (took 0))))
                              #js {:facts (js/JSON.parse (took from))
                                   :fired fired
                                   :spent (not (zero? (.halted x)))
                                   :said (if (pos? from) (took 0 from) "")})))) ; what a rule or a trace printed
                  :say (fn [s]
                         (guard
                          (fn []
                            (let [fine (.answer x e (put s) effort)
                                  s (if (zero? fine) (plain-error (took 0)) (took 0))]
                              (if (zero? (.halted x)) s (str s "\nStopped: it ran for too long."))))))
                  :close (fn [] (.destroy x e))})))))))
