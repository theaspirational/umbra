;; SPDX-License-Identifier: MPL-2.0
(ns umbra.door
  "Lets the tests look into the game and change it, by the names it had in
  JavaScript. It is compiled with the same settings as the game and never
  published."
  (:require-macros [umbra.door :refer [everything]])
  (:require [umbra.main]))

(def ^:private asks "These take Clojure data." #{"decide" "raider" "deliver" "gatherer" "ripen" "muster"})
(defn- to-js [v] (if (coll? v) (clj->js v) v))

(defn share [o name get set]
  (js/Object.defineProperty
   o name
   #js {:configurable true
        :enumerable true
        :get (fn []
               (let [v (get)]
                 (if-not (js-fn? v)
                   (to-js v)
                   (fn [& args]
                     (to-js (apply v (if (asks name) (map #(js->clj % :keywordize-keys true) args) args)))))))
        :set set}))

(set! js/globalThis.umbraDoor (everything))
