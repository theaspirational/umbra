; SPDX-License-Identifier: MPL-2.0
; Light is only yours once it is home.

(deftemplate worth "Light in one piece"
  (slot kind)
  (slot light (type NUMBER)))

(deftemplate unloading
  (slot near (type NUMBER))      ; this close to the ground the load comes off
  (slot health (type NUMBER)))   ; and the spirit is well again

(deffacts light
  (worth (kind light) (light 1))
  (worth (kind sunlight) (light 8))
  (unloading (near 150) (health 1)))

; ---------- a piece is caught ----------
(deftemplate caught
  (slot kind)
  (slot pieces (type NUMBER)))
(deftemplate loads
  (slot light (type NUMBER))
  (slot sunlight (type NUMBER)))

(defrule catch-light
  (caught (kind light) (pieces ?n))
  (worth (kind light) (light ?worth))
  =>
  (assert (loads (light (* ?n ?worth)) (sunlight 0))))

(defrule catch-sunlight
  (caught (kind sunlight) (pieces ?n))
  (worth (kind sunlight) (light ?worth))
  =>
  (assert (loads (light (* ?n ?worth)) (sunlight (* ?n ?worth)))))

; ---------- on the way, asked with raiders.clp ----------
(deftemplate road "Ten times a second"
  (slot seconds (type NUMBER))   ; since the last time
  (slot chance (type NUMBER))    ; a roll from 0 to 1
  (slot raiders (type NUMBER))   ; already here
  (slot people (type NUMBER)))   ; other pilots near you, see gatherers.clp
(deftemplate delivered
  (slot light (type NUMBER))
  (slot health (type NUMBER)))

(defrule bring-home
  (road)
  (pilot (load ?load&:(> ?load 0)))
  (place (surface ?ground))
  (unloading (near ?near&:(< ?ground ?near)) (health ?health))
  =>
  (assert (delivered (light ?load) (health ?health))))

; ---------- a gate is tapped, or a number is dialled ----------
(deftemplate gate
  (slot sun (type NUMBER))       ; how far from its sun the other side is
  (slot of (type NUMBER))        ; the number of that sun, see suns.clp
  (slot apart (type NUMBER)))    ; 1 if this side is at another sun
(deftemplate shut
  (slot why))

(defrule gate-shut-by-load "A leap home would take the road away, and the risk with it"
  (gate)
  (pilot (load ?load&:(> ?load 0)))
  =>
  (assert (shut (why load))))

(defrule gate-shut-by-heat
  (gate (sun ?at) (of ?of))
  (pilot (armour ?level))
  (sun (number ?of) (heat ?heat))
  (armour (level ?level) (holds ?holds&:(< ?at (* ?holds ?heat))))
  =>
  (assert (shut (why heat))))

(defrule gate-shut-by-dark "Gates reach no further than their own sun. The way to another one has to be flown"
  (gate (apart 1))
  =>
  (assert (shut (why dark))))
