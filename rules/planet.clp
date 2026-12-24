; SPDX-License-Identifier: MPL-2.0
; The planet is home and wallet. It keeps the glow of all it ever got.

(deftemplate size "Of the planet"
  (slot start (type NUMBER))     ; radius with no light at all
  (slot more (type NUMBER))      ; added each time the light doubles
  (slot light (type NUMBER))     ; the first doubling
  (slot most (type NUMBER))
  (slot place (type NUMBER))     ; radius for one more place to grow something
  (slot places (type NUMBER)))   ; at most

(deftemplate steps "Growing costs nothing: light brought home ripens the planet"
  (slot first (type NUMBER))     ; light for the first step
  (slot more (type NUMBER))      ; each step takes this much more than the one before
  (slot most (type NUMBER)))

(deftemplate growth
  (slot most (type NUMBER)))     ; the highest level of one thing

(deftemplate relic
  (slot grade (type NUMBER))
  (slot below (type NUMBER))     ; a roll from 0 to 1 under this
  (slot points (type NUMBER))
  (slot name))

(deftemplate levels
  (slot points (type NUMBER))    ; level n begins at this times (n - 1) squared
  (slot most (type NUMBER)))

(deffacts planet
  (size (start 46) (more 13) (light 20) (most 118) (place 8.5) (places 12))
  (steps (first 8.75) (more 1.5) (most 60))
  (growth (most 5))
  (relic (grade 4) (below 0.01) (points 240) (name "Legendary"))
  (relic (grade 3) (below 0.055) (points 110) (name "Epic"))
  (relic (grade 2) (below 0.2) (points 60) (name "Rare"))
  (relic (grade 1) (below 0.46) (points 35) (name "Uncommon"))
  (relic (grade 0) (below 1) (points 20) (name "Common"))
  (levels (points 40) (most 99)))

; ---------- how much may grow? ----------
(deftemplate planet
  (slot light (type NUMBER))     ; all it ever got
  (slot used (type NUMBER)))     ; steps already taken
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

; ---------- a plus is tapped ----------
(deftemplate tend
  (slot level (type NUMBER)))    ; of what grows there, 0 for nothing yet
(deftemplate grows
  (slot level (type NUMBER)))

(defrule something-grows
  (tend (level ?level))
  (ripe (steps ?steps&:(> ?steps 0)))
  (growth (most ?most&:(< ?level ?most)))
  =>
  (assert (grows (level (+ ?level 1)))))
