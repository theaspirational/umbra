# The workbench: change the rules while you play

```sh
python3 dev.py
```

It opens the game on your own computer. Every number and decision of the game is in [`rules/*.clp`](rules). Save one of those files, and the open game follows at once: same place, same cargo, same raiders behind you. Nothing to install: Python runs the workbench, the browser runs the game.

This planet is a separate one. Your real planet is not touched, and other pilots do not see the experiment.

## Two ways to change a rule

**In an editor.** Open `rules/raiders.clp`, change `(share 0.35)` to `(share 0.5)`, save.

**From a second terminal.** This is also the way for Claude Code or any other tool.

```sh
python3 dev.py set raiders theft share 0.5        # one number: file, fact, slot, value
python3 dev.py set sun armour level=0 costs 40    # level=0 picks one fact of several
python3 dev.py rule '(defrule generous (road) (pilot (load 0) (trips 0)) => (assert (say (text "Welcome"))))'
python3 dev.py rule '(undefrule generous)'
python3 dev.py undo
```

`rule` replaces a piece with the same name in the file where it stands. A new one goes to `rules/mine.clp`.

If a rule is wrong, the last good set stays in force. The file, the line and the reason appear in the terminal and at the top of the game. `rule` and `set` do not even write the file in that case. A rule that goes round in circles is stopped after 1,000 firings, and the set before it comes back.

## Start where it matters

`python3 dev.py place raid`, or click the line at the top of the game.

| Place | |
| --- | --- |
| `raid` | 150 light on the way and a raider 600 units behind |
| `middle` | Middle Ring with 60 light |
| `heat` | just outside the heat line, no armour, 90 light |
| `sun` | the same with full armour and 200 light |
| `rich` | at home with 3,000 light and no armour |
| `home`, `rim` | the beginning, and the edge of the galaxy |
| `again` | the last one once more |

## Compare how two sets feel

```sh
python3 dev.py save calm
python3 dev.py save wild
python3 dev.py use calm
```

Sets live in `.dev/`, which Git ignores. `use` writes the set into `rules/`.

## Look inside

```sh
python3 dev.py state       # where the spirit is, its load, health, raiders
python3 dev.py last        # the last facts the game put down, by question, and the answers
python3 dev.py tables      # all numbers in force
python3 dev.py ask '(square (depth 0.5) (own 0))'      # facts in, facts out
python3 dev.py say '(ppdefrule raider-steals)'         # any CLIPS expression, also (rules), (facts), (matches raider-comes)
python3 dev.py js 'cargo = 300'                        # any JavaScript inside the game
python3 dev.py check                                   # do the files load?
```

With no workbench running, `rule`, `set`, `check`, `ask`, `say`, `tables` and `js` still work. Node.js then plays the part of the browser.

## What kind of change does what

| You change | The open game |
| --- | --- |
| `rules/*.clp` | takes the new set at once |
| `client/*`, `dev/page.js`, `engine/clips.wasm`, `locations/*.json` | reloads and goes on from the same place with the same load and raiders |
| `build.py`, `dev.py` | nothing: start `dev.py` again |

When you like the result, `python3 build.py` puts it into `universe.html`.

## Notes for Claude Code

1. Ask the player to run `python3 dev.py`, or start it with `--quiet` if they asked you to.
2. Read the rule file before you change it. The comment beside each slot says what the number means.
3. Change one thing at a time with `set` or `rule`, then `place again`, and ask how it feels.
4. A new rule answers with one `assert` and changes nothing else. It must not depend on which rule fires first, so never write `(not (...))` about a fact that another rule asserts.
5. `state` and `last` show what happened. `undo` takes one step back.
6. Before a commit: `python3 dev.py check`, `python3 build.py`, `python3 check.py`.

## Protocol for other tools

While the workbench runs, `.dev/session.json` holds `{"port":8765,"token":"…"}`. Send `POST http://127.0.0.1:<port>/do` with the header `X-Umbra: <token>` and one JSON object. The answer is `{"ok":true,"value":…}` or `{"ok":false,"error":"…"}`.

| Object | Value |
| --- | --- |
| `{"do":"rule","text":"(defrule …)"}` | `{"changed":["added …"]}` |
| `{"do":"set","words":["raiders","theft","share","0.5"]}` | the same |
| `{"do":"ask","facts":"(road …)\n(pilot …)"}` | `{"facts":[["name",{"slot":1}]],"fired":1,"stopped":false,"printed":""}` |
| `{"do":"say","text":"(facts)"}` | text |
| `{"do":"js","text":"cargo"}` | the value as JSON |
| `{"do":"state"}`, `last`, `tables`, `undo`, `check`, `sets` | |
| `{"do":"place","name":"raid"}`, `save`, `use` | |

`js` runs inside the game and sees all of its variables. A language that compiles to JavaScript, such as ClojureScript, can use it as the far end of its REPL without adding anything to the game.

The server listens on 127.0.0.1 only. It refuses a request without the token, from another origin or for another host name. The page's half is [`dev/page.js`](dev/page.js), and `check.py` fails the build if any of it gets into `universe.html`.
