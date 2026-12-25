;; SPDX-License-Identifier: MPL-2.0
(ns umbra.wing
  "Two locks on one secret: X-Wing, draft-connolly-cfrg-xwing-kem. One lock is
  ML-KEM-768, which a quantum computer is not known to open, written by us in
  kem.cljs. The other is X25519, which the browser brings along and which people
  have tested for many years. Whoever wants the secret has to open both, so a
  mistake in our own code alone gives nothing away.

  A key to show has 1,216 bytes, an answer 1,120. tests/wing.cjs holds this
  against the vectors of the draft and against another implementation."
  (:require [umbra.base :refer [joined random-bytes]]
            [umbra.kem :refer [kem-pair enclose disclose]]
            [umbra.lattice :refer [sha3 shake]]))

(def ^:private label #js [92 46 47 47 94 92])
(def ^:private base (let [b (js/Uint8Array. 32)] (aset b 0 9) b))
;; Browsers take a raw X25519 secret only in this wrapping (PKCS #8).
(def ^:private wrapping #js [48 46 2 1 0 48 5 6 3 43 101 110 4 34 4 32])

(defn- ^:async x25519 "Throws if theirs is one of the few keys that always give zero." [secret theirs]
  (let [mine (await (.importKey js/crypto.subtle "pkcs8" (joined wrapping secret) "X25519" false #js ["deriveBits"]))
        pub (await (.importKey js/crypto.subtle "raw" theirs "X25519" false #js []))]
    (js/Uint8Array. (await (.deriveBits js/crypto.subtle #js {:name "X25519" :public pub} mine 256)))))
(defn- combined [post-quantum classic box pk] (sha3 post-quantum classic box pk label))

(defn ^:async wing-pair "What to show, pk, and what to keep, from 32 random bytes."
  ([] (wing-pair (random-bytes 32)))
  ([seed]
   (let [all (shake 96 seed) k (kem-pair (.slice all 0 64)) x (.slice all 64) px (await (x25519 x base))]
     #js {:pk (joined (.-ek k) px) :k k :x x :px px})))

(defn ^:async wing-enclose "The answer to a shown key and the secret in it. Nil if that is no key."
  ([pk] (wing-enclose pk (random-bytes 64)))
  ([pk seed]
   (when (= (.-length pk) 1216)
     (when-let [e (enclose (.slice pk 0 1184) (.slice seed 0 32))]
       (let [x (.slice seed 32) px (.slice pk 1184) cx (await (x25519 x base)) sx (await (x25519 x px))]
         #js {:box (joined (.-box e) cx) :secret (combined (.-secret e) sx cx px)})))))

(defn ^:async wing-disclose "The secret in an answer. A damaged answer gives another secret." [pair box]
  (when (= (.-length box) 1120)
    (let [cx (.slice box 1088) sx (await (x25519 (.-x pair) cx))]
      (combined (disclose (.-k pair) (.slice box 0 1088)) sx cx (.-px pair)))))

(defn ^:async wing? "Does this browser know X25519?" [] (boolean (try (await (x25519 (random-bytes 32) base)) (catch :default _ nil))))
