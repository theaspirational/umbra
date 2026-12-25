# SPDX-License-Identifier: MPL-2.0
"""A workshop with four real Chrome windows: the host and three friends.

  python3 tests/workshop.py            through the two public servers
  python3 tests/workshop.py --local    through two small servers on this computer

It needs Chrome and ChromeDriver. CHROME names another browser binary.
"""
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT/'pwa'), str(ROOT/'tests')]
from broker import Broker  # noqa: E402
from test_site import command, running, until  # noqa: E402

LOCAL = '--local' in sys.argv
FRAME = 'element-6066-11e4-a52e-4f735466cecf'


class Window:
    def __init__(self, url, size, name):
        options = {'args': ['--headless=new', '--window-size='+size, '--disable-dev-shm-usage', '--no-sandbox', '--disable-gpu']}
        if os.environ.get('CHROME'):
            options['binary'] = os.environ['CHROME']
        made = command('POST', 'session', {'capabilities': {'alwaysMatch': {'browserName': 'chrome', 'goog:chromeOptions': options}}})
        self.path, self.name, self.inside = 'session/'+made['sessionId'], name, False
        command('POST', self.path+'/url', {'url': url})

    def js(self, code):
        return command('POST', self.path+'/execute/sync', {'script': 'return '+code, 'args': []})

    def outer(self, code):
        """In the page around the game, which the host cannot change."""
        command('POST', self.path+'/frame', {'id': None})
        self.inside = False
        return self.js(code)

    def game(self, code):
        if not self.inside:
            command('POST', self.path+'/frame', {'id': None})
            element = command('POST', self.path+'/element', {'using': 'css selector', 'value': 'iframe'})
            command('POST', self.path+'/frame', {'id': element})
            self.inside = True
        return self.js(code)

    def join(self):
        until(lambda: self.outer("!document.getElementById('join').disabled"), 'the button')
        self.outer(f"(document.getElementById('name').value={json.dumps(self.name)},document.getElementById('join').click(),1)")
        until(lambda: self.sure('!!umbra.main.last_frame'), self.name+' in the game', 60)

    def sure(self, code):
        """The game may just be opening."""
        try:
            return self.game(code)
        except OSError:
            self.inside = False
            return False

    def close(self):
        command('DELETE', self.path)


class Host:
    """dev.py in a copy of the repository."""
    def __init__(self, folder, *words):
        self.folder, self.printed = folder, ''
        self.run = subprocess.Popen([sys.executable, '-u', 'dev.py', 'workshop', '--quiet', '--port', '0', '--door', '0', *words],
                                    cwd=folder, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
        threading.Thread(target=self.listen, daemon=True).start()

    def listen(self):
        for line in self.run.stdout:
            self.printed += line

    def says(self, pattern, since=0, seconds=90):
        until(lambda: re.search(pattern, self.printed[since:]) or self.run.poll() is not None, pattern+' in\n'+self.printed[-3000:], seconds)
        found = re.search(pattern, self.printed[since:])
        assert found, 'dev.py stopped:\n'+self.printed
        return found

    def cli(self, *words):
        r = subprocess.run([sys.executable, 'dev.py', *words], cwd=self.folder, capture_output=True, text=True, timeout=60)
        assert r.returncode == 0, r.stdout+r.stderr
        return r.stdout


# A guest who has the invitation but not the key tries to be the host.
FORGER = r"""
const [code,servers,topic,older]=JSON.parse(process.argv[1]),s=crypto.subtle,e=t=>new TextEncoder().encode(t),cat=(...a)=>Buffer.concat(a.map(x=>Buffer.from(x)));
const field=t=>cat([e(t).length>>8,e(t).length&255],e(t)),packet=(h,...p)=>{const b=cat(...p),l=[];let n=b.length;do{l.push(n%128+(n>127?128:0));n>>=7}while(n);return cat([h],l,b)};
(async()=>{
 const key=await s.importKey('raw',await s.digest('SHA-256',e('umbra/w1/key/'+code)),'AES-GCM',false,['encrypt','decrypt']);
 const seal=async b=>{const iv=crypto.getRandomValues(new Uint8Array(12));return cat([9,1],iv,new Uint8Array(await s.encrypt({name:'AES-GCM',iv,additionalData:e(topic)},key,b)))};
 const open=servers.map(u=>new WebSocket(u,'mqtt'));open.forEach(w=>{w.binaryType='arraybuffer';w.onerror=()=>{};w.onopen=()=>w.send(packet(16,field('MQTT'),[4,2,0,30],field('um'+Math.random())))});
 const heads=[];
 await new Promise(done=>{setTimeout(done,15000);open.forEach(w=>{w.onmessage=async m=>{const a=Buffer.from(m.data);
  if(a[0]===32)w.send(packet(130,[0,1],field(topic),[0]));
  if(a[0]>>4===3){let i=1;while(a[i++]&128);const b=a.subarray(i+2+a.readUInt16BE(i));
   try{const p=Buffer.from(await s.decrypt({name:'AES-GCM',iv:b.subarray(2,14),additionalData:e(topic)},key,b.subarray(14)));if(p[0]===1){heads.push(p);done()}}catch{}}}})});
 const real=heads[0];if(!real)throw Error('heard no head');
 const words=JSON.parse(real.subarray(130)),evil=e('RULES'),n=words.n+1000;
 const own=await s.generateKey({name:'ECDSA',namedCurve:'P-256'},true,['sign']),pub=new Uint8Array(await s.exportKey('raw',own.publicKey));
 const text=e(JSON.stringify({...words,n,closed:true})),sig=async k=>new Uint8Array(await s.sign({name:'ECDSA',hash:'SHA-256'},own.privateKey,cat(e('umbra/w1/head\n'),text)));
 const tries=[cat([1],await sig(),pub,text],                       // another key
  cat([1],await sig(),real.subarray(65,130),text),                  // the host's key, a wrong signature
  cat([1],real.subarray(1,130),text),                               // the host's signature under other words
  ...(older?[Buffer.from(older,'hex')]:[])];                        // a true head from before
 for(const t of tries)for(const w of open)if(w.readyState===1)w.send(packet(48,field(topic),await seal(t)));
 console.log(real.toString('hex'));setTimeout(()=>process.exit(),700)
})().catch(x=>{console.error(x);process.exit(1)})
""".replace("cat([1],await sig(),pub,text]", "cat([1],await sig(),pub,text)")


def main():
    driver = subprocess.Popen(['chromedriver', '--port=9515', *(['--disable-build-check'] if os.environ.get('CHROME') else [])],
                              stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    windows, host = [], None
    brokers = [Broker(), Broker()] if LOCAL else []
    try:
        until(running, 'ChromeDriver')
        with tempfile.TemporaryDirectory() as d:
            copy = Path(d)/'umbra'
            shutil.copytree(ROOT, copy, ignore=shutil.ignore_patterns('.git', 'undone', 'workshop*.json', 'dist', '*.webp', '__pycache__'))
            host = Host(copy, *(['--servers', ','.join(b.url for b in brokers)] if LOCAL else []))
            link = host.says(r'Try it +(\S+)')[1]
            address, invitation = link.split('#')
            servers = json.loads(re.search(r'"servers": (\[[^\]]*\])', (copy/'.dev/workshop/index.html').read_text())[1])
            host.says('carries the workshop')
            god = Window(host.says(r'Play here: (\S+)')[1], '1100,700', 'host')
            windows.append(god)
            until(lambda: god.js('!!(window.umbra&&umbra.main.last_frame)'), 'the game of the host', 60)

            # Before joining: a warning, and nothing of the game.
            olena = Window((copy/'.dev/workshop/umbra-workshop.html').as_uri(), '412,915', 'Olena')
            max_ = Window(link, '1280,800', 'Max')
            windows += [olena, max_]
            for w in (olena, max_):
                assert 'can run any code in this page' in w.outer("document.getElementById('warn').innerText")
                assert w.outer("document.querySelectorAll('iframe').length") == 0
            lost = Window(address, '412,915', 'Lost')
            assert lost.outer("document.getElementById('join').disabled&&document.getElementById('status').innerText").startswith('This page needs an invitation')
            lost.close()
            started = time.monotonic()
            olena.join()
            print(f'PASS joined from a file, {time.monotonic()-started:.1f} s', flush=True)
            max_.join()
            friends = [olena, max_]
            host.says(r'Max \(.*is in the workshop')

            def everywhere(code, what, who=None, seconds=30):
                begun = time.monotonic()
                for w in who or friends:
                    until(lambda: w.sure(code), what+' at '+w.name, seconds)
                print(f'PASS {what}, {time.monotonic()-begun:.1f} s', flush=True)

            # The frame is sealed.
            olena.outer("(localStorage.setItem('umbra/p3/rings/home','a real planet'),1)")
            for w in friends:
                assert w.game('self.origin') == 'null'
                for reach in ('localStorage.length', 'document.cookie', 'indexedDB.open("x")&&parent.document', 'parent.document.body', 'top.localStorage',
                              'top.location="https://example.com/"', 'parent.location.replace("about:blank")'):
                    assert w.game('(()=>{try{return "open: "+('+reach+')}catch(e){return e.name}})()') in ('SecurityError', 'TypeError'), reach
                assert command('POST', w.path+'/execute/async', {'args': [], 'script':
                               'const done=arguments[0];fetch("https://example.com/",{mode:"no-cors"}).then(()=>done("open"),e=>done("shut"))'}) == 'shut'
                assert w.game('window.open("https://example.com/")') is None
            print('PASS the sealed frame: no storage, no page around it, no other address, no window', flush=True)

            # They see each other in the sky of this workshop.
            everywhere('umbra.state.pilots.size>=2', 'everybody sees the others')

            # Rules, code, single forms, something once.
            share = '/:share 0.5/.test(cljs.core.pr_str(umbra.rules.theft_law))'
            host.cli('set', 'raiders', 'theft', 'share', '0.5')
            everywhere(share, 'a rule')
            for w in friends:
                w.game('(umbra.helm.arrive(umbra.space.tile(-6,2),0,0),umbra.state.port=0,umbra.state.moved=true,umbra.state.cargo=6,1)')
            flight = copy/'src/umbra/flight.cljs'
            code = flight.read_text()
            flight.write_text(code.replace('(defn flight [dt]', '(def workshop-mark 1)\n(defn flight [dt]'))
            everywhere('umbra.flight.workshop_mark===1', 'a saved file')
            assert olena.game('umbra.state.cargo') >= 6, 'the flight went on'
            subprocess.run([sys.executable, 'dev.py', 'repl'], cwd=copy, input="(in-ns 'umbra.canvas)\n(defn flare [& _] (set! js/globalThis.noGlow true))\n",
                           text=True, capture_output=True, timeout=60)
            everywhere('self.noGlow===true', 'a drawing function from the REPL')
            host.cli('eval', '(set! cargo 5000)')
            host.cli('eval', "(everyone (set! js/globalThis.hello 7))")
            everywhere('self.hello===7', 'something once for everyone')
            assert max_.game('umbra.state.cargo') != 5000, 'what only the host tried stays there'

            # Mistakes stay with the host.
            before = len(host.printed)
            flight.write_text(code.replace('(-! notice dt)', '(-! notice nothing)'))
            host.says('✕ src/umbra/flight', before)
            before = len(host.printed)
            flight.write_text(code.replace('(defn flight [dt]', '(defn flight [dt]\n  (when (> age 0) (throw (js/Error. "falls apart")))'))
            host.says('(?s)Kept from your friends.*falls apart', before)
            assert 'the last change' in host.cli('guests') and olena.game('umbra.flight.workshop_mark') == 1
            before = len(host.printed)
            flight.write_text(code.replace('(defn flight [dt]', '(def workshop-mark 2)\n(defn flight [dt]'))
            everywhere('umbra.flight.workshop_mark===2', 'a mistake in flight stayed with the host, the next version came')
            # One that only a friend's game notices.
            before = len(host.printed)
            host.cli('eval', '(def only-here (if (= js/self js/parent) 1 (throw (js/Error. "not at my place"))))')
            host.says('(?s)kept the version before.*not at my place', before)
            until(lambda: 'did not work here' in max_.outer("document.getElementById('news').innerText"), 'word of it')
            assert olena.game('umbra.flight.workshop_mark===2&&self.noGlow&&umbra.main.last_frame>0')
            host.cli('undo')
            until(lambda: host.cli('guests').count('the last change') == 2, 'agreement')
            print('PASS a change that fails at a friend is refused there, and the host sees why', flush=True)

            # Late.
            late = Window(link, '900,700', 'Late')
            windows.append(late)
            late.join()
            friends.append(late)
            everywhere(share+'&&umbra.flight.workshop_mark===2&&self.noGlow&&self.hello===undefined', 'who comes late has it all', [late])
            host.says(r'Late \(.*is in the workshop')

            # A forger.
            topic = 'umbra/w1/'+__import__('hashlib').sha256(('umbra/w1/topic/'+invitation.split('.')[0]).encode()).hexdigest()[:32]+'/d'

            def forge(older=''):
                r = subprocess.run(['node', '-e', FORGER, json.dumps([invitation.split('.')[0], servers, topic, older])], capture_output=True, text=True, timeout=60)
                assert r.returncode == 0, r.stderr
                return r.stdout.strip()
            older = forge()
            host.cli('set', 'raiders', 'theft', 'share', '0.6')
            everywhere(share.replace('0.5', '0.6'), 'a true change after three forged ones')
            forging = threading.Thread(target=forge, args=(older,))
            forging.start()             # an old state would soon be put right, so look all the time
            while forging.is_alive() or time.monotonic()-ended < 2:
                ended = time.monotonic() if forging.is_alive() else ended
                assert all(w.game(share.replace('0.5', '0.6')) for w in friends), 'a forged or an old state was taken'
                time.sleep(.05)
            for w in friends:
                assert 'closed' not in w.outer("document.getElementById('news').innerText")
            print('PASS another key, a wrong signature, changed words and an old state are ignored', flush=True)

            # One raider for all.
            for i, w in enumerate(friends):
                w.game(f'(umbra.helm.arrive(umbra.space.tile(-6,2),{i*160},0),umbra.lens.home_view(true),umbra.state.port=0,umbra.state.moved=true,umbra.state.cargo=0,umbra.state.hunters=[],1)')
            everywhere('[...umbra.state.pilots.values()].filter(p=>Math.hypot(p.x-umbra.space.g_x(),p.y-umbra.space.g_y())<700).length>=2', 'three pilots side by side')
            max_.game('(umbra.state.cargo=60,umbra.home.home,umbra.state.home.trips=3,umbra.state.hunters.push({x:umbra.state.me.x+140,y:umbra.state.me.y+90,vx:0,vy:0,a:0,hp:400,speed:0,trail:[],name:"Raider",col:"#ff5f6d",id:3,t:0,loot:20,gold:0}),1)')
            everywhere('[...umbra.pack.theirs.values()].some(t=>t.list.length===1&&t.list[0].loot===20)', 'the others see the raider', [olena, late])
            max_.game('(umbra.state.hunters[0].hp=2,umbra.state.next_fire=1e9,1)')
            until(lambda: max_.game('umbra.state.hunters.length===0'), 'help', 30)
            print('PASS their familiars beat it together', flush=True)

            # Undo, step by step, for everyone.
            host.cli('undo')
            everywhere(share, 'undo of a rule')
            host.cli('undo')
            everywhere('umbra.flight.workshop_mark===1', 'undo of a file')
            assert 'workshop-mark 1' in flight.read_text() and list((copy/'.dev/undone').rglob('flight.cljs'))
            host.cli('undo')

            def dark(w):
                w.game('(self.noGlow=0,1)')
                time.sleep(.3)
                return w.game('self.noGlow===0')
            for w in friends:
                until(lambda: dark(w), 'undo of a form at '+w.name)
            print('PASS undo of a form', flush=True)
            until(lambda: host.cli('guests').count('the last change') == 3, 'agreement')

            # A friend's real things were never touched, and leaving leaves nothing.
            assert olena.outer("JSON.stringify(Object.entries(localStorage))") == '[["umbra/p3/rings/home","a real planet"]]'
            olena.outer("(document.getElementById('leave').click(),1)")
            host.says(r'Olena \(.*left')
            assert olena.outer("document.querySelectorAll('iframe').length") == 0
            host.run.terminate()
            until(lambda: 'host closed the workshop' in max_.outer("document.getElementById('news').innerText"), 'the goodbye')
            assert max_.game('umbra.main.last_frame>0')
            print('PASS leaving, and the end of a workshop', flush=True)
    except BaseException:
        if host:
            print('\n--- dev.py ---\n'+host.printed[-6000:], flush=True)
        raise
    finally:
        for w in windows:
            try:
                w.close()
            except OSError:
                pass
        if host:
            host.run.terminate()
            host.run.wait(20)
        driver.terminate()


if __name__ == '__main__':
    main()
