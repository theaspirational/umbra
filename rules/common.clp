; SPDX-License-Identifier: MPL-2.0
; UMBRA in rules. The game puts down a few facts, the rules answer with facts.
;
; One rule answers with one fact and changes nothing else, so the order in which
; rules fire never matters. Chance, time and distance always come from the game.
; That way the same facts give the same answer on every device.

(deftemplate pilot "The spirit that asks"
  (slot load (type NUMBER))      ; light on the way, all of it
  (slot sunlight (type NUMBER))  ; the part of that load that came from the sun
  (slot health (type NUMBER))    ; 1 is well, 0 is burned out
  (slot armour (type NUMBER))    ; level, 0 is none
  (slot trips (type NUMBER)))    ; loads brought home so far

(deftemplate place "Where the spirit is"
  (slot sun (type NUMBER))       ; from the sun: 0 is its centre, 1 is the edge of the galaxy
  (slot home (type NUMBER))      ; from the home square, in squares
  (slot surface (type NUMBER))   ; from the ground of the own planet
  (slot of (type NUMBER))        ; the number of the nearest sun, see suns.clp. The slot sun counts from that one
  (slot turn (type NUMBER))      ; 0 when its last flare is over, 1 when the next one is
  (slot out (type NUMBER)))      ; metres past its edge, 0 within

; Any rule may also answer with these two. They are here for your own rules.
(deftemplate say "A line on the screen"
  (slot text))
(deftemplate gift "Something for the spirit, or taken from it"
  (slot load (type NUMBER) (default 0))
  (slot health (type NUMBER) (default 0))
  (slot energy (type NUMBER) (default 0)))
