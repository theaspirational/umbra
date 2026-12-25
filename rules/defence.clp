; SPDX-License-Identifier: MPL-2.0
; Light at home is seen from far away. When a load comes home, a wave may set out
; for the planet: a shower of rocks, or moths that drink light. The familiars
; hold them off, each team in its own way, and the spirit may help or fly on.
; Only light that the planet keeps is at stake, never its size, the armour or a
; familiar. So the question before each flight grows: which team do I leave at home?

(deftemplate lookout "When a wave sets out"
  (slot trips (type NUMBER))     ; none before so many loads came home
  (slot crew (type NUMBER))      ; none before so many familiars live there
  (slot light (type NUMBER))     ; a planet that keeps less is not worth the way
  (slot chance (type NUMBER))    ; for the smallest load that comes home. The first wave is certain
  (slot per (type NUMBER))       ; as much again for a load this big
  (slot most (type NUMBER))
  (slot peace (type NUMBER))     ; seconds of quiet after a wave
  (slot warning (type NUMBER)))  ; seconds until the first of them is in reach of the guards

(deftemplate stake "What one wave can knock loose or drink"
  (slot share (type NUMBER))     ; of the light the planet keeps
  (slot most (type NUMBER)))

(deftemplate rock "It falls on the planet and knocks light loose"
  (slot first (type NUMBER))     ; so many in the very first wave
  (slot base (type NUMBER))      ; later this many,
  (slot per (type NUMBER))       ; and one more for so many familiars
  (slot most (type NUMBER))
  (slot hits (type NUMBER))      ; hits it takes to break one,
  (slot tougher (type NUMBER))   ; and one more for so many familiars
  (slot speed (type NUMBER))     ; metres a second
  (slot gap (type NUMBER))       ; seconds between two of them
  (slot ore (type NUMBER)))      ; a broken one leaves one light, and this much more for each hit it took

(deftemplate moth "It settles on the planet, drinks and flies off with it"
  (slot each (type NUMBER))      ; so many of them come for one rock
  (slot hits (type NUMBER))
  (slot tougher (type NUMBER))
  (slot speed (type NUMBER))
  (slot gap (type NUMBER))
  (slot sway (type NUMBER))      ; metres it flutters to each side
  (slot fill (type NUMBER))      ; it drinks this many times what a rock knocks loose,
  (slot sips (type NUMBER))      ; and takes so many seconds for it
  (slot dust (type NUMBER)))     ; a beaten one leaves one light, and this much more for each hit it took

(deftemplate mix "What a wave is made of"
  (slot moths (type NUMBER))     ; none before this wave
  (slot rocks (type NUMBER))     ; a roll under this: rocks only
  (slot both (type NUMBER)))     ; a roll over this: half and half. Between: moths only

(deftemplate siege "Around the planet while a wave is on"
  (slot lamps (type NUMBER))     ; metres from the ground in which the lamps slow them
  (slot fetch (type NUMBER))     ; metres from the ground in which couriers find loose light
  (slot loose (type NUMBER))     ; seconds a piece of loose light drifts before it is gone
  (slot far (type NUMBER)))      ; a moth this far out is gone with what it drank

(deftemplate praise "For a wave of which nothing touched the ground"
  (slot light (type NUMBER)))    ; for each rock or moth that came

(deftemplate role "What a team does in a wave, and how more familiars add to it. Guards shoot as they always do"
  (slot name)
  (slot first (type NUMBER))     ; with one familiar
  (slot most (type NUMBER))      ; what a crowd comes close to
  (slot half (type NUMBER)))     ; so many more bring half of the way there

(deffacts defence
  (lookout (trips 4) (crew 3) (light 30) (chance 0.3) (per 200) (most 0.75) (peace 100) (warning 18))
  (stake (share 0.08) (most 120))
  (rock (first 3) (base 3) (per 4) (most 16) (hits 2) (tougher 1.8) (speed 85) (gap 2.2) (ore 0.1))
  (moth (each 0.7) (hits 2) (tougher 3) (speed 62) (gap 2.6) (sway 55) (fill 1.5) (sips 6) (dust 0.12))
  (mix (moths 3) (rocks 0.4) (both 0.7))
  (siege (lamps 520) (fetch 2200) (loose 14) (far 1500))
  (praise (light 0.5))
  (role (name courier) (first 0.3) (most 2.4) (half 12))        ; pieces of loose light they bring in a second
  (role (name lamplighter) (first 0.12) (most 0.6) (half 12))   ; of their speed is lost in the light of the lamps
  (role (name gardener) (first 0.12) (most 0.6) (half 12))      ; of a blow stays in the ground
  (role (name weaver) (first 1) (most 9) (half 12)))            ; hits their veil takes in one wave

; ---------- how good is each team in a wave? ----------
(deftemplate stand
  (slot job)
  (slot power (type NUMBER)))    ; 0 if nobody does it

(defrule team-stands
  (team (job ?job) (size ?size))
  (role (name ?job) (first ?first) (most ?most) (half ?half))
  =>
  (assert (stand (job ?job) (power
    (if (> ?size 0) then (+ ?first (/ (* (- ?most ?first) (- ?size 1)) (+ ?half (- ?size 1)))) else 0)))))

; ---------- does a wave set out? ----------
(deftemplate arrival "A load has come home"
  (slot light (type NUMBER))     ; the load
  (slot chance (type NUMBER))    ; a roll from 0 to 1
  (slot luck (type NUMBER))      ; another one
  (slot peace (type NUMBER)))    ; seconds since the last wave was over
(deftemplate keep "The planet as a wave finds it"
  (slot light (type NUMBER))     ; that it keeps
  (slot crew (type NUMBER))      ; familiars that live there
  (slot waves (type NUMBER)))    ; waves it met so far
(deftemplate wave-comes
  (slot rocks (type NUMBER))
  (slot moths (type NUMBER))
  (slot rock-hits (type NUMBER))
  (slot moth-hits (type NUMBER))
  (slot stake (type NUMBER))     ; light that each of them can knock loose
  (slot seconds (type NUMBER)))  ; until the first is in reach

(defrule wave-comes "Never to a newcomer or a poor planet, and never two in a row"
  (arrival (light ?load) (chance ?roll) (luck ?luck) (peace ?quiet))
  (keep (light ?light) (crew ?crew) (waves ?waves))
  (pilot (trips ?trips))
  (lookout (trips ?t&:(>= ?trips ?t)) (crew ?c&:(>= ?crew ?c)) (light ?l&:(>= ?light ?l))
           (chance ?chance) (per ?per) (most ?most) (peace ?peace&:(>= ?quiet ?peace)) (warning ?warning))
  (stake (share ?share) (most ?much))
  (rock (first ?first) (base ?base) (per ?each) (most ?all) (hits ?rh) (tougher ?rt))
  (moth (each ?for) (hits ?mh) (tougher ?mt))
  (mix (moths ?from) (rocks ?low) (both ?high))
  (test (or (= ?waves 0) (< ?roll (min ?most (* ?chance (+ 1 (/ ?load ?per)))))))
  =>
  (assert (wave-comes
    (rocks (integer (+ 0.5 (* (if (= ?waves 0) then ?first else (min ?all (+ ?base (/ ?crew ?each))))
                              (- 1 (if (or (< (+ ?waves 1) ?from) (< ?luck ?low)) then 0 else (if (< ?luck ?high) then 1 else 0.5)))))))
    (moths (integer (+ 0.5 (* (if (= ?waves 0) then ?first else (min ?all (+ ?base (/ ?crew ?each))))
                              ?for
                              (if (or (< (+ ?waves 1) ?from) (< ?luck ?low)) then 0 else (if (< ?luck ?high) then 1 else 0.5))))))
    (rock-hits (+ ?rh (integer (/ ?crew ?rt))))
    (moth-hits (+ ?mh (integer (/ ?crew ?mt))))
    (stake (max 1 (/ (min ?much (* ?share ?light))
                     (if (= ?waves 0) then ?first else (min ?all (+ ?base (/ ?crew ?each)))))))
    (seconds ?warning))))

; ---------- one reaches the ground ----------
(deftemplate lands
  (slot kind)                    ; rock or moth
  (slot stake (type NUMBER))     ; the light it can knock loose
  (slot veil (type NUMBER)))     ; hits the veil still takes
(deftemplate veil-holds
  (slot left (type NUMBER)))
(deftemplate light-falls "Knocked loose, it drifts around the planet for a while"
  (slot light (type NUMBER)))
(deftemplate moth-drinks
  (slot light (type NUMBER))     ; its fill
  (slot seconds (type NUMBER)))

(defrule veil-holds "Whatever touches the veil is gone, and so is a strand of it"
  (lands (veil ?veil&:(>= ?veil 1)))
  =>
  (assert (veil-holds (left (- ?veil 1)))))

(defrule rock-strikes "Gardeners hold a part of the light in the ground"
  (lands (kind rock) (stake ?stake) (veil ?veil&:(< ?veil 1)))
  (keep (light ?light&:(> ?light 0)))
  (stand (job gardener) (power ?held))
  =>
  (assert (light-falls (light (min ?light (max 1 (integer (+ 0.5 (* ?stake (- 1 ?held))))))))))

(defrule moth-settles "On a planet without light it finds nothing and leaves"
  (lands (kind moth) (stake ?stake) (veil ?veil&:(< ?veil 1)))
  (keep (light ?light&:(> ?light 0)))
  (stand (job gardener) (power ?held))
  (moth (fill ?fill) (sips ?seconds))
  =>
  (assert (moth-drinks (light (min ?light (max 1 (integer (+ 0.5 (* ?stake ?fill (- 1 ?held)))))))
                       (seconds ?seconds))))

; ---------- a familiar or the spirit breaks one ----------
(deftemplate broken
  (slot kind)
  (slot hits (type NUMBER))      ; that it took
  (slot loot (type NUMBER)))     ; light a moth had drunk
(deftemplate wreck
  (slot light (type NUMBER)))    ; that it leaves behind, loose

(defrule rock-breaks
  (broken (kind rock) (hits ?hits))
  (rock (ore ?ore))
  =>
  (assert (wreck (light (integer (+ 1 (* ?ore ?hits)))))))

(defrule moth-falls "What it drank comes back"
  (broken (kind moth) (hits ?hits) (loot ?loot))
  (moth (dust ?dust))
  =>
  (assert (wreck (light (+ ?loot (integer (+ 1 (* ?dust ?hits))))))))

; ---------- the wave is over ----------
(deftemplate wave-over
  (slot came (type NUMBER))      ; rocks and moths
  (slot through (type NUMBER)))  ; of them touched the ground
(deftemplate clean-watch
  (slot light (type NUMBER)))

(defrule clean-watch
  (wave-over (came ?came) (through 0))
  (praise (light ?each))
  =>
  (assert (clean-watch (light (integer (+ 0.5 (* ?each ?came)))))))
