;; SPDX-License-Identifier: MPL-2.0
(ns umbra.door
  (:require [cljs.analyzer.api :as ana]
            [clojure.string :as str]))

(def renamed
  "The tests are written in JavaScript and older than the ClojureScript game.
  Most names only change their shape, view-scale to viewScale. These differ."
  '{clamp cl, held keys, map-open map, pilot-id pilotID, say-line alertMe, check-sum checkSky, stop brakeFlight
    count-up count, last-said last, burn-out burnout, less-motion reduced, text-width textWidth})

(defn- js-name [sym]
  (let [[head & more] (str/split (str/replace (name sym) #"[?!]$" "") #"-")]
    (apply str head (map str/capitalize more))))

(defmacro everything
  "An object with a getter and a setter for every public name of the game."
  []
  (let [spaces (filter #(re-matches #"umbra\..*" (name %)) (ana/all-ns))
        vars (for [space (sort spaces) :when (not ('#{umbra.lang umbra.door} space))
                   [sym info] (sort-by key (ana/ns-publics space)) :when (not (:macro info))]
               [(str (or (renamed sym) (js-name sym))) (symbol (name space) (name sym)) info])
        twice (for [[n all] (group-by first vars) :when (next all)] [n (map second all)])]
    (when (seq twice) (throw (ex-info (str "Two namespaces share a name: " (pr-str twice)) {})))
    (let [o (gensym "o")]
    `(let [~o (cljs.core/js-obj)]
       ~@(for [[n sym {:keys [fn-var method-params]}] vars]
           (let [v (gensym "v")]
             `(share ~o ~n
                     (fn [] ~sym)
                     (fn [~v]
                       (set! ~sym
                             ;; A plain function from a test has to answer to every arity.
                             ~(if fn-var
                                `(fn ~@(for [params (distinct (map count method-params))
                                             :let [args (repeatedly params #(gensym "a"))]]
                                         `([~@args] (~v ~@args))))
                                v))))))
       ~o))))
