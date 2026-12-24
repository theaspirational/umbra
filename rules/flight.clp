; SPDX-License-Identifier: MPL-2.0
; Numbers for the flight itself. The motion between them is drawn every frame,
; so it stays in the code.

(deftemplate flight
  (slot cruise (type NUMBER))    ; speed on a tap or an arrow key
  (slot boost (type NUMBER))
  (slot drain (type NUMBER))     ; share of energy a second of boost takes
  (slot recover (type NUMBER)))  ; and a second without it gives back

(deftemplate familiar "What the small companion does by itself"
  (slot task)
  (slot reach (type NUMBER))     ; how far from the spirit
  (slot pause (type NUMBER)))    ; seconds until the next one

(deftemplate pull "From how far things fly to the spirit"
  (slot of)
  (slot reach (type NUMBER)))

(deffacts flight
  (flight (cruise 248) (boost 660) (drain 0.287) (recover 0.18))
  (familiar (task mine) (reach 321) (pause 0.29))
  (familiar (task tend) (reach 147) (pause 0.83))
  (familiar (task wake) (reach 137) (pause 0.55))
  (familiar (task fight) (reach 330) (pause 0.3))
  (pull (of light) (reach 163))
  (pull (of stolen) (reach 420))
  (pull (of sunlight) (reach 185)))
