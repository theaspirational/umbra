#!/usr/bin/env python3
# SPDX-License-Identifier: MPL-2.0
"""A workbench for the rules: the open game takes every change at once.

  python3 dev.py                    start it and play, Ctrl+C stops it
  python3 dev.py rule '(defrule …)' add or replace one piece, in its file
  python3 dev.py set raiders theft share 0.5    change one number
  python3 dev.py undo               take the last change back
  python3 dev.py place raid         begin at: home rich rim middle raid heat sun again
  python3 dev.py state | last | tables          what is going on
  python3 dev.py ask '(square (depth 0.5) (own 0))'    facts in, facts out
  python3 dev.py say '(facts)'      any CLIPS expression
  python3 dev.py js 'cargo=300'     any JavaScript inside the game
  python3 dev.py save bold | use bold | sets    named sets of rules
  python3 dev.py check              do the rule files load?

Without a running workbench, check, ask, say, js and tables run in Node.
The files in rules/ are the truth: an editor works as well as these commands.
DEV.md describes the protocol for other tools.
"""
import http.server
import json
import os
import queue
import re
import secrets
import shutil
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

ROOT = build.ROOT
HOME = ROOT/'.dev'
SESSION = HOME/'session.json'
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
    html = (ROOT/'universe.html').read_text(encoding='utf-8')
    js = zlib.decompress(base64.b64decode(re.search("const packed='([^']+)'", html)[1])).decode()
    return json.JSONDecoder().raw_decode(js, js.index('const RULES=')+len('const RULES='))[0]


# ---------- without a browser ----------
def alone(order):
    node = shutil.which('node')
    if not node:
        raise ValueError('Open the game first (python3 dev.py), or install Node.js to work without it')
    with tempfile.TemporaryDirectory() as d:
        page = Path(d)/'dev.html'
        page.write_text(build.render(bench='alone', rules_text=published()), encoding='utf-8')
        done = subprocess.run([node, ROOT/'dev/alone.cjs', page], input=json.dumps({'files': files(), **order}),
                              capture_output=True, text=True, encoding='utf-8')
    if done.returncode:
        raise ValueError(done.stderr.strip()[-600:])
    return json.loads(done.stdout)


# ---------- the server ----------
class Bench:
    def __init__(self, port):
        self.token = secrets.token_urlsafe(24)
        self.pages, self.waiting, self.past = {}, {}, []
        self.good = published()     # what a freshly opened page starts with
        self.seen = files()         # what the files held when last looked at
        self.trouble = ''
        self.count = 0
        self.lock = threading.RLock()
        self.server = http.server.ThreadingHTTPServer(('127.0.0.1', port), self.handler())
        self.server.daemon_threads = True
        self.port = self.server.server_port
        self.url = f'http://127.0.0.1:{self.port}/?t={self.token}'

    def page(self):
        return build.render(bench=self.token, rules_text=self.good)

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
            if order['do'] == 'rules':
                for page in others:
                    page.put({**order, 'id': 0})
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
                self.past.append(old)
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
            while self.past:
                back = self.past.pop()
                depth = len(self.past)
                answer = self.change(back) if back != files() else {'ok': False}
                del self.past[depth:]   # an undo is not a change to come back to
                if answer['ok']:
                    return answer       # a set that never worked is passed over
            raise ValueError('Nothing to undo since the start')
        if what == 'check':
            return self.judge(files())
        if what in ('save', 'use', 'sets'):
            return named(order, self.change)
        try:
            answer = self.tell(order)
        except LookupError:
            answer = alone(order)
        if self.trouble:
            answer['trouble'] = self.trouble
        return answer

    def watch(self):
        code, last = self.code(), None
        while True:
            time.sleep(.1)
            try:
                now = files()
                if now != self.seen and now == last:    # an editor may still be writing
                    with self.lock:
                        old, self.seen = self.seen, now
                        self.past.append(old)
                    answer = self.judge(now)
                    note(', '.join(answer['value']['changed']) if answer['ok'] else answer['error'], answer['ok'])
                last = now
                if self.code() != code:
                    code = self.code()
                    note('code changed, the page reloads and goes on where it was')
                    for page in list(self.pages.values()):
                        page.put({'do': 'reload'})
            except (OSError, ValueError, LookupError) as e:
                note(str(e), False)

    @staticmethod
    def code():
        return [(p.name, p.stat().st_mtime_ns) for d, g in (('client', '*'), ('dev', '*.js'), ('engine', '*.wasm'),
                ('locations', '*.json')) for p in sorted((ROOT/d).glob(g))]

    def handler(bench):
        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *a):
                pass

            def allowed(self):
                own = (f'127.0.0.1:{bench.port}', f'localhost:{bench.port}')
                origin = self.headers.get('Origin')
                given = self.headers.get('X-Umbra') or (re.search(r'[?&]t=([\w-]+)', self.path) or ['', ''])[1]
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

            def do_GET(self):
                if not self.allowed():
                    return self.send('Open the address that dev.py printed.', 'text/plain', 403)
                where = self.path.partition('?')[0]
                try:
                    if where == '/':
                        self.send(bench.page(), 'text/html')
                    elif where == '/source':
                        html = bench.page()
                        self.send(zlib.decompress(base64.b64decode(re.search("const packed='([^']+)'", html)[1])), 'text/javascript')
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
                name = (re.search(r'[?&]p=(\w+)', self.path) or ['', secrets.token_hex(4)])[1]
                bench.pages[name] = line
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
                            bench.trouble = order['trouble']
                            note(order['trouble'], False)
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
    print(time.strftime('%H:%M:%S'), '✓' if fine else '✕', text or 'nothing changed', flush=True)


def serve(port, show):
    bench = Bench(port)
    HOME.mkdir(exist_ok=True)
    SESSION.write_text('')
    os.chmod(SESSION, 0o600)
    SESSION.write_text(json.dumps({'port': bench.port, 'token': bench.token}))
    threading.Thread(target=bench.watch, daemon=True).start()
    print('Play here:', bench.url, '\nThis planet is a separate one, and other pilots do not see it.\nEdit rules/*.clp, or run python3 dev.py --help in a second terminal.\n', flush=True)
    if show:
        webbrowser.open(bench.url)
    try:
        bench.server.serve_forever()
    except KeyboardInterrupt:
        print()
    finally:
        SESSION.unlink(missing_ok=True)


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
    if what in ('undo', 'state', 'last', 'tables', 'sets', 'check'):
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
    if order['do'] == 'undo':
        raise ValueError('Nothing is running. Git knows older versions: git checkout rules')
    return alone({'do': 'rules'} if order['do'] == 'check' else order)


def main(words):
    if words and words[0] in ('-h', '--help', 'help'):
        return print(__doc__)
    if not words or words[0].startswith('--'):
        port = int(words[words.index('--port')+1]) if '--port' in words else 8765
        return serve(port, '--quiet' not in words)
    try:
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
