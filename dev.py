#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""A workbench: the open game takes every change of its rules and its code at once.

  python3 dev.py                    start it and play, Ctrl+C stops it
  python3 dev.py repl               ClojureScript inside the running game
  python3 dev.py eval '(set! cargo 300)'        one form of it
  python3 dev.py rule '(defrule …)' add or replace one piece, in its file
  python3 dev.py set raiders theft share 0.5    change one number
  python3 dev.py undo               take the last change back
  python3 dev.py place raid         begin at: home rich rim middle raid heat sun
                                dusk pulse hollow dark again
  python3 dev.py state | last | tables          what is going on
  python3 dev.py ask '(team (job guard) (size 10))'    facts in, facts out
  python3 dev.py say '(facts)'      any CLIPS expression
  python3 dev.py js 'innerWidth'    any JavaScript in the page
  python3 dev.py save bold | use bold | sets    named sets of rules
  python3 dev.py check              do the rule files load?
  python3 dev.py workshop           friends fly along and get every change: --link, --new
  python3 dev.py guests | invite https://…      who is there, and the whole link for your own page

Without a running workbench, check, ask, say, js and tables run in Node.
The files are the truth: an editor works as well as these commands. For the
rules that is rules/*.clp, for flight, drawing and the rest src/umbra.
DEV.md describes the protocol for other tools.
"""
import html
import http.server
import json
import os
import queue
import re
import secrets
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.request
import webbrowser
import zlib
import base64
from pathlib import Path

import build
import cljs
import workshop

ROOT = build.ROOT
HOME = ROOT/'.dev'
SESSION = HOME/'session.json'
LIVE = HOME/'live'               # the game compiled for the workbench
EDITORS = ROOT/'.nrepl-port'     # where editors look for a REPL
PIECE = re.compile(r'\(\s*(def[a-z]+)\s+([^\s()";]+)')


# ---------- the rule files ----------
def files():
    return build.rules()


def path(name):
    return ROOT/'rules'/(build.slug(name)+'.clp')


def write(new):
    """Put a whole set into rules/. The licence line stays on every file."""
    for name, text in new.items():
        if files().get(name) != text:
            path(name).write_text('; SPDX-License-Identifier: MPL-2.0\n'+text+'\n', encoding='utf-8')
    for name in set(files()) - set(new):
        path(name).unlink()


def pieces(text):
    """(kind, name, start, end) of every top-level piece."""
    found, depth, start = [], 0, 0
    for m in re.finditer(r';[^\n]*|"(?:\\.|[^"\\])*"|[()]', text, re.S):
        if m[0] == '(':
            if not depth:
                start = m.start()
            depth += 1
        elif m[0] == ')':
            depth -= 1
            if depth < 0:
                raise ValueError('One ) too many')
            if not depth:
                head = PIECE.match(text, start)
                found.append((head[1] if head else '', head[2] if head else '', start, m.end()))
    if depth:
        raise ValueError('A ( is never closed')
    return found


def with_rule(old, text, name=None):
    """The set with these pieces put in place of the ones they are named after."""
    new = dict(old)
    for kind, piece, a, b in pieces(text):
        code = text[a:b]
        gone = re.match(r'\(\s*undefrule\s+([^\s()]+)\s*\)', code)
        if not kind and not gone:
            raise ValueError('Expected (defrule …), (deffacts …), (deftemplate …) or (undefrule …)')
        want = ('defrule', gone[1]) if gone else (kind, piece)
        for f, body in new.items():
            hit = [p for p in pieces(body) if p[:2] == want]
            if hit:
                new[f] = body[:hit[0][2]] + ('' if gone else code) + body[hit[0][3]:]
                break
        else:
            if gone:
                raise ValueError('There is no rule '+gone[1])
            f = name or 'mine'
            new[f] = (new.get(f, '')+'\n\n'+code).strip()
    return new


def with_number(old, words):
    """set <file> <fact> [<slot>=<value> to choose one] <slot> <value>"""
    if len(words) < 4:
        raise ValueError('set FILE FACT [SLOT=VALUE] SLOT VALUE, such as: set sun armour level=0 costs 40')
    name, fact, *which, slot, value = words
    if name not in old:
        raise ValueError('There is no rules/'+name+'.clp')
    if not re.fullmatch(r'-?\d+(\.\d+)?', value):
        raise ValueError(value+' is not a number')
    hits = []
    for kind, _, a, b in pieces(old[name]):
        if kind != 'deffacts':
            continue
        for m in re.compile(r'\('+re.escape(fact)+r'((?:\s*\([^()]*\))+)\s*\)').finditer(old[name], a, b):
            slots = dict(re.findall(r'\(\s*(\S+)\s+([^()]*?)\s*\)', m[1]))
            if all(slots.get(w.partition('=')[0]) == w.partition('=')[2] for w in which):
                hits.append(m)
    if len(hits) != 1:
        raise ValueError(f'{len(hits)} facts fit ({fact} …) in rules/{name}.clp'+('' if not hits else '. Choose one with SLOT=VALUE'))
    m, count = hits[0], 0
    changed, count = re.subn(r'\(\s*'+re.escape(slot)+r'\s+[^()]*\)', f'({slot} {value})', m[0])
    if count != 1:
        raise ValueError(f'({fact} …) has no slot {slot}')
    return {**old, name: old[name][:m.start()]+changed+old[name][m.end():]}


def published():
    """The rules inside universe.html: a set that is known to load."""
    game = (ROOT/'universe.html').read_text(encoding='utf-8')
    js = zlib.decompress(base64.b64decode(re.search("const packed='([^']+)'", game)[1])).decode()
    return json.JSONDecoder().raw_decode(js, js.index('RULES=')+len('RULES='))[0]


def page(rules_text, live, token='', room=None):
    """The game in many small files, so that each can be replaced in flight."""
    shell = build.render(code=' ')
    world = build.metadata()['world']
    engine = base64.b64encode((ROOT/'engine/clips.wasm').read_bytes()).decode()
    constants = build.constants(world, rules_text).replace('</', '<\\/')
    solo = "" if room else "try{localStorage.setItem('umbra/p3/'+WORLD+'/solo','1')}catch{} // other pilots are no part of an experiment"
    head = f"""<script>
const UMBRA={json.dumps({'token': token, 'live': live, 'servers': room and room.servers})},WORLD='{room.world if room else world+'-dev'}',EDITION='{build.metadata()['version']}';
{constants}
let CLIPS=null;
try{{CLIPS=new WebAssembly.Instance(new WebAssembly.Module(Uint8Array.from(atob('{engine}'),s=>s.charCodeAt(0))),{{}}).exports}}catch{{}}
{solo}
var CLOSURE_BASE_PATH=UMBRA.live+'goog/';
</script>
<script src="{live}goog/base.js"></script>
<script src="{live}goog/deps.js"></script>
<script src="{live}cljs_deps.js"></script>
<script>goog.require('umbra.bench')</script>
<script>umbra.bench.start()</script>
"""
    return shell[:shell.rindex('<script>')]+head+shell[shell.rindex('</script>')+len('</script>\n'):]


def sources():
    return {p.relative_to(ROOT).as_posix(): p.read_text(encoding='utf-8') for p in sorted((ROOT/'src').rglob('*.clj*'))}


# ---------- without a browser ----------
def alone(order):
    node = shutil.which('node')
    if not node:
        raise ValueError('Open the game first (python3 dev.py), or install Node.js to work without it')
    if not java_runs():
        cljs.live()
    with tempfile.TemporaryDirectory() as d:
        html = Path(d)/'dev.html'
        html.write_text(page(published(), LIVE.as_posix()+'/'), encoding='utf-8')
        done = subprocess.run([node, ROOT/'dev/alone.cjs', html], input=json.dumps({'files': files(), **order}),
                              capture_output=True, text=True, encoding='utf-8')
    if done.returncode:
        raise ValueError(done.stderr.strip()[-600:])
    return json.loads(done.stdout)


def java_runs():
    """Somebody else keeps the compiled code fresh already."""
    return SESSION.is_file() and '"repl"' in SESSION.read_text()


# ---------- the server ----------
class Bench:
    def __init__(self, port, room=None):
        self.token = secrets.token_urlsafe(24)
        self.pages, self.waiting, self.past = {}, {}, []
        self.good = published()     # what a freshly opened page starts with
        self.seen = files()         # what the files held when last looked at
        self.trouble = self.last = ''
        self.count = 0
        self.closing = False
        self.forms = []             # definitions from the REPL that no file has yet
        self.lock = threading.RLock()
        self.server = http.server.ThreadingHTTPServer(('127.0.0.1', port), self.handler())
        self.server.daemon_threads = True
        self.port = self.server.server_port
        self.url = f'http://127.0.0.1:{self.port}/?t={self.token}'
        self.live = f'/live/{self.token}/'
        self.compiled = threading.Event()   # the code worked once, so there is something to play
        self.compiler = None
        self.sources = sources()    # the code that is in force, as text
        self.room = room and workshop.Workshop(self, note, **room)
        self.mouth = threading.Lock()

    def page(self):
        if self.compiled.is_set() and (not self.room or self.room.world):
            return page(self.good, self.live, self.token, self.room)
        return ('<meta http-equiv="refresh" content="1"><body style="background:#03060e;color:#cfe3ff;font:15px/1.5 ui-monospace,monospace">'
                '<pre>'+html.escape(self.trouble or 'Compiling the game. The first time takes about 20 seconds.'))

    def compile(self, done):
        """The Java side: it compiles what changes and runs the REPL."""
        self.compiler = subprocess.Popen(cljs.command('-m', 'umbra.dev'), cwd=ROOT, stdin=subprocess.PIPE, text=True)
        self.to_java({'port': self.port, 'token': self.token, 'workshop': self.room and self.room.config})
        self.done = done
        if self.compiler.wait() and not self.closing:
            note('The compiler stopped. Start dev.py again', False)

    def to_java(self, words):
        try:
            with self.mouth:
                self.compiler.stdin.write(json.dumps(words)+'\n')
                self.compiler.stdin.flush()
        except (OSError, ValueError):
            pass                    # it stopped, and compile() says so

    def tell(self, order):
        """Send one order to the open page and wait for its answer."""
        with self.lock:
            if not self.pages:
                raise LookupError('no page')
            self.count += 1
            box = self.waiting[self.count] = queue.Queue()
            order = {**order, 'id': self.count}
            *others, latest = self.pages.values()
            latest.put(order)
            if order['do'] in ('rules', 'code', 'eval'):
                for other in others:
                    other.put({**order, 'id': 0})
        try:
            return box.get(timeout=15)
        except queue.Empty:
            raise ValueError('The game did not answer. Is its tab in front?') from None
        finally:
            self.waiting.pop(order['id'], None)

    def judge(self, new):
        """Let the game try a set. The files are written only if it works."""
        try:
            answer = self.tell({'do': 'rules', 'files': new})
        except LookupError:
            answer = alone({'do': 'rules', 'files': new})
        self.trouble = '' if answer['ok'] else answer['error']
        if answer['ok']:
            if self.room and new != self.good:
                self.room.change(', '.join(answer['value']['changed']), rules=new)
            self.good = new
        return answer

    def change(self, new):
        with self.lock:
            old = files()
            if new == old:
                return {'ok': True, 'value': {'changed': []}}
        answer = self.judge(new)
        if answer['ok']:
            with self.lock:
                self.past.append(('rules', old))
                write(new)
                self.seen = files()
            note(', '.join(answer['value']['changed']))
        return answer

    def do(self, order):
        what = order.get('do')
        if what == 'rule':
            return self.change(with_rule(files(), order['text'], order.get('file')))
        if what == 'set':
            return self.change(with_number(files(), order['words']))
        if what == 'undo':
            if sources() != self.sources:
                return self.restore(self.sources)   # only leave the text behind that never worked
            while self.past:
                kind, back = self.past.pop()
                if kind == 'code':
                    return self.restore(back)
                if kind == 'form':
                    return self.forget(back)
                depth = len(self.past)
                answer = self.change(back) if back != files() else {'ok': False}
                del self.past[depth:]   # an undo is not a change to come back to
                if answer['ok']:
                    return answer       # a set that never worked is passed over
            raise ValueError('Nothing to undo since the start')
        if what == 'check':
            return self.judge(files())
        if what in ('code', 'trouble', 'ready'):
            return self.from_compiler(what, order)
        if what in ('room', 'guest', 'line', 'guests', 'invite'):
            return self.from_room(what, order)
        if what in ('save', 'use', 'sets'):
            return named(order, self.change)
        try:
            answer = self.tell(order)
        except LookupError:
            if what == 'eval':
                raise ValueError('No game is open. Open '+self.url) from None
            answer = alone(order)
        if self.trouble:
            answer['trouble'] = self.trouble
        if what == 'eval' and answer['ok'] and order.get('share'):
            self.shared(order)
        return answer

    def restore(self, old):
        """The code as it was. The compiler sees the files change and does the rest."""
        now, aside = sources(), HOME/'undone'/time.strftime('%H%M%S')
        names = [name for name in {**old, **now} if old.get(name) != now.get(name)]
        for name in names:
            if name in now:         # what an undo takes away can still be looked at
                (aside/name).parent.mkdir(parents=True, exist_ok=True)
                (aside/name).write_text(now[name], encoding='utf-8')
            if name in old:
                (ROOT/name).write_text(old[name], encoding='utf-8')
            else:
                (ROOT/name).unlink()
        self.sources = old
        note('back: '+', '.join(names)+f'. The text it replaced is in {aside.relative_to(ROOT)}')
        return {'ok': True, 'value': {'changed': names}}

    def shared(self, order):
        """A form from the REPL that the friends get too."""
        if self.room and order['share'] == 'once':
            self.room.change('something for everyone', once=order['text'])
        elif order['share'] == 'kept':
            form = (order['text'], order['file'])
            self.past.append(('form', form))
            self.forms.append(form)
            if self.room:
                name = re.search(r'\bumbra(?:\.\w+)+(?= = )', order['text'])
                self.room.change(name[0].removeprefix('umbra.') if name else 'a definition', form=form)

    def forget(self, form):
        """A definition from the REPL is gone: its file is loaded again, then the others that came after it."""
        if form not in self.forms:
            return self.do({'do': 'undo'})      # the file was saved since, and took its place
        self.forms.reverse()
        self.forms.remove(form)
        self.forms.reverse()
        try:
            answer = self.tell({'do': 'code', 'changed': [form[1]]})
            for text, file in self.forms:
                if file == form[1]:
                    self.tell({'do': 'eval', 'text': text})
        except LookupError:
            answer = {'ok': True, 'value': {'loaded': []}}
        if self.room:
            self.room.drop_waiting(form)
            self.room.change('one step back', drop=form)
        return answer

    def from_room(self, what, order):
        if not self.room:
            raise ValueError('No workshop is open: python3 dev.py workshop')
        if what == 'room':
            self.room.room(order['code'], order['print'])
        elif what == 'guest':
            self.room.hear(order['text'])
        elif what == 'line':
            self.room.line(order['server'], order['up'])
        elif what == 'guests':
            return {'ok': True, 'value': self.room.list() or 'Nobody else yet'}
        elif what == 'invite':
            return {'ok': True, 'value': self.room.invite(order['at'])}
        return {'ok': True}

    def show_friends(self, text):
        for page in list(self.pages.values()):
            page.put({'do': 'friends', 'text': text, 'id': 0})

    def show_trouble(self, text):
        self.trouble = text
        for page in list(self.pages.values()):
            page.put({'do': 'trouble', 'text': text, 'id': 0})

    def from_compiler(self, what, order):
        if what == 'ready':
            SESSION.write_text(json.dumps({'port': self.port, 'token': self.token, 'repl': order['repl']}))
            EDITORS.write_text(str(order['repl']))
            self.done()
            if self.room and self.compiled.is_set():
                threading.Thread(target=self.welcome, daemon=True).start()
            return {'ok': True}
        if what == 'trouble':
            self.trouble = order['text']
            note(self.trouble, False)
            self.show_trouble(self.trouble)
            return {'ok': True}
        self.trouble = ''
        self.last = ''
        fresh = not self.compiled.is_set()
        self.compiled.set()
        if fresh or not order['changed']:
            return {'ok': True}
        try:
            answer = self.tell(order)
            note(', '.join(order['changed']) if answer['ok'] else answer['error'], answer['ok'])
        except LookupError:
            answer = {'ok': True}
        if answer['ok']:
            now = sources()
            if not self.room:
                self.flown(now)
            self.forms = [f for f in self.forms if f[1] not in order['changed']]
            if self.room:
                self.room.change(', '.join(re.sub(r'^umbra/|\.js$', '', f) for f in order['changed']), files=(workshop.compiled(), now))
        return answer

    def flown(self, now):
        """This code works. In a workshop that means it flew for a moment too."""
        if now != self.sources:
            self.past.append(('code', self.sources))
            self.sources = now

    def welcome(self):
        try:
            while not self.room.code:
                time.sleep(.05)
            self.room.begin(self.good)
            if self.good != files():
                self.judge(files())
        except (OSError, ValueError, KeyError) as e:
            note('The workshop did not open: '+str(e), False)

    def watch(self):
        code, last = self.code(), None
        while True:
            time.sleep(.1)
            try:
                now = files()
                if now != self.seen and now == last:    # an editor may still be writing
                    with self.lock:
                        old, self.seen = self.seen, now
                        self.past.append(('rules', old))
                    answer = self.judge(now)
                    note(', '.join(answer['value']['changed']) if answer['ok'] else answer['error'], answer['ok'])
                last = now
                if self.code() != code:
                    code = self.code()
                    note('the page reloads and goes on where it was')
                    for page in list(self.pages.values()):
                        page.put({'do': 'reload'})
            except (OSError, ValueError, LookupError) as e:
                note(str(e), False)

    @staticmethod
    def code():
        return [(p.name, p.stat().st_mtime_ns) for d, g in (('client', '*.in'), ('engine', '*.wasm'), ('locations', '*.json')) for p in sorted((ROOT/d).glob(g))]

    def handler(bench):
        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *a):
                pass

            def allowed(self, given=''):
                own = (f'127.0.0.1:{bench.port}', f'localhost:{bench.port}')
                origin = self.headers.get('Origin')
                given = given or self.headers.get('X-Umbra') or (re.search(r'[?&]t=([\w-]+)', self.path) or ['', ''])[1]
                return (self.headers.get('Host') in own and (origin is None or origin in ['http://'+h for h in own])
                        and secrets.compare_digest(given.encode(), bench.token.encode()))

            def send(self, body, kind='application/json', status=200):
                data = body if isinstance(body, bytes) else (body if isinstance(body, str) else json.dumps(body)).encode()
                self.send_response(status)
                for k, v in (('Content-Type', kind+'; charset=utf-8'), ('Content-Length', str(len(data))),
                             ('Cache-Control', 'no-store'), ('X-Frame-Options', 'DENY'), ('Referrer-Policy', 'no-referrer')):
                    self.send_header(k, v)
                self.end_headers()
                self.wfile.write(data)

            def compiled(self, name):
                """A file of the compiled game. The address itself holds the token."""
                file = (LIVE/name).resolve()
                if not file.is_relative_to(LIVE.resolve()) or not file.is_file():
                    return self.send('Not here', 'text/plain', 404)
                self.send(file.read_bytes(), 'text/javascript' if file.suffix == '.js' else 'text/plain')

            def do_GET(self):
                where = self.path.partition('?')[0]
                if where.startswith('/live/'):
                    token, _, name = where[len('/live/'):].partition('/')
                    if self.allowed(token):
                        return self.compiled(name)
                if not self.allowed():
                    return self.send('Open the address that dev.py printed.', 'text/plain', 403)
                try:
                    if where == '/':
                        self.send(bench.page(), 'text/html')
                    elif where == '/events':
                        self.events()
                    else:
                        self.send('Not here', 'text/plain', 404)
                except (ValueError, OSError) as e:
                    self.send(str(e), 'text/plain', 500)

            def events(self):
                self.send_response(200)
                self.send_header('Content-Type', 'text/event-stream')
                self.send_header('Cache-Control', 'no-store')
                self.end_headers()
                line = queue.Queue()
                line.put({'do': 'rules', 'files': files(), 'id': 0})
                for text, _ in bench.forms:
                    line.put({'do': 'eval', 'text': text, 'id': 0})
                name = (re.search(r'[?&]p=(\w+)', self.path) or ['', secrets.token_hex(4)])[1]
                bench.pages[name] = line
                if bench.room and bench.room.open:
                    bench.room.show()
                note('game connected')
                try:
                    while True:
                        try:
                            data = json.dumps(line.get(timeout=5))
                        except queue.Empty:
                            data = ''
                        self.wfile.write((f'data: {data}\n\n' if data else ': still here\n\n').encode())
                        self.wfile.flush()
                except OSError:
                    pass
                finally:
                    bench.pages.pop(name, None)

            def do_POST(self):
                if not self.allowed():
                    return self.send({'ok': False, 'error': 'Wrong token or origin'}, status=403)
                size = int(self.headers.get('Content-Length') or 0)
                if size > 5_000_000:
                    return self.send({'ok': False, 'error': 'Too long'}, status=413)
                try:
                    order = json.loads(self.rfile.read(size))
                    if self.path == '/answer':
                        if 'bye' in order:
                            bench.pages.pop(order['bye'], None)
                        elif 'trouble' in order:
                            if order['trouble'] != bench.last:  # it may come with every frame
                                note(order['trouble'], False)
                            bench.trouble = bench.last = order['trouble']
                        elif order.get('id') == 0:
                            bench.trouble = order.get('error', '')
                            if bench.trouble:
                                note(bench.trouble, False)
                        elif order.get('id') in bench.waiting:
                            bench.waiting[order.pop('id')].put(order)
                        return self.send({'ok': True})
                    if self.path == '/do':
                        return self.send(bench.do(order))
                    self.send({'ok': False, 'error': 'Not here'}, status=404)
                except (ValueError, KeyError, TypeError, OSError) as e:
                    self.send({'ok': False, 'error': str(e)})
        return Handler


def named(order, change):
    """Whole sets of rules under a name, to compare how they feel."""
    place = HOME/'sets'
    if order['do'] == 'sets':
        return {'ok': True, 'value': sorted(p.stem for p in place.glob('*.json'))}
    f = place/(build.slug(order['name'])+'.json')
    if order['do'] == 'save':
        place.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps(files(), indent=1, ensure_ascii=False), encoding='utf-8')
        return {'ok': True, 'value': 'saved '+f.stem}
    if not f.is_file():
        raise ValueError('There is no set '+f.stem)
    return change(json.loads(f.read_text(encoding='utf-8')))


def note(text, fine=True):
    print(time.strftime('%H:%M:%S ')+('✓ ' if fine else '✕ ')+(text or 'nothing changed')+'\n', end='', flush=True)


def serve(port, show, room=None):
    cljs.java()                     # says how to get Java if there is none
    bench = Bench(port, room)
    HOME.mkdir(exist_ok=True)
    SESSION.write_text('')
    os.chmod(SESSION, 0o600)
    SESSION.write_text(json.dumps({'port': bench.port, 'token': bench.token}))

    def ready():
        note('compiled')
        if show:
            webbrowser.open(bench.url)
    threading.Thread(target=bench.watch, daemon=True).start()
    threading.Thread(target=bench.compile, args=(ready,), daemon=True).start()
    print('Play here:', bench.url, """
"""+('This planet is a separate one, for this workshop.' if room else 'This planet is a separate one, and other pilots do not see it.')+"""
Edit src/umbra or rules/*.clp and save. In a second terminal: python3 dev.py repl
Compiling the game. The first time takes about 20 seconds.
""", flush=True)
    signal.signal(signal.SIGTERM, signal.default_int_handler)
    try:
        bench.server.serve_forever()
    except KeyboardInterrupt:
        print()
    finally:
        bench.closing = True
        if bench.room:
            bench.room.close()
        if bench.compiler:
            bench.compiler.stdin.close()
            bench.compiler.wait(10)
        for file in (SESSION, EDITORS):
            file.unlink(missing_ok=True)


# ---------- the REPL in a terminal ----------
def bencode(v):
    if isinstance(v, int):
        return b'i%de' % v
    if isinstance(v, str):
        return b'%d:' % len(v.encode())+v.encode()
    return b'd'+b''.join(bencode(k)+bencode(v[k]) for k in sorted(v))+b'e'


def bdecode(f):
    c = f.read(1)
    if c == b'i':
        return int(b''.join(iter(lambda: f.read(1), b'e')))
    if c in (b'l', b'd'):
        items = []
        while f.peek(1)[:1] != b'e':
            items.append(bdecode(f))
        f.read(1)
        return items if c == b'l' else dict(zip(items[::2], items[1::2]))
    if not c:
        raise ValueError('dev.py was stopped')
    return f.read(int(c+b''.join(iter(lambda: f.read(1), b':')))).decode()


class Repl:
    """ClojureScript in the running game, over the same door that editors use."""
    def __init__(self):
        try:
            port = json.loads(SESSION.read_text())['repl']
            self.line = socket.create_connection(('127.0.0.1', port))
        except (OSError, ValueError, KeyError):
            raise ValueError('Start the game first: python3 dev.py') from None
        self.answers = self.line.makefile('rb')
        self.line.sendall(bencode({'op': 'clone', 'session': '0'}))     # session 0 talks to the game
        self.session = bdecode(self.answers)['new-session']
        self.space = 'umbra.bench'

    def __call__(self, code):
        fine = True
        self.line.sendall(bencode({'op': 'eval', 'id': '1', 'session': self.session, 'code': code}))
        while True:
            r = bdecode(self.answers)
            print(r.get('out', '')+(r['value']+'\n' if 'value' in r else ''), end='', flush=True)
            print(r.get('err', ''), end='', file=sys.stderr, flush=True)
            self.space = r.get('ns', self.space)
            fine = fine and 'ex' not in r
            if 'done' in r.get('status', []):
                return fine


def whole(code):
    """Is every bracket closed? Strings, characters and comments may hold others."""
    rest = re.sub(r'"(?:\\.|[^"\\])*"|\\.|;[^\n]*', '', code, flags=re.S)
    return '"' not in rest and sum(map(rest.count, '([{')) <= sum(map(rest.count, ')]}'))


def talk():
    try:
        import readline  # noqa: F401  arrow keys and history
    except ImportError:
        pass
    repl = Repl()
    print('ClojureScript inside the open game. (in-ns \'umbra.flight) goes into a file, Ctrl+D leaves.')
    code = ''
    while True:
        try:
            code += input('' if code else repl.space+'=> ')+'\n'
        except KeyboardInterrupt:
            print()
            code = ''
            continue
        except EOFError:
            return print()
        if code.strip() and whole(code):
            repl(code)
            code = ''
        elif not code.strip():
            code = ''


# ---------- the command line ----------
def order_of(words):
    what, *rest = words
    text = ' '.join(rest)
    if text == '-':
        text = sys.stdin.read()
    if what in ('rule', 'say', 'js'):
        return {'do': what, 'text': text}
    if what == 'ask':
        return {'do': 'ask', 'facts': text}
    if what in ('place', 'save', 'use'):
        return {'do': what, 'name': text}
    if what == 'set':
        return {'do': 'set', 'words': rest}
    if what == 'invite':
        return {'do': what, 'at': text}
    if what in ('undo', 'guests', 'state', 'last', 'tables', 'sets', 'check'):
        return {'do': what}
    raise ValueError('Unknown command '+what+'. Try python3 dev.py --help')


def send(order):
    try:
        session = json.loads(SESSION.read_text())
        request = urllib.request.Request(f"http://127.0.0.1:{session['port']}/do", json.dumps(order).encode(),
                                         {'X-Umbra': session['token']})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request, timeout=40) as r:
            return json.load(r)
    except (FileNotFoundError, ValueError, urllib.error.URLError):
        pass                        # no workbench is running
    if order['do'] in ('rule', 'set'):
        new = with_rule(files(), order['text']) if order['do'] == 'rule' else with_number(files(), order['words'])
        answer = alone({'do': 'rules', 'files': new})
        if answer['ok']:
            write(new)
        return answer
    if order['do'] in ('save', 'use', 'sets'):
        return named(order, lambda new: write(new) or {'ok': True, 'value': 'in force'})
    if order['do'] in ('guests', 'invite'):
        raise ValueError('No workshop is open: python3 dev.py workshop')
    if order['do'] == 'undo':
        raise ValueError('Nothing is running. Git knows older versions: git checkout rules')
    return alone({'do': 'rules'} if order['do'] == 'check' else order)


def main(words):
    if words and words[0] in ('-h', '--help', 'help'):
        return print(__doc__)
    if not words or words[0].startswith('--') or words[0] == 'workshop':
        def given(name, otherwise=None):
            return words[words.index(name)+1] if name in words else otherwise
        room = {'servers': (given('--servers') or '').split(',') if '--servers' in words else None, 'fresh': '--new' in words,
                'port': int(given('--door', 8766)), 'link': '--link' in words} if words[:1] == ['workshop'] else None
        return serve(int(given('--port', 8765)), '--quiet' not in words, room)
    try:
        if words[0] == 'repl':
            return talk()
        if words[0] == 'eval':
            text = ' '.join(words[1:])
            return None if Repl()(sys.stdin.read() if text == '-' else text) else sys.exit(1)
        answer = send(order_of(words))
    except ValueError as e:
        answer = {'ok': False, 'error': str(e)}
    if answer.get('trouble'):
        print('✕', answer['trouble'], '\n', file=sys.stderr)
    if not answer['ok']:
        sys.exit('✕ '+answer['error'])
    value = answer.get('value')
    print(value if isinstance(value, str) else json.dumps(value, indent=1, ensure_ascii=False))


if __name__ == '__main__':
    main(sys.argv[1:])
