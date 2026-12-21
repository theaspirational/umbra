<p align="center">
  <a href="https://theaspirational.github.io/umbra/"><img src="art/intro.svg" width="100%" alt="UMBRA · One HTML file under 64 KiB. A spirit and its familiar fly through a torus plotted from 9,999 gates."></a>
</p>

<p align="center">
  <strong><a href="https://theaspirational.github.io/umbra/">Play now</a></strong>　·　
  <a href="https://github.com/theaspirational/umbra/releases/latest/download/universe.html">Download HTML</a>　·　
  <a href="README.uk.md">Українською</a>
</p>

**This multiplayer game is smaller than the picture above.** [Quiet Orbit v3.4.0](https://github.com/theaspirational/umbra/releases/tag/v3.4.0) fits in **57,331 bytes**. The SVG takes 64,717 bytes. Every dot on its ring marks a gate you can fly to.

In UMBRA you fly as a spirit. Your familiar breaks asteroids, wakes sleeping stars and plays a note for each new light. Fly alone offline, then revisit a sector together to see your skies merge.

Tap to fly and stop. Double tap to cruise. Pinch or scroll out to see all 9,999 sectors. **Find me** brings you back.

To meet a friend, use **Public** on the same relay. Tap a gate, share its four digits and choose **Wait here**. Your friend enters the code at another gate. Public flights use test relays by default. Choose **Solo** to stay offline.

## What fits in 64 KiB?

**A map with no edge.** The [101 × 99 grid](client/expanse.js) wraps both ways. The [banner generator](art/intro.cjs) reads gate coordinates from the game and turns those two axes into angles on a torus. In flight, the client [generates habitats from seeds](client/belt.js) and keeps at most 32 in cache. Zoom out far enough and [one cached canvas](client/lens.js) draws the whole chart.

**40,955,904 stars.** A [seeded generator](client/spirit.js) puts the same star in the same place for every pilot. Saving whether it shines takes one bit. A sector holds 4,096 bits in 512 bytes. Stars stay lit, so a [bitwise OR](client/memory.js) merges two skies in any order, even if a packet arrives twice.

**12 bytes to find you.** [Public flight](client/commons.js) uses separate MQTT topics for the map and each sector. A global announcement carries your sector in a 12-byte payload. Only pilots in that sector need the 26-byte motion updates.

<details>
<summary><strong>What survives when the relay disappears?</strong></summary>

Pilots keep their own skies in browser storage. Switch to **Solo**, wake a star and try **Journey → ✦ stars → Export sky**. Import the same file twice on another device. The second import adds zero stars.

An optional [Keeper](AWAKENING.md#run-a-keeper) remembers sectors after the last pilot leaves. The [mirror tool](node/sky.py) uses a Merkle tree to skip identical branches when syncing two copies. A single changed sector costs at most five 512-byte blocks plus the root pointer. At least one copy has to survive.

</details>

## Try the size challenge

The [build](build.py) packs JavaScript with DEFLATE. The [browser](client/shell.html.in) unpacks it with `DecompressionStream`, draws with Canvas and [synthesizes sound](client/main.js) with Web Audio. The 65,536-byte limit covers the complete HTML file on disk.

With Python 3.10+ and Node.js 22+ you can reproduce both files without installing packages.

```sh
python3 build.py
python3 check.py
node art/intro.cjs
wc -c universe.html art/intro.svg
```

**8,205 bytes left in v3.4.0.** What would you add? [Add a landmark](locations/harbor.json) or make a feature smaller. Include the byte difference in your PR.

[Fork UMBRA](https://github.com/theaspirational/umbra/fork) · [Contribute](CONTRIBUTING.md) · [Flight guide](AWAKENING.md) · [Run a node](NODE.md) · [Host a mirror](HOSTING.md) · [MPL-2.0](LICENSE)
