; SPDX-License-Identifier: MPL-2.0
; The sun gives the rarest light there is, and its heat wears a spirit down.
; Armour is the only thing you buy. It moves the line. Weavers give you seconds past it.

(deftemplate armour
  (slot level (type NUMBER))
  (slot holds (type NUMBER))     ; safe down to this distance from the sun
  (slot costs (type NUMBER)))    ; light for the next level, 0 if there is none

(deftemplate heat "Health lost a second, past that line"
  (slot start (type NUMBER))     ; at the line
  (slot rise (type NUMBER))      ; and this much more
  (slot step (type NUMBER))      ; one such step further in
  (slot curve (type NUMBER)))

(deftemplate healing "Health gained a second"
  (slot space (type NUMBER))     ; in any cool place
  (slot home (type NUMBER)))

(deftemplate glow "Sunlight that drifts by"
  (slot most (type NUMBER))      ; pieces a second beside the sun
  (slot from (type NUMBER))      ; none further out than this
  (slot over (type NUMBER))      ; full after this much of the way in
  (slot curve (type NUMBER)))

(deftemplate waking "After a break, or after burning out"
  (slot calm (type NUMBER))      ; seconds without heat
  (slot health (type NUMBER))    ; at least
  (slot keeps (type NUMBER)))    ; share of the load that is left after burning out

(deftemplate signs
  (slot weak (type NUMBER))      ; health at which the heart is heard
  (slot relief (type NUMBER)))   ; this far outside the line it is over

(deffacts sun
  (armour (level 0) (holds 0.5) (costs 80))
  (armour (level 1) (holds 0.385) (costs 260))
  (armour (level 2) (holds 0.275) (costs 700))
  (armour (level 3) (holds 0.175) (costs 1600))
  (armour (level 4) (holds 0.1) (costs 0))
  (heat (start 0.012) (rise 0.043) (step 0.1) (curve 1.5))
  (healing (space 0.055) (home 0.6))
  (glow (most 0.62) (from 0.6) (over 0.5) (curve 2))
  (waking (calm 5) (health 0.6) (keeps 0))
  (signs (weak 0.4) (relief 0.012)))

; ---------- heat and health ----------
(deftemplate sunshine "Ten times a second"
  (slot seconds (type NUMBER))   ; since the last time
  (slot chance (type NUMBER))    ; a roll from 0 to 1
  (slot awake (type NUMBER))     ; seconds since the game was opened
  (slot docked (type NUMBER))    ; 1 at home
  (slot shade (type NUMBER)))    ; seconds of shade left from the weavers
(deftemplate line "Where the heat begins, here and now"
  (slot at (type NUMBER)))
(deftemplate burns
  (slot rate (type NUMBER)))
(deftemplate shaded "Instead of burning"
  (slot rate (type NUMBER)))     ; seconds of shade that go in a second
(deftemplate heals
  (slot rate (type NUMBER)))
(deftemplate weak
  (slot health (type NUMBER)))
(deftemplate relief
  (slot distance (type NUMBER)))

(defrule line-of-heat "The armour of the pilot, the heat of the sun, and its flare"
  (sunshine)
  (pilot (armour ?level))
  (place (of ?of) (turn ?turn))
  (armour (level ?level) (holds ?holds))
  (sun (number ?of) (heat ?heat) (swell ?swell) (rest ?rest))
  =>
  (assert (line (at (+ (* ?holds ?heat)
    (* ?swell (max 0 (- 1 (/ (abs (- ?turn (/ (+ 1 ?rest) 2))) (/ (- 1 ?rest) 2))))))))))

(deftemplate flare-nears
  (slot seconds (type NUMBER)))

(defrule flare-nears "Only for those whom it would reach"
  (sunshine)
  (pilot (armour ?level))
  (place (of ?of) (sun ?at) (turn ?turn) (out 0))
  (armour (level ?level) (holds ?holds))
  (sun (number ?of) (heat ?heat) (swell ?swell) (beat ?beat&:(> ?beat 0)) (warns ?warns)
       (rest ?rest&:(< ?turn ?rest)&:(> ?turn (- ?rest (/ ?warns ?beat)))))
  (test (< ?at (+ (* ?holds ?heat) ?swell)))
  =>
  (assert (flare-nears (seconds (* ?beat (- ?rest ?turn))))))

(defrule shade-holds "What the weavers made takes the heat first"
  (sunshine (awake ?awake) (shade ?shade&:(> ?shade 0)))
  (place (sun ?at))
  (waking (calm ?calm&:(>= ?awake ?calm)))
  (line (at ?line&:(< ?at ?line)))
  (heat (step ?step))
  (cloth (deeper ?deeper))
  =>
  (assert (shaded (rate (+ 1 (/ (* ?deeper (- ?line ?at)) ?step))))))

(defrule heat-burns
  (sunshine (awake ?awake) (shade ?shade&:(<= ?shade 0)))
  (place (sun ?at))
  (waking (calm ?calm&:(>= ?awake ?calm)))
  (line (at ?line&:(< ?at ?line)))
  (heat (start ?start) (rise ?rise) (step ?step) (curve ?curve))
  =>
  (assert (burns (rate (+ ?start (* ?rise (** (/ (- ?line ?at) ?step) ?curve)))))))

(defrule cool-space-heals "Only the load, never the health, should force a trip home"
  (sunshine (awake ?awake) (docked 0))
  (place (sun ?at) (out 0))
  (waking (calm ?calm))
  (line (at ?line))
  (healing (space ?rate))
  (test (or (< ?awake ?calm) (>= ?at ?line)))
  =>
  (assert (heals (rate ?rate))))

(defrule home-heals
  (sunshine (docked 1))
  (healing (home ?rate))
  =>
  (assert (heals (rate ?rate))))

(defrule glow-is-weak
  (burns)
  (pilot (health ?health))
  (signs (weak ?weak&:(< ?health ?weak)))
  =>
  (assert (weak (health ?health))))

(defrule heat-is-over
  (sunshine)
  (place (sun ?at))
  (line (at ?line))
  (signs (relief ?more&:(> ?at (+ ?line ?more))))
  =>
  (assert (relief (distance ?at))))

; ---------- the rarest light ----------
(deftemplate sunlight-falls
  (slot pieces (type NUMBER)))

(defrule sunlight-falls "A sun that flares throws most of it right after a flare"
  (sunshine (seconds ?seconds) (chance ?roll))
  (place (sun ?at) (of ?of) (turn ?turn) (out 0))
  (sun (number ?of) (rays ?times) (rest ?rest))
  (glow (most ?most) (from ?from&:(< ?at ?from)) (over ?over) (curve ?curve))
  (test (< ?roll (* ?seconds ?most (** (min 1 (/ (- ?from ?at) ?over)) ?curve)
    ?times (if (> ?rest 0) then (max 0 (- 1 (/ ?turn ?rest))) else 1))))
  =>
  (assert (sunlight-falls (pieces 1))))

; ---------- a sun that pulls ----------
(deftemplate pulled
  (slot speed (type NUMBER)))    ; metres a second toward the sun
(deftemplate burden "Nearer than this you cannot climb with what you carry"
  (slot at (type NUMBER)))
(deftemplate torn
  (slot share (type NUMBER)))    ; of the load, a second

(defrule sun-pulls
  (sunshine)
  (pilot (load ?load))
  (place (of ?of) (sun ?at&:(> ?at 0)) (out 0))
  (sun (number ?of) (pull ?pull&:(> ?pull 0)) (weight ?weight) (most ?most))
  =>
  (assert (pulled (speed (min ?most (* ?pull (+ 1 (/ ?load ?weight)) (max 0 (- (/ 1 (** ?at 2)) 1))))))))

(defrule line-of-burden
  (sunshine)
  (pilot (load ?load))
  (place (of ?of))
  (sun (number ?of) (pull ?pull&:(> ?pull 0)) (weight ?weight) (grip ?grip))
  (flight (cruise ?cruise))
  =>
  (assert (burden (at (/ 1 (sqrt (+ 1 (/ (* ?grip ?cruise) (* ?pull (+ 1 (/ ?load ?weight)))))))))))

(defrule load-is-torn "It takes light until you are light enough to climb"
  (sunshine (awake ?awake))
  (waking (calm ?calm&:(>= ?awake ?calm)))
  (pilot (load ?load&:(> ?load 0)))
  (place (of ?of))
  (pulled (speed ?speed))
  (flight (cruise ?cruise))
  (sun (number ?of) (tears ?tears) (grip ?grip&:(> ?speed (* ?grip ?cruise))))
  =>
  (assert (torn (share (* ?tears (+ 0.04 (- (/ ?speed ?cruise) ?grip)))))))

; ---------- no health is left ----------
(deftemplate burned-out)
(deftemplate wakes-at-home
  (slot load (type NUMBER))
  (slot health (type NUMBER)))

(defrule burns-out "The load is gone, the planet and the armour are not"
  (burned-out)
  (pilot (load ?load))
  (waking (keeps ?share))
  =>
  (assert (wakes-at-home (load (integer (* ?share ?load))) (health 1))))

; ---------- the armour button ----------
(deftemplate purse "Asked with the balance at home"
  (slot light (type NUMBER)))
(deftemplate armour-made
  (slot level (type NUMBER))
  (slot price (type NUMBER)))
(deftemplate armour-short
  (slot price (type NUMBER)))

(defrule make-armour
  (purse (light ?light))
  (pilot (armour ?level))
  (armour (level ?level) (costs ?price&:(> ?price 0)))
  (test (>= ?light ?price))
  =>
  (assert (armour-made (level (+ ?level 1)) (price ?price))))

(defrule armour-too-dear
  (purse (light ?light))
  (pilot (armour ?level))
  (armour (level ?level) (costs ?price&:(> ?price ?light)))
  =>
  (assert (armour-short (price ?price))))
