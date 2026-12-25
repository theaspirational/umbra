; SPDX-License-Identifier: MPL-2.0
; Familiars live around the planet and circle it, each job in an orbit of its own.
; Each step the planet ripens brings one more, see planet.clp. They cost nothing,
; and at home they change jobs for free. So the question before each flight is:
; which team do I leave at work?

(deftemplate job "What a team is good for, and how more familiars add to it"
  (slot name)
  (slot first (type NUMBER))     ; with one familiar
  (slot most (type NUMBER))      ; what a crowd comes close to
  (slot half (type NUMBER)))     ; so many more bring half of the way there

(deftemplate watch "Guards"
  (slot pause (type NUMBER))     ; seconds between two shots of one guard
  (slot escort (type NUMBER)))   ; one of so many flies along with the spirit

(deftemplate errand "Couriers"
  (slot least (type NUMBER))     ; a smaller load is not worth the way
  (slot sun (type NUMBER))       ; they come no closer to the sun than this
  (slot speed (type NUMBER)))    ; metres a second

(deftemplate garden "Gardeners, in the home square"
  (slot sooner (type NUMBER)))   ; how much their skill shortens the wait for new rocks

(deftemplate cloth "Weavers"
  (slot deeper (type NUMBER)))   ; shade wears out this much faster one step of heat past the line

(deffacts familiars
  (job (name guard) (first 650) (most 1900) (half 14))           ; metres around the planet
  (job (name courier) (first 20) (most 260) (half 16))           ; light in one trip
  (job (name lamplighter) (first 0.6) (most 4) (half 14))        ; squares around home without new raiders
  (job (name gardener) (first 0.04) (most 0.25) (half 12))       ; more of the home square in bloom
  (job (name weaver) (first 6) (most 60) (half 14))              ; seconds of shade for one trip
  (watch (pause 1.2) (escort 5))
  (errand (least 10) (sun 0.3) (speed 2600))
  (garden (sooner 1))
  (cloth (deeper 0.25)))

; ---------- how good is each team? ----------
(deftemplate team "Asked when somebody changes jobs"
  (slot job)
  (slot size (type NUMBER)))     ; familiars with this job
(deftemplate skill "Goes into the questions about the road, the sun and the squares"
  (slot job)
  (slot power (type NUMBER)))    ; 0 if nobody does it

(defrule team-has-skill
  (team (job ?job) (size ?size))
  (job (name ?job) (first ?first) (most ?most) (half ?half))
  =>
  (assert (skill (job ?job) (power
    (if (> ?size 0) then (+ ?first (/ (* (- ?most ?first) (- ?size 1)) (+ ?half (- ?size 1)))) else 0)))))

(deftemplate escorts
  (slot size (type NUMBER)))

(defrule guards-fly-along
  (team (job guard) (size ?size))
  (watch (escort ?each))
  =>
  (assert (escorts (size (integer (/ ?size ?each))))))

; ---------- does a courier come? ----------
(deftemplate errands "Asked along the road"
  (slot out (type NUMBER)))      ; 1 if they went already on this trip
(deftemplate courier-takes
  (slot light (type NUMBER))
  (slot sunlight (type NUMBER)))

(defrule courier-takes "Once a trip, a part of the load, and never out of the heat or across the dark"
  (errands (out 0))
  (pilot (load ?load) (sunlight ?gold))
  (place (sun ?at) (of 0) (out 0))
  (skill (job courier) (power ?power&:(> ?power 0)))
  (errand (least ?least&:(>= ?load ?least)) (sun ?sun&:(>= ?at ?sun)))
  =>
  (assert (courier-takes
    (light (min ?load (integer ?power)))
    (sunlight (integer (+ 0.5 (/ (* ?gold (min ?load (integer ?power))) ?load)))))))
