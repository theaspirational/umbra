;; SPDX-License-Identifier: MPL-2.0
(ns umbra.state
  "Everything that changes while the game runs, in one place. The other files
  hold functions, so they can be loaded again in the middle of a flight and
  nothing here is lost. From the REPL: (set! cargo 300), (set! (.-x me) 0)."
  (:refer-clojure :exclude [min max])
  (:require [umbra.base :refer [$ read-local]]
            [umbra.lang :refer [min max]]))

;; ---------- the screen ----------
(defonce canvas ($ "view"))
(defonce c (.getContext canvas "2d" #js {:alpha true}))
(defonce W 0)
(defonce H 0)
(defonce dpr 1)
(defonce portrait false)
(defonce compact false)
(defonce scale 1)                 ; pixels per metre in flight on this screen
(defonce low false)               ; save power
(defonce calm false)              ; the camera needs the time that drawing takes
(defonce muted false)
(def less-motion (.-matches (js/matchMedia "(prefers-reduced-motion: reduce)")))
(def coarse (.-matches (js/matchMedia "(pointer: coarse)")))
(def forgetful "Safari, but not an app on the Home Screen: it erases a website after a week without a visit."
  (boolean (and js/window.GestureEvent (not js/navigator.standalone) (not (.-matches (js/matchMedia "(display-mode: standalone)"))))))

;; ---------- the flight ----------
(def world-offset js/OFFSET)
(defonce me #js {:x 0 :y 0 :vx 0 :vy 0 :a -0.58 :boost false :energy 1 :trail #js []})
(defonce wisp #js {:x 0 :y 0 :dx 36 :dy -24 :vx 0 :vy 0}) ; the familiar
(defonce stage 1)                 ; the square the spirit is in
(defonce age 0)                   ; seconds of flight since the start
(defonce clock 0)                 ; time of this frame, in milliseconds
(defonce stamp 0)
(defonce target nil)              ; the point to fly to
(defonce moved false)
(defonce pending-gate 0)
(defonce beyond nil)              ; what the gate does if it leads to a planet, and not to another gate
(defonce homing nil)              ; :home, a pilot, a planet or a sun to fly to, or nothing
(defonce held (js/Set.))          ; keys that are down
(defonce boost-finger nil)
(defonce shots #js [])            ; expanding circles
(defonce light 0)                 ; a flash over the whole screen
(defonce flash "")                ; the line of text at the bottom
(defonce notice 0)                ; how long it stays

;; ---------- the view ----------
(defonce cx 0)
(defonce cy 0)
(defonce cent-x 0)
(defonce cent-y 0)
(defonce view-scale 1)
(defonce map-open false)
(defonce map-mix 0)
;; Depth is a natural log, so equal finger ratios cover equal distances.
(defonce depth 0)
(defonce pan-x 0)
(defonce pan-y 0)
;; want is depth before it snaps to flight, so slow gestures still add up.
;; loose means the view was dragged off the spirit and stays where it was put.
(defonce want 0)
(defonce loose false)
(defonce rejoin false)
(defonce touches (js/Map.))
(defonce dragged false)
(defonce multi false)
(defonce pinch nil)
(defonce tapped nil)
(defonce slide nil)
(defonce hover "")
(defonce taps #js [])             ; what can be tapped in this frame
(defonce visible "")              ; the open panel

;; ---------- the load, raiders and the sun ----------
(defonce cargo 0)                 ; light on the way
(defonce rare 0)                  ; the part of it that came from the sun
(defonce flown 0)                 ; the tail as it is drawn, which grows slowly
(defonce track #js [])            ; the flown path the tail hangs on
(defonce pours #js [])            ; tails on their way into a planet, see pour.cljs
(defonce hunters #js [])
(defonce gatherers #js [])          ; computer pilots after the same light, see gatherers.cljs
(defonce bounty nil)               ; the rich place they are after
(defonce ring-now -1)
(defonce edge-at -9)
(defonce vital 1)                 ; health
(defonce warm 0)
(defonce rays #js [])
(defonce weather #js {:out 0 :wind 0 :line 0 :burden 0 :pull 0 :torn 0 :spent 0 :freezes 0 :quiet 0}) ; what the sun or the dark does here
(defonce voyage nil)              ; where a flight through the dark leads: :home, a sun, or nothing
(defonce woke-at 0)
(defonce hot-at 0)
(defonce beat 0)
(defonce harvested 0)
(defonce drops #js [])
(defonce sparks #js [])
(defonce beam nil)
(defonce casts #js [])            ; rockets, wisps and whatever else a skill sent out, see arts.cljs
(defonce next-fire 0)

;; ---------- the planet ----------
(defonce home #js {:id "" :n 0 :name "" :spent 0 :shown 0 :grown #js [] :flew 0 :used 0 :arm 0
                   :crew #js {"guard" 1 "courier" 0 "lamplighter" 0 "gardener" 0 "weaver" 0} :called 0 :sent 0 :suns 0 :from 0})
(defonce shards (max 0 (min 1e9 (let [n (js/parseInt (read-local "shards"))] (if (js/isNaN n) 0 n)))))
(defonce others (js/Map.))        ; your other planets by id, see estate.cljs
(defn novice? "Has no light come home yet, to any planet of this player?" []
  (and (zero? (or (.-trips home) 0)) (zero? (.-size others))))
(defonce port 0)                  ; the square of the planet while the spirit rests there
(defonce home-save 0)             ; when to save next
(defonce saved-at 0)
(defonce clean false)             ; a picture without buttons

;; ---------- the familiars around it ----------
(defonce shade 0)                 ; seconds of the weavers' shade left on this trip
(defonce courier-load 0)          ; what a courier would take right now, 0 if none comes
(defonce runner nil)              ; the courier on its way, in metres from the sun
(defonce bolts #js [])            ; shots of the guards
(defonce along 0)                 ; 0 while the escort is in its orbit, 1 when it is beside the spirit
(defonce came-at -9)              ; when the last familiar arrived
(defonce snug false)              ; the view came close to the planet the spirit rests at
(defonce guest nil)               ; the planet of somebody else that the spirit rests at, see neighbours.cljs

;; ---------- waves on the planet ----------
(defonce wave nil)                ; the one that is on its way or here, see defence.cljs
(defonce invaders #js [])         ; all who came with it, in metres from the middle of the planet
(defonce veil 0)                  ; hits the weavers' veil still takes
(defonce fetches #js [])          ; where couriers just reached for loose light
;; In metres from the middle of the planet too, see battle.cljs.
(defonce darts #js [])            ; shots of the spirits
(defonce embers #js [])           ; sparks and gifts that beaten ones left
(defonce fighting false)          ; the spirit is in the middle of a called wave
(defonce boons #js {:fan 0 :hush 0}) ; until when each gift works

;; ---------- others ----------
(defonce pilot-id (let [n (aget (js/crypto.getRandomValues (js/Uint32Array. 1)) 0)] (if (zero? n) 1 n)))
(defonce left-id 0)               ; the number before, if somebody else took it over
(defonce pilots (js/Map.))
(defonce online (not= (read-local "solo") "1"))
(defonce serial 0)                ; counts what this pilot has sent
(defonce unseen-till 0)              ; until then nothing is said in the open sky

;; ---------- linked devices ----------
(defonce link nil)                ; the secret and the counters
(defonce gone false)              ; a newer window of this game goes on instead
(defonce queue (js/Set.))         ; squares the other devices should hear of

(defn resting? "Another device or window flies now." []
  (or gone
      (and (some? link) (not (.-fresh link))
           (not= (or (.-holder link) "") "")
           (not= (.-holder link) (.-id link)))))
