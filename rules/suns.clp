; SPDX-License-Identifier: MPL-2.0
; The suns you can fly to. Around each of them something else decides how far in
; you dare to go: armour at the first one, raiders at Dusk, time at Pulse, your
; own load at Hollow. One more line is one more sun.

(deftemplate sun
  (slot number (type NUMBER))    ; 0 is the first one. Its place and size are the map itself, see rules.cljs
  (slot name)
  (slot says)                    ; on arrival
  (slot tint)
  (slot east (type NUMBER))      ; from the first sun, in whole squares
  (slot south (type NUMBER))
  (slot reach (type NUMBER))     ; from its centre to its edge, in squares, 9 at most
  (slot radius (type NUMBER))    ; of its body, in metres
  (slot raiders (type NUMBER))   ; so many times the usual
  (slot gives (type NUMBER))     ; so many times the light in rocks and creatures
  (slot rays (type NUMBER))      ; so many times the sunlight
  (slot heat (type NUMBER))      ; how far its heat reaches: 1 as at the first sun, 0 for none
  (slot beat (type NUMBER))      ; seconds from one flare to the next, 0 if it is steady
  (slot rest (type NUMBER))      ; quiet for this share of the time
  (slot swell (type NUMBER))     ; a flare pushes the heat this much further out
  (slot warns (type NUMBER))     ; seconds of warning
  (slot pull (type NUMBER))      ; how hard it draws you in, 0 for not at all
  (slot weight (type NUMBER))    ; as hard again for each such load
  (slot tears (type NUMBER)))    ; share of the load it takes a second, once you cannot climb

(deffacts suns
  (sun (number 0) (name "The Sun") (tint "#ffb25e") (raiders 1) (gives 1) (rays 1) (heat 1))
  (sun (number 1) (name "Dusk") (says "no heat, and raiders all the way in") (tint "#ff6f4e")
       (east -13) (south 12) (reach 5.5) (radius 2200) (raiders 1.8) (gives 1.6))
  (sun (number 2) (name "Pulse") (says "go in after a flare, be out before the next") (tint "#8fc0ff")
       (east 2) (south -19) (reach 3.6) (radius 900) (raiders 0) (gives 1) (rays 3)
       (heat 0.4) (beat 64) (rest 0.72) (swell 0.3) (warns 8))
  (sun (number 3) (name "Hollow") (says "the more you carry, the harder it pulls") (tint "#c79bff")
       (east 14) (south 17) (reach 4.6) (radius 1100) (raiders 0.3) (gives 2.5)
       (pull 8) (weight 40) (tears 0.25)))
