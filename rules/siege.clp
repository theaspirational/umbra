; SPDX-License-Identifier: MPL-2.0
; A wave that the player calls. It has a strength, some rounds, and a price: the
; planet has a heart, and if that breaks, what was staked is gone. The waves that
; come by themselves are in defence.clp and never cost more than a little light.
; The planet's size, its armour and what grew on it are never at stake. Familiars
; do not die either: they scatter, and light that comes home shows them the way.
; Each kind of enemy has its own way to strike and its own place where it is soft.
; Butterflies are kind. They bring gifts, and nothing here can hurt one.

(deftemplate might "How hard a called wave is, and what it is about"
  (slot level (type NUMBER))
  (slot name)
  (slot rounds (type NUMBER))    ; 0: it never ends, so nobody can hold it
  (slot every (type NUMBER))     ; seconds until the next round comes, whether this one is beaten or not
  (slot heart (type NUMBER))     ; hits the planet takes
  (slot light (type NUMBER))     ; share of the kept light that is lost with it
  (slot crew (type NUMBER))      ; share of the familiars that scatter
  (slot prize (type NUMBER))     ; light for holding it, but never more than was at stake
  (slot least (type NUMBER))     ; a planet that keeps less has nothing to stake
  (slot fits (type NUMBER))      ; about so many familiars hold it
  (slot dive (type NUMBER)))     ; seconds between two burrs that break out of the ranks

(deftemplate host "Who comes in which round"
  (slot level (type NUMBER))
  (slot kind)
  (slot from (type NUMBER))      ; the first round with them,
  (slot each (type NUMBER))      ; and then every so many rounds
  (slot size (type NUMBER))
  (slot more (type NUMBER))      ; so many more in each round after the first
  (slot most (type NUMBER))
  (slot hits (type NUMBER))      ; that one of them takes
  (slot grow (type NUMBER)))     ; times this in each round after the first

(deftemplate foe "What each kind is like"
  (slot kind)
  (slot speed (type NUMBER))     ; metres a second
  (slot blow (type NUMBER))      ; what it does to the heart
  (slot sparks (type NUMBER))    ; that a beaten one leaves
  (slot size (type NUMBER))      ; metres from its middle in which a dart strikes it
  (slot weak)                    ; where it is soft. all: anywhere. back, front: seen from the planet. crack: on one flank.
                                 ; eye: in front, while it is open. knots: three around it. lit: anywhere, but only in light. none: it is kind
  (slot wide (type NUMBER))      ; half of the angle in which a hit finds that place
  (slot hard (type NUMBER))      ; what is left of a hit anywhere else
  (slot soft (type NUMBER))      ; a hit on the weak spot counts so many times
  (slot rank (type NUMBER))      ; how hard it is to beat, 1 to 5. 0: it does not count
  (slot says))                   ; said once, when the player meets the first of them

(deftemplate harm "Kinds of damage"
  (slot how)                     ; dart: a spirit. bolt: a guard. companion: the familiar beside the spirit. burst: all the light of the sparks.
                                 ; blast: a grudge that breaks. touch: a spirit that something ran into
  (slot through (type NUMBER))   ; this part of a hard shell does not matter to it
  (slot finds (type NUMBER)))    ; 1: it counts more on a weak spot. 0: it strikes evenly

(deftemplate trait "What some of them do, in numbers"
  (slot of)
  (slot worth (type NUMBER)))

(deftemplate arena "Where a called wave is fought"
  (slot edge (type NUMBER)))     ; metres from the ground. Nobody shoots further, and nobody is hit before

(deftemplate darts "How a spirit shoots. It aims by itself"
  (slot reach (type NUMBER))
  (slot pause (type NUMBER))
  (slot speed (type NUMBER))
  (slot hits (type NUMBER))
  (slot per (type NUMBER))       ; one hit more for so many familiars: the planet lends its light to all who fight for it
  (slot daze (type NUMBER))      ; seconds without a shot after a sting or a blow
  (slot safe (type NUMBER)))     ; seconds until it can be dazed again

(deftemplate burst "All the light of the sparks at once"
  (slot sparks (type NUMBER))    ; it takes so many
  (slot drip (type NUMBER))      ; so many come by themselves in a second
  (slot reach (type NUMBER))
  (slot darts (type NUMBER)))    ; it strikes like so many darts

(deftemplate boon "What a butterfly brings to whoever flies to it"
  (slot kind)                    ; fan: three darts at once. hush: all of them slow. mend: the heart
  (slot worth (type NUMBER)))    ; seconds, or hits

(deftemplate aid "Friends who fly here to help"
  (slot most (type NUMBER))      ; so many at once
  (slot near (type NUMBER))      ; metres from the planet
  (slot least (type NUMBER))     ; seconds of help before there is a thank-you
  (slot share (type NUMBER)))    ; of the prize. It comes on top and costs the owner nothing

(deftemplate way-back "Familiars that scattered find the way home with the light"
  (slot first (type NUMBER))     ; so many with every load,
  (slot per (type NUMBER)))      ; and one more for so much light

(deffacts siege
  (might (level 1) (name "Drizzle") (rounds 2) (every 45) (heart 12) (light 0) (crew 0) (prize 5) (least 0) (fits 3) (dive 9))
  (might (level 2) (name "Shower") (rounds 3) (every 50) (heart 12) (light 0.1) (crew 0) (prize 20) (least 60) (fits 8) (dive 6))
  (might (level 3) (name "Storm") (rounds 4) (every 55) (heart 12) (light 0.34) (crew 0) (prize 80) (least 120) (fits 18) (dive 4))
  (might (level 4) (name "Siege") (rounds 5) (every 60) (heart 12) (light 1) (crew 0) (prize 240) (least 200) (fits 40) (dive 3))
  (might (level 5) (name "Eclipse") (rounds 6) (every 60) (heart 12) (light 1) (crew 0.25) (prize 700) (least 400) (fits 60) (dive 2.2))
  (might (level 6) (name "The long night") (rounds 0) (every 40) (heart 12) (light 1) (crew 0.5) (prize 0) (least 400) (fits 0) (dive 2))

  (host (level 1) (kind burr) (from 1) (each 1) (size 8) (more 4) (most 12) (hits 5) (grow 1))
  (host (level 1) (kind rock) (from 1) (each 1) (size 3) (more 1) (most 4) (hits 7) (grow 1))
  (host (level 1) (kind shell) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 8) (grow 1))

  (host (level 2) (kind burr) (from 1) (each 1) (size 12) (more 3) (most 18) (hits 11) (grow 1.1))
  (host (level 2) (kind rock) (from 1) (each 1) (size 4) (more 2) (most 8) (hits 17) (grow 1.1))
  (host (level 2) (kind squint) (from 2) (each 1) (size 1) (more 1) (most 2) (hits 20) (grow 1))
  (host (level 2) (kind boulder) (from 3) (each 1) (size 1) (more 0) (most 1) (hits 34) (grow 1))
  (host (level 2) (kind butterfly) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 1) (grow 1))

  (host (level 3) (kind burr) (from 1) (each 1) (size 16) (more 3) (most 26) (hits 10) (grow 1.1))
  (host (level 3) (kind rock) (from 1) (each 1) (size 5) (more 1) (most 8) (hits 17) (grow 1.1))
  (host (level 3) (kind boulder) (from 3) (each 1) (size 2) (more 1) (most 3) (hits 60) (grow 1.1))
  (host (level 3) (kind squint) (from 2) (each 1) (size 2) (more 1) (most 4) (hits 39) (grow 1.1))
  (host (level 3) (kind shell) (from 1) (each 1) (size 1) (more 1) (most 3) (hits 38) (grow 1.1))
  (host (level 3) (kind grudge) (from 2) (each 1) (size 1) (more 1) (most 3) (hits 24) (grow 1.1))
  (host (level 3) (kind butterfly) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 1) (grow 1))

  (host (level 4) (kind burr) (from 1) (each 1) (size 20) (more 3) (most 32) (hits 13) (grow 1.1))
  (host (level 4) (kind rock) (from 1) (each 1) (size 6) (more 1) (most 10) (hits 20) (grow 1.1))
  (host (level 4) (kind boulder) (from 2) (each 1) (size 2) (more 1) (most 4) (hits 76) (grow 1.1))
  (host (level 4) (kind squint) (from 2) (each 1) (size 3) (more 1) (most 5) (hits 52) (grow 1.1))
  (host (level 4) (kind shell) (from 1) (each 1) (size 2) (more 1) (most 4) (hits 48) (grow 1.1))
  (host (level 4) (kind grudge) (from 2) (each 1) (size 2) (more 1) (most 4) (hits 30) (grow 1.1))
  (host (level 4) (kind murk) (from 3) (each 1) (size 2) (more 1) (most 4) (hits 31) (grow 1.1))
  (host (level 4) (kind thicket) (from 5) (each 5) (size 1) (more 0) (most 1) (hits 520) (grow 1))
  (host (level 4) (kind butterfly) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 1) (grow 1))

  (host (level 5) (kind burr) (from 1) (each 1) (size 24) (more 3) (most 36) (hits 16) (grow 1.08))
  (host (level 5) (kind rock) (from 1) (each 1) (size 6) (more 1) (most 11) (hits 25) (grow 1.08))
  (host (level 5) (kind boulder) (from 1) (each 1) (size 2) (more 1) (most 5) (hits 90) (grow 1.08))
  (host (level 5) (kind squint) (from 1) (each 1) (size 3) (more 1) (most 6) (hits 66) (grow 1.08))
  (host (level 5) (kind shell) (from 1) (each 1) (size 2) (more 1) (most 5) (hits 61) (grow 1.08))
  (host (level 5) (kind grudge) (from 2) (each 1) (size 2) (more 1) (most 5) (hits 38) (grow 1.08))
  (host (level 5) (kind murk) (from 2) (each 1) (size 2) (more 1) (most 5) (hits 38) (grow 1.08))
  (host (level 5) (kind thicket) (from 3) (each 3) (size 1) (more 0) (most 1) (hits 700) (grow 1.2))
  (host (level 5) (kind butterfly) (from 1) (each 1) (size 1) (more 0) (most 1) (hits 1) (grow 1))

  (host (level 6) (kind burr) (from 1) (each 1) (size 10) (more 3) (most 36) (hits 4) (grow 1.3))
  (host (level 6) (kind rock) (from 1) (each 1) (size 3) (more 1) (most 11) (hits 7) (grow 1.3))
  (host (level 6) (kind boulder) (from 3) (each 1) (size 2) (more 1) (most 5) (hits 29) (grow 1.3))
  (host (level 6) (kind squint) (from 2) (each 1) (size 2) (more 1) (most 7) (hits 18) (grow 1.3))
  (host (level 6) (kind shell) (from 2) (each 1) (size 1) (more 1) (most 6) (hits 16) (grow 1.3))
  (host (level 6) (kind grudge) (from 3) (each 1) (size 1) (more 1) (most 6) (hits 12) (grow 1.3))
  (host (level 6) (kind murk) (from 3) (each 1) (size 1) (more 1) (most 7) (hits 11) (grow 1.3))
  (host (level 6) (kind thicket) (from 4) (each 3) (size 1) (more 0) (most 1) (hits 190) (grow 1.3))
  (host (level 6) (kind butterfly) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 1) (grow 1))

  (foe (kind rock) (speed 88) (blow 1) (sparks 1) (size 26) (weak all) (wide 0) (hard 1) (soft 1) (rank 1) (says ""))
  (foe (kind burr) (speed 74) (blow 1) (sparks 1) (size 24) (weak all) (wide 0) (hard 1) (soft 1) (rank 1) (says ""))
  (foe (kind boulder) (speed 52) (blow 2) (sparks 2) (size 44) (weak crack) (wide 0.8) (hard 0.6) (soft 2.5) (rank 2)
       (says "Boulders split · strike the glowing crack and they do not"))
  (foe (kind grudge) (speed 165) (blow 1) (sparks 3) (size 30) (weak back) (wide 0.9) (hard 0.8) (soft 3) (rank 2)
       (says "A grudge follows your spirit · break it among the others"))
  (foe (kind sipper) (speed 62) (blow 1) (sparks 1) (size 26) (weak back) (wide 1.1) (hard 1) (soft 2) (rank 2)
       (says "Sippers drink your light · strike the sack on their back"))
  (foe (kind squint) (speed 120) (blow 1) (sparks 3) (size 30) (weak eye) (wide 1.3) (hard 0.35) (soft 3) (rank 3)
       (says "A squint is soft while its eye is open"))
  (foe (kind shell) (speed 40) (blow 3) (sparks 4) (size 40) (weak back) (wide 1.2) (hard 0.15) (soft 2) (rank 3)
       (says "Shellbacks are hard in front · fly behind them"))
  (foe (kind murk) (speed 80) (blow 1) (sparks 3) (size 30) (weak lit) (wide 0) (hard 0.12) (soft 1.5) (rank 3)
       (says "Murks are solid only in light · fly close"))
  (foe (kind thicket) (speed 46) (blow 6) (sparks 14) (size 78) (weak knots) (wide 0.62) (hard 0.12) (soft 1.6) (rank 5)
       (says "Three knots hold the thicket together"))
  (foe (kind sting) (speed 185) (blow 1) (sparks 0) (size 18) (weak all) (wide 0) (hard 1) (soft 1) (rank 0) (says ""))
  (foe (kind butterfly) (speed 105) (blow 0) (sparks 0) (size 62) (weak none) (wide 0) (hard 0) (soft 0) (rank 0)
       (says "A butterfly has a gift for you · fly to it"))

  (harm (how dart) (through 0) (finds 1))
  (harm (how bolt) (through 0) (finds 1))
  (harm (how companion) (through 0) (finds 1))
  (harm (how burst) (through 0.6) (finds 0))
  (harm (how blast) (through 1) (finds 0))
  (harm (how touch) (through 1) (finds 0))

  (trait (of light) (worth 210))        ; metres around a spirit in which a murk is solid
  (trait (of gnaw) (worth 5))           ; seconds between two bites of a murk that clings to the planet
  (trait (of open) (worth 1.5))         ; seconds an eye is open before the sting
  (trait (of closed) (worth 2.4))       ; and closed after it, and up to one more
  (trait (of blast) (worth 175))        ; metres around a grudge that its end reaches
  (trait (of fuse) (worth 22))          ; seconds a grudge follows a spirit. Then it falls on the planet
  (trait (of brood) (worth 3))          ; seconds between two burrs from a thicket
  (trait (of stagger) (worth 3.5))      ; seconds a thicket stands still when a knot breaks

  (arena (edge 640))
  (darts (reach 330) (pause 0.18) (speed 900) (hits 1) (per 6) (daze 1.5) (safe 3.2))
  (burst (sparks 24) (drip 0.45) (reach 430) (darts 12))
  (boon (kind fan) (worth 12))
  (boon (kind hush) (worth 7))
  (boon (kind mend) (worth 3))
  (aid (most 7) (near 1700) (least 25) (share 0.2))
  (way-back (first 1) (per 60)))

; ---------- what is it about? ----------
(deftemplate dare "The player looks at a strength, or calls it"
  (slot level (type NUMBER)))
(deftemplate at-stake "All of this is known before it begins, and does not change any more"
  (slot light (type NUMBER))     ; lost if the heart breaks
  (slot crew (type NUMBER))      ; familiars that scatter then
  (slot prize (type NUMBER)))    ; light for holding it
(deftemplate too-poor
  (slot least (type NUMBER)))

(defrule at-stake "Somebody always stays: two familiars at the least"
  (dare (level ?level))
  (keep (light ?light) (crew ?crew))
  (might (level ?level) (light ?share) (crew ?part) (prize ?prize) (least ?least&:(>= ?light ?least)))
  =>
  (assert (at-stake
    (light (integer (+ 0.5 (* ?share ?light))))
    (crew (max 0 (min (- ?crew 2) (integer (+ 0.5 (* ?part ?crew))))))
    (prize (if (> ?share 0) then (min ?prize (integer (+ 0.5 (* ?share ?light)))) else ?prize)))))

(defrule too-poor
  (dare (level ?level))
  (keep (light ?light))
  (might (level ?level) (least ?least&:(< ?light ?least)))
  =>
  (assert (too-poor (least ?least))))

; ---------- a round ----------
(deftemplate next-round
  (slot level (type NUMBER))
  (slot number (type NUMBER)))
(deftemplate band
  (slot kind)
  (slot size (type NUMBER))
  (slot hits (type NUMBER)))

(defrule band-comes
  (next-round (level ?level) (number ?n))
  (host (level ?level) (kind ?kind) (from ?from&:(>= ?n ?from)) (each ?each&:(= 0 (mod (- ?n ?from) ?each)))
        (size ?size) (more ?more) (most ?most) (hits ?hits) (grow ?grow))
  =>
  (assert (band (kind ?kind)
                (size (min ?most (+ ?size (* ?more (- ?n ?from)))))
                (hits (integer (+ 0.5 (* ?hits (** ?grow (- ?n ?from)))))))))

; ---------- one reaches the ground ----------
(deftemplate ram
  (slot kind)
  (slot veil (type NUMBER))      ; hits the veil still takes
  (slot heart (type NUMBER)))    ; and the heart behind it
(deftemplate heart-beats
  (slot left (type NUMBER)))

(defrule veil-saves "The veil takes one hit, however hard"
  (ram (veil ?veil&:(>= ?veil 1)))
  =>
  (assert (veil-holds (left (- ?veil 1)))))

(defrule heart-struck
  (ram (kind ?kind) (veil ?veil&:(< ?veil 1)) (heart ?heart))
  (foe (kind ?kind) (blow ?blow))
  =>
  (assert (heart-beats (left (max 0 (- ?heart ?blow))))))

(deftemplate planting "Asked when a wave is called"
  (slot level (type NUMBER)))
(deftemplate heart-of
  (slot hits (type NUMBER)))

(defrule heart-of "Gardeners give the heart roots"
  (planting (level ?level))
  (might (level ?level) (heart ?heart))
  (stand (job gardener) (power ?held))
  =>
  (assert (heart-of (hits (integer (+ 0.5 (/ ?heart (- 1 ?held))))))))

; ---------- afterwards ----------
(deftemplate load-home "Light came home while some are still out there"
  (slot light (type NUMBER))
  (slot astray (type NUMBER)))
(deftemplate find-home
  (slot crew (type NUMBER)))

(defrule find-home
  (load-home (light ?light) (astray ?out&:(> ?out 0)))
  (way-back (first ?first) (per ?per))
  =>
  (assert (find-home (crew (min ?out (+ ?first (integer (/ ?light ?per))))))))

(deftemplate stood-by "A friend helped to hold a wave"
  (slot level (type NUMBER))
  (slot seconds (type NUMBER)))
(deftemplate thank-you
  (slot light (type NUMBER)))

(defrule thank-you
  (stood-by (level ?level) (seconds ?seconds))
  (might (level ?level) (prize ?prize&:(> ?prize 0)))
  (aid (least ?least&:(>= ?seconds ?least)) (share ?share))
  =>
  (assert (thank-you (light (max 1 (integer (+ 0.5 (* ?share ?prize))))))))
