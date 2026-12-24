;; SPDX-License-Identifier: MPL-2.0
(ns umbra.lang
  "The few words this game adds to ClojureScript. All of them are macros, so
  they cost nothing in flight.

  Things that move every frame are plain JavaScript objects and arrays, read
  with (.-x me) and changed in place. Everything else is ordinary Clojure data."
  (:refer-clojure :exclude [min max abs]))

;; (cos a) is Math.cos(a), without a function in between. That goes for min, max and
;; abs too: the ones of ClojureScript ask more questions and took a tenth of a frame.
(defmacro ^:private defmath [& names]
  `(do ~@(for [n names]
           `(defmacro ~n [& ~'args] (cons '~(symbol "js" (str "Math." n)) ~'args)))))

(defmath min max abs cos sin asin atan2 hypot sqrt exp log log2 log10 floor ceil round pow imul random)

(defmacro +! "Add to a place: (+! age dt), (+! (.-x me) 5)" [place & more] `(set! ~place (+ ~place ~@more)))
(defmacro -! [place & more] `(set! ~place (- ~place ~@more)))
(defmacro *! [place & more] `(set! ~place (* ~place ~@more)))

(defmacro sets! "Several at once: (sets! cargo 0, rare 0)" [& pairs]
  `(do ~@(for [[place value] (partition 2 pairs)] `(set! ~place ~value))))

(defmacro put! "Fields of one object: (put! me x 0 y 0)" [object & pairs]
  (let [o (gensym "o")]
    `(let [~o ~object]
       ~@(for [[field value] (partition 2 pairs)] `(set! (~(symbol (str ".-" field)) ~o) ~value))
       ~o)))

(defmacro each
  "Runs the body for every element of an array: (each [h hunters] …), with its
  index: (each [h hunters i] …). What the body adds to the array comes along."
  [[x xs i] & body]
  (let [i (or i (gensym "i")) a (gensym "a")]
    `(let [~a ~xs]
       (loop [~i 0]
         (when (< ~i (alength ~a))
           (let [~x (aget ~a ~i)] ~@body)
           (recur (inc ~i)))))))

(defmacro each-back
  "The same from the end, so that the body may take its element out."
  [[x xs i] & body]
  (let [i (or i (gensym "i")) a (gensym "a")]
    `(let [~a ~xs]
       (loop [~i (dec (alength ~a))]
         (when (>= ~i 0)
           (let [~x (aget ~a ~i)] ~@body)
           (recur (dec ~i)))))))

(defmacro attempt "The body, or nil if it throws." [& body]
  `(try ~@body (catch :default _# nil)))
