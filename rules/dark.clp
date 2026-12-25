; SPDX-License-Identifier: MPL-2.0
; The way to another sun. The light you carry keeps you warm there, so a crossing
; costs a part of the load. How much do you take, and when do you turn back?

(deftemplate dark "Between the suns it is cold, and nothing slows you down"
  (slot from (type NUMBER))      ; metres past the edge of a sun
  (slot over (type NUMBER))      ; and full after so many more
  (slot speed (type NUMBER))     ; metres a second on top
  (slot burns (type NUMBER))     ; light a second that keeps you warm
  (slot share (type NUMBER))     ; and this part of the load
  (slot freezes (type NUMBER))   ; health a second, once there is no light left
  (slot strays (type NUMBER))    ; lost sunlight that drifts by, a second
  (slot most (type NUMBER)))     ; metres: nobody flies further out

(deffacts dark
  (dark (from 500) (over 3000) (speed 650) (burns 0.8) (share 0.003) (freezes 0.1) (strays 0.06) (most 32000)))

(deftemplate spent "Light a second that burns to keep you warm"
  (slot rate (type NUMBER)))
(deftemplate freezes
  (slot rate (type NUMBER)))
(deftemplate stray-falls
  (slot pieces (type NUMBER)))

(defrule light-keeps-warm
  (sunshine)
  (pilot (load ?load&:(> ?load 0)))
  (place (out ?out))
  (dark (from ?from&:(> ?out ?from)) (burns ?burns) (share ?share))
  =>
  (assert (spent (rate (+ ?burns (* ?share ?load))))))

(defrule cold-bites
  (sunshine (awake ?awake))
  (waking (calm ?calm&:(>= ?awake ?calm)))
  (pilot (load ?load&:(<= ?load 0)))
  (place (out ?out))
  (dark (from ?from&:(> ?out ?from)) (freezes ?rate))
  =>
  (assert (freezes (rate ?rate))))

(defrule stray-falls "Somebody lost it here"
  (sunshine (seconds ?seconds) (chance ?roll))
  (place (out ?out))
  (dark (from ?from&:(> ?out ?from)) (strays ?often&:(< ?roll (* ?seconds ?often))))
  =>
  (assert (stray-falls (pieces 1))))
