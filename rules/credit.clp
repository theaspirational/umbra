; SPDX-License-Identifier: MPL-2.0
; Promises between planets. A unit is a count between people who know each
; other. It is no money: light does not turn into units, nor units into light.

(deftemplate trust "How much another planet may owe you"
  (slot start (type NUMBER))     ; the most you can choose for a planet that has given nothing back yet
  (slot share (type NUMBER))     ; and this part of what it has given back so far
  (slot most (type NUMBER))      ; nobody goes over this
  (slot together (type NUMBER))  ; all planets together may owe this much more than they ever gave back
  (slot daily (type NUMBER))     ; no more than this counts as given back in one day, so trust takes time
  (slot quiet (type NUMBER))     ; days with a debt and nothing given back, then nothing new
  (slot once (type NUMBER)))     ; the most you can promise in one go

(deftemplate words "What others say about a planet"
  (slot share (type NUMBER))     ; a word weighs this part of your own experience
  (slot days (type NUMBER)))     ; and is forgotten after so long

(deftemplate choice "What you can pick as your trust in one planet"
  (slot units (type NUMBER)))
(deftemplate pot "What you can pick for all of them together"
  (slot units (type NUMBER)))

(deftemplate standing "How a planet is called for what it gave back"
  (slot from (type NUMBER))
  (slot name))

(deffacts credit
  (trust (start 10) (share 0.5) (most 100) (together 30) (daily 10) (quiet 30) (once 100))
  (words (share 0.5) (days 180))
  (choice (units 0)) (choice (units 5)) (choice (units 10)) (choice (units 20))
  (choice (units 30)) (choice (units 50)) (choice (units 75)) (choice (units 100))
  (pot (units 0)) (pot (units 10)) (pot (units 30)) (pot (units 100)) (pot (units 300))
  (standing (from 0) (name "New to you"))
  (standing (from 1) (name "Began to keep its word"))
  (standing (from 10) (name "Keeps its word"))
  (standing (from 40) (name "Kept its word for long"))
  (standing (from 120) (name "Like an old friend")))

(deftemplate dealing "What you know about one planet"
  (slot chosen (type NUMBER))    ; the trust you picked
  (slot earned (type NUMBER))    ; what it has given back to you, as far as it counts
  (slot word (type NUMBER))      ; what the words of others weigh
  (slot owes (type NUMBER))      ; what it owes you now
  (slot quiet (type NUMBER))     ; days since it last gave something back, or since the debt began
  (slot others (type NUMBER))    ; what other planets owe you beyond what each gave back
  (slot together (type NUMBER))) ; what you picked for all of them

(deftemplate choices (slot most (type NUMBER)))
(defrule trust-grows-slowly
  (dealing (earned ?earned) (word ?word))
  (trust (start ?start) (share ?share) (most ?most))
  =>
  (assert (choices (most (integer (min ?most (+ ?start (* ?share (+ ?earned ?word)))))))))

(deftemplate limit (slot units (type NUMBER)))
(defrule debt-has-a-limit
  (dealing (chosen ?chosen) (earned ?earned) (word ?word) (owes ?owes) (quiet ?quiet) (others ?others) (together ?together))
  (trust (start ?start) (share ?share) (most ?most) (quiet ?days))
  =>
  (assert (limit (units (integer (max 0 (min ?chosen ?most
                                             (+ ?start (* ?share (+ ?earned ?word)))
                                             (+ ?earned (max 0 (- ?together ?others)))
                                             (if (and (> ?owes 0) (>= ?quiet ?days)) then ?owes else ?most))))))))

(deftemplate returned "A planet gave something back"
  (slot units (type NUMBER))
  (slot today (type NUMBER)))    ; what already counted today
(deftemplate counts (slot units (type NUMBER)))
(defrule trust-takes-time
  (returned (units ?units) (today ?today))
  (trust (daily ?daily))
  =>
  (assert (counts (units (max 0 (min ?units (- ?daily ?today)))))))

(deftemplate reference "One planet says how much another one gave back"
  (slot units (type NUMBER))
  (slot known (type NUMBER))     ; what the one who says it has given back to you
  (slot days (type NUMBER)))     ; how old the word is
(deftemplate weighs (slot units (type NUMBER)))
(defrule a-word-weighs-what-its-speaker-does
  (reference (units ?units) (known ?known) (days ?days))
  (words (share ?share) (days ?most&:(<= ?days ?most)))
  =>
  (assert (weighs (units (* ?share (min ?units ?known))))))
