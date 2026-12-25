# The workbench: change the game while you play

```sh
python3 dev.py
```

It opens the game on your own computer, and the open game takes every change at once: same place, same cargo, same raiders behind you.

- **Rules** live in [`rules/*.clp`](rules): every number and decision.
- **Code** lives in [`src/umbra`](src/umbra): flight, drawing, creatures, sound, everything else. It is ClojureScript.

It needs Python 3.10+ and Java 11 or newer. On a Mac: `brew install openjdk`. The first start fetches the ClojureScript compiler, 29 MB, from Maven Central and checks it by hash. Nothing of the workbench gets into the published game.

This planet is a separate one. Your real planet is not touched, and other pilots do not see the experiment.

## Change the code in flight

**Save a file.** Open `src/umbra/flight.cljs`, change `steer`, save. About a second later the flight goes on with the new function. All state sits in [`state.cljs`](src/umbra/state.cljs) and survives. If the file has a mistake, the old code stays in force, and the place and the reason appear in the terminal and at the top of the game.

**Or send one form from your editor.** It runs in the open game in about a tenth of a second, and nothing has to be saved.

| Editor | How to connect |
| --- | --- |
| VS Code or Cursor with [Calva](https://calva.io) | Start `dev.py`. Run **Calva: Connect to a Running REPL Server, not in Project**, or **in Project** if it asks for none. The settings are in [`.vscode`](.vscode/settings.json). Then **Alt+Enter** evaluates the form around the cursor |
| Emacs with CIDER | `cider-connect-clj` to the port in `.nrepl-port`, then evaluate `(umbra.dev/cljs)` in the REPL buffer |
| Anything that speaks nREPL | The port is in `.nrepl-port`. A session starts in Clojure, `(umbra.dev/cljs)` moves it into the game |
| No editor | `python3 dev.py repl`, or `python3 dev.py eval '(set! cargo 300)'` |

Things to try in `python3 dev.py repl`:

```clojure
(set! cargo 300)                       ; a tail of light behind you
(place "raid")                         ; a raider 600 metres behind
(situation)                            ; where the spirit is, its load, health, raiders
(put! me vx 0, vy -900)                ; a kick upwards
(in-ns 'umbra.canvas)                  ; into a file, to replace its functions
(defn flare [& _])                     ; no more glow around things
```

A form that you evaluate changes the open game, not the file. A reload of the page brings back what the files say.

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
| `swarm` | at home with 41 familiars, eight in each job |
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
python3 dev.py ask '(team (job guard) (size 10))'           # facts in, facts out
python3 dev.py say '(ppdefrule raider-steals)'         # any CLIPS expression, also (rules), (facts), (matches raider-comes)
python3 dev.py eval '(keys rules/law)'                 # any ClojureScript inside the game
python3 dev.py js 'innerWidth'                         # any JavaScript in the page
python3 dev.py check                                   # do the files load?
```

With no workbench running, `rule`, `set`, `check`, `ask`, `say`, `tables` and `js` still work. Node.js then plays the part of the browser, and Java compiles the game once.

## What kind of change does what

| You change | The open game |
| --- | --- |
| `rules/*.clp` | takes the new set at once |
| `src/umbra/**`, `dev/umbra/bench.cljs` | takes the new functions within about a second |
| `client/shell.html.in`, `engine/clips.wasm`, `locations/*.json` | reloads and goes on from the same place with the same load and raiders |
| `*.py`, `dev/umbra/*.clj` | nothing: start `dev.py` again |

When you like the result: `python3 build.py` puts new rules into `universe.html`, and `python3 cljs.py` compiles new code into it first.

## Notes for Claude Code

1. Ask the player to run `python3 dev.py`, or start it with `--quiet` if they asked you to.
2. Read the rule file before you change it. The comment beside each slot says what the number means.
3. Change one thing at a time with `set`, `rule` or `eval`, then `place again`, and ask how it feels. Write code that worked into its file.
4. A new rule answers with one `assert` and changes nothing else. It must not depend on which rule fires first, so never write `(not (...))` about a fact that another rule asserts.
5. `state` and `last` show what happened. `undo` takes one step back.
6. Before a commit: `python3 dev.py check`, `python3 cljs.py`, `python3 check.py`.

## Protocol for other tools

While the workbench runs, `.dev/session.json` holds `{"port":8765,"token":"…"}`. Send `POST http://127.0.0.1:<port>/do` with the header `X-Umbra: <token>` and one JSON object. The answer is `{"ok":true,"value":…}` or `{"ok":false,"error":"…"}`.

| Object | Value |
| --- | --- |
| `{"do":"rule","text":"(defrule …)"}` | `{"changed":["added …"]}` |
| `{"do":"set","words":["raiders","theft","share","0.5"]}` | the same |
| `{"do":"ask","facts":"(road …)\n(pilot …)"}` | `{"facts":[["name",{"slot":1}]],"fired":1,"stopped":false,"printed":""}` |
| `{"do":"say","text":"(facts)"}` | text |
| `{"do":"js","text":"umbra.state.cargo"}` | the value as JSON |
| `{"do":"state"}`, `last`, `tables`, `undo`, `check`, `sets` | |
| `{"do":"place","name":"raid"}`, `save`, `use` | |

`js` runs in the page. The names of the game are there by namespace: `umbra.state.cargo`, `umbra.flight.flight`. For ClojureScript, talk nREPL to the port in `.nrepl-port`.

The server listens on 127.0.0.1 only. It refuses a request without the token, from another origin or for another host name. The REPL listens there too, without a token, as nREPL servers do: any program on your computer can use it while `dev.py` runs, a web page cannot. The page's half is [`bench.cljs`](dev/umbra/bench.cljs), the other half [`dev.clj`](dev/umbra/dev.clj) and [`nrepl.clj`](dev/umbra/nrepl.clj). `check.py` fails the build if any of it gets into `universe.html`.
