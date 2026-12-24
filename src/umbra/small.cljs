;; SPDX-License-Identifier: MPL-2.0
(ns umbra.small
  "A second engine for the same rule files. It takes over where a browser has
  WebAssembly switched off, and the tests hold it against CLIPS. It knows
  templates with single slots, facts, and rules that only assert."
  (:require [umbra.pieces :refer [pieces]]))

(def ^:private token
  (js/RegExp. ";[^\\n]*|\"((?:\\\\[^]|[^\"\\\\])*)\"|[()&|~]|:(?=\\()|[^\\s()&|~\";]+" "g"))
(def ^:private numeral #"^[-+]?(\d+\.?\d*|\.\d+)(e[-+]?\d+)?$")

(defn- read-all "Text to nested vectors of symbols, strings and numbers." [text]
  (let [out (reduce (fn [open m]
                      (let [t (aget m 0) add #(conj (pop open) (conj (peek open) %))]
                        (case (.charAt t 0)
                          ";" open
                          "(" (conj open [])
                          ")" (let [done (peek open) open (pop open)]
                                (conj (pop open) (conj (peek open) done)))
                          "\"" (add (.replace (aget m 1) (js/RegExp. "\\\\([^])" "g") "$1"))
                          (add (if (re-find numeral (.toLowerCase t)) (js/Number t) (symbol nil t))))))
                    [[]]
                    (js/Array.from (.matchAll text token)))]
    (first out)))

(defn- fail [piece text]
  (throw (js/Error. (str (when (seq (:name piece)) (str (:name piece) ": ")) text))))

(defn- numbers [f]
  (fn [& xs]
    (when-let [[odd] (seq (remove number? xs))] (throw (js/Error. (str "Expected a number, got " odd))))
    (apply f xs)))

(def ^:private functions
  (merge
   (update-vals {"+" + "-" - "*" * "/" / "<" < ">" > "<=" <= ">=" >= "=" == "min" min "max" max
                 "abs" #(js/Math.abs %)
                 "**" #(js/Math.pow %1 %2)
                 "sqrt" #(js/Math.sqrt %)
                 "integer" #(js/Math.trunc %)
                 "mod" (fn [a b] (- a (* b (js/Math.trunc (/ a b)))))
                 "<>" (fn [a & more] (not-any? #(== a %) more))}
                numbers)
   {"eq" (fn [a & more] (every? #(= a %) more))
    "neq" (fn [a & more] (not-any? #(= a %) more))
    "not" not
    "str-cat" str}))

(defn- variable? [t] (and (symbol? t) (= "?" (.charAt (name t) 0))))
(defn- value "What a word stands for." [t]
  (if (symbol? t) (case (name t) "TRUE" true "FALSE" false (name t)) t))

(defn- compile-expression "An expression becomes a function of the variables." [t piece]
  (cond
    (variable? t) (fn [vars]
                    (let [v (get vars t ::none)]
                      (if (= v ::none) (fail piece (str t " has no value")) v)))
    (not (vector? t)) (constantly (value t))
    :else
    (let [[f & args] t f (name f) use #(compile-expression % piece)]
      (case f
        "if" (let [[q then a else b] args]
               (when-not (and (= then 'then) (case (count args) 3 true 5 (= else 'else) false))
                 (fail piece "if needs then and else"))
               (let [q (use q) a (use a) b (if else (use b) (constantly false))]
                 #(if (q %) (a %) (b %))))
        "and" (let [all (mapv use args)] (fn [vars] (every? #(% vars) all)))
        "or" (let [all (mapv use args)] (fn [vars] (boolean (some #(% vars) all))))
        (let [call (or (functions f) (fail piece (str "the small engine has no (" f " ...)")))
              all (mapv use args)]
          (fn [vars] (apply call (map #(% vars) all))))))))

(defn- template [kinds t piece]
  (or (kinds (name (first t))) (fail piece (str "there is no template " (first t)))))
(defn- slot-of [kind t [slot] piece]
  (if (contains? kind (name slot)) (name slot) (fail piece (str (first t) " has no slot " slot))))

(defn- compile-fact "A fact becomes a function of the variables, giving [name slots]." [kinds t piece]
  (let [kind (template kinds t piece)
        given (into {} (for [[_ e :as s] (rest t)] [(slot-of kind t s piece) (compile-expression e piece)]))]
    (fn [vars]
      [(name (first t)) (reduce-kv (fn [all slot f] (assoc all slot (f vars))) kind given)])))

(defn- compile-test
  "What a slot must hold: ?x, 5, ~light, a|b, ?x&:(> ?x 0). Gives a function of
  the slot and the variables, which answers with the variables or nil."
  [constraint piece]
  (loop [[t & more] constraint, no false, any [[]]]
    (if (nil? t)
      (fn [x vars]
        (some (fn [all] (reduce (fn [vars f] (or (f x vars) (reduced nil))) vars all)) any))
      (let [mark (when (symbol? t) (name t))]
        (case mark
          "&" (recur more no any)
          "~" (recur more true any)
          "|" (recur more no (conj any []))
          (let [[f more]
                (cond
                  (= mark ":") (let [e (compile-expression (first more) piece)]
                                 [(fn [_ vars] (when (e vars) vars)) (rest more)])
                  (= mark "?") [(fn [_ vars] vars) more]
                  (variable? t) [(fn [x vars]
                                   (let [v (get vars t ::none)]
                                     (cond (= v ::none) (assoc vars t x) (= v x) vars))) more]
                  :else (let [k (value t)] [(fn [x vars] (when (= x k) vars)) more]))
                f (if no (fn [x vars] (when-not (f x vars) vars)) f)]
            (recur more false (conj (pop any) (conj (peek any) f)))))))))

(defn- compile-pattern [kinds t piece]
  (let [kind (template kinds t piece)
        tests (vec (for [[_ & constraint :as s] (rest t)] [(slot-of kind t s piece) (compile-test constraint piece)]))]
    {:name (name (first t))
     :fits (fn [slots vars]
             (reduce (fn [vars [slot f]] (or (f (slots slot) vars) (reduced nil))) vars tests))}))

(defn- compile-condition [kinds [head inner :as t] piece]
  (case (name head)
    "test" {:test (compile-expression inner piece)}
    "not" (assoc (compile-pattern kinds inner piece) :not true)
    (compile-pattern kinds t piece)))

(defn- compile-rule [kinds t piece]
  (let [arrow (.indexOf (to-array t) (first (filter #{'=>} t)))]
    (when (neg? arrow) (fail piece "a rule needs =>"))
    {:name (:name piece)
     :piece piece
     :when (mapv #(compile-condition kinds % piece) (filter vector? (subvec t 2 arrow)))
     :then (vec (for [[action & facts] (subvec t (inc arrow))
                      f (if (= action 'assert) facts (fail piece "the small engine can only assert"))]
                  {:gives (name (first f)) :make (compile-fact kinds f piece)}))}))

(defn- matches "Every way the conditions hold: [the facts used, the variables]." [store conditions vars used]
  (if-let [c (first conditions)]
    (let [more (rest conditions) facts (store (:name c))]
      (cond
        (:test c) (when ((:test c) vars) (matches store more vars used))
        (:not c) (when-not (some #((:fits c) % vars) facts) (matches store more vars used))
        :else (mapcat (fn [i slots]
                        (when-let [vars ((:fits c) slots vars)]
                          (matches store more vars (conj used i))))
                      (range) facts)))
    [[used vars]]))

(defn- slot-default [[_ & more]]
  (let [found #(first (filter (fn [m] (= % (first m))) more))]
    (if-let [[_ v] (found 'default)] (value v)
            (if (some #(= 'NUMBER (second %)) more) 0 "nil"))))

(def ^:private put (fnil conj []))
(defn- to-js [facts] (to-array (map (fn [[n slots]] #js [n (clj->js slots)]) facts)))

(defn small-engine [text]
  (let [all (mapv (fn [p] [p (first (read-all (:code p)))]) (pieces text))
        of (fn [kind] (filter #(= kind (:kind (first %))) all))
        kinds (into {} (for [[p t] (of "deftemplate")]
                         [(:name p) (into {} (for [[_ s :as slot] (filter vector? (drop 2 t))]
                                               [(name s) (slot-default (rest slot))]))]))
        tables (vec (for [[p t] (of "deffacts") f (drop 2 t) :when (vector? f)]
                      ((compile-fact kinds f p) {})))
        rules (vec (for [[p t] all :when (not (#{"deftemplate" "deffacts"} (:kind p)))]
                     (if (= "defrule" (:kind p))
                       (compile-rule kinds t p)
                       (fail p (str "the small engine does not know " (:kind p))))))
        derived (set (mapcat #(map :gives (:then %)) rules))
        base (reduce (fn [store [n slots]] (update store n put slots)) {} tables)]
    (doseq [r rules c (:when r)]
      (when (and (:not c) (derived (:name c)))
        (fail (:piece r) (str "(not (" (:name c) ")) would depend on the order of rules"))))
    #js {:tables (to-js tables)
         :close (fn [])
         :ask
         (fn [asked most]
           (let [asked (map #((compile-fact kinds % {}) {}) (read-all asked))]
             (loop [store (reduce (fn [store [n slots]] (update store n put slots)) base asked)
                    news nil                     ; names of what came in the last round
                    done #{}                     ; a rule fires once for the same facts
                    out []]
               (let [firing (for [r rules
                                  :when (or (nil? news) (some #(news (:name %)) (:when r)))
                                  [used vars] (matches store (:when r) {} [])
                                  :let [id [(:name r) used]]
                                  :when (not (done id))]
                              [id r vars])
                     firing (vec (take (inc (- most (count done))) firing))
                     done (into done (map first) firing)
                     fresh (into [] (comp (mapcat (fn [[_ r vars]] (map #((:make %) vars) (:then r))))
                                          (distinct)
                                          (remove (fn [[n slots]] (some #(= slots %) (store n)))))
                                 firing)
                     spent (> (count done) most)]
                 (if (or spent (empty? fresh))
                   #js {:facts (to-js out) :fired (count done) :spent spent :said ""}
                   (recur (reduce (fn [store [n slots]] (update store n put slots)) store fresh)
                          (set (map first fresh)) done (into out fresh)))))))}))
