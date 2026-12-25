<p align="center">
  <a href="https://theaspirational.github.io/umbra/"><img src="art/intro.svg" width="100%" alt="UMBRA · Gather light, carry it home. A tilted solar system plotted from the 13,041 asteroids and creatures in the game."></a>
</p>

<p align="center">
  <strong><a href="https://theaspirational.github.io/umbra/">Play now</a></strong>　·　
  <a href="https://github.com/theaspirational/umbra/releases/latest/download/universe.html">Download HTML</a>　·　
  <a href="#roadmap">Roadmap</a>　·　
  <a href="README.uk.md">Українською</a>
</p>

**A whole solar system in one HTML file of 373,465 bytes.** The picture above takes 71,821. Every dot in it is an asteroid or a creature you can find in the game.

You are a spirit with a planet of your own on the quiet rim. Fly out, gather light and carry it home. The closer you go to the sun, the more light there is, and the harder it is to bring back.

![Four scenes from the game: a home planet with a mill and a cottage, a raider stealing light, a flight beside the sun, the map with its rings and heat line](flight.webp)

1. **Fly.** Tap to go to a point. Drag to look around. Pinch, scroll, or double tap and slide one finger to zoom from your spirit out to other suns.
2. **Gather.** Your familiar breaks asteroids and tends creatures. The light follows you as a tail.
3. **Bring it home.** Only delivered light is yours. On the way, raiders may take a third of the load.
4. **Go closer.** Light at home buys armour. Armour lets you stand the heat longer.
5. **Meet.** A friend says where they are. Zoom out, find their name, tap it, and your spirit flies there. Say something, and it appears in a bubble above you.

> **You are not alone out there.** Open the game and you see everyone else who has it open: on the map, and next to you when you meet. No account, no code, no address. It also plays offline. [What is shared and what is not](#what-do-pilots-share).

**Phone and laptop, one planet.** Under **?** choose **Your devices**, scan the code, and go on where you stopped. [How devices stay together](#how-do-two-devices-play-one-planet)

## Decisions and the reasons behind them

### Why must light be carried?

Earlier drafts counted light the moment you touched it. Flying back had no purpose, so distance had no meaning. Now [everything you gather](src/umbra/road.cljs) stays at risk until you reach your planet. That one rule turns an empty stretch of space into a decision: go home, or go a little further?

- **The load is visible.** It trails behind the spirit, so you see at a glance how much you can lose.
- **Gates stay shut while you carry light.** A teleport home would remove the road, and the risk with it.
- **A raider takes 35% of the load, once, and flees.** You can boost away, or chase it and take the light back. Light at home is out of reach.
- **Raiders are computer pilots and are labelled NPC.** A new game has few players, and it still has to be interesting on the first day.

### Why rings around a sun?

Risk needs a place on the map that everyone can see. The [system](src/umbra/space.cljs) is a disc with a radius of 36 km and three rings. The rim is empty, slow and calm. The centre is crowded, rich and far from home.

| | Quiet Rim | Middle Ring | Sun Ring |
| --- | ---: | ---: | ---: |
| Squares | 132 | 80 | 21 |
| Asteroids and creatures per square | 33 | 81 | 102 |
| Raiders | few | common | only where it is still cool |

An asteroid takes about 4 minutes to return on the rim and about 1 minute next to the sun. The previous map needed 14 minutes of flight from edge to centre. This one takes under 2.5, so a whole trip fits into a few minutes.

A [test pilot](tests/rings.cjs) checks the rules on every change. A separate bot with human-like delays flew whole trips to set the numbers. These are simulations, not data from players.

| Bot trips | Light brought home | Minutes | Robbed on the way |
| --- | ---: | ---: | ---: |
| Rim, no armour | 42 | 2.2 | 5% |
| Middle Ring, no armour | 79 | 1.9 | 33% |
| Beside the sun, full armour | 367 | 3.1 | 29% |

### Why heat and armour?

The sun throws off the rarest light in the game. One particle is worth eight ordinary ones, and there are more of them the closer you get. [Heat](src/umbra/road.cljs) is the price. Without armour you last about 3 seconds beside the sun. With all four levels you last about a minute.

- **Armour is the only thing you buy.** Levels cost 80, 260, 700 and 1,600 light. One purchase with one effect is easy to understand without a shop.
- **Heat never forces a trip home.** Health returns in about 18 seconds in any cool place. Only the load makes you turn back.
- **Burning out costs the load and nothing else.** You wake up at home. The planet, the armour and the savings stay.

### Why a planet instead of a counter?

A number in a corner is easy to forget. A [planet](src/umbra/home.cljs) is a home, a wallet and something to show a friend. Its glow is your balance. Its size is everything you have ever brought back. Fifteen things can grow on it, from a mill to a world tree, and growing them is free. You never have to choose between a beautiful planet and a stronger spirit.

### Why are the rules not code?

Every price, chance and decision of the game stands in [seven short files](rules): what a raider takes, how heat grows, when the planet is ripe. They are written for [CLIPS](https://www.clipsrules.net/), a rule engine that began at NASA, and the game carries the engine inside.

```clips
(defrule heat-burns
  (sunshine (awake ?awake))
  (pilot (armour ?level))
  (place (sun ?at))
  (waking (calm ?calm&:(>= ?awake ?calm)))
  (armour (level ?level) (holds ?holds&:(< ?at ?holds)))
  (heat (start ?start) (rise ?rise) (step ?step) (curve ?curve))
  =>
  (assert (burns (rate (+ ?start (* ?rise (** (/ (- ?holds ?at) ?step) ?curve)))))))
```

- **You can change them while you play.** Start [`python3 dev.py`](DEV.md), edit a number, save, and the open game follows from the same place with the same raiders behind you.
- **A fork can be another game.** Put a file of your own rules into `rules/`. No programming is needed to make raiders polite or armour free.
- **The same facts give the same answer on every device.** Chance, time and place come from outside, numbers have four decimals at most, and the order in which rules fire does not matter. One day two phones can check each other's result that way. They do not do it yet.
- **The engine can be replaced.** It sits behind [one small interface](src/umbra/rules.cljs). A [second engine](src/umbra/small.cljs) without WebAssembly reads the same files. It takes over where a browser has that switched off, and the tests compare the two.

Motion, drawing, sound and networking are [ClojureScript](src/umbra), because they run on every frame. So is the shape of the map. You can change them in flight too: save a file, or send one function from your editor, and the open game goes on with it. In a [workshop](DEV.md#change-it-for-your-friends-too) friends fly along and get every change of yours, in a page of its own and never in this file. The game asks the rules ten times a second, and at once when something happens.

**Did the move change the game?** The [tests](tests/rules.cjs) fly v4.1.0 and this version side by side with the same dice, and they never drift apart. In play there are three small differences: heat and raiders react up to a tenth of a second later, numbers are cut to four decimals, and one asteroid of 13,042 is gone because of that.

### What did we try and drop?

- **Unique resources and trade.** Two prototypes gave planets or regions their own materials, with neighbours who bartered and lent. Trade became the centre of the game and pushed flying aside. There is now one resource and nobody to bargain with.
- **Planets close together.** Neighbours were easy to reach, and the sense of scale was gone. Distance is what this game is about.
- **Light that counts at once.** See above. It made the way home pointless.
- **9,999 worlds as a headline.** The old map had that many squares. The number was synthetic, and nobody could feel it. The map now shows where you have been and how brightly your home shines.

## How it fits

The limit is **655,360 bytes for the complete HTML file on disk**. Everything the game needs has to be inside. Until v4.1 it was 65,536, and every feature still names its price in bytes. Linking devices and carrying a planet in a file cost 12.6 KB together. The limit moved to make room for CLIPS, which takes more than half of the file. Planet keys and everything that checks them cost 14.5 KB.

| Step | Bytes |
| --- | ---: |
| The compiled game with the rules | 393,327 |
| The same after DEFLATE, as Base64 text | 155,116 |
| CLIPS as WebAssembly | 415,851 |
| The same after DEFLATE, as Base64 text | 201,932 |
| With the page, styles and help | **373,465** |
| Left | **281,895** |

**Why ClojureScript costs bytes, and why we pay.** Until 4.3 the game was JavaScript. Finding out how a flight should feel takes hundreds of small changes, and each one meant a reload. In ClojureScript a function is replaced while the raider is still behind you. The price is 70 KB for the language, a few hundredths of a second at the start, and a compiler. A frame takes as long as before. To be sure the game was the same, we played both editions in a real browser with one clock and the same dice, through 44 steps of taps, gestures and keys, and compared the page and every pixel.

**No pictures, no audio files.** [Asteroids](src/umbra/canvas.cljs) are drawn once as a random mesh of triangles and reused. [Creatures](src/umbra/paint/life.cljs) come from five body plans with different proportions. [Sounds](src/umbra/sound.cljs) are a few oscillators, so each star you wake adds a note.

**The map is a formula.** Each square is [generated from its number](src/umbra/belt.cljs). The same number always gives the same rocks, colours, gate and name. Squares you have seen stay in memory, 233 short lists at most. The [cover](art/intro.cjs) calls the same function for all 233 squares, which is why its dots are real.

**Zoom is a logarithm.** [Depth](src/umbra/lens.cljs) changes by equal steps for equal finger ratios, and the point under your fingers stays where it is. From far away a square is one prepared sprite and the sky is one cached image. The previous version drew up to about 26,000 shapes per frame at that distance. Bodies, trails and the tail fade by their size on screen, never at a switch, and a wide screen lets go of the shapes sooner.

**A star takes one bit.** A square has 4,096 stars in 512 bytes. Stars never go out, so a [bitwise OR](src/umbra/sky.cljs) merges two skies in any order. Linked devices use this to add up what each of them woke, and a star that arrives twice changes nothing.

**The build is reproducible.** [build.py](build.py) puts the file together with nothing but Python. Two of its parts come out of a compiler, so both are kept in the repository: the game itself, [umbra.js](client/umbra.js), and the engine, [clips.wasm](engine/clips.wasm). You need not take our word for either. [CI](.github/workflows/check.yml) compiles the [source](src/umbra) again and compares every byte. A [second job](.github/workflows/engine.yml) downloads the original CLIPS 6.4.2 source, checks its hash, compiles it and compares every byte too. The module imports nothing: it cannot read a file, open a connection or look at the clock.

<a id="why-is-this-version-offline"></a>
### What do pilots share?

Only what you can see. A packet has 28 bytes: a random number for this launch, where the spirit is, how fast it moves, where it looks, its armour, and how long and how golden its tail is. The [familiar](src/umbra/familiar.cljs) flies along by itself on each screen.

| Shared | Never shown to others |
| --- | --- |
| Position and motion | Amount of light, at home and on the way |
| Look: armour, familiar, tail | Health |
| A callsign that changes at every launch | What grows on your planet |
| A line of chat, when you write one | Stars, relics, level |
| Your planet and its name, [once you show it](#how-does-a-friend-know-that-it-is-you) | Your planet and its name, until then |

**Raiders, asteroids and cargo stay your own.** Nobody can take your light, and you cannot take theirs. If two phones disagree about who holds the light, it is either copied or lost, and a modified client could simply claim it. That needs rules for agreement which do not exist yet. A position needs none: a false one harms nobody.

**Two servers at once.** v3.4.0 tried a second public server only when the first was slow, so two friends could end up on different ones and never meet. Now [every pilot holds both](src/umbra/radio.cljs), EMQX and HiveMQ, and drops the copies. Either one is enough. A lost connection comes back without a reload.

**Few packets.** Each side continues the last known motion. A [pilot speaks up](src/umbra/friends.cljs) only when that guess is off by 9 metres near others, or by 90 when alone. At rest that is one packet in four seconds.

**Strangers write packets too.** Whatever does not fit the format is dropped: impossible places, speeds and looks, old numbers, oversized text. Chat is drawn on the canvas as plain text, up to 80 characters, only from pilots within 1.5 km, and it is throttled. You can mute a pilot or switch bubbles off.

**Know the limits.** These are free test servers that we do not run. Positions and chat are not encrypted, so write nothing private. The server sees your network address, as any website does. A packet can be forged, and a determined stranger can crowd the sky with false pilots. Everyone receives everything, which suits groups of friends and some dozens of others. A device follows 160 pilots at most.

**Fly with others** under **?** switches all of it off. Then the game sends nothing, unless you linked devices of your own. [check.py](check.py) fails the build if the code addresses any other server.

The [relay](node/relay.py) in this repository understands these packets, so a server of our own can replace the public ones. The most useful tool for later is the [mirror](node/sky.py). It stores a shared sky as a Merkle tree, so two copies compare one hash and skip every branch that matches. Planets kept on many nodes will need the same trick.

Your v3.4.0 stars, relics and shards are not erased. The game keeps its own storage under a different name and does not read or change the old one. Pilots of v3.4.0 live on another map and do not appear here.

### How do two devices play one planet?

You scan a code once. After that, the device you opened last flies and the other one rests, with a **Fly here** button. There is no account and no server that keeps your planet.

- **A shared secret.** Linked devices hold the same 130 random bits. An address and a key [follow from it](src/umbra/chain.cljs), and neither gives away the other. Messages are sealed with AES-256-GCM on the device. Servers and strangers see random bytes of two fixed sizes.
- **The picture is not the secret.** The QR code holds a code that works once, for ten minutes, and only brings the secret across. It stands after the # of the address, which browsers do not send, and the game removes it from the address at once.
- **One flight counts.** Each device counts its own progress, so a copy knows whether it already holds everything another one did. If both flew without a connection, the later flight goes on and the earlier planet waits on a shelf, where you can bring it back. Light never adds up. Stars and relics do.
- **Nothing is replaced without a word.** When two different planets meet, you choose. The other one goes to the shelf.
- **A lost device.** Give the planet [new keys](#what-if-a-phone-is-lost) and link the devices you still have again. They get a new secret. The lost one keeps the copy it had, and friends stop believing it.

**Know the limits.** Both devices must be open at the same moment to catch up, because the public servers keep nothing. They can see that two connections use the same address. Someone next to you may guess that you changed devices, because one pilot leaves where another appears. An installed app on an iPhone has its own storage, so open the link there with **I have a code**.

**Or carry it in a file.** **Copy in a file** saves the whole planet: light, armour, what has grown, stars, relics, keys, the planets you know and the place you stopped. It is a text file because Android phones refuse to share endings they do not know. The file is a copy, and the two planets do not follow each other. **Whoever holds the file holds the planet**, its name and its keys included. It says when you saved it and nothing else about you. Sky files exported by earlier 4.x versions still open there.

### How does a friend know that it is you?

Your callsign changes at every launch, and anyone may call a planet Solanum. So every planet has [keys of its own](src/umbra/keys.cljs), from the first second and without a question. Old saves get them too.

Get close to a pilot, open the chat and choose **Show my planet**. Their game checks the keys, writes **⌂ Solanum** under your spirit and remembers it. At your next launch it finds you again under the new callsign. **Journey** lists the planets you know, and **Copy my card** gives you a link for friends who are not here.

- **Strangers cannot follow you.** Until you show the planet, the game sends nothing about it. After that it says [sixteen bytes](src/umbra/passport.cljs) every ten seconds. Only someone who knows your planet can compute them, and they differ at every launch.
- **A name has to be proved.** A friend's game sends random bytes, and yours signs them together with your present callsign. A recording of an old answer is worth nothing, and neither is one made for another pilot. The proof is asked for again every minute.
- **A stolen callsign does not help.** If somebody sends packets under your number, your game takes a new one at once, and the planet's name moves with it.
- **Two planets of one person have nothing in common.** There is no key above the planets, so nobody can link them unless the owner shows that they belong together. Another planet also flies under another callsign.
- **Made for the time after today's cryptography.** The signature is [ML-DSA-65](src/umbra/lattice.cljs), a standard of NIST that quantum computers are not known to break. A simulated slow phone signs in a few hundredths of a second. We wrote it ourselves, in 300 lines, because everything has to fit into the file. The [tests](tests/keys.cjs) hold it against the vectors of NIST and against another implementation, byte for byte. No outside expert has reviewed it.

#### What if a phone is lost?

A planet has two keys. The **day key** speaks for it. The **spare key** can do one thing only: put a new day key in the place of the old one. The planet's address never changes.

**Give new keys**, under **Your devices**, makes the old day key worthless to everyone who knows your planet and hears of the change. But the spare key is on every linked device and in every copy, so whoever finds your phone could do the same. **Take the spare key out** moves it into a file of its own and off the devices. Keep that file somewhere else, and only you can give new keys.

**Know the limits.** Showing a planet cannot be taken back. A card shown in flight crosses the open servers, so whoever listens there at that moment may keep it. A link you send to a friend does not. The servers can tell that the same planet is back, because its door has a fixed address. Someone who has not met you since you changed the keys still believes the old ones, until a node keeps the latest list. The proof says who flies, not what they say: positions and chat lines are not signed.

## Roadmap

A tick means that it works in v4.5 or that the tool is in this repository. Open items say how far they got.

**The flight**

- [x] A planet of your own from the first second, saved on the device
- [x] The next visit goes on from the exact place you left
- [x] Three rings, richer and riskier toward the sun
- [x] Light carried as a tail, delivered at home, partly stolen on the way
- [x] Raiders that you can outrun, fight or rob back
- [x] Sun particles, heat, health and four levels of armour
- [x] Fifteen things that grow on the planet, relics as its moons, a picture to share
- [x] Smooth zoom from the spirit to other suns
- [ ] Other suns that you can fly to. *Now they are only drawn on the far map*
- [ ] Familiars that orbit the planet, each with a profession, in place of building things. *Idea*
- [ ] Rival gatherers who compete for the same light. *Idea*
- [ ] Skills or equipment with a real choice between them. *Idea*

**The file**

- [x] One HTML file under 640 KiB, 281,895 bytes free
- [x] A build that needs only Python, checked byte for byte
- [x] Installable web app that plays offline, with updates on the next launch
- [x] The whole planet in one file, for another device or as a backup
- [x] Phone and laptop play the same planet after one scan
- [x] The rules of the game in readable files, changed while you play
- [x] Flight, drawing and everything else changed while you play, from an editor
- [x] A [workshop](DEV.md#change-it-for-your-friends-too) where one host changes the game and friends feel it mid-flight, with the same raiders for all
- [ ] Measure real iPhones, Android phones and Macs: frame time, battery, sound. *Next. So far only headless Chromium*
- [ ] Watch new players in their first minute. *Next*

**Flying together**

- [x] See everyone who is in the game, on the map and up close, without a code
- [x] Fly to a pilot with one tap, around the heat
- [x] Speech bubbles for pilots nearby, with mute
- [ ] Private messages and rooms. *Not started. Public servers would need encryption*
- [ ] Agreement on cargo, theft and health between players who do not trust each other. *Open question, and the key to shared play*
- [ ] See a friend's planet, also while the friend is away. *Designed: the planet has an address and a sealed door now, a node has to keep the copy*
- [ ] Room for many homes. *Now 14 squares can hold one*
- [ ] Raiders give way to people as more of them play. *Idea*

**A network without an owner**

- [x] A [relay](node/relay.py) that anyone can run, and links between relays
- [x] A [Keeper](node/keeper.py) that remembers the shared sky, and [mirrors](node/sky.py) on a Merkle tree
- [ ] Our first public relay and Keeper. *The code is ready, nothing is deployed*
- [ ] A node that keeps the last sealed copy of a planet, so that linked devices need not be open together. *The messages are ready for it, the node is not*
- [ ] Nodes that find each other without a fixed list. *Idea*
- [ ] Turn our node off, and let two new pilots still meet. *The test for all of the above*

**Between planets**

- [x] Planet keys that survive quantum computers, with new ones for a lost device
- [x] Friends recognise your planet under any callsign, strangers do not
- [ ] Several planets for one person, with easy travel between them. *The keys are ready for it: each planet has its own*
- [ ] Mutual credit: signed promises between two planets, valid without the internet. *Drafted, not in the game. The keys to sign them are*
- [ ] Reputation. *Idea. Open question: does it belong to a planet or to a player?*
- [ ] A chain of our own. *Idea for later. With few nodes, whoever runs most of them could rewrite history, so signed promises come first*

Light, relics and stars are part of the game and have no money value.

## Build it, change it

With Python 3.10+ you can change the rules or a landmark and put the file together. To change the code you also need Java 11+, and Node.js 22+ for the checks.

```sh
python3 dev.py            # change it while you play
python3 dev.py workshop   # the same while friends fly along
python3 build.py          # rules, landmarks and the page
python3 cljs.py           # the code in src/, then the same
python3 check.py
node art/intro.cjs
wc -c universe.html art/intro.svg
```

**281,895 bytes are left. What would you add?** [Change a rule or the flight itself](DEV.md) and feel it at once, [put a landmark on the map](locations/harbor.json) or make a feature smaller. Write the byte difference in your PR.

| Read next | |
| --- | --- |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Your first landmark, your own world in a fork |
| [DEV.md](DEV.md) | Changing a running game, by hand or with Claude Code, alone or with friends in it |
| [HOSTING.md](HOSTING.md) | Publishing, mirrors, updates and offline play |
| [NODE.md](NODE.md) · [PROTOCOL.md](PROTOCOL.md) · [AWAKENING.md](AWAKENING.md) | Relays, packets of 4.x and 3.4, linked devices, planet keys, the planet file, the shared sky of v3.4.0 |

[Fork UMBRA](https://github.com/theaspirational/umbra/fork) · [Releases](https://github.com/theaspirational/umbra/releases) · [MPL-2.0](LICENSE) · CLIPS: [MIT No Attribution](engine/CLIPS-LICENSE.txt)
