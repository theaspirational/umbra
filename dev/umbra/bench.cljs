;; SPDX-License-Identifier: MPL-2.0
(ns umbra.bench
  "The page's half of the workbench. It takes new rules from dev.py and new code
  from the REPL while the game runs. It is no part of the published file, and
  check.py makes sure of that."
  (:require [clojure.string :as str]
            [umbra.base :refer [PI $]]
            [umbra.belt :refer [belts]]
            [umbra.crew :refer [jobs skill-fact crew-total]]
            [umbra.defence :refer [muster]]
            [umbra.siege :refer [call-wave]]
            [umbra.gatherers :refer [gatherer ripen]]
            [umbra.helm :refer [arrive]]
            [umbra.home :refer [enter-home head-home save-home]]
            [umbra.lang :refer [cos sin atan2 round hypot attempt sets! put! each]]
            [umbra.lens :refer [home-view]]
            [umbra.main :as main]
            [umbra.pack :as pack]
            [umbra.panels :refer [panel]]
            [umbra.pieces :refer [pieces]]
            [umbra.radio :as radio]
            [umbra.road :refer [raider]]
            [umbra.rules :as rules :refer [RULES engine enact exact decide rings limits rim suns]]
            [umbra.space :refer [planet-at square-at gx gy span title-of sunward deep-at ring-of sun-here distance pilot-fact place-fact]]
            [umbra.state :as state :refer [me home stage age cargo rare vital port moved shards hunters rays drops track
                                           ring-now hot-at woke-at target homing voyage weather visible]]))

(declare tell-line send)

;; ---------- the rules ----------
(defonce files RULES)
(defonce good #js [])                    ; the sets before this one
(defonce trouble "")
(defonce note "")
(defonce last-answers {})                ; question to what was asked and answered
(defonce mishaps #js [])                 ; what went wrong in flight since a change
(defonce friends "")                     ; in a workshop: who is here and has the last change

(defn- all-pieces [files]
  (for [[file text] (js/Object.entries files) p (pieces text)] (assoc p :file file)))

(defn- blame "Finds the piece that breaks the set, and says where it stands." [files why]
  (let [broken (first (for [[file text] (js/Object.entries files)
                            :let [e (try (pieces text) nil (catch :default e e))] :when e]
                        (str "rules/" file ".clp:" (.replace (.-message e) (js/RegExp. "^Line (\\d+): ") "$1 "))))
        list (when-not broken (vec (all-pieces files)))
        works? (fn [n] (try (.close (engine (str/join "\n" (map :code (take n list))))) true (catch :default _ false)))]
    (cond
      broken broken
      (works? (count list)) why
      :else (loop [a 0, b (count list)]  ; the first a pieces work, the first b do not
              (if (> (- b a) 1)
                (let [m (quot (+ a b) 2)] (if (works? m) (recur m b) (recur a m)))
                (let [{:keys [file line name]} (list a)]
                  (str "rules/" file ".clp:" line " " name "\n"
                       (.trim (.replace why (js/RegExp. "^\\s*ERROR:\\s*$" "m") "")))))))))

(defn- changes [before after]
  (let [by-name #(into {} (map (juxt (juxt :kind :name) :code)) (all-pieces %))
        was (by-name before) is (by-name after)]
    (concat (for [[k code] is :when (not= code (was k))] (str (if (was k) "changed " "added ") (second k)))
            (for [k (keys was) :when (not (is k))] (str "removed " (second k))))))

(set! rules/mend                         ; a set that loads can still go wrong in flight
      (fn [why asked]
        (set! files (or (.pop good) RULES))
        (set! trouble (str why "\nThe set before it is back in force. It was asked:\n" asked))
        (try (enact files) (catch :default _ (set! files RULES) (enact RULES)))
        (tell-line)
        (.push mishaps (str "Rules: " trouble))
        (send #js {:trouble trouble})))
(set! rules/watcher
      (fn [asked r]
        (set! last-answers (assoc last-answers (second (re-find #"^\((\S+?)[\s)]" asked))
                                  {:asked (str/split-lines asked) :answered (js->clj (.-facts r)) :printed (.-said r)}))))

;; ---------- begin where it matters ----------
(defonce place-was "")

(defn- at "A square and a place in it, counted in squares from the first sun." [[x y] load arm]
  (when (not= visible "") (panel))
  (arrive (square-at (round x) (round y)) (* (- x (round x)) span) (* (- y (round y)) span))
  (home-view true)
  (sets! state/port 0, state/moved true, state/cargo load, state/rare 0, state/vital 1, state/hot-at 0, state/woke-at -99,
         state/homing nil, state/voyage nil, state/target nil)
  (put! me energy 1)
  (when-not (pos? (.-trips home)) (put! home trips 1))
  (when arm (put! home arm arm)))

(defn- home-angle [] (atan2 (gy (.-n home)) (gx (.-n home))))
(defn- toward "This far from the sun, 1 at the rim, on the side of home." ([r] (toward r 0))
  ([r off] (let [a (+ (home-angle) off)] [(* r rim (cos a)) (* r rim (sin a))])))
(defn- beside "At another sun, this far from it: 1 is its edge. On its side toward the first one." [k r]
  (let [s (aget suns k) a (atan2 (- (.-y s)) (- (.-x s))) d (* r (.-reach s))]
    [(+ (.-x s) (* d (cos a))) (+ (.-y s) (* d (sin a)))]))
(defn- rest-at-home [] (sets! state/cargo 0, state/rare 0, state/hunters #js []) (enter-home))

(def places
  {"home" rest-at-home
   "rich" (fn [] (set! state/shards 3000) (put! home arm 0) (rest-at-home))
   "swarm" (fn [] (put! home used 40 crew (js/Object.fromEntries (map #(array % 8) jobs))) (rest-at-home))
   "wave" (fn []
            (put! home used 19 trips 9 crew (js/Object.fromEntries (map #(array % 4) jobs)))
            (sets! state/shards 600, state/wave nil, state/invaders #js [])
            (rest-at-home)
            (muster (or (first (:wave-comes (decide [:arrival {:light 90 :chance 0 :luck (js/Math.random) :peace 1e6}]
                                                    [:keep {:light 600 :crew (crew-total) :waves 5}] (pilot-fact))))
                        {:rocks 5 :sippers 3 :shells 1 :rock-hits 9 :sipper-hits 6 :shell-hits 9 :stake 6 :seconds 12})))
   "siege" (fn []
             (put! home used 39 trips 9 siege nil crew (js/Object.fromEntries (map #(array % 8) jobs)))
             (sets! state/shards 600, state/wave nil, state/invaders #js [])
             (rest-at-home)
             (call-wave 3))
   "return" (fn []
              (rest-at-home)
              (let [p (planet-at (.-n home))]
                (put! me x (- (.-x p) 560) y (- (.-y p) 420)))
              (sets! port 0, moved true, state/cargo 200, state/rare 66, state/flown 56, state/pours #js []
                     track (js/Array.from #js {:length 125} (fn [_ i] #js {:x (- (.-x me) (* 10 (- 125 i))) :y (- (.-y me) (* 8 (- 125 i)))})))
              (home-view)
              (head-home))
   "rim" #(at (toward 0.8 0.4) 0 nil)
   "middle" #(at (toward 0.55) 60 nil)
   "raid" (fn []
            (at (toward 0.6) 150 nil)
            (raider (or (first (:raider-comes (decide [:road {:seconds 1e6 :chance 0 :raiders 0}] (skill-fact "lamplighter") (pilot-fact) (place-fact))))
                        {:strength 8 :speed 400}))
            (let [h (aget hunters (dec (.-length hunters))) a (home-angle)]
              (put! h x (- (.-x me) (* 600 (cos a))), y (- (.-y me) (* 600 (sin a))))))
   "race" (fn []
            (at (toward 0.55) 30 nil)
            (put! home trips 9)
            (dotimes [_ 2] (gatherer (first (:habit rules/law))))
            (ripen {:size 6 :times 3 :buds 4 :lasts 40}))
   "heat" #(at (toward (+ (aget limits 0) 0.03)) 90 0)
   "sun" #(let [top (dec (.-length limits))] (at (toward (+ (aget limits top) 0.04)) 200 top))
   "dusk" #(at (beside 1 0.4) 150 nil)
   "pulse" #(at (beside 2 0.45) 60 nil)
   "hollow" #(at (beside 3 0.5) 150 nil)
   "dark" #(at (beside 1 1.9) 120 nil)})

(defn situation []
  {:square (title-of stage) :stage stage :x (round (.-x me)) :y (round (.-y me)) :speed (round (hypot (.-vx me) (.-vy me)))
   :near (.-name (sun-here)) :out (round (.-out weather)) :sun (exact (sunward)) :ring (rings (ring-of (deep-at (.-x me) (.-y me)))) :load cargo :sunlight rare
   :health (exact vital) :energy (exact (.-energy me)) :armour (.-arm home) :balance shards :trips (or (.-trips home) 0)
   :atHome (not (zero? port)) :seconds (round age) :engine (if js/CLIPS "CLIPS" "small")
   :raiders (for [h hunters] {:gap (round (distance h me)) :hits (.-hp h) :speed (round (.-speed h)) :loot (.-loot h)})})

(defn place "Begins at: home rich swarm wave siege return rim middle raid race heat sun
  dusk pulse hollow dark, or again." [name]
  (let [name (if (= name "again") (if (= place-was "") "raid" place-was) name)
        go (or (places name) (throw (js/Error. (str "Places: " (str/join ", " (keys places)) ", again"))))]
    (go)
    (set! place-was name)
    (situation)))

;; ---------- code while the game runs ----------
(set! js/goog.isProvided_ (fn [_] false)) ; the same file may come again
(when-not js/globalThis.CLOSURE_IMPORT_SCRIPT ; and may need a library that was not here before
  (set! js/globalThis.CLOSURE_IMPORT_SCRIPT
        (fn [name text]
          (js/globalThis.eval (or text (let [r (js/XMLHttpRequest.)] (.open r "GET" name false) (.send r) (.-responseText r))))
          true)))

(defn- bring "One compiled file. What it defines takes the place of what was there." [name]
  (js/Promise. (fn [done fail]
                 (let [s (js/document.createElement "script")]
                   (set! (.-src s) (str js/UMBRA.live name "?" (js/Date.now)))
                   (set! (.-onload s) (fn [] (.remove s) (done)))
                   (set! (.-onerror s) #(fail (js/Error. (str name " did not load"))))
                   (.append js/document.head s)))))

(defn- run "Runs what the REPL compiled, and catches what it prints." [text]
  (let [out (atom "")]
    (binding [*print-fn* #(swap! out str %) *print-err-fn* #(swap! out str %)]
      (let [value (js/eval text)]
        #js {:value (if (nil? value) "nil" (str value)) :out @out}))))

;; ---------- does the game still fly? ----------
(defn watch-flight "Every error from now on goes to tell." [tell]
  (.addEventListener js/globalThis "error"
                     (fn [e]
                       (let [text (str "In flight: " (.-message e) "\n" (some-> e .-error .-stack))]
                         (when (< (.-length mishaps) 9) (.push mishaps text))
                         (tell text)))))

(defn ^:async steady "Lets the game fly for a moment after a change. Throws what went wrong." []
  (set! (.-length mishaps) 0)
  (await (js/Promise. (fn [done]
                        (let [frames (atom 0)
                              look (fn look [] (if (or (pos? (.-length mishaps)) (> (swap! frames inc) 24)) (done) (js/requestAnimationFrame look)))]
                          (js/requestAnimationFrame look)
                          (js/setTimeout done 1500))))) ; a hidden page draws nothing
  (when (pos? (.-length mishaps)) (throw (js/Error. (aget mishaps 0))))
  true)

;; ---------- what an outside tool can ask for ----------
(defn- plain [v]
  (try (js/JSON.parse (js/JSON.stringify v (fn [_ x] (cond (instance? js/Map x) (js/Object.fromEntries x)
                                                           (instance? js/Set x) (js/Array.from x)
                                                           (fn? x) "(function)"
                                                           :else x))))
       (catch :default _ (str v))))

(def orders
  {"rules" (fn [o]                       ; the whole set at once: all of it works or nothing changes
             (let [new (.-files o) before files]
               (try (enact new) (catch :default e (set! trouble (blame new (.-message e))) (throw (js/Error. trouble))))
               (.push good before)
               (when (> (.-length good) 50) (.shift good))
               (sets! files new, trouble "")
               (.clear belts)
               (let [list (changes before new)]
                 (when (seq list) (set! note (str/join ", " list)))
                 {:changed list})))
   "ask" (fn [o] (let [r (.ask rules/program (.-facts o) rules/patience)]
                   {:facts (.-facts r) :fired (.-fired r) :stopped (.-spent r) :printed (.-said r)}))
   "say" (fn [o] (if-let [say (.-say rules/program)]
                   (say (.-text o))
                   (throw (js/Error. "This browser has no WebAssembly, so CLIPS cannot answer."))))
   "last" (fn [_] last-answers)
   "tables" (fn [_] rules/law)
   "state" (fn [_] (situation))
   "place" (fn [o] (place (.-name o)))
   "js" (fn ^:async js [o] (plain (await (js/eval (.-text o)))))
   "eval" (fn [o] (run (.-text o)))
   "steady" (fn [_] (steady))
   "friends" (fn [o] (set! friends (.-text o)) true)
   "code" (fn ^:async code [o]
            (await (bring "cljs_deps.js"))
            (doseq [f (.-changed o)] (await (bring f)))
            (set! trouble "")
            (set! note (str/join ", " (map #(.replace % (js/RegExp. "^umbra/|\\.js$" "g") "") (.-changed o))))
            {:loaded (.-changed o)})
   "trouble" (fn [o] (set! trouble (.-text o)) true)})

(defn ^:async perform [o]
  (try (let [act (or (orders (.-do o)) (throw (js/Error. (str "Unknown: " (.-do o)))))]
         #js {:ok true :value (clj->js (await (act o)))})
       (catch :default e #js {:ok false :error (or (.-message e) (str e)) :stack (or (.-stack e) "")})))

;; ---------- a page that has to load again keeps the flight ----------
(defn- stash []
  (save-home)
  (let [copy #(js/Object.assign #js {} % #js {:trail #js []})]
    (js/sessionStorage.setItem
     "umbra-bench"
     (js/JSON.stringify #js {:stage stage :cargo cargo :rare rare :vital vital :port port :moved moved :track track :rays rays
                             :ring ring-now :place place-was :me (copy me) :hunters (.map hunters copy) :target target
                             :homing (when (keyword? homing) (name homing)) :voyage (cond (keyword? voyage) (name voyage) voyage (.-k voyage))
                             :drops (.map drops #(js/Object.assign #js {} % #js {:start (- (.-start %) age)}))}))))

(defn- take-back []
  (when-let [s (js/sessionStorage.getItem "umbra-bench")]
    (js/sessionStorage.removeItem "umbra-bench")
    (let [v (js/JSON.parse s)]
      (arrive (.-stage v) (.. v -me -x) (.. v -me -y))
          (sets! state/cargo (.-cargo v), state/rare (.-rare v), state/vital (.-vital v), state/port (.-port v)
             state/moved (.-moved v), state/track (.-track v), state/rays (.-rays v), state/ring-now (.-ring v)
             state/hunters (.-hunters v), state/target (.-target v), state/homing (when (.-homing v) (keyword (.-homing v)))
             state/voyage (let [w (.-voyage v)] (cond (string? w) (keyword w) (number? w) (aget suns w)))
             state/woke-at -99, place-was (.-place v))
      (js/Object.assign me (.-me v))
      (doseq [d (.-drops v)] (put! d start (+ (.-start d) age)) (.push drops d)))))

;; ---------- the line to dev.py ----------
(defn- post [to body & [more]]
  (js/fetch to (js/Object.assign #js {:method "POST" :headers #js {:X-Umbra js/UMBRA.token} :body (js/JSON.stringify body)} more)))
(defonce answer (fn [body] (.catch (post "/answer" body) (fn [_])))) ; a guest of a workshop answers elsewhere
(defn send [body] (answer body))
(defn- ^:async ask-server [body] (await (.json (await (post "/do" body)))))

(defn- tell-line "The line at the top of the game." []
  (when-let [dot (some-> ($ "bench") .-firstChild)]
    (let [bad (not= trouble "")]
      (set! (.-textContent dot)
            (str (if bad "✕ " "● ")
                 (->> (str/split-lines (cond bad trouble (= note "") "rules and code in force" :else note)) (take 6) (str/join "\n"))
                 (when (not= friends "") (str "\n" friends))))
      (set! (.. dot -style -color) (if bad "#ff8a7a" "#8effc9")))))

(defn- ^:async open-menu [menu]
  (let [add (fn [text f]
              (let [b (js/document.createElement "button")]
                (set! (.-textContent b) text)
                (set! (.. b -style -cssText) "margin:2px;font:12px ui-monospace,monospace;cursor:pointer")
                (set! (.-onclick b) (fn ^:async pressed []
                                      (.blur b)
                                      (set! (.-hidden menu) true)
                                      (let [r (await (f))]
                                        (when-not (.-ok r) (set! trouble (.-error r)) (tell-line)))))
                (.append menu b)))]
    (.replaceChildren menu)
    (doseq [name (concat (keys places) ["again"])] (add name #(perform #js {:do "place" :name name})))
    (.append menu (js/document.createElement "br"))
    (add "undo" #(ask-server #js {:do "undo"}))
    (doseq [name (.-value (await (ask-server #js {:do "sets"})))] (add (str "use " name) #(ask-server #js {:do "use" :name name})))))

(defn- ^:async hear [e]
  (let [o (js/JSON.parse (.-data e))]
    (if (= (.-do o) "reload")
      (do (stash) (js/location.reload))
      (let [r (await (perform o))]
        (tell-line)
        (when (not= (.-do o) "friends") (send (js/Object.assign #js {:id (.-id o)} r)))))))

(defn start "Beside umbra.main/start, once." []
  (when js/UMBRA.servers (each [b radio/brokers i] (set! (.-url b) (aget js/UMBRA.servers i))))
  (main/start)
  (when js/UMBRA.servers (pack/start))
  (take-back)
  (let [box (js/document.createElement "div")
        tab (str "p" state/pilot-id (js/Math.floor (js/Date.now)))]
    (set! (.-id box) "bench")
    (set! (.. box -style -cssText) "position:fixed;left:50%;top:6px;transform:translateX(-50%);max-width:min(560px,60vw);font:12px/1.4 ui-monospace,monospace;text-align:center;z-index:9")
    (set! (.-innerHTML box) (str "<button style=\"all:unset;cursor:pointer;white-space:pre-wrap;padding:3px 9px;border-radius:9px;background:#05111fd9\"></button>"
                                 "<div hidden style=\"margin-top:4px;padding:7px;border-radius:9px;background:#05111ff2\"></div>"))
    (.append js/document.body box)
    (let [dot (.-firstChild box) menu (.-lastChild box)]
      (set! (.-onclick dot) (fn [] (.blur dot) (set! (.-hidden menu) (not (.-hidden menu))) (when-not (.-hidden menu) (open-menu menu)))))
    (tell-line)
    (let [line (js/EventSource. (str "/events?t=" js/UMBRA.token "&p=" tab))]
      (set! (.-onmessage line) #(hear %))
      (set! (.-onerror line) (fn [] (set! note "dev.py is not running") (tell-line)))
      (set! (.-onopen line) (fn [] (set! note "") (tell-line))))
    (.addEventListener js/globalThis "pagehide" #(post "/answer" #js {:bye tab} #js {:keepalive true}))
    (watch-flight #(send #js {:trouble %}))))
