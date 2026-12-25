; SPDX-License-Identifier: MPL-2.0
; Gatherers are computer pilots like the raiders, but they want the light out there
; and never the light you carry. Now and then a few rocks or creatures ripen
; together and hold more than usual. Gatherers feel it first and set out. Do you
; race them, leave it to them, or fly along and find the next one with them?

(deftemplate swarm "How often one comes, and how many stay around you"
  (slot edge (type NUMBER))      ; a second, at the edge of the galaxy
  (slot rise (type NUMBER))      ; more of them, in full at the sun
  (slot curve (type NUMBER))
  (slot alone (type NUMBER))     ; one only, up to this depth
  (slot most (type NUMBER))
  (slot trips (type NUMBER))     ; none before you have brought home so many loads
  (slot safe (type NUMBER))      ; none this close to home, in squares
  (slot sun (type NUMBER)))      ; none closer to the sun than this

(deftemplate habit "What each of them is like"
  (slot speed (type NUMBER))     ; metres a second: you are slower without a boost, and faster with it
  (slot reach (type NUMBER))     ; metres to what it works on
  (slot pause (type NUMBER))     ; seconds for a hit on a rock. A creature takes three of them
  (slot spills (type NUMBER))    ; this share of the light it leaves behind, for whoever comes along
  (slot holds (type NUMBER))     ; with so much light it flies home
  (slot seconds (type NUMBER))   ; or after so long
  (slot sight (type NUMBER)))    ; or this far from you

(deftemplate bounty "A rich place"
  (slot often (type NUMBER))     ; a second, while there is none
  (slot depth (type NUMBER))     ; none further out than this
  (slot size (type NUMBER))      ; so many rocks or creatures
  (slot times (type NUMBER))     ; each with so many times the light
  (slot buds (type NUMBER))      ; seconds that only gatherers know of it
  (slot lasts (type NUMBER))     ; seconds until it is over
  (slot near (type NUMBER))      ; metres from you, at least
  (slot far (type NUMBER)))      ; and at most

(deftemplate people "Computer pilots make room for people"
  (slot near (type NUMBER))      ; a pilot within so many metres counts
  (slot raiders (type NUMBER))   ; each of them leaves this share of the raiders
  (slot least (type NUMBER))     ; but never less than this
  (slot gatherers (type NUMBER))) ; and sends so many gatherers away

(deffacts gatherers
  (swarm (edge 0.002) (rise 0.16) (curve 2) (alone 0.34) (most 3) (trips 4) (safe 1.2) (sun 0.3))
  (habit (speed 330) (reach 120) (pause 0.9) (spills 0.25) (holds 60) (seconds 150) (sight 3600))
  (bounty (often 0.022) (depth 0.3) (size 6) (times 2) (buds 4) (lasts 40) (near 900) (far 1900))
  (people (near 5000) (raiders 0.5) (least 0.2) (gatherers 2)))

; ---------- does one come, does a place ripen? ----------
(deftemplate field "Once a second on the way"
  (slot seconds (type NUMBER))   ; since the last time
  (slot chance (type NUMBER))    ; a roll from 0 to 1
  (slot luck (type NUMBER))      ; and another one
  (slot gatherers (type NUMBER)) ; already here
  (slot rich (type NUMBER))      ; 1 while there is a rich place
  (slot people (type NUMBER)))   ; other pilots near you
(deftemplate gatherer-comes
  (slot speed (type NUMBER)))
(deftemplate place-ripens
  (slot size (type NUMBER))
  (slot times (type NUMBER))
  (slot buds (type NUMBER))
  (slot lasts (type NUMBER)))

(defrule gatherer-comes "Never in the first trips, never near home, never where people are enough"
  (field (seconds ?seconds) (chance ?roll) (gatherers ?here) (people ?people))
  (pilot (trips ?trips))
  (place (sun ?at) (of ?of) (home ?home) (out 0))
  (sun (number ?of) (heat ?heat) (gatherers ?times))
  (swarm (edge ?edge) (rise ?rise) (curve ?curve) (alone ?alone) (most ?most) (trips ?first&:(>= ?trips ?first))
         (safe ?safe&:(>= ?home ?safe)) (sun ?sun&:(>= ?at (* ?sun ?heat))))
  (people (gatherers ?each))
  (habit (speed ?speed))
  (test (< ?here (- (if (< (- 1 ?at) ?alone) then 1 else ?most) (* ?each ?people))))
  (test (< ?roll (* ?seconds ?times (+ ?edge (* ?rise (** (max 0 (- 1 ?at)) ?curve))))))
  =>
  (assert (gatherer-comes (speed ?speed))))

(defrule place-ripens
  (field (seconds ?seconds) (luck ?roll) (rich 0))
  (pilot (trips ?trips))
  (place (sun ?at) (of ?of) (home ?home) (out 0))
  (sun (number ?of) (gatherers ?times))
  (swarm (trips ?first&:(>= ?trips ?first)) (safe ?safe&:(>= ?home ?safe)))
  (bounty (often ?often&:(< ?roll (* ?seconds ?times ?often))) (depth ?depth&:(>= (- 1 ?at) ?depth))
          (size ?size) (times ?more) (buds ?buds) (lasts ?lasts))
  =>
  (assert (place-ripens (size ?size) (times ?more) (buds ?buds) (lasts ?lasts))))

; ---------- does one fly home? ----------
(deftemplate gatherer "One that is here already"
  (slot id (type NUMBER))        ; they are counted from 0
  (slot gap (type NUMBER))       ; to the spirit
  (slot age (type NUMBER))       ; seconds since it came
  (slot load (type NUMBER)))     ; light it has gathered
(deftemplate gatherer-leaves
  (slot id (type NUMBER))
  (slot why))

(defrule gatherer-is-full
  (gatherer (id ?id) (load ?load))
  (habit (holds ?holds&:(>= ?load ?holds)))
  =>
  (assert (gatherer-leaves (id ?id) (why full))))

(defrule gatherer-has-enough
  (gatherer (id ?id) (gap ?gap) (age ?age))
  (habit (seconds ?long) (sight ?far))
  (test (or (> ?age ?long) (> ?gap ?far)))
  =>
  (assert (gatherer-leaves (id ?id) (why tired))))

(defrule gatherer-keeps-off "The squares around a home belong to who lives there"
  (gatherer (id ?id))
  (place (home ?home))
  (swarm (safe ?safe&:(< ?home ?safe)))
  =>
  (assert (gatherer-leaves (id ?id) (why home))))

(defrule gatherer-makes-room "The last to come are the first to go"
  (gatherer (id ?id))
  (field (people ?people&:(> ?people 0)))
  (swarm (most ?most))
  (people (gatherers ?each&:(>= ?id (- ?most (* ?each ?people)))))
  =>
  (assert (gatherer-leaves (id ?id) (why people))))
