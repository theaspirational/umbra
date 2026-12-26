; SPDX-License-Identifier: MPL-2.0
; Experience comes from relics (planet.clp) and from every enemy that is beaten.
; Each new level is one point, and a point is one rank of a skill on the tree. The
; tree has three branches, and nobody has points for all of it for a long time. So
; the question is: which way do I grow? Whoever regrets it may take all points back
; at home, for nothing.
;
; The whole tree stands in this file, and the page draws whatever it finds here:
; move a skill to another branch, ask more points for it, let it follow from
; another one, or write one more rule about when a skill opens. A number that a
; skill has once never changes. What a skill does in flight is in src/umbra/arts.cljs.

(deftemplate lesson "What a beaten enemy teaches"
  (slot base (type NUMBER))
  (slot root (type NUMBER))      ; and this much more for the root of the hits it took: a tough one teaches more, but not a hundred times more
  (slot raider (type NUMBER))    ; a raider takes few hits, so it counts this many times
  (slot afar (type NUMBER))      ; share of it when familiars did it alone, far from the spirit
  (slot aid (type NUMBER)))      ; share for a friend who helps

(deftemplate school "Points to learn with"
  (slot start (type NUMBER))     ; at level 1
  (slot each (type NUMBER)))     ; and with every further level

(deftemplate branch "A column of the tree"
  (slot name)
  (slot place (type NUMBER))     ; from left to right
  (slot title)
  (slot tint))

(deftemplate talent "A skill on the tree"
  (slot name)
  (slot title)
  (slot number (type NUMBER))    ; a save and another device know it by this, so it never changes and is never used again
  (slot branch)                  ; one of the branches
  (slot tier (type NUMBER))      ; how far down
  (slot side (type NUMBER))      ; 0 left, 1 right, 0.5 in the middle
  (slot most (type NUMBER))      ; ranks
  (slot price (type NUMBER))     ; points for each rank
  (slot after)                   ; the skill above it that has to be known, or none
  (slot spent (type NUMBER))     ; points in the tiers above it, in the same branch
  (slot wait (type NUMBER)))     ; seconds until it can be used again. 0: it works by itself

(deftemplate yields "What a rank of a skill is good for"
  (slot of)
  (slot what)
  (slot first (type NUMBER))     ; with the first rank
  (slot more (type NUMBER)))     ; and with each one after it

(deftemplate toolbar
  (slot spark (type NUMBER))     ; seconds that a caught spark takes off every wait
  (slot raider (type NUMBER)))   ; so many darts are one hit on a raider

(deftemplate relearn "Taking all points back"
  (slot price (type NUMBER)))    ; light

(deffacts skills
  (school (start 0) (each 1))
  (relearn (price 0))
  (branch (name fire) (place 1) (title "Fire") (tint "#ff9658"))
  (branch (name time) (place 2) (title "Time") (tint "#b9a4ff"))
  (branch (name light) (place 3) (title "Light") (tint "#80ffd5"))
  (lesson (base 0.5) (root 0.4) (raider 3.5) (afar 0.5) (aid 0.5))
  (toolbar (spark 0.35) (raider 3))

  ; How each of them strikes, see siege.clp
  (harm (how rocket) (through 0.5) (finds 0))
  (harm (how pulse) (through 0.35) (finds 0))
  (harm (how neutron) (through 1) (finds 1))                    ; no shell stops it
  (harm (how wisp) (through 0.1) (finds 0))
  (harm (how splinter) (through 0.2) (finds 0))

  ; Fire: strike harder
  (talent (name rockets) (title "Rockets") (number 1) (branch fire) (tier 1) (side 0) (most 3) (price 1) (after none) (spent 0) (wait 13))
  (yields (of rockets) (what count) (first 1) (more 1))
  (yields (of rockets) (what darts) (first 18) (more 1))         ; each strikes like so many darts
  (yields (of rockets) (what blast) (first 120) (more 10))       ; everything so near to where it bursts
  (yields (of rockets) (what reach) (first 900) (more 0))
  (talent (name keen) (title "Keen darts") (number 2) (branch fire) (tier 1) (side 1) (most 5) (price 1) (after none) (spent 0) (wait 0))
  (yields (of keen) (what share) (first 0.12) (more 0.12))       ; harder darts, a faster companion
  (talent (name pulse) (title "Pulse") (number 3) (branch fire) (tier 2) (side 0) (most 3) (price 1) (after rockets) (spent 1) (wait 24))
  (yields (of pulse) (what seconds) (first 5) (more 1))
  (yields (of pulse) (what every) (first 0.5) (more 0))
  (yields (of pulse) (what darts) (first 2.2) (more 0.4))
  (yields (of pulse) (what reach) (first 220) (more 25))
  (talent (name splinters) (title "Splinters") (number 4) (branch fire) (tier 3) (side 1) (most 3) (price 1) (after keen) (spent 3) (wait 0))
  (yields (of splinters) (what darts) (first 1.5) (more 1))      ; for everything near one that breaks
  (yields (of splinters) (what reach) (first 95) (more 10))
  (talent (name neutron) (title "Neutron beam") (number 5) (branch fire) (tier 4) (side 0.5) (most 3) (price 1) (after pulse) (spent 5) (wait 28))
  (yields (of neutron) (what seconds) (first 3) (more 0.5))
  (yields (of neutron) (what darts) (first 13) (more 2.5))       ; a second, for everything on its line
  (yields (of neutron) (what reach) (first 760) (more 0))

  ; Time: be faster than they are
  (talent (name slow) (title "Slow time") (number 6) (branch time) (tier 1) (side 0) (most 3) (price 1) (after none) (spent 0) (wait 28))
  (yields (of slow) (what seconds) (first 5) (more 1.5))
  (yields (of slow) (what pace) (first 0.45) (more -0.05))       ; what is left of their speed
  (talent (name haste) (title "Haste") (number 7) (branch time) (tier 1) (side 1) (most 5) (price 1) (after none) (spent 0) (wait 0))
  (yields (of haste) (what share) (first 0.07) (more 0.07))      ; of every wait
  (talent (name leap) (title "Leap") (number 8) (branch time) (tier 2) (side 0) (most 3) (price 1) (after slow) (spent 1) (wait 9))
  (yields (of leap) (what far) (first 380) (more 90))
  (yields (of leap) (what safe) (first 1) (more 0.25))           ; seconds in which nothing touches it afterwards
  (talent (name echo) (title "Echo") (number 9) (branch time) (tier 3) (side 1) (most 3) (price 1) (after haste) (spent 3) (wait 0))
  (yields (of echo) (what share) (first 0.15) (more 0.15))       ; everything that lasts, lasts longer
  (talent (name stasis) (title "Stasis") (number 10) (branch time) (tier 4) (side 0.5) (most 3) (price 1) (after leap) (spent 5) (wait 34))
  (yields (of stasis) (what seconds) (first 4) (more 0.75))
  (yields (of stasis) (what reach) (first 210) (more 30))
  (yields (of stasis) (what far) (first 700) (more 0))           ; it opens around the nearest one within this

  ; Light: stay well, and let others help
  (talent (name shield) (title "Shield") (number 11) (branch light) (tier 1) (side 0) (most 3) (price 1) (after none) (spent 0) (wait 26))
  (yields (of shield) (what seconds) (first 4) (more 1.5))
  (talent (name grasp) (title "Long grasp") (number 12) (branch light) (tier 1) (side 1) (most 5) (price 1) (after none) (spent 0) (wait 0))
  (yields (of grasp) (what share) (first 0.15) (more 0.15))      ; light and sparks come from further away
  (talent (name mend) (title "Mend") (number 13) (branch light) (tier 2) (side 0) (most 3) (price 1) (after shield) (spent 1) (wait 50))
  (yields (of mend) (what heart) (first 2) (more 1))             ; pieces of the planet's heart, in a called wave
  (yields (of mend) (what health) (first 0.4) (more 0.2))        ; and everywhere, of the own glow
  (talent (name roots) (title "Deep roots") (number 14) (branch light) (tier 3) (side 1) (most 3) (price 1) (after grasp) (spent 3) (wait 0))
  (yields (of roots) (what heart) (first 1) (more 1))            ; more pieces in the heart of the planet
  (talent (name swarm) (title "Golden swarm") (number 15) (branch light) (tier 4) (side 0.5) (most 3) (price 1) (after mend) (spent 5) (wait 42))
  (yields (of swarm) (what count) (first 3) (more 1))
  (yields (of swarm) (what seconds) (first 11) (more 2))
  (yields (of swarm) (what pause) (first 0.5) (more 0))          ; of each, between two shots
  (yields (of swarm) (what darts) (first 1.3) (more 0.2))
  (yields (of swarm) (what reach) (first 460) (more 0)))

; ---------- what may be learned now? ----------
(deftemplate learning "The question"
  (slot points (type NUMBER))    ; that are left
  (slot level (type NUMBER)))
(deftemplate known "Every skill, and none, which everybody has"
  (slot name)
  (slot rank (type NUMBER))
  (slot above (type NUMBER)))    ; points in its branch, in the tiers above it
(deftemplate opens "It can be learned, or one rank more of it"
  (slot name))
(deftemplate barred "It can not, and that is why"
  (slot name)
  (slot why)                     ; full, after, above or points
  (slot need (type NUMBER)))     ; so many points are missing

(defrule opens
  (learning (points ?points))
  (talent (name ?name) (most ?most) (price ?price) (after ?after) (spent ?spent))
  (known (name ?name) (rank ?rank) (above ?above))
  (known (name ?after) (rank ?before))
  (test (and (< ?rank ?most) (> ?before 0) (>= ?above ?spent) (>= ?points ?price)))
  =>
  (assert (opens (name ?name))))

(defrule shut-full
  (learning)
  (talent (name ?name) (most ?most))
  (known (name ?name) (rank ?rank))
  (test (>= ?rank ?most))
  =>
  (assert (barred (name ?name) (why full) (need 0))))

(defrule shut-after
  (learning)
  (talent (name ?name) (after ?after))
  (known (name ?after) (rank ?before))
  (test (<= ?before 0))
  =>
  (assert (barred (name ?name) (why after) (need 0))))

(defrule shut-above
  (learning)
  (talent (name ?name) (spent ?spent))
  (known (name ?name) (above ?above))
  (test (< ?above ?spent))
  =>
  (assert (barred (name ?name) (why above) (need (- ?spent ?above)))))

(defrule shut-points
  (learning (points ?points))
  (talent (name ?name) (price ?price))
  (test (< ?points ?price))
  =>
  (assert (barred (name ?name) (why points) (need (- ?price ?points)))))

; ---------- may all points come back? ----------
(deftemplate regret "The question"
  (slot docked (type NUMBER))    ; 1 at home
  (slot wave (type NUMBER))      ; 1 while one is here
  (slot light (type NUMBER)))    ; at home
(deftemplate points-back (slot price (type NUMBER)))
(deftemplate points-stay (slot why))   ; away, wave or light

(defrule points-back
  (regret (docked 1) (wave 0) (light ?light))
  (relearn (price ?price))
  (test (>= ?light ?price))
  =>
  (assert (points-back (price ?price))))

(defrule points-stay-away
  (regret (docked 0) (wave 0))
  =>
  (assert (points-stay (why away))))

(defrule points-stay-wave
  (regret (wave 1))
  =>
  (assert (points-stay (why wave))))

(defrule points-stay-light
  (regret (docked 1) (wave 0) (light ?light))
  (relearn (price ?price))
  (test (< ?light ?price))
  =>
  (assert (points-stay (why light))))

; ---------- what does it teach? ----------
(deftemplate fallen "An enemy is beaten"
  (slot kind)                    ; raider, or anything else
  (slot hits (type NUMBER))      ; that it took
  (slot by))                     ; spirit: near it. familiars: far from it. friend: the spirit helps at another planet
(deftemplate taught
  (slot points (type NUMBER)))

(defrule taught
  (fallen (kind ?kind) (hits ?hits) (by ?by))
  (lesson (base ?base) (root ?root) (raider ?raider) (afar ?afar) (aid ?aid))
  =>
  (assert (taught (points (* (+ ?base (* ?root (sqrt (max 0 ?hits))))
                             (if (eq ?kind raider) then ?raider else 1)
                             (if (eq ?by spirit) then 1 else (if (eq ?by friend) then ?aid else ?afar)))))))
