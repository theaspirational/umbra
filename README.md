<p align="center">
  <a href="https://theaspirational.github.io/umbra/"><img src="art/intro.svg" width="100%" alt="UMBRA · Gather light, carry it home. A tilted solar system plotted from asteroids and creatures in the game, with three more suns behind it."></a>
</p>

<p align="center">
  <strong><a href="https://theaspirational.github.io/umbra/">Play now</a></strong>　·　
  <a href="https://github.com/theaspirational/umbra/releases/latest/download/universe.html">Download HTML</a>　·　
  <a href="#roadmap">Roadmap</a>　·　
  <a href="README.uk.md">Українською</a>
</p>

**Four suns in one HTML file of 570,866 bytes.** The picture above takes 86,521. Every dot in it is one of the 24,866 asteroids and creatures you can find in the game.

You are a spirit with a planet of your own on the quiet rim. Fly out, gather light and carry it home. The closer you go to the sun, the more light there is, and the harder it is to bring back.

![Four scenes from the game: a home planet with familiars in orbit, a raider stealing light, a flight beside the sun, the map with its rings and heat line](flight.webp)

1. **Fly.** Tap to go to a point. Drag to look around. Pinch, scroll, or double tap and slide one finger to zoom from your spirit out to other suns.
2. **Gather.** Your familiar breaks asteroids and tends creatures. The light follows you as a tail.
3. **Bring it home.** Only delivered light is yours. On the way, raiders may take a third of the load. At the planet the tail winds around it and melts into the ground, and the number on the planet grows with every light.
4. **Buy familiars, give them jobs.** The light you bring buys them, and they circle your planet. Guards shoot, couriers fetch light, weavers give shade.
5. **Go closer.** Light at home buys armour. Armour lets you stand the heat longer.
6. **Hold your planet.** Light at home draws showers of rocks, and sippers that drink it. Your familiars hold them off. Help them, or fly on. [What is at stake](#why-does-a-wave-come-for-the-planet)
7. **Call a wave.** Ready for more? Choose how strong it comes, lead your spirit with a finger, and it shoots. Friends who fly to you shoot with you. [What you can win and lose](#what-if-you-want-a-harder-wave)
8. **Cross the dark.** Zoom out and tap another sun. Light burns on the way, and each sun has rules of its own.
9. **Meet.** A friend says where they are. Zoom out, find their name, tap it, and your spirit flies there. Say something, and it appears in a bubble above you. Give yourself a name that [only your friends see](#who-sees-your-own-name).
10. **Visit.** A friend shows you their planet, and it stands on your map. Fly there, or take any gate, and see how it glows and who lives on it. [How a visit works](#how-do-you-visit-a-friends-planet)
11. **Promise.** Got something from a planet you know? Sign it a few units. That works with no internet too, from one screen to the other camera. [How](#how-can-two-planets-owe-each-other)
12. **Write.** Send a private message to a planet you know, from any sun. Only the two of you can read it. If the other one is away, it waits. [What others can still tell](#how-do-two-planets-write-to-each-other)

> **You are not alone out there.** Open the game and you see everyone else who has it open: on the map, and next to you when you meet. No account, no code, no address. It also plays offline. [What is shared and what is not](#what-do-pilots-share).

**Phone and laptop, one planet.** Under **?** choose **Your devices**, scan the code, and go on where you stopped. [How devices stay together](#how-do-two-devices-play-one-planet)

**One pilot, several planets.** Tap the name of your planet, make another one and go there at once. Through a gate you bring a load along. Nobody else can see that both are yours. [What belongs to whom](#how-can-one-person-have-several-planets)

## Decisions and the reasons behind them

### Why must light be carried?

Earlier drafts counted light the moment you touched it. Flying back had no purpose, so distance had no meaning. Now [everything you gather](src/umbra/road.cljs) stays at risk until you reach your planet. That one rule turns an empty stretch of space into a decision: go home, or go a little further?

- **The load is visible.** It trails behind the spirit, so you see at a glance how much you can lose.
- **Any gate takes you home with your load.** Every square but the sun's own has a gate. Tap it and choose a planet of yours, or a friend who let you in, and you are there at once with all you carry. So the road at risk is the one to the nearest gate. [What that changed](#what-did-the-gates-change)
- **A number opens only to empty hands.** Every gate also has four digits. Dial them to come out at that gate. With a load you cannot, or light could hop from gate to gate toward the sun and back.
- **A raider takes 35% of the load, once, and flees.** You can boost away, or chase it and take the light back. Light at home is out of its reach.
- **Raiders are computer pilots and are labelled NPC.** A new game has few players, and it still has to be interesting on the first day. [Near people they become rare](#why-does-somebody-else-want-the-same-light).

#### What did the gates change?

Until 4.15 every gate stayed shut under a load, because a leap home would take the road away. Since 4.16 it leads home, so the [bot](tests/trips.cjs) flew 100 trips a row both ways, and [32 to each of the other suns](tests/far.cjs). It takes the nearest gate as soon as it has enough:

| Bot trips | Light a minute, by the road · by a gate | Robbed, by the road · by a gate |
| --- | ---: | ---: |
| Rim, no armour | 21 · 13 | 6% · 7% |
| Middle Ring, no armour | 39 · 36 | 26% · 29% |
| Sun Ring, armour 2 | 79 · 82 | 16% · 13% |
| Beside the sun, full armour | 89 · 128 | 55% · 6% |
| Dusk, no armour | 50 · 64 | 16% · 3% |
| Pulse, no armour | 52 · 81 | 0% · 0% |
| Hollow, diving for more | 115 · 153 | 44% · 31% |

Out on the rim and in the Middle Ring a gate gains nothing: raiders come while you gather, and on the road home the familiar goes on picking up light. Near the suns the road was the dangerous part, and there it is all but gone. What is left to decide is how long you stay. A difference of a few is chance, and these are simulations, not data from players.

### Why rings around a sun?

Risk needs a place on the map that everyone can see. The [system](src/umbra/space.cljs) is a disc with a radius of 36 km and three rings. The rim is empty, slow and calm. The centre is crowded, rich and far from home.

| | Quiet Rim | Middle Ring | Sun Ring |
| --- | ---: | ---: | ---: |
| Squares | 132 | 80 | 21 |
| Asteroids and creatures per square | 33 | 81 | 102 |
| Raiders | few | common | only where it is still cool |

An asteroid takes about 4 minutes to return on the rim and about 1 minute next to the sun. The previous map needed 14 minutes of flight from edge to centre. This one takes under 2.5, so a whole trip fits into a few minutes.

A [test pilot](tests/rings.cjs) checks the rules on every change. A separate [bot](tests/trips.cjs) with human-like delays flew whole trips to set the numbers. Here it has the familiar that every planet starts with. These are simulations, not data from players.

| Bot trips | Light brought home | Minutes | Robbed on the way |
| --- | ---: | ---: | ---: |
| Rim, no armour | 47 | 1.7 | 5% |
| Middle Ring, no armour | 79 | 1.9 | 19% |
| Beside the sun, full armour | 334 | 3.4 | 39% |

### Why does somebody else want the same light?

Alone in a field of rocks there is no hurry, and so no choice either. [Gatherers](rules/gatherers.clp) are computer pilots, labelled NPC like the raiders. They fly the same rings, break the same rocks and pull a tail of their own.

Now and then half a dozen rocks or creatures ripen together, turn golden and hold three times the light. An arrow says how much and how far. A thin line from each gatherer shows where it is going, and a number says when it gets there.

| You can | What you get | What it costs |
| --- | --- | --- |
| **Race them** | You are faster with a boost, and whoever finishes a rock has its light | The boost you may need for a raider |
| **Leave it** | Your own way, in your own time | The place is empty ten or twenty seconds later |
| **Fly along** | Tap a gatherer. It leaves a quarter of the light behind, and it knows the next rich place four seconds before you | You arrive second |

- **They never rob you.** Your tail is no business of theirs, and they leave the rocks within 300 metres of you alone, unless it is a rich place.
- **The rim stays calm.** Nobody comes before you have brought four loads home, and never to the squares around it. After that one drops by on the rim now and then. Rich places begin further in.
- **They fly where the question fits:** at the first sun and at Dusk. At Pulse and Hollow the sun itself is enough to think about.

The [bot](tests/trips.cjs) flew 200 trips a row with 4.10 and with this version, with and without racing. Light a minute, so that a longer trip does not look better:

| Bot trips | 4.10 | Leaves rich places | Races for them | Robbed, 4.10 and now |
| --- | ---: | ---: | ---: | ---: |
| Rim, no armour | 19 | 20 | 20 | 6% · 5% |
| Middle Ring, no armour | 36 | 38 | 42 | 23% · 26% |
| Sun Ring, armour 2 | 83 | 87 | 87 | 19% · 13% |
| Beside the sun, full armour | 91 | 92 | 93 | 48% · 50% |

A difference of two or three is chance. So a trip pays what it paid before. A race seems to pay a little more in the Middle Ring, and nowhere less. It meets a gatherer up close on six trips of ten there and on two of ten at the rim. Simulations again, not players.

**Computer pilots make room for people.** They are there because a new game has few players. When a real pilot flies within five kilometres of you, two of three gatherers leave and raiders come half as often. With two pilots near, no gatherer stays. With three, raiders are down to a fifth, but never gone, or the road home would mean nothing. Your device sees all that by itself: it already knows where the others are, so no new message is sent. A false pilot can therefore chase away your gatherers and some raiders, and nothing worse.

### Why heat and armour?

The sun throws off the rarest light in the game. One particle is worth eight ordinary ones, and there are more of them the closer you get. [Heat](src/umbra/road.cljs) is the price. Without armour you last about 3 seconds beside the sun. With all four levels you last about a minute.

- **Armour is the only thing you buy.** Levels cost 80, 260, 700 and 1,600 light. One purchase with one effect is easy to understand without a shop.
- **Heat never forces a trip home.** Health returns in about 18 seconds in any cool place. Only the load makes you turn back.
- **Burning out costs the load and nothing else.** You wake up at home. The planet, the armour and the savings stay.

### Why other suns?

After some evenings by the first sun you know how it goes: more armour, closer in, more light. Another sun that is only bigger would be more of the same. So each of the three [others](rules/suns.clp) asks a different question.

| Sun | What is there | What you decide |
| --- | --- | --- |
| **The Sun** | Heat that armour holds off | How close does my armour let me go? |
| **Dusk** | An old, cold sun. No heat at all, so you can go right up to it, but raiders come almost twice as often | How much can I carry before they come for it? |
| **Pulse** | A small white one with no raiders. Every 75 seconds it flares and burns far past its usual line, then its sunlight is richest | When do I run for the shadow? |
| **Hollow** | No light of its own. It pulls, harder the more you carry, and past a line it tears light out of your tail | How much can I still lift out of here? |

**The dark between them has a price.** You have no planet on the way and nothing shines there, so [your light burns to keep you warm](rules/dark.clp). The map says what a crossing takes. With an empty tail you freeze and wake up at home. Nothing slows you down out there, so a crossing takes about half a minute, and bits of stray sunlight drift past.

**Home stays home.** Light from Hollow counts only on your own planet, so the way back is part of every trip. A gate shortens it: there is one in every square of every sun, and it leads home across the dark. The first light you bring from a sun stays there: a small likeness of that sun goes around your planet. A number dialled at a gate does not reach across the dark, and couriers do not cross it.

A [bot](tests/far.cjs) flew 32 trips each, from homes on the side of the sun it was going to:

| Bot trips | Light brought home | Minutes | Robbed on the way |
| --- | ---: | ---: | ---: |
| Dusk, no armour | 145 | 2.8 | 19% |
| Dusk, a big load | 258 | 3.3 | 28% |
| Pulse, no armour | 149 | 3.2 | 0% |
| Pulse, armour 4 | 403 | 3.7 | 3% |
| Hollow, staying high | 140 | 2.3 | 6% |
| Hollow, diving for more | 314 | 3.4 | 50% |

With full armour Pulse pays about as well by the minute as the first sun does. Dusk and Hollow come close without any armour, if you get the load home. These are simulations too.

**Pilots meet at each sun.** Every sun has a channel of its own, so a crowd at one costs nothing at another. In the dark you hear both ends. Versions 4.1 to 4.8 know the first sun only, and meet you there as before.

### Why a planet instead of a counter?

A number in a corner is easy to forget. A [planet](src/umbra/home.cljs) is a home, a wallet and something to show a friend. Its glow is your balance. Its size is everything you have ever brought back. Its orbits are full of those who came to live there.

### Why familiars instead of buildings?

Until 4.4 fifteen things could grow on the planet, from a mill to a world tree. They were pretty and changed nothing. Now light brings a [familiar](src/umbra/crew.cljs) that circles the planet and has a job. The first one, a guard, is there from the first second.

| Job | What it does | The decision it changes |
| --- | --- | --- |
| **Guard** | Shoots raiders near the planet. Every fifth flies along with you | Run home with a raider behind you, or shake it off first? |
| **Courier** | Comes on one tap and takes a part of the load home. Once a trip, not near the sun | Turn back now, or send a part and go on? |
| **Lamplighter** | No new raider shows up within its light | Where is it safe to gather? |
| **Gardener** | More rocks and creatures around the planet, and they return sooner | A short safe trip, or a long rich one? |
| **Weaver** | Some seconds of shade from the heat on every trip | How deep to dive past your armour? |

- **Light buys them, and nothing else does.** Beside your planet their button takes the place of **Home**. The first costs 9 light, which is one short flight, the tenth 22, the thirtieth 52 and the last 97. Up to 60 come, plus the first guard. The price stands in [the rules](rules/planet.clp).
- **It is the light that armour is made of.** So there is a choice after every flight: one more familiar, armour for the sun, or light kept at home, which waves come for and which a called wave asks for. Light that is spent still counts for the size of the planet.
- **They change jobs for free beside your planet.** You choose a team for the next flight, and no choice can spoil a planet.
- **A crowd helps less than it counts.** The first familiar of a job brings the most. All the numbers stand in [one file](rules/familiars.clp).
- **The rule about the road still holds.** A courier is the one exception, and it is small: one part of one load, and it does not come to the sun.
- **Raiders follow further than before.** With a guard at home they no longer turn away at the edge of your square. They come to the door, where the guards wait.
- **Nothing old is lost.** What had grown on a planet still stands there, and every level of it is now a familiar. Until 4.20 familiars came by themselves as the planet grew. Whoever came that way stays, and what a planet had earned by then arrives when it is opened. A linked device that still runs an older version goes on as before until it is updated.

How much does a job bring? The same bot, with ten more familiars in one job:

| Ten more | Where the bot flew | Before | After |
| --- | --- | ---: | ---: |
| Guards | Beside the sun, full armour | 334 light in 3.4 min | 381 in 3.3 |
| Couriers | Middle Ring, no armour | 79 light in 1.9 min | 111 in 2.8 |
| Lamplighters | Rim | a raider on 33% of trips | 19% |
| Gardeners | Around home | 51 light a minute | 78 |
| Weavers | Past the heat line, armour 2 | 118 light in 2.4 min | 169 in 2.6 |

### Why does a wave come for the planet?

Light at home was safe for good, so nothing ever happened at home. The jobs of the familiars helped the next flight and nothing else. Now light that comes home is seen from far away, and a [wave](src/umbra/defence.cljs) may set out for it: a shower of rocks that knock light loose, or sippers that settle on the planet and drink. From the fifth wave on, a shellback walks among the rocks. The familiars that stayed hold it off, as the towers of a tower defence game do, and every job has its part.

| Job | Its part in a wave |
| --- | --- |
| **Guard** | Shoots whatever comes, as far out as it shoots raiders. A shellback turns only its hard front to it |
| **Lamplighter** | In the light of the lamps they come slower, so the guards have more time |
| **Weaver** | A veil around the planet takes the first hits |
| **Gardener** | A part of each blow stays in the ground |
| **Courier** | Fetches the light that was knocked loose, and what broken rocks leave behind |

- **Which team stays at home?** That was the question before each flight, and now it has a second side. A team made for the sun has few guards.
- **Help, or fly on.** The spirit's companion strikes whatever comes near it, and loose light that the spirit touches flies home. A wave gives 18 seconds of warning and comes from the side of the sun, so nobody has to fly out into the dark to meet it.
- **Only light is at stake, and little of it.** One wave can take 8% of what the planet keeps, and 120 at most. That holds for every wave that comes by itself. The planet never shrinks, and armour and familiars are out of reach. Light that was knocked loose drifts around the planet for 14 seconds, and a sipper that is beaten gives back what it drank.
- **A clean watch pays.** Broken rocks leave light, and a wave of which nothing touched the ground brings a little more.
- **Never for a newcomer.** No wave comes before four loads are home, three familiars live there and the planet keeps 30 light. The first wave is three small rocks. After a wave there is peace for 100 seconds at least.
- **The wave is your own.** Only friends whom you let visit see them, once they fly to your planet. While the page of the familiars is open the game stands still, so jobs can be changed in the middle of a wave.
- **All of it is rules.** How many come, how tough they are and what each job is worth stands in [one file](rules/defence.clp).

What one wave leaves behind, on a planet with 45 familiars that keeps 1,082 light. A [bot](tests/waves.cjs) played it, not people:

| Team | Spirit away: rocks | sippers | Spirit flies at them: rocks | sippers |
| --- | ---: | ---: | ---: | ---: |
| Shared out evenly | +27 | +35 | +50 | +35 |
| Half are guards | +43 | +34 | +43 | +33 |
| Guards only | +6 | +5 | +24 | +13 |
| Weavers and couriers, one guard | 0 | −36 | +11 | +29 |
| No guards | −8 | −30 | +6 | +30 |

### What if you want a harder wave?

Waves that come by themselves are mild, because nobody asked for them. A strong team was bored, and a player with ten minutes had nothing to fight for. So there is a button, within 640 metres of the planet and in every view. **[Call a wave](src/umbra/siege.cljs)**, and choose how strong it comes. What a loss takes is written beside each strength before you begin:

| Strength | Rounds | If the heart breaks | If you hold it |
| --- | ---: | --- | ---: |
| **Drizzle** | 2 | nothing | +5 |
| **Shower** | 3 | 10% of the light that the planet keeps | +20 |
| **Storm** | 4 | 34% | +80 |
| **Siege** | 5 | all of it | +240 |
| **Eclipse** | 6 | all of it, and a quarter of the familiars scatter | +700 |
| **The long night** | no end | all of it, and half of the familiars scatter | a record |

- **You fight with one finger.** Hold it down, and the spirit follows. It aims and shoots by itself, so the choice that is left is the good one: where to be. And every enemy is soft [in a place of its own](#who-comes-and-where-are-they-soft), so where to be is a new question each time.
- **Sparks fill a ring.** Beaten ones leave them. When the ring is full, one tap strikes everything around you. Now, or when it gets worse? A butterfly brings a gift to whoever flies to it: three darts at once, a slower swarm, or a mended heart.
- **The planet has a heart.** Whatever lands breaks a piece of its ring. Each job helps: guards shoot, lamps slow them, weavers mend the veil before every round, gardeners make the heart bigger, couriers fetch sparks. A spirit that is hit is dazed for a moment and loses nothing.
- **Familiars scatter, they do not die.** A planet that loses them for good is weaker for the next wave, then loses that too, and one bad evening undoes weeks. So they find their way back with the light you bring: one with every load, and one more for every 60 light. A loss costs you flights and not the planet. Two always stay.
- **Nothing is lost by a stray tap.** Where all the light is at stake, the game names the amount and asks once more. A planet that keeps too little cannot be staked. The prize is never more than what you risk, but for the first five light.
- **Closing the page changes nothing.** The wave goes on in the same round, with the same heart and the same stake, on a linked device and from a planet file too. Until it is over, the light at home cannot be spent.
- **Nobody holds the long night.** It has no last round. How far did you get?

#### Who comes, and where are they soft?

Until 4.20 all of them were alike: a dart was a dart, wherever it struck. And moths were the enemy, though butterflies are kind. Now each kind strikes in its own way, and has one place where it is soft. A weak spot is a direction, so with one finger you find it by flying there. Nothing has to be read: **gold is soft, rose will strike, blue is hard**. A golden arc shows where to be, and it lights up when you are there. A hit on the spot rings, one on a shell is dull.

| Enemy | How it strikes | Where it is soft | Toughness |
| --- | --- | --- | --- |
| **Rock** | Falls | Anywhere | ◆ |
| **Burr** | Marches in ranks, comes nearer at each turn, breaks out and dives | Anywhere | ◆ |
| **Boulder** | Falls slowly and splits into two rocks | A glowing crack on one flank. Broken there, it does not split | ◆◆ |
| **Grudge** | Hunts your spirit, not the planet | The fuse that burns behind it. Its blast strikes all the others around it, so lead it to them | ◆◆ |
| **Sipper** | Lands and drinks light, only in waves that come by themselves | The sack on its back, and all of it while it drinks | ◆◆ |
| **Squint** | Keeps away and shoots stings that daze | Its eye, open for a second and a half before each shot. You have to be in front of it | ◆◆◆ |
| **Shellback** | Walks slowly behind a plate and takes three pieces of the heart | Its back. From the front, one hit in seven counts | ◆◆◆ |
| **Murk** | Clings to the planet and gnaws, one piece every five seconds | It is solid only in light: near a spirit, or where lamplighters shine | ◆◆◆ |
| **Thicket** | Huge. Burrs grow in it and fly off | Three knots around it. Each breaks on its own, and then it stands still for a moment | ◆◆◆◆◆ |

- **Butterflies are kind.** One crosses the field with a gift, and gives it to whoever flies to it: three darts at once, a slower swarm, or a mended heart. Nobody aims at one, and nothing here can hurt one. After a wave that was held, some come and dance around the planet.
- **Familiars and you need each other.** Guards shoot from the planet, so they see the front of everything: good against an open eye, poor against a shellback. Lamps make murks solid. What the familiars cannot reach is yours.
- **All of it is rules.** Who comes in which round, how wide a weak spot is and what a hit counts there stands in [one file](rules/siege.clp).

How often is it held? A [bot](tests/sieges.cjs) played ten waves for each number. It is a middling player at best. First the familiars alone, then with a spirit that shoots whatever is near, then with one that flies to the weak spots:

| Familiars | 8 | 18 | 32 | 44 | 61 |
| --- | ---: | ---: | ---: | ---: | ---: |
| **Drizzle** | 100 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% |
| **Shower** | 100 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% |
| **Storm** | 0 · 0 · 0% | 0 · 40 · 80% | 90 · 100 · 100% | 100 · 100 · 100% | 100 · 100 · 100% |
| **Siege** | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 0 · 50% | 20 · 100 · 100% | 100 · 100 · 100% |
| **Eclipse** | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 60 · 100% |
| **The long night** | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 0 · 0% | 0 · 0 · 0% |

#### How do friends help?

Whoever may [visit your planet](#how-do-you-visit-a-friends-planet) flies there and [shoots along](src/umbra/aid.cljs), up to seven at once. There is nothing to press and nobody to invite. It works in waves that come by themselves too. One friend who knows the weak spots turns an Eclipse that 32 familiars never held into one that they held twelve times out of twelve. Even with seven the long night ends the same way, only later.

- **Your device decides.** It plays the whole wave and tells the guests what they see. A guest's device says only where its spirit is and when it lets go of a burst. So a changed game can help you from an odd place, and that is the worst it can do. It cannot cost you light or familiars.
- **A guest risks nothing.** If the wave is held, they get a fifth of the prize as light to carry. It does not come out of yours.
- **Guests see the wave, never the stake.** How much light you have stays with you.
- **Older versions fly beside it as before.** In 4.19 and 4.20 a friend helps too, and sees the older kinds in place of the new ones. In 4.18 they see your planet and no wave.

### What does a level give?

A choice. The game counted levels from the beginning, but nobody saw them, and they changed nothing. Now the level stands at the bottom of the screen with a ring around it, and every new one brings a point for a [skill](rules/skills.clp). The relics you found before count too, so an old planet begins with points to spend.

**[Experience](src/umbra/growth.cljs)** comes from relics, 20 to 240 for one, and from everything you beat: enemies at your planet, raiders on the road, a wave at a friend's. A tough enemy teaches more than a weak one, but not a hundred times more. What your familiars beat while you are far away counts half. Level n begins at 40 · (n − 1)² experience:

| Level | 2 | 3 | 5 | 10 | 20 | 52 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Experience | 40 | 160 | 640 | 3,240 | 14,440 | 104,040 |
| Storms of about 300 each | 1 | 1 | 3 | 11 | 48 | 350 |

At level 52 you have a point for everything on the tree. Until then you choose a way down:

| | Fire: strike harder | Time: win a moment | Light: stand firm |
| --- | --- | --- | --- |
| At the top | **Rockets** seek the nearest and burst. **Keen darts** strike harder | **Slow time**: enemies crawl, you do not. **Haste**: every wait is shorter | **Shield**: nothing stings you. **Long grasp**: light comes from further away |
| Below | **Pulse**: rings throw everything around you back | **Leap**: 380 metres and more at once | **Mend**: your glow, and the heart of the planet |
| Then | **Splinters**: what breaks strikes its neighbours | **Echo**: skills and gifts last longer | **Deep roots**: a bigger heart in waves you call |
| At the bottom | **Neutron beam**: through every shell | **Stasis**: around one enemy time stands still | **Golden swarm**: wisps that shoot |

- **Four places at the bottom.** A tap on the level opens the tree. A skill you learn goes to a free place by itself, and with a tap you put it on another. In flight a tap on its place uses it, or the keys 1 to 4. Ten skills want a place and there are four, so that is a choice as well.
- **A wait instead of a price.** A skill costs no light. It is ready again after a while, sooner if you catch sparks. A skill that would hit nobody says so and is not used up.
- **Changing your mind is free.** At home you take all points back. A wrong turn at level 5 should not follow you to level 30.
- **The tree is text.** Branches, prices, what has to come before a skill and when points may come back are [facts and rules](rules/skills.clp), not code. Change them while the game runs, and the page draws the new tree at once. Only what a skill does in flight is [code](src/umbra/arts.cljs), because it is worked out in every frame.
- **Butterflies are safe** from all of it.
- **Two devices, one tree.** [Each device counts what it earned itself](src/umbra/growth.cljs), and a copy takes the higher count of each. So nothing is lost and nothing is counted twice, whatever flew without a connection. If both spent the same point, both skills stay learned and the second one waits for the next level.
- **At a friend's planet** your skills work too. Your friend's device does what they do, by its own rules, and it never lets you hurry. If their game is older, yours says so and the skill stays ready.

What are they worth? The [bot](tests/sieges.cjs) uses each skill as soon as it can and never thinks about when. How often it held eight waves at level 8, with seven points in one branch:

| | no skills | Fire | Time | Light | some of each | the same at level 15 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| **Siege**, 18 familiars | 0% | 13% | 38% | 0% | 0% | 75% |
| **Siege**, 32 familiars | 50% | 100% | 100% | 100% | 100% | 100% |
| **Eclipse**, 32 familiars | 0% | 25% | 75% | 50% | 0% | 100% |

So a few levels carry you about one strength further than your familiars alone. Nobody holds the long night with skills either, only longer.

### Why are the rules not code?

Every price, chance and decision of the game stands in [fifteen short files](rules): what a raider takes, how heat grows, when the planet is ripe. They are written for [CLIPS](https://www.clipsrules.net/), a rule engine that began at NASA, and the game carries the engine inside.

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

**Did the move change the game?** The [tests](tests/rules.cjs) fly v4.1.0 and this version side by side with the same dice, on a planet where no familiar works and with no gatherers around, and they never drift apart. In play there are three small differences: heat and raiders react up to a tenth of a second later, numbers are cut to four decimals, and one asteroid of 13,042 is gone because of that.

### What does a new player see first?

A spirit, a planet and one place to tap. Nothing else, because the game had grown faster than anybody could learn it.

- **One thing at a time.** A [cue](src/umbra/cues.cljs) points at the one thing that matters now, in the world itself and in a few words. What you have done once is not pointed at again.
- **A button comes when it is of use.** The house with the first light, the familiars once there is light for one, the double arrow when raiders may come, armour after two trips.
- **The first tap leads to light.** Until 4.10 nothing to gather was in sight, and a tap near the planet opened a page or drew you back.
- **[A simulated newcomer](tests/first.cjs)** that follows the cues has light for a second familiar in under half a minute. People are slower and more surprising, so here is [how to watch one](WATCHING.md).

### What did we try and drop?

- **Unique resources and trade.** Two prototypes gave planets or regions their own materials, with neighbours who bartered and lent. Trade became the centre of the game and pushed flying aside. There is now one resource and nobody to bargain with.
- **Planets close together.** Neighbours were easy to reach, and the sense of scale was gone. Distance is what this game is about.
- **Light that counts at once.** See above. It made the way home pointless.
- **9,999 worlds as a headline.** The old map had that many squares. The number was synthetic, and nobody could feel it. The map now shows how brightly your home shines.
- **Stars to wake.** Until 4.17 the familiar lit small stars as you flew, 4,096 in a square. They asked nothing of the player and changed nothing in the game, but every frame drew them. What stays found is relics now.

## How it fits

The limit is **655,360 bytes for the complete HTML file on disk**. Everything the game needs has to be inside. Until v4.1 it was 65,536, and every feature still names its price in bytes. Linking devices and carrying a planet in a file cost 12.6 KB together. The limit moved to make room for CLIPS, which takes about half of the file. Planet keys and everything that checks them cost 14.5 KB, promises with their camera and their sealed talks 28.7 KB, several planets 11.7 KB, visits and copies at a node 16.5 KB, gatherers 8.5 KB, private messages 20.8 KB, waves on the planet 11.0 KB, the homecoming of the tail 4.8 KB, called waves and friends who help 26.9 KB, a name for friends 5.2 KB, enemies with weak spots 9.9 KB, levels with skills 24.5 KB.

| Step | Bytes |
| --- | ---: |
| The compiled game with the rules | 785,019 |
| The same after DEFLATE, as Base64 text | 330,672 |
| CLIPS as WebAssembly | 415,851 |
| The same after DEFLATE, as Base64 text | 201,932 |
| With the page, styles and help | **570,866** |
| Left | **84,494** |

**Why ClojureScript costs bytes, and why we pay.** Until 4.3 the game was JavaScript. Finding out how a flight should feel takes hundreds of small changes, and each one meant a reload. In ClojureScript a function is replaced while the raider is still behind you. The price is 70 KB for the language, a few hundredths of a second at the start, and a compiler. A frame takes as long as before. To be sure the game was the same, we played both editions in a real browser with one clock and the same dice, through 44 steps of taps, gestures and keys, and compared the page and every pixel.

**No pictures, no audio files.** [Asteroids](src/umbra/canvas.cljs) are drawn once as a random mesh of triangles and reused. [Creatures](src/umbra/paint/life.cljs) come from five body plans with different proportions. [Sounds](src/umbra/sound.cljs) are a few oscillators.

**The map is a formula.** Each square is [generated from its number](src/umbra/belt.cljs). The same number always gives the same rocks, colours, gate and name. Squares you have seen stay in memory, 436 short lists at most. The [cover](art/intro.cjs) calls the same function for the squares of all four suns, which is why its dots are real.

**Zoom is a logarithm.** [Depth](src/umbra/lens.cljs) changes by equal steps for equal finger ratios, and the point under your fingers stays where it is. From far away a square is one prepared sprite and the sky is one cached image. The previous version drew up to about 26,000 shapes per frame at that distance. Bodies, trails and the tail fade by their size on screen, never at a switch, and a wide screen lets go of the shapes sooner. The view never comes closer by itself: whoever flies to a planet sees it from as far away as they flew.

**The tail lands, the light is already safe.** What you bring home is counted and saved in one step, before anything moves. [The way of the tail](src/umbra/pour.cljs) into the planet is only a picture: where each light is follows from the time alone, so a page that closes halfway loses nothing. When a friend you can see brings light to a planet on your map, their tail goes into it too. No packet says so: a tail that is gone beside a planet has only one place to be.

**Not only Chrome.** On every change the [whole game](tests/engines.py) is also played in the engines of Safari and Firefox: a first flight, home, all four suns, keys, promises, two linked devices, a visit, the planet file, sound, a reload, the installed game without a server. All of them get the same 25,366 rocks to a millimetre, the same answers from the rules and the same signatures, although their sines differ in the last digit.

**The build is reproducible.** [build.py](build.py) puts the file together with nothing but Python. Two of its parts come out of a compiler, so both are kept in the repository: the game itself, [umbra.js](client/umbra.js), and the engine, [clips.wasm](engine/clips.wasm). You need not take our word for either. [CI](.github/workflows/check.yml) compiles the [source](src/umbra) again and compares every byte. A [second job](.github/workflows/engine.yml) downloads the original CLIPS 6.4.2 source, checks its hash, compiles it and compares every byte too. The module imports nothing: it cannot read a file, open a connection or look at the clock.

<a id="why-is-this-version-offline"></a>
### What do pilots share?

Only what you can see. A packet has 28 bytes: a random number for this launch, where the spirit is, how fast it moves, where it looks, its armour, and how long and how golden its tail is. The [companion](src/umbra/familiar.cljs) of a spirit flies along by itself on each screen. Guards that fly along are seen by you alone.

| Shared | Never shown to others |
| --- | --- |
| Position and motion, to those at the same sun | Amount of light, at home and on the way |
| Look: armour, familiar, tail | Health |
| A callsign that changes at every launch | The familiars that fly along with you |
| A line of chat, when you write one | Relics, level, skills |
| Your planet and its name, [once you show it](#how-does-a-friend-know-that-it-is-you) | Your planet and its name, until then |
| Your own name, [to the friends you added](#who-sees-your-own-name) | Your own name, to everybody else |
| How the planet looks, [to the guests you let in](#how-do-you-visit-a-friends-planet) | How it looks, to everybody else |
| | Promises and [private messages](#how-do-two-planets-write-to-each-other): only the two planets see them |

**Raiders, gatherers, asteroids and cargo stay your own.** Only a wave at your planet is shown to the guests you let in, and there your device alone decides. Nobody can take your light, and you cannot take theirs. If two phones disagree about who holds the light, it is either copied or lost, and a modified client could simply claim it. That needs rules for agreement which do not exist yet. A position needs none: a false one harms nobody.

**Two servers at once.** v3.4.0 tried a second public server only when the first was slow, so two friends could end up on different ones and never meet. Now [every pilot holds both](src/umbra/radio.cljs), EMQX and HiveMQ, and drops the copies. Either one is enough. A lost connection comes back without a reload.

**Few packets.** Each side continues the last known motion. A [pilot speaks up](src/umbra/friends.cljs) only when that guess is off by 9 metres near others, or by 90 when alone. At rest that is one packet in four seconds.

**Strangers write packets too.** Whatever does not fit the format is dropped: impossible places, speeds and looks, old numbers, oversized text. Chat is drawn on the canvas as plain text, up to 80 characters, only from pilots within 1.5 km, and it is throttled. You can mute a pilot or switch bubbles off.

**Know the limits.** These are free test servers that we do not run, and anybody may listen to everything that passes through them. Positions and chat are not encrypted, so write nothing private there. [Messages](#how-do-two-planets-write-to-each-other) are. The server sees your network address, as any website does. A packet can be forged. A determined stranger can crowd the sky with false pilots, change your callsign again and again, or make so much noise that nobody hears anybody. Your planet and your light are out of reach. Everyone receives everything, which suits groups of friends and some dozens of others. A device follows 160 pilots at most.

**Fly with others** under **?** switches all of it off. Then the game sends nothing, unless you linked devices of your own. [check.py](check.py) fails the build if the code addresses any other public server. The only other address is a [node](#what-does-a-node-learn) that you choose yourself.

The [relay](node/relay.py) in this repository understands positions and chat, so a server of our own can one day replace the public ones. Planets, visits, promises and messages do not pass through it yet. The [vault](node/vault.py) keeps sealed copies of planets. For later there is the [mirror](node/sky.py). It stores a shared sky as a Merkle tree, so two copies compare one hash and skip every branch that matches. Planets kept on many nodes will need the same trick.

Your v3.4.0 stars, relics and shards are not erased. The game keeps its own storage under a different name and does not read or change the old one. Pilots of v3.4.0 live on another map and do not appear here.

### How do two devices play one planet?

You scan a code once. After that, the device you opened last flies and the other one rests, with a **Fly here** button. There is no account. Nothing outside your devices keeps the planet, unless you choose a [node](#what-does-a-node-learn) for a sealed copy.

- **A shared secret.** Linked devices hold the same 130 random bits. An address and a key [follow from it](src/umbra/chain.cljs), and neither gives away the other. Messages are sealed with AES-256-GCM on the device. Servers and strangers see random bytes of two fixed sizes.
- **The picture is not the secret.** The QR code holds a code that works once, for ten minutes, and only brings the secret across. It stands after the # of the address, which browsers do not send, and the game removes it from the address at once.
- **One flight counts.** Each device counts its own progress, so a copy knows whether it already holds everything another one did. If both flew without a connection, the later flight goes on and the earlier planet waits on a shelf, where you can bring it back. Light never adds up. Relics, experience and skills do.
- **Nothing is replaced without a word.** When two different planets meet, you choose which one you fly from. The other one waits among [your planets](#how-can-one-person-have-several-planets).
- **All of your planets come along.** Linked devices share the whole list. Each planet is counted on its own. If the phone and the laptop flew from different ones without a connection, both flights count.
- **A lost device.** Give the planet [new keys](#what-if-a-phone-is-lost) and link the devices you still have again. They get a new secret. The lost one keeps the copy it had, and friends stop believing it.

**Need not be open together.** Without a node, both devices must be open at the same moment to catch up, because the public servers keep nothing. Enter a node under **Your devices** on one of them, and the others hear of it. From then on the device that flies leaves its [last word](src/umbra/stores.cljs) there, sealed with the same shared secret: all your planets, the load, relics, promises, messages and the planets you know. The laptop picks it up in the evening, long after the phone went dark. The same rules decide which flight counts.

**Know the limits.** Whoever listens at the public servers can see that two devices use the same address, and when. A code to link devices opens your planets, so tap **Link** only for a device of your own. Someone next to you may guess that you changed devices, because one pilot leaves where another appears. An installed app on an iPhone has its own storage, so open the link there with **I have a code**.

**Safari forgets.** It [erases what a website has stored](https://webkit.org/tracking-prevention/) after seven days without a tap there, and a planet is stored like that. The game says so under **Your devices**. A second device, a copy in a file or the app on the Home Screen keeps the planet safe.

**Or carry it in a file.** **Copy in a file** saves the whole planet: light, armour, familiars, relics, level and skills, keys, the planets you know, your promises and the place you stopped. It is a text file because Android phones refuse to share endings they do not know. The file is a copy, and the two planets do not follow each other. **Whoever holds the file holds the planet**, its name and its keys included. It says when you saved it and nothing else about you. If you have several planets, the file holds all of them. **Only this planet** makes one for somebody else, without your level, your other relics and your other planets. It does hold the keys of this one, the planets it knows and its promises. Files from earlier 4.x versions still open there. The stars in them are passed over.

### How can one person have several planets?

One planet for yourself, another for a café. Tap the name of your planet, or choose **Your planets** under **?**, and **Make another planet**. It costs nothing and starts with nothing. From then on you go from one to the other at once, from that page or with a tap on the map, as long as you carry no light. Through a gate you go with any load, and it comes off at the planet you go to.

| Belongs to the planet | Belongs to you |
| --- | --- |
| Light, armour, familiars, what grew there | Relics you found |
| Name, keys, the pilots it knows | Your level and your skills |
| Promises, and trust it has earned | |
| Its last eight relics as moons | |

- **Why light at home stays where it is.** [Nothing you have unloaded moves](src/umbra/estate.cljs) from one planet of yours to another. So there is no moment when it is in two places or in none, whatever breaks off, gets copied or meets on two devices.
- **Why a load may go along.** What you carry belongs to your spirit and to no planet yet. When it goes through a gate, it is written down in one piece with the planet you arrive at. If the page closes in between, you still have it at the old one. [A test](tests/estate.cjs) closes the page after every single step, and another one lets a linked device wake up in the middle. Only two devices that both fly without a connection can each bring the same load home, because neither knows of the other.
- **Why promises stay too.** [A promise](#how-can-two-planets-owe-each-other) is signed by a planet. Whoever trusted your café trusts the café, and must not find out from a debt that it is yours. So each planet has a book of its own, and a new planet starts without trust.
- **Why relics are yours.** You found them, and they can be found only once. They add up like a set, so having them twice changes nothing. Others never see them.
- **Why travel takes no time.** From the list your spirit goes with empty hands, so there is nothing to risk. With a load you first have to reach a gate. A long empty flight would be a punishment for having a second planet. It would also show the way to anyone who watches the map.
- **Why there is room now.** Until now a planet could stand in 14 squares, always in the same spot. Now [111 squares](src/umbra/space.cljs) of the quiet rim have some 3,800 places, and the place follows from the number of the planet. Planets that already exist stay where they are.

#### Who can tell that two planets are mine?

Other pilots cannot, unless you show them both. When you leave a planet, its callsign says goodbye. At the other one you have a new callsign, and nobody sees you for 20 to 60 seconds, a different time on each trip. The game connects to the servers again as somebody new. Each planet has keys, a door, acquaintances and promises of its own. It never says hello to a friend of the other one, and a private talk ends when you leave. New planets stand anywhere on the rim, not next to the first.

**Know the limits.** These links remain:

- **The two public servers see your network address.** It is the same at both planets. Whoever runs them could tell.
- **Linked devices keep one address of their own.** It is the same for all of your planets, and the connection stays open when you go from one to the other. Whoever listens at the servers can see that the same address is busy while one planet leaves and another one comes.
- **When few people are online, time tells a lot.** One pilot leaves, another appears within a minute, and that happens every evening. Wait a while if it matters to you.
- **What you do yourself.** The same way of writing in the chat, a familiar name, or showing both planets to one friend. The file with all planets says that they belong together, and so does your unlocked phone.

### How does a friend know that it is you?

Your callsign changes at every launch, and anyone may call a planet Solanum. So every planet has [keys of its own](src/umbra/keys.cljs), from the first second and without a question. Old saves get them too.

Get close to a pilot, open the chat and choose **Show my planet**. Their game checks the keys, writes **⌂ Solanum** under your spirit and remembers it. At your next launch it finds you again under the new callsign. **Journey** lists the planets you know, and **Copy my card** gives you a link for friends who are not here.

- **Your callsign gives nothing away.** Until you show the planet, the game sends nothing about it. After that it says [sixteen bytes](src/umbra/passport.cljs) every ten seconds. Only someone who knows your planet can compute them, and they differ at every launch.
- **A name has to be proved.** A friend's game sends random bytes, and yours signs them together with your present callsign. A recording of an old answer is worth nothing, and neither is one made for another pilot. The proof is asked for again every minute.
- **A stolen callsign does not help.** If somebody sends packets under your number, your game takes a new one within a moment, and the planet's name moves with it. The proof also says at which sun you are, so nobody can borrow your number somewhere else.
- **Two planets of one person have nothing in common.** There is no key above the planets, and each flies under a callsign of its own. [What can still give you away](#who-can-tell-that-two-planets-are-mine)
- **Made for the time after today's cryptography.** The signature is [ML-DSA-65](src/umbra/lattice.cljs), a standard of NIST that quantum computers are not known to break. A simulated slow phone signs in a few hundredths of a second. We wrote it ourselves, in 300 lines, because everything has to fit into the file. The [tests](tests/keys.cjs) hold it against the vectors of NIST and against another implementation, byte for byte. No outside expert has reviewed it.

#### What if a phone is lost?

A planet has two keys. The **day key** speaks for it. The **spare key** can do one thing only: put a new day key in the place of the old one. The planet's address never changes.

**Give new keys**, under **Your devices**, makes the old day key worthless to everyone who knows your planet and hears of the change. But the spare key is on every linked device and in every copy, so whoever finds your phone could do the same. **Take the spare key out** moves it into a file of its own and off the devices. Keep that file somewhere else, and only you can give new keys.

**Know the limits.** Showing a planet cannot be taken back. A card shown in flight crosses the open servers, so whoever listens there at that moment may keep it. A link you send to a friend does not. After that its door has a fixed address, so whoever listens at the servers can tell that the same planet is back, and with a recorded card also which one. Someone who has not met you since you changed the keys still believes the old ones, unless they visit your planet: the picture of it brings the latest keys along. The proof says who flies, not what they say: positions and chat lines are not signed, and a false line can stand under your name for a moment before your game notices. New planets that show themselves are remembered twelve at once and then one in three minutes, so that nobody can bury your friends under made-up ones.

#### Who sees your own name?

Your callsign is another one at every launch, so nobody can call you by it. Open **Friends** under **?**, or tap your callsign at the top, and type a name. It goes to nobody yet. Then add people, on that page or in the chat when they are near. They see **Vasyl ⌂ Solanum**, and everybody else still sees the callsign.

- **You add each one by hand.** To know your planet is not enough, because strangers may know it too. Adding is one way: you see their name when they add you.
- **It never crosses the open sky.** The name travels [inside the sealed talk](src/umbra/post.cljs) that carries private messages, and only after the friend's game has signed with the keys of the planet you added. Those who listen at the servers can tell that somebody called there, and not why.
- **It belongs to the planet.** Each planet of yours has [a name and friends of its own](src/umbra/names.cljs), and a new one starts with neither. So a name does not tell anybody that two planets are yours, unless you use the same one for both and somebody knows both.
- **Nobody can wear it.** The name stands before the planet whose keys brought it, with a ⌂ between them. The game takes that mark out of every name that comes in.
- **You can take it back.** Remove a friend, and their game deletes the name. Forget a planet, and yours deletes theirs.

**Know the limits.** What a friend has read, they know, and a changed game can keep it. Both sides need 4.20 or later, and the friend has to know your planet and to have messages switched on. The name goes over when you are both in the game; a node does not carry it. Your linked devices have the same name and friends, and so does the file with all your planets. **Only this planet** has neither.

### How do you visit a friend's planet?

Show your planet to a pilot nearby, or send your card. The one who gets it finds your planet on the map, flies there and docks. Any gate leads there too, also with a load, which stays yours. They see its name, how big and how bright it is, the familiars at work, what still grows on it, the moons, and the first lights of other suns. While you are both in the game, the picture follows within seconds. With a [node](#what-does-a-node-learn) it is there while you sleep, and says how old it is.

- **You decide who comes.** The card holds a guest key besides the address. In flight your game hands it only to pilots who were near when you showed the planet, sealed for each of them, and it tells you how many that were. Under **Journey** you can close the door to all guests, or change the lock and show the planet again to those you still want.
- **The planet signs its own portrait.** Its [day key](#how-does-a-friend-know-that-it-is-you) signs [the picture](src/umbra/visit.cljs) together with the time. Nobody can invent one, touch one up, or pass off an old one to a friend who has seen a newer one.
- **What stays private.** Your exact light is never sent. The glow has five steps and the size is rounded. Armour, flights and the places of your relics are left out. But familiars cost light, so whoever counts them can guess roughly how much you brought home at least.
- **A visit changes nothing.** A guest looks, and [helps in a wave](#how-do-friends-help). They cannot take, leave or move anything, and you are not told who came.
- **Two planets in one square stand apart.** If a friend's planet would touch another one, each guest's map moves it aside a little. Gates still lead there.

**Know the limits.** What a guest has seen, they keep: a closed door hides only what comes later. A guest could pass the guest key on. Near means what the map says, and a changed game can say that it is near, so look who is there before you show the planet. The key passes in flight only if both have 4.14 or later. The card works with 4.10. Somebody who records the handover in flight and owns a quantum computer one day could read it, so for the long run send the card or change the lock. A card made before 4.10 still proves your planet, but does not open the door.

### How do two planets write to each other?

A friend's planet is on your map, and you want to tell them something that is nobody else's business. Open **Messages** (the envelope, the **?** page or the **L** key), choose the planet and write. You can be at different suns. If you are both in the game, it arrives in about a second.

- **Only the two of you can read it.** For [every talk](src/umbra/post.cljs) the two planets agree on a new secret with [X-Wing](src/umbra/wing.cljs). It puts two locks on one door: X25519, tested for many years, and ML-KEM-768, made for the time of quantum computers. Whoever wants to listen has to break both.
- **The writer is proven.** Both sides sign the talk with the [day key](#how-does-a-friend-know-that-it-is-you) of their planet, and the caller also signs whom they mean. A borrowed name, a changed message or a recorded one that is played again does nothing.
- **It waits.** If your friend is away, the message [stays on your device](src/umbra/letters.cljs) and goes out by itself when you are both in the game. If you both use the same [node](#what-does-a-node-learn), a sealed copy waits there, and you can close the game. ✓ means that it is on their device. Whether they have read it, nobody tells you.
- **You decide who writes.** Only a planet that you know can write to you. That includes one that a stranger showed you in flight. It gets three messages until you answer. You can mute it, block it, delete the conversation, or switch messages off for everybody.
- **An old recording stays closed.** Both sides forget the secret when a talk ends, and every copy at a node has a key of its own that is thrown away after use. Somebody who recorded the servers and gets your phone a year later cannot open the old talks with it.
- **Your devices have the same messages.** Linked ones pass them on to each other. **Copy in a file** contains none.

| Who | What they can still tell |
| --- | --- |
| The two public servers | Your network address, that two connections talk, when, and whether little or much was said. If a planet was ever shown in flight, also that this planet was called. Not what was said |
| Anybody who listens there | The same without the network address |
| Others who know your planet | That it is in the game, and that somebody knocked at its door. Not who |
| A node | Your network address, and that some boxes changed. Every message box has the same size |

**Know the limits.** Messages are safe on the way, not from everything:

- **What is on the phone can be read on the phone.** Whoever holds your device unlocked reads the conversations there. Delete what should not stay. Your friend keeps their half.
- **After a loss, give [new keys](#what-if-a-phone-is-lost).** A friend's game stops talking to the lost phone as soon as it hears of them. Until then the finder can read what arrives and write in your name.
- **Linked devices have one lasting key.** Somebody who recorded what they told each other, and later gets into one of them, could read the messages passed on that way. Linking them again makes a new key.
- **A crowd can hold up a new friend.** Whoever knows your planet can knock without a name. If many do, a first message may take long. Friends you have already talked to have a word of their own and get through.
- **Blocked is not said, but it can be guessed.** Your game stays silent. A changed game on the other side might tell silence from absence.
- **No outside expert has reviewed it.** The [tests](tests/wing.cjs) hold X-Wing against the examples of its authors and against another implementation, and [others](tests/letters.cjs) forge, repeat, lose and delay everything. That finds mistakes. It does not prove that none are left.

A message has up to 400 characters, and a conversation keeps the last 100. Both sides need 4.13 or later. **Rooms** for more than two are not here: a room has to agree on who is in it, and it shows its guests to each other. That is another promise than this one.

### What does a node learn?

A node here is a [small program](node/vault.py) that keeps the last sealed copy and nothing before it. It is one Python file without other packages, and a Raspberry Pi is enough. **There is no public one yet, and the game plays the same without.** [How to run one](NODE.md#сховище-копій-vaultpy) (in Ukrainian, the commands speak for themselves).

| It has to know | It cannot know |
| --- | --- |
| The network address you come from | Whose planet it is, its name or address |
| That some box was opened or changed | What is in it: the key never leaves your devices and guests |
| Which boxes one connection opens, also those of several planets of yours and those of two friends who write to each other | Exactly how much is in it: every box has one of two sizes |

- **Nobody can overwrite your copy.** Replacing one takes a password that only your devices can compute. A guest who is faster than you could take an empty box and keep it from you, and then a new lock helps. The node stores no more than its hash.
- **It can lose a copy or show an old one, not a false one.** Your devices keep everything and leave it again. Every guest checks the signature.
- **Nobody gets all of it.** One network address may take a tenth of the lines and of the new boxes a day. For that the node counts addresses in memory, as hashes that it cannot turn back, and forgets them when it stops.
- **It forgets.** It writes no log. A box that nobody opened for 400 days is thrown away. Closing the door empties your box.

### How can two planets owe each other?

You sit in a café and the barista's planet is one you know. You take a coffee and promise it three units. Next week you fix their bicycle, and they cross out three. No bank, no coin and no server of ours: two people keep count, and both sign.

Open **Journey** and choose **Promises** beside a planet you know, or tap it in the chat.

- **Each side signs only what costs it.** A [sheet](src/umbra/ledger.cljs) holds three numbers that can only grow: what I promised you, what you gave back, what I let go. Nobody gains by making one up. An old sheet, a copied one or one that comes late changes nothing, because the greatest number counts.
- **You choose how far you trust.** Nobody may owe you anything until you say how much, planet by planet. A new planet can get 10 units at most. After it has given something back, half of that comes on top, up to 100. What is over your limit does not count, and the game tells you to hand nothing over for it.
- **All planets together have a limit too.** They may owe you 30 units more than they ever gave back, or another number that you pick. So a hundred new planets of one person get no more than three.
- **It works without internet.** One device shows [a code that moves](src/umbra/flicker.cljs), the other [reads it with its camera](src/umbra/eye.cljs). A promise takes about 26 pictures. The camera may miss any of them. A file works as well.
- **Nobody listens in.** Online, two planets agree on a secret with [ML-KEM-768](src/umbra/kem.cljs), a standard of NIST made for the time of quantum computers, and [talk](src/umbra/parley.cljs) under it. The servers and your other friends can tell that somebody called you, not who or why.
- **Two devices of one planet never overwrite each other.** Each writes on a line of its own, and the lines add up. Whoever goes back to an old copy gets the missing sheets from the other side.

**A unit is not money.** It is a count between people who know each other. It cannot be bought or sold, light does not turn into units, and nobody pays you out. What one unit means is between the two of you.

#### Who is worth trusting?

Reputation belongs to a planet, not to a person. We cannot know who sits behind two planets, and [the game promises](#how-does-a-friend-know-that-it-is-you) not to tell. So a new planet weighs nothing, whoever flies it.

It grows from one thing only: what the planet gave back to **you**. Ten units a day count at most, so nobody becomes trustworthy in an afternoon. A planet can also **show what others say about it**. You hear only from planets that gave something back to you, and their word weighs half of that at most. Forty planets that praise each other weigh nothing if you never dealt with any of them.

**We tried to cheat it.** The [tests](tests/promises.cjs) do so on every change. This still gets through:

- **Taking and leaving.** Somebody promises, gets the coffee and never comes back, or comes back as a new planet. You lose up to what you allowed. A patient cheat who gives back 180 units over weeks can then take 100.
- **A creditor who says nothing.** You fixed the bicycle, but only they can cross out your debt. If they do not, your word stands against theirs.
- **A lost book.** If you go back to an old copy, the other side has to bring what is missing. An honest one does so by itself. A dishonest one can keep quiet about what it owes you. Link a second device, or save a copy.
- **A stolen planet.** Whoever holds your file or an unlocked device can promise in your name until you give the planet new keys. Those you met in between may believe them.
- **A friend who lies for others.** Their word can make a stranger look better. It cannot raise the limit for all planets together.

A signed promise cannot be taken back or denied, and the one who holds it can show it to anybody. Games before 4.7 do not understand promises.

## Roadmap

A tick means that it works in v4.22 or that the tool is in this repository. Open items say how far they got.

**The flight**

- [x] A planet of your own from the first second, saved on the device
- [x] The next visit goes on from the exact place you left
- [x] Three rings, richer and riskier toward the sun
- [x] Light carried as a tail, delivered at home, partly stolen on the way
- [x] The tail passes over to the planet light by light, and the light at home is written on it
- [x] Raiders that you can outrun, fight or rob back
- [x] Sun particles, heat, health and four levels of armour
- [x] Familiars that light buys, each with one of five jobs
- [x] Relics as moons of the planet, a picture to share
- [x] Smooth zoom from the spirit to other suns
- [x] Three more suns that you can fly to, each with rules of its own, and a dark between them that takes light
- [x] Rival gatherers who compete for the same light, and rich places to race them for
- [x] Waves that come for the light at home, and familiars that hold them off, each job in its own way
- [x] Waves that you call yourself, in six strengths, with light and familiars at stake and a spirit that shoots
- [x] Nine kinds of enemies, each with its own way to strike and its own weak spot, and butterflies that bring gifts
- [x] A level that every relic and every beaten enemy raises, and a [tree of skills](#what-does-a-level-give) with more to learn than there are places to use it
- [ ] Real players instead of a bot decide whether the jobs, the suns, the waves, the skills and their prizes are balanced. *Next*

**The file**

- [x] One HTML file under 640 KiB, 84,494 bytes free
- [x] A build that needs only Python, checked byte for byte
- [x] Installable web app that plays offline, with updates on the next launch
- [x] The whole planet in one file, for another device or as a backup
- [x] Phone and laptop play the same planet after one scan
- [x] The rules of the game in readable files, changed while you play
- [x] Flight, drawing and everything else changed while you play, from an editor
- [x] A [workshop](DEV.md#change-it-for-your-friends-too) where one host changes the game and friends feel it mid-flight, with the same raiders for all
- [ ] Measure real iPhones, Android phones and Macs: frame time, battery, sound. *Next. So far the engines of Chrome, Safari and Firefox on a server*
- [x] A first flight that shows one thing at a time
- [ ] Watch new players in their first minute. *Next. [How to do it](WATCHING.md)*

**Flying together**

- [x] See everyone who is in the game, on the map and up close, without a code
- [x] Fly to a pilot with one tap, around the heat
- [x] Speech bubbles for pilots nearby, with mute
- [x] [Private messages](#how-do-two-planets-write-to-each-other) between two planets that know each other, sealed for the two of them
- [ ] Rooms for more than two. *Idea. A room has to agree on who is in it, and it shows its guests to each other*
- [ ] Agreement on cargo, theft and health between players who do not trust each other. *Open question, and the key to shared play*
- [x] [Visit a friend's planet](#how-do-you-visit-a-friends-planet), with a node also while the friend is away
- [x] Room for many homes: about 3,800 places in 111 squares of the rim
- [x] [Hold a wave together](#how-do-friends-help) at a friend's planet
- [x] Raiders and gatherers give way to people who fly near you

**A network without an owner**

- [x] A [relay](node/relay.py) that anyone can run, and links between relays
- [x] A [Keeper](node/keeper.py) that remembers the shared sky, and [mirrors](node/sky.py) on a Merkle tree
- [x] A [node](node/vault.py) that keeps the last sealed copy of a planet, so that linked devices need not be open together
- [ ] Our first public relay, Keeper and node for copies. *The code is ready, nothing is deployed*
- [ ] Nodes that find each other without a fixed list. *Idea*
- [ ] Turn our node off, and let two new pilots still meet. *The test for all of the above*

**Between planets**

- [x] Planet keys that survive quantum computers, with new ones for a lost device
- [x] Friends recognise your planet under any callsign, strangers do not
- [x] A name of your own that only the friends you added can see
- [x] Several planets for one person, with travel between them at once, through a gate also with a load, and nobody else sees that they belong together
- [x] Mutual credit: signed promises between two planets, valid without the internet
- [x] Reputation of a planet, from what it gave back to you and to planets you dealt with
- [ ] Debts that go round in a circle close by themselves: you owe me, I owe her, she owes you. *Drafted*
- [ ] Try the moving code between real phones, in a dim café and in the sun. *Next. So far only a simulated camera*
- [ ] A chain of our own. *Idea for later. With few nodes, whoever runs most of them could rewrite history, so signed promises came first*

Light and relics are part of the game and have no money value.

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

**84,494 bytes are left. What would you add?** [Change a rule or the flight itself](DEV.md) and feel it at once, [put a landmark on the map](locations/harbor.json) or make a feature smaller. Write the byte difference in your PR.

| Read next | |
| --- | --- |
| [WATCHING.md](WATCHING.md) | What to ask and what to look for when somebody plays for the first time |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Your first landmark, your own world in a fork |
| [DEV.md](DEV.md) | Changing a running game, by hand or with Claude Code, alone or with friends in it |
| [HOSTING.md](HOSTING.md) | Publishing, mirrors, updates and offline play |
| [NODE.md](NODE.md) · [PROTOCOL.md](PROTOCOL.md) · [AWAKENING.md](AWAKENING.md) | Running a node, relays, packets of 4.x and 3.4, linked devices, planet keys, the planet file, the shared sky of v3.4.0 |

[Fork UMBRA](https://github.com/theaspirational/umbra/fork) · [Releases](https://github.com/theaspirational/umbra/releases) · [MPL-2.0](LICENSE) · CLIPS: [MIT No Attribution](engine/CLIPS-LICENSE.txt)
