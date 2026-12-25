; SPDX-License-Identifier: MPL-2.0
; Raiders keep to the road home and look for light. The heat is no place for them.

(deftemplate prowl "How often they come, by distance from the sun"
  (slot edge (type NUMBER))      ; a second, at the edge of the galaxy
  (slot rise (type NUMBER))      ; more of them this far in
  (slot over (type NUMBER))      ; the rise takes this much of the way
  (slot curve (type NUMBER))
  (slot sun (type NUMBER))       ; none closer to the sun than this
  (slot fade (type NUMBER)))     ; and few just outside of it

(deftemplate lure "How the load draws them"
  (slot least (type NUMBER))     ; not worth it up to this load
  (slot start (type NUMBER))
  (slot per (type NUMBER))       ; as much again for each such load
  (slot most (type NUMBER)))

(deftemplate gang "How many at once"
  (slot alone (type NUMBER))     ; one only, up to this depth
  (slot per (type NUMBER))       ; one more for each such load
  (slot most (type NUMBER))
  (slot safe (type NUMBER)))     ; none comes this close to home, in squares

(deftemplate strength "Hits it takes to beat one"
  (slot base (type NUMBER))
  (slot deeper (type NUMBER))
  (slot per (type NUMBER))       ; one more for each such load
  (slot most (type NUMBER)))     ; but no more than this for the load

(deftemplate speed
  (slot base (type NUMBER))
  (slot deeper (type NUMBER))
  (slot per (type NUMBER))
  (slot most (type NUMBER)))

(deftemplate patience
  (slot gap (type NUMBER))       ; loses sight of you
  (slot seconds (type NUMBER))   ; or has had enough
  (slot depth (type NUMBER))     ; or finds it too hot
  (slot escape (type NUMBER)))   ; gone with the loot

(deftemplate theft
  (slot near (type NUMBER))      ; close enough to touch
  (slot share (type NUMBER))     ; of the load
  (slot least (type NUMBER))
  (slot strength (type NUMBER))) ; the thief stands at least this many hits

(deftemplate reward "For a beaten raider, beside what it took"
  (slot base (type NUMBER))
  (slot deeper (type NUMBER))
  (slot pieces (type NUMBER)))   ; in so many pieces at most

(deffacts raiders
  (prowl (edge 0.004) (rise 0.05) (over 0.42) (curve 2.4) (sun 0.3) (fade 0.1))
  (lure (least 7) (start 0.4) (per 95) (most 3.2))
  (gang (alone 0.3) (per 140) (most 3) (safe 0.8))
  (strength (base 4) (deeper 10) (per 24) (most 14))
  (speed (base 285) (deeper 75) (per 2.4) (most 140))
  (patience (gap 1750) (seconds 28) (depth 0.74) (escape 1500))
  (theft (near 46) (share 0.35) (least 1) (strength 5))
  (reward (base 3) (deeper 8) (pieces 12)))

; ---------- does one come? ----------
(deftemplate danger "Raiders a second here, for the smallest load"
  (slot rate (type NUMBER)))
(deftemplate raider-comes
  (slot strength (type NUMBER))
  (slot speed (type NUMBER)))

(defrule danger-here
  (road)
  (place (sun ?at) (of ?of) (out 0))
  (sun (number ?of) (heat ?heat) (raiders ?times))
  (prowl (edge ?edge) (rise ?rise) (over ?over) (curve ?curve) (sun ?sun&:(>= ?at (* ?sun ?heat))) (fade ?fade))
  =>
  (assert (danger (rate (* ?times (+ ?edge
    (* ?rise
       (** (max 0 (min 1 (/ (- 1 ?at) ?over))) ?curve)
       (max 0 (min 1 (/ (- ?at (* ?sun ?heat)) ?fade))))))))))

(defrule raider-comes "Never on the first trip, never near home or in the light of the lamps, and seldom among people"
  (road (seconds ?seconds) (chance ?roll) (raiders ?here) (people ?people))
  (people (raiders ?keep) (least ?few))
  (pilot (load ?load) (trips ?trips&:(> ?trips 0)))
  (place (sun ?at) (home ?home))
  (danger (rate ?rate))
  (lure (least ?least&:(> ?load ?least)) (start ?start) (per ?per) (most ?most))
  (skill (job lamplighter) (power ?lamps))
  (gang (alone ?alone) (per ?each) (most ?all) (safe ?safe&:(>= ?home (+ ?safe ?lamps))))
  (strength (base ?s) (deeper ?sd) (per ?sp) (most ?sm))
  (speed (base ?v) (deeper ?vd) (per ?vp) (most ?vm))
  (test (< ?here (if (< (- 1 ?at) ?alone) then 1 else (min ?all (+ 1 (integer (/ ?load ?each)))))))
  (test (< ?roll (* ?seconds ?rate (max ?few (** ?keep ?people)) (min ?most (+ ?start (/ ?load ?per))))))
  =>
  (assert (raider-comes
    (strength (+ ?s (integer (+ 0.5 (* ?sd (max 0 (- 1 ?at))) (min ?sm (/ ?load ?sp))))))
    (speed (+ ?v (* ?vd (max 0 (- 1 ?at))) (min ?vm (/ ?load ?vp)))))))

; ---------- does one give up? ----------
(deftemplate raider "One that is here already"
  (slot id (type NUMBER))
  (slot gap (type NUMBER))       ; to the spirit
  (slot ground (type NUMBER))    ; to the ground of the own planet
  (slot age (type NUMBER))       ; seconds since it came
  (slot loot (type NUMBER)))     ; light it has taken
(deftemplate raider-leaves
  (slot id (type NUMBER))
  (slot why))

(defrule raider-escapes
  (raider (id ?id) (gap ?gap) (loot ?loot&:(> ?loot 0)))
  (patience (escape ?far&:(> ?gap ?far)))
  =>
  (assert (raider-leaves (id ?id) (why loot))))

(defrule raider-gives-up "With guards at home it dares to follow to the door, and there they wait for it"
  (raider (id ?id) (gap ?gap) (ground ?ground) (age ?age) (loot 0))
  (skill (job guard) (power ?reach))
  (pilot (load ?load))
  (place (sun ?at) (home ?home) (of ?of))
  (sun (number ?of) (heat ?heat))
  (gang (safe ?safe))
  (patience (gap ?far) (seconds ?long) (depth ?hot))
  (test (>= ?at (* ?heat (- 1 ?hot))))
  (test (or (> ?gap ?far) (> ?age ?long)
            (and (<= ?load 0) (>= ?ground ?reach))
            (and (< ?home ?safe) (<= ?reach 0))))
  =>
  (assert (raider-leaves (id ?id) (why tired))))

(defrule raider-too-hot
  (raider (id ?id) (loot 0))
  (place (sun ?at) (of ?of))
  (sun (number ?of) (heat ?heat))
  (patience (depth ?hot&:(< ?at (* ?heat (- 1 ?hot)))))
  =>
  (assert (raider-leaves (id ?id) (why heat))))

; ---------- one touches the spirit ----------
(deftemplate touch
  (slot strength (type NUMBER)))
(deftemplate stolen
  (slot light (type NUMBER))
  (slot sunlight (type NUMBER))
  (slot strength (type NUMBER)))

(defrule raider-steals "Once, and then it flees"
  (touch (strength ?strength))
  (pilot (load ?load&:(> ?load 0)) (sunlight ?gold))
  (theft (share ?share) (least ?least) (strength ?stands))
  =>
  (assert (stolen
    (light (max ?least (integer (+ 0.5 (* ?load ?share)))))
    (sunlight (integer (+ 0.5 (/ (* ?gold (max ?least (integer (+ 0.5 (* ?load ?share))))) ?load))))
    (strength (max ?strength ?stands)))))

; ---------- a familiar strikes one ----------
(deftemplate struck
  (slot strength (type NUMBER))  ; hits it could stand before this one
  (slot loot (type NUMBER)))
(deftemplate beaten
  (slot light (type NUMBER))
  (slot pieces (type NUMBER)))

(defrule raider-beaten
  (struck (strength ?strength&:(<= ?strength 1)) (loot ?loot))
  (place (sun ?at))
  (reward (base ?base) (deeper ?deeper) (pieces ?pieces))
  =>
  (assert (beaten
    (light (+ ?loot ?base (integer (+ 0.5 (* ?deeper (max 0 (- 1 ?at)))))))
    (pieces ?pieces))))
