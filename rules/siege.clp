; SPDX-License-Identifier: MPL-2.0
; A wave that the player calls. It has a strength, some rounds, and a price: the
; planet has a heart, and if that breaks, what was staked is gone. The waves that
; come by themselves are in defence.clp and never cost more than a little light.
; The planet's size, its armour and what grew on it are never at stake. Familiars
; do not die either: they scatter, and light that comes home shows them the way.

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
  (slot dive (type NUMBER)))     ; seconds between two moths that break out of the ranks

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
  (slot kind)                    ; moth, rock, boulder, hornet, sting, queen, comet
  (slot speed (type NUMBER))     ; metres a second
  (slot blow (type NUMBER))      ; what it does to the heart
  (slot sparks (type NUMBER))    ; that a beaten one leaves
  (slot size (type NUMBER)))     ; metres from its middle in which a dart strikes it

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

(deftemplate boon "What a comet leaves, for whoever catches it"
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
  (might (level 2) (name "Shower") (rounds 3) (every 50) (heart 12) (light 0.1) (crew 0) (prize 30) (least 60) (fits 8) (dive 6))
  (might (level 3) (name "Storm") (rounds 4) (every 55) (heart 12) (light 0.34) (crew 0) (prize 120) (least 120) (fits 18) (dive 4))
  (might (level 4) (name "Siege") (rounds 5) (every 60) (heart 12) (light 1) (crew 0) (prize 350) (least 200) (fits 32) (dive 3))
  (might (level 5) (name "Eclipse") (rounds 6) (every 60) (heart 12) (light 1) (crew 0.25) (prize 900) (least 400) (fits 50) (dive 2.2))
  (might (level 6) (name "The long night") (rounds 0) (every 40) (heart 12) (light 1) (crew 0.5) (prize 0) (least 400) (fits 0) (dive 2))

  (host (level 1) (kind moth) (from 1) (each 1) (size 8) (more 4) (most 12) (hits 5) (grow 1))
  (host (level 1) (kind rock) (from 1) (each 1) (size 3) (more 1) (most 4) (hits 7) (grow 1))

  (host (level 2) (kind moth) (from 1) (each 1) (size 12) (more 3) (most 18) (hits 11) (grow 1.1))
  (host (level 2) (kind rock) (from 1) (each 1) (size 4) (more 2) (most 8) (hits 17) (grow 1.1))
  (host (level 2) (kind comet) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 12) (grow 1))

  (host (level 3) (kind moth) (from 1) (each 1) (size 18) (more 4) (most 30) (hits 11) (grow 1.1))
  (host (level 3) (kind rock) (from 1) (each 1) (size 5) (more 2) (most 11) (hits 18) (grow 1.1))
  (host (level 3) (kind boulder) (from 3) (each 1) (size 2) (more 1) (most 3) (hits 50) (grow 1.1))
  (host (level 3) (kind hornet) (from 2) (each 1) (size 2) (more 1) (most 4) (hits 30) (grow 1.1))
  (host (level 3) (kind comet) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 24) (grow 1))

  (host (level 4) (kind moth) (from 1) (each 1) (size 22) (more 4) (most 36) (hits 15) (grow 1.1))
  (host (level 4) (kind rock) (from 1) (each 1) (size 6) (more 2) (most 14) (hits 25) (grow 1.1))
  (host (level 4) (kind boulder) (from 2) (each 1) (size 2) (more 1) (most 5) (hits 70) (grow 1.1))
  (host (level 4) (kind hornet) (from 2) (each 1) (size 3) (more 1) (most 6) (hits 45) (grow 1.1))
  (host (level 4) (kind queen) (from 5) (each 5) (size 1) (more 0) (most 1) (hits 650) (grow 1))
  (host (level 4) (kind comet) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 40) (grow 1))

  (host (level 5) (kind moth) (from 1) (each 1) (size 26) (more 3) (most 40) (hits 20) (grow 1.08))
  (host (level 5) (kind rock) (from 1) (each 1) (size 7) (more 2) (most 16) (hits 31) (grow 1.08))
  (host (level 5) (kind boulder) (from 1) (each 1) (size 2) (more 1) (most 7) (hits 85) (grow 1.08))
  (host (level 5) (kind hornet) (from 1) (each 1) (size 3) (more 1) (most 8) (hits 58) (grow 1.08))
  (host (level 5) (kind queen) (from 3) (each 3) (size 1) (more 0) (most 1) (hits 900) (grow 1.2))
  (host (level 5) (kind comet) (from 1) (each 1) (size 1) (more 0) (most 1) (hits 60) (grow 1))

  (host (level 6) (kind moth) (from 1) (each 1) (size 10) (more 4) (most 40) (hits 5) (grow 1.3))
  (host (level 6) (kind rock) (from 1) (each 1) (size 3) (more 2) (most 16) (hits 8) (grow 1.3))
  (host (level 6) (kind boulder) (from 3) (each 1) (size 2) (more 1) (most 7) (hits 24) (grow 1.3))
  (host (level 6) (kind hornet) (from 2) (each 1) (size 2) (more 1) (most 9) (hits 14) (grow 1.3))
  (host (level 6) (kind queen) (from 4) (each 3) (size 1) (more 0) (most 1) (hits 220) (grow 1.3))
  (host (level 6) (kind comet) (from 2) (each 1) (size 1) (more 0) (most 1) (hits 12) (grow 1.2))

  (foe (kind moth) (speed 74) (blow 1) (sparks 1) (size 24))
  (foe (kind rock) (speed 88) (blow 1) (sparks 1) (size 26))
  (foe (kind boulder) (speed 52) (blow 2) (sparks 2) (size 44))
  (foe (kind hornet) (speed 120) (blow 1) (sparks 3) (size 28))
  (foe (kind sting) (speed 185) (blow 1) (sparks 0) (size 18))
  (foe (kind queen) (speed 46) (blow 6) (sparks 12) (size 74))
  (foe (kind comet) (speed 230) (blow 0) (sparks 4) (size 30))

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
