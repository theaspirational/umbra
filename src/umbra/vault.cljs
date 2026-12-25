;; SPDX-License-Identifier: MPL-2.0
(ns umbra.vault
  "Copies at a node, for the time when nobody is here to answer.

  A node is a small server that somebody runs, node/vault.py. It keeps the last
  sealed message of a box and hands it to whoever opens that box. The address of
  a box and its key follow from a secret and from the node, as with every lane,
  so the node sees random addresses, random bytes and two sizes. It cannot tell
  what is a planet, whose it is, or which boxes are the same at another node.

  Whoever wants to change a box has to bring a token. The node keeps only its
  hash. So those who may read a box, such as guests, cannot spoil it.

  The published game knows no node, and without one nothing here runs."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [now arr encode-text joined read-local save-local read-json]]
            [umbra.chain :as chain :refer [lanes open-door close-lane envelope]]
            [umbra.lang :refer [attempt put! sets!]]
            [umbra.radio :as radio :refer [nodes use-nodes leave-at-nodes tune]]
            [umbra.sky :refer [base64 from-base64]]))

(def LARGE "Bytes of a portrait or a shelf before sealing." 11600)
(def SMALL "The same for the last word of a linked device." 2400)
(def ^:private space "umbra/b1/")

;; ---------- which node ----------
(defn read-node "An address somebody typed, or \"\". Without a certificate only this computer may be the node." [text]
  (or (attempt
       (let [t (.trim (js/String text)) u (js/URL. (if (.test (js/RegExp. "^[a-z]+:/" "i") t) t (.join #js ["wss:" "" t] "/")))
             own (.test (js/RegExp. "^(localhost|127\\.0\\.0\\.1)$") (.-hostname u))
             path (if (= (.-pathname u) "/") "/umbra" (.-pathname u))]
         (when (and (or (= (.-protocol u) "wss:") (and own (= (.-protocol u) "ws:"))) (= (.-username u) "") (= (.-search u) "")
                    (.includes (.-hostname u) (if own "" ".")) (< (count (.-host u)) 80) (< (count path) 40))
           (str (.-protocol u) "//" (.-host u) path))))
      ""))
(defonce node "")                        ; the address in force
(defonce chosen-at 0)                    ; when the player decided about it, 0 for the one of this edition
(defn choose-node "Linked devices tell each other, and the later choice counts. True if it changed something." [url at]
  (when (> at chosen-at)
    (set! chosen-at at)
    (set! chain/node-choice #js [url at])
    (save-local "node" (js/JSON.stringify #js [url at]))
    (when (not= url node)
      (set! node url)
      (doseq [k (arr (.keys lanes)) :when (.-box (.get lanes k))] (close-lane k))
      (use-nodes (if (= url "") #js [] #js [url]))
      true)))
(defn wake-node []
  (let [[url at] (attempt (read-json "node"))]
    (set! node (if (and (string? url) (number? at)) (do (sets! chosen-at at, chain/node-choice #js [url at]) (read-node url)) js/NODE))
    (when (not= node "") (use-nodes #js [node]))))
(defn node-open? [] (.some nodes #(boolean (.-open %))))

;; ---------- boxes ----------
;; Every box that is open here: code, secret for its token, hear, put what is to be
;; left there, heard once the node said what it has, tries and at for the last try.
(defonce boxes (js/Map.))
(defn- lane-of [code] (str code "@" node))
(defn- ^:async hash16 [& parts]
  (.slice (js/Uint8Array. (await (.digest js/crypto.subtle "SHA-256" (apply joined parts)))) 0 16))
(defn- ^:async token-of "Another one at every node, so no node can use it elsewhere." [secret name]
  (await (hash16 (encode-text (str space "token/" node "/" name "/" secret)))))

;; A token changes with the keys of a planet. The node still waits for the old one.
(defn- old-tokens [] (let [o (attempt (read-json "tokens"))] (if (and o (object? o)) o #js {})))
(defn- keep-token [name token]
  (let [o (old-tokens)] (when (not= (aget o name) token) (aset o name token) (save-local "tokens" (js/JSON.stringify o)))))

(defn- ^:async leave "One try to leave a copy." [box]
  (let [lane (.get lanes (lane-of (.-code box))) body (.-put box)]
    (put! box at (now), tries (inc (.-tries box)))
    (when (and lane body)
      (let [next (await (token-of (.-secret box) (.-name lane)))
            known (when (odd? (.-tries box)) (aget (old-tokens) (.-name lane))) ; another device may have changed it
            sealed (if (zero? (.-length body)) body (await (envelope lane body)))]
        (put! box iv (.join (.slice sealed 2 14)), token (base64 next))
        (leave-at-nodes (joined (if known (from-base64 known) next) (await (hash16 next)) sealed) (.-name lane))))))

(defn- left "The node has said it to everybody, us too: so it is kept." [box lane]
  (when (.-turns box) (keep-token (.-name lane) (.-token box)))
  (let [body (.-put box)]
    (put! box put nil, tries 0, kept (js/Date.now))
    (when (.-done box) ((.-done box) body))))

(defn open-box
  "hear gets the bytes of a copy and whether it was kept or is news right now.
  Nil bytes: the box is empty. more are fields of the box."
  [code secret hear more]
  (when (and (not= node "") (some? js/crypto.subtle) (not (.has boxes code)))
    (let [box (js/Object.assign #js {:code code :secret secret :hear hear :put nil :heard false :tries 0 :at -1e5 :kept 0} more)
          said (fn [body kept iv]
                 (when (identical? (.get boxes code) box)
                   (if (and (.-put box) (not kept) (= iv (.-iv box)))
                     (left box (.get lanes (lane-of code)))
                     (do (when kept (put! box heard true)) (hear body kept)))))]
      (.set boxes code box)
      (.catch (open-door (lane-of code) said space
                         #js {:again true :box true
                              :blank #(cond % (said nil true "")
                                            (and (.-put box) (zero? (.-length (.-put box)))) (left box (.get lanes (lane-of code))))})
              (fn [] (.delete boxes code)))
      box)))
(defn close-box [code]
  (.delete boxes code)
  (close-lane (lane-of code)))
(defn put-in-box "Leaves this in an open box as soon as the node has said what is there." [code body]
  (when-let [box (.get boxes code)] (put! box put body, tries 0, at (- (now) 5400))))

(defn hurry "The page may close in a moment." [code]
  (when-let [box (.get boxes code)] (when (and (.-put box) (.-heard box) (node-open?)) (leave box))))

(set! radio/node-up #(.forEach boxes (fn [box] (put! box heard false, tries 0))))

(defn tend-boxes "Called about ten times a second." []
  (when (and (pos? (.-size boxes)) (node-open?))
    (.forEach boxes
              (fn [box]
                (when (and (.-put box) (.-heard box) (> (- (now) (.-at box)) 6000))
                  (if (< (.-tries box) 4)
                    (leave box)
                    (do (put! box put nil) (when (.-lost box) ((.-lost box))))))))))
