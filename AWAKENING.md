# UMBRA 3.3 · Open Skies

Open this branch’s standalone `universe.html`. Public and solo flights start in **Cinder Belt** at tile **0, 0**. Private rooms keep the five-beacon route for older clients.

## Fly the grid

- Tap once to keep flying in that direction. Double tap to stop at the first tap’s world position. Tap your spirit or press **X** to brake immediately.
- Read global metres beside the minimap and tile coordinates at the top. Each square spans 4,200 metres. Moving right increases X and moving down increases Y. The edges of the 101 × 99 grid wrap around.
- Open **Atlas** with **G**. Drag the grid, use arrows or tap **All** to zoom out. Choose a square and press **Fly** to follow the shortest course to its centre. **Locate me** returns the chart to your tile.
- Tap **Gate** or press **E** to approach a gate. Within 94 metres, choose a destination in **Atlas** and press **Teleport**. An active **Scan** temporarily replaces the gate button with **Relic**.
- Find a friend under **Pilots**. **Locate** selects a distant tile. **Fly to** approaches someone who is already in your tile.

## Start at the belt

The familiar fires at nearby asteroids. Each segment is one hit. Fly within 163 metres of the mint shards to draw them in before they fade. The mint counter saves locally when browser storage is available. Shards have no exchange value. They are separate from relics, XP and portable star memory.

Asteroids regenerate after about 48 seconds of play. Nearby clients share recent damage on a best-effort basis. Only local participation can produce shards. These encounters are temporary and can diverge after a disconnect or when a square falls out of the local cache.

From the starting tile, fly east into Glass Reef, south into Rose Veil, north into Seed Vault or west into Violet Drift. In these first four habitats the familiar gives light to nearby life and restores boost. Throughout the grid it also wakes dormant stars. Each new light adds a note when sound is on.

## Carry a sky

1. Open **Atlas**. The star beside Atlas counts lights here. The expandable **✦ stars** row counts the whole local sky.
2. Choose **Export sky**. The portable `.memory` file contains only star maps. Keep a copy outside the browser, particularly before moving to a different host, browser or local file.
3. On another device open **Atlas → ✦ stars → Import sky**. Import takes the union with the current sky. Importing twice has the same effect as importing once. Only use files you trust. Lights are permanent in this version.

Solo flights record stars locally. Public flights exchange the active sector, including earlier solo lights, with others on the same world and broker. Revisit a sector to share it. Private room packets and the original five-beacon gate, relics and XP are independent. Older clients can fly with you but do not see M1 stars.

Browser storage is per origin and can be cleared. The client uses IndexedDB with a localStorage fallback. If storage fails, export before closing. A downloaded HTML contains the engine and the seed. Carry the memory file separately.

## Run a Keeper

The standard relay remains ephemeral. A Keeper is an optional relay with SQLite storage. For a local experiment with Python 3.11+ and the relay dependencies, run from the repository root.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install websockets==16.0
mkdir -p "$HOME/umbra-archive"
KEEPER_DB="$HOME/umbra-archive/sky.db" \
KEEPER_SNAPSHOT="$HOME/umbra-archive/umbra.memory" \
.venv/bin/python node/relay.py
```

In **Pilots → Custom node** enter `ws://127.0.0.1:8765/mqtt` on that computer. For a phone or public host, use a [WSS endpoint](NODE.md). For Docker, set `UMBRA_DATA` to an absolute directory writable by UID 65534 and run `docker compose -f node/compose.yaml -f node/keeper.yaml up -d --build`. The default world is `umbra`. Set `KEEPER_WORLD` for a fork.

SQLite commits each new union. If configured, the relay replaces a snapshot every five minutes when there are changes. Keep independent copies. For a manual export or an offline import use these commands. Use a separate snapshot path from any running exporter.

```sh
python3 node/keeper.py "$HOME/umbra-archive/sky.db" export copy.memory
python3 node/keeper.py "$HOME/umbra-archive/sky.db" import copy.memory
```

A Keeper sends stored bits on subscription. A new visitor can recover a sector even after all former visitors have left. A Keeper only knows sectors it has received. Federation is active while the corresponding subscriptions exist. Independent islands can exchange snapshots. No public Keeper is required or bundled.

## Memory protocol M1

Each world has 9,999 sectors. A sector has 64 × 64 cells with stable row-major indices. The frozen seed formula in client/spirit.js gives each cell one star. Bit i uses byte floor(i / 8), mask 1 shifted left by i mod 8. Set bits only accumulate. Changes merge by bitwise OR. Keep this layout stable for M1.

An independent MQTT 3.1.1 connection subscribes to `umbra/m1/{world}/{sector}` over the same broker as open flight. Each QoS 0 publication is 524 bytes with no retain. The 12-byte header uses marker 5, one request byte (0 or 1), a nonzero 32-bit sender ID, a nonzero 32-bit sequence and a 16-bit sector. Integers are big endian. The next 512 bytes hold the sector. Full bitmaps on join, after changes and periodically repair missed updates. Tabs can also use BroadcastChannel. Each pilot uses up to one additional connection. An older relay may reject M1 while the flight continues.

The snapshot starts with UTF-8 `umbra/m1/{world}/` and LF. Each record holds a 16-bit sector followed by 512 bytes. Records are strictly increasing. A final big-endian 32-bit FNV-1a checksum covers all preceding bytes. Both readers check the whole format before merging.

This is shared scenery for cooperative groups. Public inputs are unverified. Any participant could light an entire sector. The checksum only detects accidental corruption. There is no claim of first discovery, proof of play, reward or currency attached to an M1 bit. Without a surviving copy the sky cannot be recovered.

Run `python3 check.py` and `.venv/bin/python node/test.py` with Node 22.4+ for compatibility, union, live federation, snapshot interchange and cold restart tests.

## Mirror a sky without SQLite

A player can publish a browser export as an immutable block tree in an empty directory. A Keeper can publish its periodic export the same way. The resulting directory works on a USB drive, a mounted filesystem or a static HTTP server. The tool uses only the Python standard library. Keep private data outside the public directory.

```sh
python3 node/sky.py publish umbra.memory mirror
python3 node/sky.py pull combined.memory mirror
python3 node/sky.py pull combined.memory https://example.org/sky
```

Replace the example with a trusted mirror. Pull creates the destination if missing. If it exists, pull checks the world and checksum, walks only differing subtrees, then atomically replaces the file with the union. Import that file in Atlas. To exchange changes in both directions, publish the combined file and pull from it on the other side. Do not run simultaneous writers against the same destination.

HEAD is the M1 world header followed by a lowercase hex root and LF. Four hex digits of the zero-based sector index select a path down a radix-16 Merkle tree. Each internal block holds 16 child addresses. A leaf holds 512 sector bytes. Zero addresses mark empty branches. Each filename is the SHA-256 digest of a one-byte height (0 at leaves through 4 at the root) followed by the block payload. Publish writes blocks first and replaces HEAD last. Old blocks remain and may grow over time. Keep a copy of HEAD to revisit a particular root. Run a fresh publish in a new directory to keep only the current tree.

An identical mirror requires just HEAD. Changing one sector takes up to five 512-byte blocks plus HEAD. For a first download or a large divergence, a single .memory file is more economical than thousands of HTTP requests. A digest checks block integrity relative to the selected root. The mirror operator still chooses which root to serve. Use a trusted source. Neither the relay nor the browser automatically crawls mirrors.
