; SPDX-License-Identifier: MPL-2.0
; The planet is home and wallet. It keeps the glow of all it ever got.

(deftemplate size "Of the planet"
  (slot start (type NUMBER))     ; radius with no light at all
  (slot more (type NUMBER))      ; added each time the light doubles
  (slot light (type NUMBER))     ; the first doubling
  (slot most (type NUMBER)))

(deftemplate steps "What the familiars cost, one after the other"
  (slot first (type NUMBER))     ; light for the first one
  (slot more (type NUMBER))      ; each takes this much more than the one before
  (slot most (type NUMBER)))

(deftemplate relic
  (slot grade (type NUMBER))
  (slot below (type NUMBER))     ; a roll from 0 to 1 under this
  (slot points (type NUMBER))
  (slot name))

(deftemplate levels
  (slot points (type NUMBER))    ; level n begins at this times (n - 1) squared
  (slot most (type NUMBER)))

(deffacts planet
  (size (start 46) (more 13) (light 20) (most 118))
  (steps (first 8.75) (more 1.5) (most 60))
  (relic (grade 4) (below 0.01) (points 240) (name "Legendary"))
  (relic (grade 3) (below 0.055) (points 110) (name "Epic"))
  (relic (grade 2) (below 0.2) (points 60) (name "Rare"))
  (relic (grade 1) (below 0.46) (points 35) (name "Uncommon"))
  (relic (grade 0) (below 1) (points 20) (name "Common"))
  (levels (points 40) (most 99)))

(deftemplate planet
  (slot light (type NUMBER))     ; all it ever got
  (slot used (type NUMBER)))     ; familiars that came already, the first guard aside

; ---------- a new familiar ----------
; Only light brings one, the same light that armour is made of. Those that a lost
; wave scattered still count, so nobody gets them cheaper for it.
(deftemplate familiar-price
  (slot light (type NUMBER)))
(deftemplate familiar-comes
  (slot price (type NUMBER)))

(defrule familiar-price "None when the orbits are full"
  (planet (used ?used))
  (steps (first ?first) (more ?more) (most ?most&:(> ?most ?used)))
  =>
  (assert (familiar-price (light (integer (+ 0.5 ?first (* ?more ?used)))))))

(defrule familiar-comes
  (purse (light ?light))
  (familiar-price (light ?price&:(>= ?light ?price)))
  =>
  (assert (familiar-comes (price ?price))))

; ---------- who comes from an older version ----------
; Until 4.20 they came by themselves, one with each step the planet ripened. What
; a planet had earned by then is still its own.
(deftemplate ripe
  (slot steps (type NUMBER)))

; n steps take first*n + more*n*(n-1)/2 light. This solves it for n.
(defrule planet-ripens
  (planet (light ?light) (used ?used))
  (steps (first ?first) (more ?more) (most ?most))
  =>
  (assert (ripe (steps (max 0 (- (min ?most
    (integer (/ (- (sqrt (+ (** (- ?first (/ ?more 2)) 2) (* 2 ?more ?light))) (- ?first (/ ?more 2))) ?more)))
    ?used))))))
