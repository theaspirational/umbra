# SPDX-License-Identifier: MPL-2.0
"""A workshop: friends fly in the game while you change it.

  python3 dev.py workshop           the workbench, and the invitation for friends
  python3 dev.py workshop --link    the same with a public link, through cloudflared
  python3 dev.py workshop --new     a new key and a new room: old invitations end
  python3 dev.py guests             who is here, and who has the last change
  python3 dev.py invite ADDRESS     the whole link, if you put the page somewhere yourself

What works in your own open game goes to the friends: a saved file, a rule, and
from the REPL every definition. (everyone (place "raid")) does something once
in every game. Undo goes one step back for everyone.

This file knows what is in force and who has it. dev/umbra/workshop.clj signs,
seals and sends, and dev/umbra/gate.cljs is the page a friend opens. Nothing of
it gets into the published game, and check.py makes sure of that.
"""
import base64
import collections
import hashlib
import http.server
import json
import queue
import re
import shutil
import struct
import subprocess
import threading
import time
import unicodedata
import zlib

import build
import cljs

ROOT = build.ROOT
HOME = ROOT/'.dev'/'workshop'
LIVE = ROOT/'.dev'/'live'
GATE = ['dev/umbra/gate.cljs', 'dev/umbra/build.clj', 'src/umbra/radio.cljs', 'src/umbra/base.cljs', 'src/umbra/lang.clj']
SERVERS = ['wss://broker.emqx.io:8084/mqtt', 'wss://broker.hivemq.com:8884/mqtt']
PIECE = 2900                    # bytes of one part; the game's radio takes packets up to 4096


def mark(text):
    """The short hash everything goes by."""
    return hashlib.sha256(text.encode()).hexdigest()[:32]


def tidy(text, most):
    """What a guest wrote, made harmless for a terminal."""
    return ' '.join(''.join(c if c == '\n' or unicodedata.category(c)[0] != 'C' else ' ' for c in str(text)).split(' '))[:most].strip()


# ---------- what a friend's browser needs ----------
def compiled():
    """[path, text] of every file of the game as the workbench compiled it, each after those it needs."""
    known = {}
    for path, gives, needs in re.findall(r'goog\.addDependency\("([^"]+)", \[([^\]]*)\], \[([^\]]*)\]', (LIVE/'cljs_deps.js').read_text()):
        names = [re.findall(r"'([^']+)'", part) for part in (gives, needs)]
        for name in names[0]:
            known[name] = path, names[1]
    done = []

    def visit(name):
        path, needs = known[name]
        if path not in done:
            for need in needs:
                visit(need)
            if path not in done:
                done.append(path)
    visit('umbra.guest')
    files = [path[3:] if path.startswith('../') else 'goog/'+path for path in done if path != 'base.js']
    return [[path, re.sub(r'\n//# sourceMappingURL=.*', '', (LIVE/path).read_text(encoding='utf-8'))] for path in files]


def gate():
    """The compiled page around the game. It is compiled again only after a change in it."""
    stamp = mark('\n'.join(build.read(f) for f in GATE))
    code, key = cljs.WORK/'gate.js', cljs.WORK/'gate.key'
    if not (code.is_file() and key.is_file() and key.read_text() == stamp):
        cljs.compiled('gate')
        key.write_text(stamp)
    return code.read_text(encoding='utf-8')


FRAME = r"""
let CLIPS=null;
addEventListener('message',async function boot({source,data}){
 if(source!==parent||!data.boot)return;
 removeEventListener('message',boot);
 try{CLIPS=(await WebAssembly.instantiate(data.boot.engine,{})).instance.exports}catch{}
 const [base,...rest]=data.boot.files;
 self.CLOSURE_NO_DEPS=true;
 (0,eval)(base[1]);
 goog.provide=name=>goog.constructNamespace_(name);
 goog.require=name=>goog.module.getInternal_(name);
 self.umbraLoad=([name,text])=>(0,eval)(text+'\n//# sourceURL='+name);
 rest.forEach(umbraLoad);
 umbra.guest.start()
});
parent.postMessage({hello:1},'*');
"""


def page(files, rules, servers, invitation=''):
    """One file: what a friend reads before joining, and the sealed game."""
    shell = build.render(code=' ')
    head = ('<script>\n'+f"const UMBRA={json.dumps({'servers': servers})},WORLD='__ROOM__',EDITION='{build.metadata()['version']}';\n"
            + build.constants(build.metadata()['world'], json.loads(rules)).replace('</', '<\\/')+FRAME+'</script>')
    frame = shell[:shell.rindex('<script>')]+head+shell[shell.rindex('</script>')+len('</script>'):]
    base = ['goog/base.js', (LIVE/'goog/base.js').read_text(encoding='utf-8')]
    packed = json.dumps({'page': frame, 'files': [base, *files], 'rules': rules}, ensure_ascii=False)
    given = json.dumps({'servers': servers, 'invite': invitation, 'packed': build.packed(packed.encode()),
                        'engine': build.packed((ROOT/'engine/clips.wasm').read_bytes())})
    html = build.read('dev/gate.html.in').replace('__SERVERS__', ' '.join(servers))
    return html.replace('__GATE__', given).replace('__CODE__', gate().replace('</script', '<\\/script'))


class Workshop:
    def __init__(self, bench, note, servers=None, fresh=False, port=8766, link=False):
        self.bench, self.note, self.port, self.link = bench, note, port, link
        self.config = {'servers': servers or SERVERS, 'fresh': fresh}
        self.servers = self.config['servers']
        self.code = self.print = ''
        self.world = None
        self.lock = threading.RLock()
        self.files, self.rules, self.forms, self.once = [], '', [], []
        self.waiting = {}           # changes that have not flown yet
        self.texts = {}             # hash to text: whatever was in force, so that an undo costs nothing
        self.sent = {}              # (hash, part) to when it went out
        self.head, self.n, self.told = b'', 0, 0
        self.guests = collections.OrderedDict()
        self.up = {}
        self.steps = queue.Queue()
        self.public = ''
        self.tunnel = None
        self.open = False

    # ---------- the start ----------
    def room(self, code, print_):
        """The host's side knows its key."""
        self.code, self.print = code, print_
        self.world = 'w-'+mark('umbra/w1/world/'+code)[:12]

    @property
    def invitation(self):
        return self.code+'.'+self.print

    def begin(self, rules):
        """Everything is compiled: make the page, open the door."""
        self.files, self.rules = compiled(), self.pack_rules(rules)
        HOME.mkdir(parents=True, exist_ok=True)
        (HOME/'index.html').write_text(page(self.files, self.rules, self.servers), encoding='utf-8')
        own = HOME/'umbra-workshop.html'
        own.write_text(page(self.files, self.rules, self.servers, self.invitation), encoding='utf-8')
        server = http.server.ThreadingHTTPServer(('127.0.0.1', self.port), door((HOME/'index.html').read_bytes()))
        server.daemon_threads = True
        self.port = server.server_port
        self.open = True
        self.publish('the beginning')
        for job in (server.serve_forever, self.share, self.watch):
            threading.Thread(target=job, daemon=True).start()
        print(f"""
The workshop is open. What works in your game reaches your friends while they fly.
Invite only people who trust you: your code runs in their browser.

  As a file   {own.relative_to(ROOT)}
              Send it. It opens in a browser on a computer or an Android phone.
  As a link   {'wait for it below' if self.link else 'python3 dev.py workshop --link, see DEV.md. Take this for an iPhone.'}
  Try it      {self.invite(f'http://127.0.0.1:{self.port}/')}
""", flush=True)
        if self.link:
            threading.Thread(target=self.dig, daemon=True).start()

    def invite(self, address):
        if not re.fullmatch(r'https?://[^\s#]+', address):
            raise ValueError('An address such as https://example.org/workshop/')
        return address+('' if address.endswith(('/', '.html')) else '/')+'#'+self.invitation

    def dig(self):
        """A public address for the page, as long as this runs. The game itself does not pass through it."""
        program = shutil.which('cloudflared')
        if not program:
            return self.note('For a link: brew install cloudflared, then start again', False)
        self.tunnel = subprocess.Popen([program, 'tunnel', '--no-autoupdate', '--url', f'http://127.0.0.1:{self.port}'],
                                       stderr=subprocess.PIPE, stdout=subprocess.DEVNULL, text=True)
        for line in self.tunnel.stderr:
            found = re.search(r'https://[a-z0-9-]+\.trycloudflare\.com', line)
            if found and not self.public:
                self.public = self.invite(found[0]+'/')
                print('\n  The link for your friends, while this window is open:\n  '+self.public+'\n', flush=True)
        if self.open:
            self.note('cloudflared stopped, so the link is gone. Friends who are in fly on', False)

    # ---------- what is in force ----------
    @staticmethod
    def pack_rules(files):
        return json.dumps(files, ensure_ascii=False, separators=(',', ':'))

    def keep(self, text):
        h = mark(text)
        self.texts[h] = text
        return h

    def publish(self, what):
        """One signed head. It names a list, and the list names everything else."""
        with self.lock:
            files = [[path, self.keep(text)] for path, text in self.files]
            text = json.dumps({'files': files, 'rules': self.keep(self.rules), 'forms': [[self.keep(t), f] for t, f in self.forms],
                               'once': [[k, self.keep(t)] for k, t in self.once]}, separators=(',', ':'))
            self.n = max(self.n+1, int(time.time()*1000))
            self.say_head({'n': self.n, 'list': self.keep(text), 'note': what[:160]})

    def say_head(self, words):
        topic = 'umbra/w1/'+mark('umbra/w1/topic/'+self.code)+'/d'
        self.head = json.dumps({'room': topic, **words}, ensure_ascii=False).encode()
        self.repeat()

    def repeat(self):
        self.told = time.monotonic()
        self.bench.to_java({'head': True, 'body': base64.b64encode(self.head).decode()})

    def send(self, h, parts=None):
        """A text in parts. Several friends may ask at once, one answer is for all."""
        data, now = zlib.compress(self.texts[h].encode(), 9), time.monotonic()
        count = -(-len(data)//PIECE)
        for i in range(count):
            if (parts is None or i in parts) and now-self.sent.get((h, i), -9) > 1.5:
                self.sent[h, i] = now
                body = b'\2'+bytes.fromhex(h)+struct.pack('>HH', i, count)+data[i*PIECE:(i+1)*PIECE]
                self.bench.to_java({'body': base64.b64encode(body).decode()})

    def change(self, what, **new):
        """Something new works in the open game: rules, code, form or once."""
        if self.open:
            self.steps.put((what, new))

    def share(self):
        """Lets the change fly here for a moment. Then it goes to the friends."""
        while True:
            what, new = self.steps.get()
            try:
                answer = self.bench.tell({'do': 'steady'})
            except LookupError:
                answer = {'ok': True}       # nobody looks here, so the friends' games decide
            except ValueError as e:
                answer = {'ok': False, 'error': str(e)}
            with self.lock:
                for kind, value in new.items():
                    # Of whole states only the last one counts. Single forms add up.
                    self.waiting[kind] = [value] if kind in ('rules', 'files') else self.waiting.get(kind, [])+[value]
                if not answer['ok']:
                    self.waiting.pop('once', None)
                    if answer['error'].startswith('Rules: '):
                        self.waiting.pop('rules', None)     # the open game went back to the set before as well
                    self.note('Kept from your friends, who fly on as before. '+answer['error'], False)
                    self.bench.show_trouble('Kept from your friends. '+answer['error'])
                    continue
                ready, self.waiting = self.waiting, {}
                before = (self.files, self.rules, self.forms, self.once)
                for rules in ready.get('rules', []):
                    self.rules = self.pack_rules(rules)
                for files, source in ready.get('files', []):
                    self.bench.flown(source)
                    was = dict(self.files)
                    fresh = {path for path, text in files if was.get(path) != text}
                    self.files, self.forms = files, [f for f in self.forms if f[1] not in fresh]
                gone = ready.get('drop', [])
                self.forms = [f for f in self.forms+ready.get('form', []) if f not in gone]
                self.once = (self.once+[(int(time.time()*1000)+i, text) for i, text in enumerate(ready.get('once', []))])[-6:]
                if before != (self.files, self.rules, self.forms, self.once):
                    self.publish(what)

    def drop_waiting(self, form):
        """An undo of something the friends never got."""
        with self.lock:
            forms = self.waiting.get('form', [])
            if form in forms:
                forms.remove(form)

    # ---------- the guests ----------
    def hear(self, text):
        """One guest says who they are, what is in force there and what is missing."""
        o = json.loads(text)
        if not isinstance(o, dict):
            return
        name = o.get('g')
        if not isinstance(name, str) or not re.fullmatch('[0-9a-f]{16}', name):
            return
        with self.lock:
            g = self.guests.get(name)
            if o.get('bye'):
                if self.guests.pop(name, None):
                    self.note(f'{g["who"]} left')
                return self.show()
            if not g:
                if len(self.guests) >= 32:
                    return
                g = self.guests[name] = {'who': '', 'n': 0, 'bad': '', 'badn': 0, 'joined': time.monotonic()}
            who, call = (tidy(o.get(k) or '', most).replace('\n', ' ') for k, most in (('name', 20), ('call', 12)))  # one line in a terminal
            who = f'{who} ({call})' if who and call else who or call or 'Someone'
            n, was = o.get('n'), (g['n'], g['badn'])
            g.update(who=who, heard=time.monotonic(), away=bool(o.get('away')), n=n if type(n) is int else 0,
                     bad=tidy(o.get('bad') or '', 600).replace('\n', '\n    '), badn=o.get('badn') if type(o.get('badn')) is int else 0)
            if call and not g.get('met'):
                g['met'] = True
                self.note(f'{who} is in the workshop')
            if g['badn'] == self.n and was[1] != self.n:
                self.note(f'{who} kept the version before. {g["bad"]}', False)
            elif g['n'] == self.n and was[0] != self.n and all(x['n'] == self.n for x in self.guests.values()):
                self.note('Everyone has it' if len(self.guests) > 1 else f'{who} has it')
            if o.get('oops'):
                self.note(f'{who}: '+tidy(o['oops'], 600).replace('\n', '\n    '), False)
            for want in (o.get('want') or [])[:60]:
                h, *parts = want
                if h in self.texts:
                    self.send(h, set(parts[0]) if parts else None)
            if self.n not in (g['n'], g['badn']) and not o.get('want') and time.monotonic()-self.told > .4:
                self.repeat()               # new here, or a head was lost on the way
        self.show()

    def list(self):
        with self.lock:
            return [{'who': g['who'], 'has': 'the last change' if g['n'] == self.n else
                     'the version before, because: '+g['bad'] if g['badn'] == self.n else 'nothing yet' if not g['n'] else 'an older version',
                     **({'away': True} if g['away'] else {})} for g in self.guests.values()]

    def show(self):
        """The line in the host's own game."""
        guests = self.list()
        have = sum(g['has'] == 'the last change' for g in guests)
        behind = [g['who'] for g in guests if g['has'].startswith('the version before')]
        text = 'workshop · nobody else yet' if not guests else (
            f'workshop · {len(guests)} here · '+('all have the last change' if have == len(guests) else f'{have} have the last change')
            + (' · kept the one before: '+', '.join(behind) if behind else ''))
        self.bench.show_friends(text+('' if any(self.up.values()) or not self.up else ' · no connection'))

    def line(self, server, up):
        if self.up.get(server, False) != up:
            self.note(f'{server} '+('carries the workshop' if up else 'is gone for now'), up)
        self.up[server] = up
        if up and self.head:
            self.repeat()
        self.show()

    def watch(self):
        while True:
            time.sleep(1)
            with self.lock:
                now = time.monotonic()
                if now-self.told > 10:
                    self.repeat()
                for name, g in list(self.guests.items()):
                    if now-g['heard'] > (170 if g['away'] else 35):
                        del self.guests[name]
                        self.note(f'{g["who"]} is gone')
                        self.show()
                self.sent = {k: t for k, t in self.sent.items() if now-t < 5}

    def close(self):
        if self.open:
            self.open = False
            self.n += 1
            self.say_head({'n': self.n, 'closed': True})
        if self.tunnel:
            self.tunnel.terminate()


def door(html):
    """A server that knows one page and nothing else. A tunnel may lead here from outside."""
    class Handler(http.server.BaseHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def do_GET(self):
            fine = self.path.partition('?')[0] == '/'
            body = html if fine else b'Not here'
            self.send_response(200 if fine else 404)
            for k, v in (('Content-Type', 'text/html; charset=utf-8' if fine else 'text/plain'), ('Content-Length', str(len(body))),
                         ('Cache-Control', 'no-store'), ('X-Frame-Options', 'DENY'), ('Referrer-Policy', 'no-referrer'),
                         ('X-Content-Type-Options', 'nosniff')):
                self.send_header(k, v)
            self.end_headers()
            self.wfile.write(body)
    return Handler
