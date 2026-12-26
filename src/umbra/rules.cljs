;; SPDX-License-Identifier: MPL-2.0
(ns umbra.rules
  "The game asks, the rules decide. Every number and decision of the game is in
  rules/*.clp. This file is the only door between them and the code.
  (:refer-clojure :exclude [min max])
  (:require [umbra.lang :refer [min max]]))

  An engine is one function. It takes the text of the rules and gives back an
  object, or throws an Error with a message for the person who wrote the rules.
    tables            the facts from deffacts, as [name, {slot: value}]
    ask(facts, most)  puts facts down as text, runs the rules, takes the facts
                      away again. Returns {facts, fired, spent, said}
    say(expression)   optional: answers the console in plain text
    close()
  Two are here, in clips.cljs and small.cljs. A third needs nothing else."
  (:require [clojure.string :as str]
            [umbra.base :refer [clamp]]
            [umbra.clips :refer [clips-engine]]
            [umbra.lang :refer [round attempt sets! +!]]
            [umbra.pieces :refer [pieces]]
            [umbra.small :refer [small-engine]]
            [umbra.sound :refer [say-line]]
            [umbra.state :refer [me cargo rare vital]]))

(def RULES js/RULES)                     ; file name to text
(def patience 1000)                      ; rules fired before a question is given up
(def engine (if js/CLIPS (clips-engine js/CLIPS) small-engine))

(defonce program nil)
(defonce numbers #{})                    ; slots that must hold a number
(defonce watcher nil)                    ; the workbench listens here
(declare enact)
(defonce mend (fn [_why _asked] (enact RULES)))

;; ---------- the tables the code reads itself ----------
(def rim 8.6)                            ; the first sun: its edge, in squares. The shape of its map is code
(def sun-r 2500)                         ; and its body, in metres
(defonce law {})                         ; {:armour [{:level 0 …} …] …}
(defonce limits #js [])                  ; how close to the sun each armour lets you go
(defonce armour #js [])                  ; what the next one costs
(defonce ring-start [])
(defonce rings [])                       ; their names, from the rim inwards
(defonce flight-law {})
(defonce asteroid-law {})
(defonce theft-law {})
(defonce size-law {})
(defonce familiar-law {})                ; by task: {:mine {:reach … :pause …} …}
(defonce pull-law {})
(defonce watch-law {})
(defonce errand-law {})
(defonce habit-law {})
(defonce people-law {})
(defonce suns #js [])                    ; see rules/suns.clp, the first one is number 0
(defonce dark-law {})
(defonce ^:private answers (js/Map.))

(defn remembered "The answer to a question that is asked often, until the rules change." [question f]
  (if (.has answers question)
    (.get answers question)
    (let [a (f)]
      (when (> (.-size answers) 2000) (.clear answers))
      (.set answers question a)
      a)))

(defn- settle-law []
  (let [steps (sort-by :level (:armour law))
        by-depth (sort-by :depth (:ring law))
        by (fn [k rows] (into {} (map (juxt (comp keyword k) identity)) rows))]
    (sets! limits (to-array (map :holds steps))
           armour (to-array (remove zero? (map :costs steps)))
           ring-start (mapv :depth by-depth)
           rings (mapv :name by-depth)
           flight-law (first (:flight law))
           asteroid-law (first (:asteroid law))
           theft-law (first (:theft law))
           size-law (first (:size law))
           familiar-law (by :task (:familiar law))
           pull-law (by :of (:pull law))
           watch-law (first (:watch law))
           errand-law (first (:errand law))
           habit-law (first (:habit law))
           people-law (first (:people law))
           dark-law (first (:dark law))
           suns (to-array (map-indexed
                           (fn [i {:keys [east south reach radius] :as s}]
                             (let [first? (zero? i)]
                               #js {:k i :x (if first? 0 (round east)) :y (if first? 0 (round south)) :law s
                                    :name (:name s) :says (:says s) :tint (:tint s)
                                    :reach (if first? rim (min 9 reach)) :r (if first? sun-r radius)}))
                           (sort-by :number (:sun law)))))
    (.clear answers)))

;; ---------- a new set of rules ----------
(defn- check-numbers [name slots kinds]
  (doseq [slot (js/Object.keys slots)]
    (when (and (kinds [name slot]) (not (js/Number.isFinite (aget slots slot))))
      (throw (js/Error. (str "(" name " (" slot " " (aget slots slot) ")) is not a number"))))))

(defn- collect "[name slots] pairs become {:name [slots …]}." [facts]
  (reduce (fn [all f] (update all (keyword (aget f 0)) (fnil conj []) (js->clj (aget f 1) :keywordize-keys true))) {} facts))

(defn enact "All of it works, or the set in force stays." [files]
  (let [text (str/join "\n" (js/Object.values files))
        list (pieces text)
        next (engine text)
        kinds (set (for [p list :when (= (:kind p) "deftemplate")
                         [_ slot] (re-seq #"\(slot\s+([^\s()]+)\s*\(type NUMBER\)" (:code p))]
                     [(:name p) slot]))
        book (collect (.-tables next))]
    (try
      (doseq [name [:flight :familiar :pull :ring :asteroid :theft :armour :waking :size :steps :relic :levels
                    :job :watch :errand :sun :dark :trust :words :choice :pot :standing
                    :swarm :habit :bounty :people :rock :sipper :shell :siege
                    :might :host :foe :harm :trait :arena :darts :burst :boon :aid
                    :school :branch :talent :yields :lesson :toolbar :relearn]]
        (when-not (book name) (throw (js/Error. (str "The game needs a (" (cljs.core/name name) " ...) fact.")))))
      (doseq [f (.-tables next)] (check-numbers (aget f 0) (aget f 1) kinds))
      (catch :default e (.close next) (throw e)))
    (attempt (some-> program .close))
    (sets! program next, numbers kinds, law book)
    (settle-law)))

;; ---------- a question ----------
;; Four decimals are plenty for the rules, and short facts are the same on every
;; device. Answers are cut the same way and sorted, so no engine can show its habits.
(defn exact [v] (/ (round (* v 1e4)) 1e4))

(defn- fact-text [[name slots]]
  (str "(" (cljs.core/name name)
       (reduce-kv (fn [s k v] (str s " (" (cljs.core/name k) " " (if (number? v) (exact v) v) ")")) "" (or slots {}))
       ")"))
(defn- trim-numbers! [slots]
  (doseq [k (js/Object.keys slots)]
    (when (number? (aget slots k)) (aset slots k (exact (aget slots k))))))

(defn decide
  "Facts in, facts out: (decide [:purse {:light 90}]) gives
  {:armour-made [{:level 1 :price 80}]}."
  [& facts]
  (let [asked (str/join "\n" (map fact-text facts))
        r (try
            (let [r (.ask program asked patience)]
              (when (.-spent r) (throw (js/Error. "The rules went round in circles and were stopped.")))
              (doseq [f (.-facts r)]
                (trim-numbers! (aget f 1))
                (check-numbers (aget f 0) (aget f 1) numbers))
              r)
            (catch :default e (mend (.-message e) asked) nil))] ; the game goes on with a set that worked
    (if (nil? r)
      {}
      (let [said (collect (sort-by js/JSON.stringify (.-facts r)))]
        (when watcher (watcher asked r))
        (doseq [s (:say said)] (say-line (str (:text s))))
        (doseq [g (:gift said)]
          (set! cargo (max 0 (+ cargo (round (:load g)))))
          (set! rare (min rare cargo))
          (set! vital (clamp (+ vital (:health g)) 0 1))
          (set! (.-energy me) (clamp (+ (.-energy me) (:energy g)) 0 1)))
        said))))

(defonce ^:private started (enact RULES))
