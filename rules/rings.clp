; SPDX-License-Identifier: MPL-2.0
; The map: poor and calm at the edge, crowded and rich toward the sun.

(deftemplate ring
  (slot number (type NUMBER))
  (slot depth (type NUMBER))     ; begins here: 0 is the edge, 1 is the sun
  (slot name))

(deftemplate asteroid "Hits it takes to break one"
  (slot hits (type NUMBER))      ; the smallest
  (slot from (type NUMBER))      ; radius of the smallest
  (slot step (type NUMBER)))     ; one hit more for each step of radius

(deftemplate crowd
  (slot edge (type NUMBER))      ; share of all places taken at the edge
  (slot deeper (type NUMBER))    ; and how much it grows toward the sun
  (slot home (type NUMBER)))     ; never fewer around the own planet

(deftemplate regrowth "Seconds until an asteroid or a creature is back"
  (slot edge (type NUMBER))
  (slot sun (type NUMBER)))

(deftemplate harvest "Light left behind"
  (slot kind)
  (slot pieces (type NUMBER))
  (slot per-hit (type NUMBER))   ; more for each hit it took
  (slot energy (type NUMBER)))   ; boost it gives back

(deffacts rings
  (ring (number 0) (depth 0) (name "Quiet Rim"))
  (ring (number 1) (depth 0.34) (name "Middle Ring"))
  (ring (number 2) (depth 0.68) (name "Sun Ring"))
  (asteroid (hits 3) (from 25) (step 11))
  (crowd (edge 0.08) (deeper 1.05) (home 0.2))
  (regrowth (edge 250) (sun 35))
  (harvest (kind asteroid) (pieces 1) (per-hit 1) (energy 0))
  (harvest (kind creature) (pieces 3) (per-hit 0) (energy 0.28)))

; ---------- what is in this square? ----------
(deftemplate square "Asked once for each square"
  (slot depth (type NUMBER))
  (slot own (type NUMBER)))      ; 1 for the home square
(deftemplate filled
  (slot share (type NUMBER)))
(deftemplate regrows
  (slot seconds (type NUMBER)))

(defrule square-filled
  (square (depth ?depth) (own ?own))
  (skill (job gardener) (power ?care))
  (crowd (edge ?edge) (deeper ?deeper) (home ?home))
  =>
  (assert (filled (share (+ (max (+ ?edge (* ?deeper ?depth)) (* ?own ?home)) (* ?own ?care))))))

(defrule square-regrows
  (square (depth ?depth) (own ?own))
  (skill (job gardener) (power ?care))
  (garden (sooner ?sooner))
  (regrowth (edge ?edge) (sun ?sun))
  =>
  (assert (regrows (seconds (* (- ?edge (* (- ?edge ?sun) ?depth)) (max 0.1 (- 1 (* ?own ?sooner ?care))))))))

; ---------- the familiar has finished one ----------
(deftemplate finished
  (slot kind)
  (slot hits (type NUMBER))
  (slot depth (type NUMBER))     ; where: 0 at the edge, 1 in the sun
  (slot of (type NUMBER))        ; the number of the sun, see suns.clp
  (slot rich (type NUMBER) (default 1))) ; so many times the usual light, see gatherers.clp
(deftemplate leaves
  (slot pieces (type NUMBER))
  (slot energy (type NUMBER)))

(defrule leaves-light
  (finished (kind ?kind) (hits ?hits) (depth ?depth) (of ?of) (rich ?rich))
  (sun (number ?of) (gives ?gives) (deeper ?deeper))
  (harvest (kind ?kind) (pieces ?pieces) (per-hit ?more) (energy ?energy))
  =>
  (assert (leaves (pieces (integer (+ 0.5 (* ?rich (+ ?gives (* ?deeper ?depth)) (+ ?pieces (* ?more ?hits)))))) (energy ?energy))))
