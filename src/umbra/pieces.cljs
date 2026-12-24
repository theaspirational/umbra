;; SPDX-License-Identifier: MPL-2.0
(ns umbra.pieces
  "Splits the text of the rules into its top-level pieces.")

;; Comments, strings, brackets and line breaks. A comment or a string may hold brackets.
(def ^:private token (js/RegExp. ";[^\\n]*|\"(?:\\\\[^]|[^\"\\\\])*\"|[()\\n\"]" "g"))
(def ^:private head #"^\(\s*([^\s()\";]+)\s*([^\s()\";]*)")

(defn pieces
  "A list of {:kind defrule :name … :code … :line … :text …}. The text also has
  the comment above the piece."
  [text]
  (let [fail #(throw (js/Error. (str "Line " %1 ": " %2)))
        found (js/Array.from (.matchAll text token))]
    (loop [k 0, depth 0, from 0, start 0, line 1, begun 1, out []]
      (if (= k (alength found))
        (if (pos? depth) (fail begun "a ( is never closed") out)
        (let [m (aget found k)
              s (aget m 0)
              i (.-index m)
              below (+ line (dec (alength (.split s "\n"))))]
          (case s
            "(" (if (zero? depth)
                  (recur (inc k) 1 from i below line out)
                  (recur (inc k) (inc depth) from start below begun out))
            ")" (cond
                  (zero? depth) (fail line "one ) too many")
                  (> depth 1) (recur (inc k) (dec depth) from start below begun out)
                  :else
                  (let [end (inc i)
                        code (subs text start end)
                        [_ kind name] (re-find head code)]
                    (recur (inc k) 0 end start below begun
                           (conj out {:kind (or kind "")
                                      :name (.replace (or name "") (js/RegExp. "^MAIN::") "")
                                      :code code
                                      :line begun
                                      :text (.trimEnd (.replace (subs text from end) (js/RegExp. "^\\s*\\n") ""))}))))
            "\"" (fail line "a \" is never closed")
            (recur (inc k) depth from start below begun out)))))))
