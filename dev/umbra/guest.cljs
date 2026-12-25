;; SPDX-License-Identifier: MPL-2.0
(ns umbra.guest
  "The game of a friend in a workshop. It runs in a sealed frame: no storage, no
  other page, no address but the two message servers. The page around it
  (gate.cljs) checks who a change comes from and hands it in here."
  (:require [umbra.bench :as bench :refer [perform steady watch-flight]]
            [umbra.friends :refer [callsign]]
            [umbra.lang :refer [each]]
            [umbra.main :as main]
            [umbra.pack :as pack]
            [umbra.radio :as radio]
            [umbra.state :refer [pilot-id]]))

(defn- up [message] (js/parent.postMessage message "*"))

(defn- ^:async must "One order of the workbench. Throws if it fails." [order]
  (let [r (await (perform order))]
    (when-not (.-ok r) (throw (js/Error. (.-error r))))))

(defn- run [text] ((.-eval js/globalThis) text))

(defn- ^:async change
  "Files first, then the rules, then single forms in their order. Then the game
  has to fly for a moment. Whatever goes wrong is told, and gate.cljs brings
  the state before it back."
  [o]
  (each [f (.-files o)]
    (try (js/globalThis.umbraLoad f)
         (catch :default e (throw (js/Error. (str (aget f 0) ": " (.-message e)))))))
  (when (.-rules o) (await (must #js {:do "rules" :files (.-rules o)})))
  (each [text (.-forms o)] (run text))
  (await (steady))
  (each [text (.-once o)]                ; done once, so there is nothing to bring back
    (try (run text) (catch :default e (up #js {:trouble (.-message e)}))))
  true)

(defn ^:async hear [e]
  (when (identical? (.-source e) js/parent)
    (let [o (.-data e)
          answer (try (await (change o)) nil (catch :default e (str (or (.-message e) e))))]
      (up #js {:id (.-id o) :error answer}))))

(defn start []
  (set! bench/answer (fn [body] (when (.-trouble body) (up #js {:trouble (.-trouble body)}))))
  (each [b radio/brokers i] (set! (.-url b) (aget js/UMBRA.servers i)))
  (watch-flight #(up #js {:trouble %}))
  (main/start)
  (pack/start)
  (.addEventListener js/globalThis "message" #(hear %))
  (up #js {:ready (callsign pilot-id)}))
