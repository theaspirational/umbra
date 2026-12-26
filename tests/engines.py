# SPDX-License-Identifier: MPL-2.0
"""The whole game in the engines of other browsers, not only in Chrome.

  python3 cljs.py tests
  python3 tests/engines.py webkit|firefox|chromium [--pictures folder]   Playwright brings the engine
  python3 tests/engines.py safari|iphone [--pictures folder]             a Mac with Xcode for the iPhone

Playwright's WebKit is Safari's engine without Safari around it, and a simulated
iPhone has the processor of the Mac and plays only what needs no finger. What only a real phone can
show is not here.
"""
import argparse
import base64
import contextlib
import functools
import http.server
import json
import math
import re
import subprocess
import sys
import tempfile
import threading
import time
import traceback
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT/'pwa'), str(ROOT/'tests')]
from broker import Broker  # noqa: E402
from build_site import build  # noqa: E402

GAME = ROOT/'.dev/tests.html'
SOLO = 'umbra/p3/rings/solo'
SAFARI = 9517                            # the port of its driver
# Before the game: when it began, and every error that nobody caught.
FIRST = """<script>window.oops=[];window.began=performance.now();
addEventListener('error',e=>oops.push('page: '+String(e.message)+' '+((e.error||{}).stack||'')));
addEventListener('unhandledrejection',e=>oops.push('promise: '+String(e.reason)+' '+((e.reason||{}).stack||'')));
new MutationObserver((_,o)=>{const i=document.getElementById('issue');if(i&&i.hidden){window.shown=performance.now();o.disconnect()}}).observe(document,{subtree:true,childList:true,attributes:true});</script>
"""


def until(check, label, limit=25.0):
    end = time.monotonic()+limit
    while time.monotonic() < end:
        got = check()
        if got:
            return got
        time.sleep(.1)
    raise RuntimeError('Timed out waiting for '+label)


class Window:
    """One window of one browser. The drivers below fill in how it is moved."""
    touch = True

    def game(self, code):
        """A line of the tests' JavaScript, with the names of the game."""
        return self.js('(()=>{with(Math)with(umbraDoor){return '+code+'}})()')

    def open(self, url, solo=True):
        self.go(url+'blank')
        self.js(f"(localStorage.setItem('{SOLO}','{int(solo)}'),1)")
        self.start(url+'game')

    def start(self, url):
        self.go(url)
        until(lambda: self.js("!!window.umbraDoor&&document.getElementById('issue').hidden"), 'the start')

    def press(self, name):
        x, y, wide = self.js(f"(r=>[r.x+r.width/2,r.y+r.height/2,r.width])(document.getElementById('{name}').getBoundingClientRect())")
        assert wide, name+' is not there'
        self.tap(x, y)

    def click(self, name):
        self.js(f"(document.getElementById('{name}').click(),1)")

    def text(self, name):
        return self.js(f"document.getElementById('{name}').textContent")

    def wait(self, code, label, limit=25.0):
        return until(lambda: self.game(code), label, limit)

    def meet(self, url):
        """Talks to the servers of the test instead of the public ones."""
        self.game("(brokers.forEach(b=>{b.url='"+url+"';b.ws&&b.ws.close()}),online?redial():setOnline(true),1)")


class Lively(Window):
    """Playwright."""
    def __init__(self, browser, name, size, touch):
        self.touch = touch
        options = {'viewport': {'width': size[0], 'height': size[1]}, 'device_scale_factor': 2 if touch else 1, 'has_touch': touch}
        if touch and name != 'firefox':
            options['is_mobile'] = True
        if name == 'chromium':
            options['permissions'] = ['clipboard-read', 'clipboard-write']
        self.context = browser.new_context(**options)
        self.page = self.context.new_page()
        self.log = []
        self.page.on('console', lambda m: m.type in ('error', 'warning') and self.log.append(m.type+': '+m.text))
        self.page.on('pageerror', lambda e: self.log.append('page: '+str(e)))

    def go(self, url):
        self.page.goto(url)

    def reload(self):
        self.page.reload()
        until(lambda: self.js("!!window.umbraDoor&&document.getElementById('issue').hidden"), 'the start')

    def js(self, code):
        return self.page.evaluate('()=>eval('+json.dumps(code)+')')

    def tap(self, x, y):
        if self.touch:
            self.page.touchscreen.tap(x, y)
        else:
            self.page.mouse.click(x, y)

    def drag(self, points):
        self.page.mouse.move(*points[0])
        self.page.mouse.down()
        for p in points[1:]:
            self.page.mouse.move(*p, steps=6)
        self.page.mouse.up()

    def spread(self, x, y):
        if self.context.browser.browser_type.name != 'chromium':        # which alone can be given two real fingers
            return
        wire = self.context.new_cdp_session(self.page)
        for kind, gap in [('touchStart', 40), *[('touchMove', 40+i*8) for i in range(1, 16)], ('touchEnd', 0)]:
            wire.send('Input.dispatchTouchEvent', {'type': kind, 'touchPoints': [{'x': x+s*gap, 'y': y, 'id': k} for k, s in enumerate((-1, 1))] if gap else []})
            time.sleep(.02)

    def key(self, name):
        self.page.keyboard.press(name)

    def shot(self):
        return self.page.screenshot()

    def close(self):
        self.context.close()


class Wired(Window):
    """WebDriver: Safari, and Safari in a simulated iPhone."""
    def __init__(self, port, wishes, touch, size=None):
        self.port, self.touch, self.log = port, touch, []
        made = self.ask('POST', 'session', {'capabilities': {'alwaysMatch': wishes}}, 240)
        self.path = 'session/'+made['sessionId']
        print('   browser:', json.dumps({k: v for k, v in made['capabilities'].items() if isinstance(v, (str, bool))}), flush=True)
        if size:
            self.ask('POST', self.path+'/window/rect', {'width': size[0], 'height': size[1]})

    def ask(self, method, path, data=None, limit=60):
        request = urllib.request.Request(f'http://127.0.0.1:{self.port}/{path}', method=method,
                                         data=None if method == 'GET' or method == 'DELETE' else json.dumps(data or {}).encode(),
                                         headers={'Content-Type': 'application/json'})
        try:
            with urllib.request.urlopen(request, timeout=limit) as answer:
                return json.load(answer)['value']
        except urllib.error.HTTPError as error:
            raise RuntimeError(path.split('/', 2)[-1]+': '+error.read().decode()[:600]) from None

    def go(self, url):
        self.ask('POST', self.path+'/url', {'url': url})

    def reload(self):
        self.ask('POST', self.path+'/refresh')
        until(lambda: self.js("!!window.umbraDoor&&document.getElementById('issue').hidden"), 'the start')

    def js(self, code):
        return self.ask('POST', self.path+'/execute/sync', {'script': 'return eval(arguments[0])', 'args': [code]})

    def finger(self, steps, name='finger'):
        return {'type': 'pointer', 'id': name, 'parameters': {'pointerType': 'touch' if self.touch else 'mouse'}, 'actions': steps}

    @staticmethod
    def at(x, y, ms=0):
        return {'type': 'pointerMove', 'origin': 'viewport', 'duration': ms, 'x': round(x), 'y': round(y)}
    down, up = {'type': 'pointerDown', 'button': 0}, {'type': 'pointerUp', 'button': 0}

    def act(self, *fingers):
        self.ask('POST', self.path+'/actions', {'actions': list(fingers)})
        if self.touch:                      # a simulated iPhone keeps the finger down until it is told once more
            self.ask('DELETE', self.path+'/actions')

    def tap(self, x, y):
        self.act(self.finger([self.at(x, y), self.down, {'type': 'pause', 'duration': 60}, self.up]))

    def drag(self, points):
        self.act(self.finger([self.at(*points[0]), self.down, *[self.at(*p, 150) for p in points[1:]], self.up]))

    def pinch(self, x, y, near, far):
        self.act(*[self.finger([self.at(x+s*near, y), self.down, self.at(x+s*far, y, 400), self.up], 'finger'+str(s)) for s in (-1, 1)])

    def key(self, name):
        self.act({'type': 'key', 'id': 'keys', 'actions': [{'type': 'keyDown', 'value': name}, {'type': 'keyUp', 'value': name}]})

    def shot(self):
        # Safari leaves every canvas out of its own pictures, so the whole screen is taken.
        if self.port != SAFARI:
            return base64.b64decode(self.ask('GET', self.path+'/screenshot'))
        # A simulated iPhone takes minutes for that. There it is the page, or the canvas alone.
        if self.touch:
            if self.js("!window.umbraDoor||umbraDoor.visible!==''"):
                return base64.b64decode(self.ask('GET', self.path+'/screenshot'))
            return base64.b64decode(self.js("(c=>{umbraDoor.world();umbraDoor.hud();return c.toDataURL('image/png')})(document.getElementById('view'))").split(',')[1])
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder, 'screen.png')
            subprocess.run(['screencapture', '-x', str(file)], check=True, timeout=30)
            return file.read_bytes()

    def close(self):
        self.ask('DELETE', self.path)


# ---------- what is played ----------
class Trip:
    def __init__(self, make, url, wire, folder, name):
        self.make, self.url, self.wire, self.folder, self.name = make, url, wire, folder, name
        self.failed, self.told = [], {}

    def picture(self, w, name):
        if self.folder:
            (self.folder/f'{name}-{self.name}.png').write_bytes(w.shot())

    def tell(self, key, value):
        self.told[key] = value
        print(f'   {key}: {value}', flush=True)

    def part(self, name, f, *windows):
        began = time.monotonic()
        try:
            f(*windows)
            print(f'PASS {name} ({time.monotonic()-began:.0f} s)', flush=True)
        except Exception as error:  # noqa: BLE001  every part has its say
            self.failed.append(name)
            print(f'FAIL {name}: {error}', flush=True)
            print('     '+traceback.format_exc().strip().splitlines()[-3].strip(), flush=True)
            for i, w in enumerate(windows):
                with contextlib.suppress(Exception):
                    self.picture(w, 'failed-'+re.sub('[^a-z]+', '-', name.lower())+'-'+str(i))
        for w in windows:
            with contextlib.suppress(Exception):
                for line in (w.js('window.oops?window.oops.splice(0):[]') or [])+w.log:
                    print('     page says: '+line[:400], flush=True)
                    if line.startswith(('page: ', 'promise: ')) or ' at ' in line:
                        self.told.setdefault('errors', []).append(name+': '+line[:300])
                w.log.clear()

    # ---------- alone ----------
    def begin(self, w):
        w.open(self.url)
        self.tell('start', w.js("Math.round(shown-began)+' ms from the first line to the first picture, '+Math.round(shown)+' from the address'"))
        self.tell('engine', w.game("(CLIPS?'CLIPS':'small engine')"))
        assert w.game('!!CLIPS')
        self.tell('page', w.js("JSON.stringify({agent:navigator.userAgent,secure:isSecureContext,size:[innerWidth,innerHeight],ratio:devicePixelRatio,canvas:[document.getElementById('view').width,document.getElementById('view').height],coarse:matchMedia('(pointer: coarse)').matches,share:!!navigator.canShare,audio:'audioSession' in navigator,persist:!!(navigator.storage&&navigator.storage.persist),subtle:!!crypto.subtle})"))
        time.sleep(3)
        self.picture(w, '01-first')

    def same_sky(self, *windows):
        """Every rock of the four suns, the places of planets, what the rules answer, and a signature:
        the same for everybody, or two pilots would not fly through one sky."""
        found = []
        for w in windows:
            w.js("(window.sum=text=>{let h=2166136261;for(let i=0;i<text.length;i++)h=Math.imul(h^text.charCodeAt(i),16777619);return (h>>>0).toString(16)},1)")
            found.append({
                # Around one and the same planet, so that nothing is left to chance.
                'rocks, to a millimetre': w.game("""(()=>{const was=[home.id,home.n],all=[];home.id='23456789abcdefgh';home.n=tile(-6,2);belts.clear();
                    for(let i=1;i<=1444;i++)if(inside(i))for(const q of belt(i))all.push([i,q.i,...[q.x,q.y,q.r].map(v=>Math.round(v*1e3)),q.cap].join());
                    home.id=was[0];home.n=was[1];belts.clear();return all.length+' '+sum(all.join(';'))})()"""),
                'places of 300 planets': w.game("sum(Array.from({length:300},(_,i)=>(p=>[p.x,p.y].join())(placeOf({id:'0123456789abcdef'.slice(4)+String(1e4+i).slice(1),n:2+i%360}))).join(';'))"),
                'answers of the rules': w.game("sum(Array.from({length:200},(_,i)=>JSON.stringify(decide(['sunshine',{awake:i}],['pilot',{armour:i%5,load:i*3,trips:i%9}],['place',{sun:2.9*i/200+.3}]))).join(';'))"),
                'a signature': w.game("sum([...signRaw(keyPair(new Uint8Array(32).fill(7)),new Uint8Array(99).fill(3),new Uint8Array(32))].join())"),
            })
        for name, value in found[0].items():
            self.tell(name, value)
            assert value == found[1][name], f'{name}: the other browser has {found[1][name]}'
        self.tell('mathematics to the last digit', [w.js("sum(Array.from({length:4000},(_,i)=>[Math.sin(i),Math.cos(i*.37),Math.pow(i+.1,.3),Math.exp(-i/99),Math.log(i+1),Math.atan2(i,7),Math.hypot(i,3.3),Math.tan(i)].join()).join())") for w in windows])

    def newcomer(self, w):
        cue = "(c=>c?[c.id,c.words,c.spot&&c.spot.x!==undefined?[sx(c.spot.x),sy(c.spot.y)]:null]:null)(cue())"
        began = time.monotonic()
        until(lambda: (w.game(cue) or [0, 0])[1] > .9, 'the first cue')
        wide, high = w.js('[innerWidth,innerHeight]')
        w.tap(*w.game(cue)[2])
        w.wait('!port', 'leaving home', 20)

        def follow():
            c = w.game(cue)
            if c and c[2] and not w.game('!!target'):
                w.tap(min(max(c[2][0], 40), wide-40), min(max(c[2][1], 130), high-140))
            return c
        until(lambda: (follow() or [0])[0] == 'home' or w.game('cargo>8'), 'enough light', 90)
        self.picture(w, '02-light')
        light = time.monotonic()-began
        w.press('nest')
        w.wait("port&&shards>=9&&cue()?.id==='first'", 'light for the first familiar', 60)
        assert w.game('crewTotal()===1'), 'nobody comes by themselves'
        w.press('crew')
        w.wait("visible==='crew'", 'the page of the familiars')
        time.sleep(.3)
        self.picture(w, '03-shop')
        w.press('hire')
        w.wait('crewTotal()===2&&idleCount()===1&&home.spent===9', 'the first familiar')
        self.picture(w, '03-bought')
        w.press('close')
        w.wait('!visible', 'closing')
        time.sleep(1.5)
        self.picture(w, '03-home')
        self.tell('a new player', f'has light after {light:.0f} s and a familiar after {time.monotonic()-began:.0f} s')

    def pages(self, w):
        """No page is wider than the screen, and each opens and closes."""
        w.press('help')
        w.wait("visible==='help'", 'help')
        time.sleep(.3)
        self.picture(w, '04-help')
        w.js("(document.querySelectorAll('#guide details').forEach(d=>d.open=true),1)")
        w.press('close')
        w.wait('!visible', 'closing')
        for name in ('planets', 'friends', 'journey', 'gate', 'carry', 'crew'):
            w.game(f"(panel('{name}'),1)")
            w.js("(document.querySelectorAll('#panel details').forEach(d=>d.open=true),1)")
            time.sleep(.3)
            self.picture(w, '05-'+name)
            over = w.js("(s=>s.scrollWidth-s.clientWidth)(document.getElementById('panel'))")
            assert over <= 0, f'{name} is {over} wider than its page'
            w.game('(panel(),1)')

    def scenes(self, w):
        """A home with everything, raiders and gatherers, the first sun, the other three, the map."""
        w.game("(home.trips=9,home.arm=3,home.shown=home.used=60,home.spent=900,shards=340,home.crew={guard:9,courier:7,lamplighter:8,gardener:8,weaver:8},remember(5),remember(77),settle(),saveHome(),hunters.length=0,1)")
        put = "port=0;moved=true;hunters.length=0;gatherers.length=0;cargo=0;vital=1;"
        looks = {
            '06-swarm': "enterHome();homeView(true)",
            '07-flight': put+"sector(tile(-4,3));resetFlight(0,0);homeView(true);cargo=150;rare=30;steerTo({x:-900,y:900})",
            '08-raiders': put+"sector(tile(-4,3));resetFlight(0,0);homeView(true);cargo=150;raider({strength:99,speed:300});raider({strength:99,speed:300});steerTo({x:900,y:0})",
            '09-sun': put+"sector(tile(0,2));resetFlight(0,-900);homeView(true);cargo=90;rare=40",
            '10-dusk': put+"arrive(squareAt(suns[1].x+1,suns[1].y+1),0,0);homeView(true)",
            '11-pulse': put+"arrive(squareAt(suns[2].x+1,suns[2].y+1),0,0);homeView(true)",
            '12-hollow': put+"arrive(squareAt(suns[3].x+2,suns[3].y+1),0,0);homeView(true)",
            '13-map': put+"sector(tile(-4,3));resetFlight(0,0);toggleMap()",
        }
        for name, code in looks.items():
            w.js('(()=>{with(Math)with(umbraDoor){'+code+'}return 1})()')
            time.sleep(2.2)
            self.picture(w, name)
            frame = w.js("""(()=>{const a=[];with(umbraDoor){for(let i=0;i<40;i++){const t=performance.now();for(let k=0;k<2;k++)flight(1/120);world();hud();a.push(performance.now()-t)}}a.sort((x,y)=>x-y);return [a[20],a[38]].map(v=>v.toFixed(1)).join(' / ')})()""")
            w.js("(window.gaps=[],(function go(t){gaps.push(t);if(gaps.length<61)requestAnimationFrame(go);else window.gapsDone=1})(performance.now()),window.gapsDone=0,1)")
            until(lambda: w.js('gapsDone'), 'sixty frames', 60)
            gap = w.js("((g)=>{const d=g.slice(2).map((t,i)=>t-g[i+1]).sort((a,b)=>a-b);return [d[29],d[56]].map(v=>v.toFixed(0)).join(' / ')})(gaps)")
            self.tell('frame '+name, f'{frame} ms of work, {gap} ms between frames (middle / slowest 5%)')
        w.game('(homeView(true),enterHome(),1)')

    def wave(self, w):
        """Rocks, a shellback and sippers come for the planet, the familiars hold them off, and the view opens for the fight."""
        frame = """(()=>{const a=[];with(umbraDoor){for(let i=0;i<40;i++){const t=performance.now();for(let k=0;k<2;k++)flight(1/120);world();hud();a.push(performance.now()-t)}}a.sort((x,y)=>x-y);return [a[20],a[38]].map(v=>v.toFixed(1)).join(' / ')})()"""
        # Forty familiars with every job, so that all five have a part in it. The planet is put back afterwards.
        was = w.game("JSON.stringify([home.used,home.shown,home.spent,home.crew,home.fends||0,home.held||0,shards])")
        w.game("(home.used=39,home.shown=home.spent=1453,home.crew={guard:9,courier:7,lamplighter:8,gardener:8,weaver:8},home.fends=5,home.held=0,shards=600,hunters.length=0,drops.length=0,enterHome(),homeView(true),1)")
        calm = w.js(frame)
        w.game("(muster(decide(['arrival',{light:90,chance:0,luck:.9,peace:1e6}],['keep',{light:600,crew:crewTotal(),waves:5}],['pilot',{load:0,sunlight:0,health:1,armour:3,trips:9}])['wave-comes'][0]),1)")
        came = w.game('wave.came')
        assert came > 10 and w.game('invaders.length===wave.came&&veil>0&&waveLine().startsWith("Wave 6 in")'), w.game('JSON.stringify([wave,invaders.length,veil,waveLine(),crewTotal(),home.crew])')
        time.sleep(1.5)
        self.picture(w, '14-wave-comes')
        w.wait('depth>.3', 'the view that opens', 30)
        assert not w.js("document.getElementById('crew').hidden"), 'the familiars are at hand while the view is open'
        w.wait('wave&&wave.broken>2', 'the first ones broken', 60)
        self.picture(w, '15-wave')
        self.tell('frame 15-wave', f'{w.js(frame)} ms of work with {came} invaders, {calm} before them (middle / slowest 5%)')
        w.wait('!wave', 'the end of the wave', 200)
        assert w.game('home.fends===6&&!invaders.length&&depth===0&&shards>500'), w.game('JSON.stringify([home.fends,invaders.length,depth,shards])')
        self.tell('a wave', w.game('flash'))
        time.sleep(1)
        self.picture(w, '16-wave-over')
        w.game("((k)=>{[home.used,home.shown,home.spent,home.crew,home.fends,home.held,shards]=k;belts.clear();enterHome();return 1})("+was+")")

    def called(self, w):
        """The player calls a wave with the button, leads the spirit with a finger while it shoots, and sets off a burst."""
        was = w.game("JSON.stringify([home.used,home.shown,home.spent,home.crew,home.trips||0,home.sieges,shards])")
        w.game("(home.used=39,home.shown=home.spent=1453,home.crew={guard:9,courier:7,lamplighter:8,gardener:8,weaver:8},home.trips=9,shards=600,hunters.length=0,drops.length=0,wave=null,invaders.length=0,enterHome(),homeView(true),setDepth(1.4),1)")          # looked at from afar, as somebody who has just flown in
        w.wait("depth>1&&!document.getElementById('call').hidden", 'the button that calls a wave', 10)
        w.press('call')
        w.wait("visible==='siege'", 'the page of the strengths', 5)
        time.sleep(.5)
        self.picture(w, '19-strengths')
        rows = "document.querySelectorAll('#mightList button')"
        w.js(f"({rows}[3].click(),1)")
        assert w.game('!wave') and w.js(f"{rows}[3].textContent") == 'Begin', 'all the light at stake, and no second question'
        w.js("(document.querySelectorAll('#panel details').forEach(d=>d.open=true),1)")
        assert w.js("(s=>s.scrollWidth<=s.clientWidth)(document.getElementById('panel'))"), 'the page of the strengths is wider than the screen'
        assert w.js(f"(b=>[...b].every(b=>(r=>r.height>=40&&r.right<=innerWidth)(b.getBoundingClientRect())))({rows})"), 'a button that a finger can not hit'
        w.js(f"({rows}[2].click(),1)")
        w.wait("wave&&wave.call===3&&visible===''", 'the called wave', 5)
        assert w.game('home.siege.g===204'), w.game('JSON.stringify(home.siege)')
        w.wait('fighting&&depth>.3', 'the view that opens', 30)
        # One finger stays down as events, because every driver holds it in another way.
        w.js("""(()=>{const v=document.getElementById('view'),keep=v.setPointerCapture;v.setPointerCapture=()=>{};window.lead=(type,x,y)=>v.dispatchEvent(new PointerEvent(type,{pointerId:73,clientX:x,clientY:y,button:type==='pointermove'?-1:0,bubbles:true}));
            lead('pointerdown',innerWidth/2+20,innerHeight*.45);lead('pointermove',innerWidth/2+90,innerHeight*.3);v.setPointerCapture=keep;return 1})()""")
        w.wait('port===0&&darts.length>0', 'the spirit that follows the finger and shoots', 60)
        w.wait('invaders.length>9', 'the ranks', 30)
        self.picture(w, '20-called')
        # One of every kind at once: how it looks, and what it costs.
        w.game("(()=>{const kinds=law.foe.map(f=>f.kind),r=radius();globalThis.keep=[invaders,wave.next,wave.dive];wave.next=wave.dive=1e9;gunner.safe=1e9;invaders=kinds.flatMap((kind,i)=>[0,1].map(j=>{const a=(i+j/2)/kinds.length*6.283,d=r+(j?520:330);return {kind,a,d,to:d,x:d*Math.cos(a),y:d*Math.sin(a),vx:1,vy:1,hp:1e6,cap:2e6,i:2*i+j,state:j,t:i,spin:.1,sway:0,speed:0,slow:0,hit:-9,loot:0,next:age+1e9,called:true,far:false,s:1,u:0,knots:kind==='thicket'?[1e6,1e6,1e6]:undefined}}));return 1})()")
        time.sleep(1)
        self.picture(w, '21-foes')
        frame = '(()=>{const a=[];with(umbraDoor){for(let i=0;i<40;i++){const t=performance.now();for(let k=0;k<2;k++)flight(1/120);world();hud();a.push(performance.now()-t)}}a.sort((x,y)=>x-y);return [a[20],a[38]].map(v=>v.toFixed(1)).join(" / ")})()'
        self.tell('frame 21-foes', f'{w.js(frame)} ms of work with two of every kind (middle / slowest 5%)')
        w.game('([invaders,wave.next,wave.dive]=keep,gunner.safe=0,1)')
        w.game('(gunner.charge=99,1)')
        w.wait("!document.getElementById('burst').hidden", 'the burst', 5)
        w.press('burst')
        w.wait('gunner.bursts>0', 'what the burst strikes', 10)
        w.js("(lead('pointerup',innerWidth/2+90,innerHeight*.3),1)")
        w.game('(wave.heart=1,home.siege.h=1,1)')
        w.wait('wave&&wave.round>1||!wave', 'the next round, or the end', 200)
        self.tell('a called wave', w.game("wave?wave.name+' round '+wave.round+', heart '+wave.heart:flash"))
        w.game("((k)=>{wave=null;invaders=[];embers=[];darts=[];home.siege=null;cargo=0;rare=0;pours.length=0;[home.used,home.shown,home.spent,home.crew,home.trips,home.sieges,shards]=k;home.strays=0;belts.clear();enterHome();homeView(true);return 1})("+was+")")

    def skills(self, w):
        """The level is on the screen. A tap on it opens the tree, a point learns a skill, and the bar uses it."""
        was = w.game("JSON.stringify([home.used,home.shown,home.crew,home.trips||0,home.sieges,shards,relicPoints,diary])")
        w.game("(home.used=17,home.shown=370,home.crew={guard:7,courier:3,lamplighter:3,gardener:2,weaver:2},home.trips=9,shards=400,wave=null,invaders=[],hunters.length=0,drops.length=0,relicPoints=4600,levelUp(999),notice=0,enterHome(),homeView(true),1)")
        w.wait("!document.getElementById('rise').hidden", 'the level on the screen', 10)
        assert w.js("document.getElementById('art1').hidden"), 'a bar with nothing on it'
        w.press('rise')
        w.wait("visible==='skills'", 'the tree', 5)
        assert w.text('treeNote').startswith('Level 11 ') and w.text('treePoints') == '10 points to spend', w.text('treeNote')+w.text('treePoints')
        pick = "[...document.querySelectorAll('#treeGrid .skill')].find(b=>b.getAttribute('aria-label').startsWith('%s,'))"
        for name in ('Rockets', 'Slow time', 'Shield', 'Pulse', 'Keen darts', 'Rockets', 'Haste', 'Neutron beam', 'Splinters'):
            w.js('('+pick % name+'.click(),1)')
            assert w.text('skillName') == name
            shut = name == 'Neutron beam'
            assert w.js("document.getElementById('learnSkill').disabled") == shut, name+': '+w.text('learnSkill')
            if not shut:
                w.press('learnSkill')
                until(lambda: w.js('('+pick % name+").className.includes('known')"), name, 5)
        assert w.text('treePoints') == '2 points to spend' and w.game("JSON.stringify(diary.b)") == '[1,6,11,3]', w.text('treePoints')+w.game("JSON.stringify(diary.b)")
        # The chosen skill goes to the place that is tapped, and what was there takes its old one.
        w.js('('+pick % 'Rockets'+'.click(),1)')
        w.js("(document.querySelectorAll('#treeBar .place')[1].click(),1)")
        assert w.game("JSON.stringify(diary.b)") == '[6,1,11,3]'
        time.sleep(.4)
        self.picture(w, '21-skills')
        over = w.js("(s=>s.scrollWidth-s.clientWidth)(document.getElementById('panel'))")
        assert over <= 0, f'the tree is {over} wider than its page'
        near = w.js("(()=>{const r=[...document.querySelectorAll('#treeGrid .skill,#treeBar .place')].map(b=>b.getBoundingClientRect());let n=1e9;for(const a of r){n=Math.min(n,a.width,a.height);for(const b of r)if(a!==b)n=Math.min(n,Math.hypot(a.x-b.x,a.y-b.y))}return n})()")
        assert near >= 44, f'skills only {near} apart or wide'
        w.game('(panel(),notice=0,callWave(3),1)')
        w.wait('invaders.filter(q=>!q.far).length>5', 'enemies near enough', 60)
        w.wait("!document.getElementById('art2').hidden", 'the bar', 5)
        w.press('art2')
        w.wait("casts.some(c=>c.kind==='rocket')", 'rockets', 10)
        w.press('art1')
        w.wait('age<slowTill', 'slow time', 10)
        self.picture(w, '22-bar')
        w.wait("waitLeft('rockets')[1]>0", 'its wait', 5)
        self.tell('skills', w.game("experience()+' XP, level '+level()"))
        w.game("((k)=>{wave=null;invaders=[];embers=[];darts=[];casts.length=0;slowTill=0;home.siege=null;[home.used,home.shown,home.crew,home.trips,home.sieges,shards,relicPoints]=k;const d=k[7];Object.assign(diary,d);levelUp(999);home.strays=0;belts.clear();enterHome();homeView(true);return 1})("+was+")")

    def homecoming(self, w):
        """A long tail passes over to the planet: counted at once, seen for a few seconds, and the view stays put."""
        frame = """(()=>{const a=[];with(umbraDoor){for(let i=0;i<40;i++){const t=performance.now();for(let k=0;k<2;k++)flight(1/120);world();hud();a.push(performance.now()-t)}}a.sort((x,y)=>x-y);return [a[20],a[38]].map(v=>v.toFixed(1)).join(' / ')})()"""
        was = w.game("JSON.stringify([home.used,home.shown,home.spent,home.crew,home.trips,shards])")
        # The companion rests: what it finds beside the planet would be a second tail.
        # It comes from the side of the sun: out in the dark, near the edge, a part of the load would burn.
        w.game("(home.used=60,home.shown=600,home.spent=0,shards=600,home.trips=1,hunters.length=0,drops.length=0,enterHome(),1)")
        w.js("""(()=>{with(Math)with(umbraDoor){port=0;moved=true;nextFire=1e9;const p=away(),u=gx(home.n)>0?-1:1,v=gy(home.n)>0?-1:1;me.x=p.x+560*u;me.y=p.y+420*v;track=Array.from({length:125},(_,i)=>({x:me.x+10*u*(125-i),y:me.y+8*v*(125-i)}));cargo=200;rare=66;flown=56;homeView(true);headHome()}return 1})()""")
        w.wait('!cargo', 'the load at home', 30)
        assert w.game('shards>=800&&pours.length===1&&pours[0].load===shards-600&&inAir()>150&&home.shown<650'), w.game('JSON.stringify([shards,pours.length,inAir(),home.shown])')
        time.sleep(.9)
        self.picture(w, '17-homecoming')
        self.tell('frame 17-homecoming', f'{w.js(frame)} ms of work while the tail comes down (middle / slowest 5%)')
        w.wait('!pours.length&&port', 'the last light down', 60)
        time.sleep(1)
        assert w.game('home.shown===wealth()&&viewScale<=Math.max(scale,1e-9)*1.001&&depth===0&&written()===1'), w.game('JSON.stringify([home.shown,viewScale,scale,depth,written()])')
        self.picture(w, '18-home-again')
        w.game("((k)=>{[home.used,home.shown,home.spent,home.crew,home.trips,shards]=k;nextFire=0;belts.clear();enterHome();return 1})("+was+")")

    def fingers(self, w):
        w.game('(panel(),port=0,moved=true,hunters.length=0,cargo=0,sector(tile(-6,3)),resetFlight(0,0),homeView(true),target=null,1)')
        wide, high = w.js('[innerWidth,innerHeight]')
        x, y = wide/2, high*.4
        w.drag([(x, y), (x+30, y+10), (x+90, y+60)])
        w.wait('loose||panX||panY', 'a drag that looks around', 5)
        w.game('(homeView(true),1)')
        w.tap(x+90, y-40)
        w.wait('!!target', 'a tap that flies', 5)
        if w.touch and hasattr(w, 'pinch'):
            w.pinch(x, y, 130, 35)
            w.wait('want>.5', 'a pinch', 5)
        w.game('(homeView(true),target=null,1)')
        # Two fingers as events, where the driver has only one.
        w.js("""(()=>{const v=document.getElementById('view'),keep=v.setPointerCapture;v.setPointerCapture=()=>{};
            const say=(type,id,x)=>v.dispatchEvent(new PointerEvent(type,{pointerId:id,clientX:x,clientY:300,button:type==='pointermove'?-1:0,bubbles:true}));
            say('pointerdown',71,60);say('pointerdown',72,320);for(let i=0;i<8;i++){say('pointermove',71,60+i*12);say('pointermove',72,320-i*12)}
            say('pointerup',71,144);say('pointerup',72,236);v.setPointerCapture=keep;return 1})()""")
        w.wait('want>.5', 'two fingers that zoom', 5)
        w.game('(homeView(true),1)')
        # From afar the way home, Find me and the boost are all at hand, and the way home comes no closer.
        w.game("(port=0,cargo=30,arrive(tile(-6,2),0,0),homeView(true),moved=true,setDepth(2),1)")
        w.wait("viewScale<scale*.2&&['nest','home','boost'].every(i=>!document.getElementById(i).hidden)", 'three buttons in a view from afar', 15)
        self.picture(w, '13-from-afar')
        w.press('nest')
        time.sleep(1)
        # The planet may stand in this very square. Then the spirit just steers for it.
        assert w.game('!!target&&depth===2'), w.game('JSON.stringify([!!homing,!!target,depth])')
        w.press('home')
        w.wait('depth===0&&abs(viewScale/scale-1)<.3', 'Find me', 10)
        w.game('(cargo=0,hunters.length=0,target=null,homing=null,homeView(true),1)')
        # What a long press or a second tap may not do: select the page or zoom it.
        styles = w.js("""JSON.stringify(Object.fromEntries(['view','boost','teams','trust','panel','close'].map(id=>{const s=getComputedStyle(document.getElementById(id));return [id,[s.webkitUserSelect||s.userSelect,s.touchAction,s.fontSize].join(' ')]})))""")
        self.tell('styles', styles)
        # Two fingers on the trackpad of a Mac: Safari has events of its own, the others a wheel with Ctrl.
        self.tell('trackpad events', w.js("'ongesturestart' in window"))
        w.js("(()=>{const v=document.getElementById('view');for(const [type,scale] of [['gesturestart',1],['gesturechange',.7],['gesturechange',.4],['gestureend',.4]]){const e=new Event(type,{bubbles:true,cancelable:true});Object.assign(e,{scale,clientX:200,clientY:300});v.dispatchEvent(e);window.gestureStopped=e.defaultPrevented}return 1})()")
        self.tell('trackpad pinch', w.game("'depth '+want.toFixed(2)+', page zoom stopped: '+gestureStopped"))
        w.game('(homeView(true),1)')
        # A pinch over a page may not zoom the browser's window: over the game nothing would bring it back.
        w.game("(panel('help'),1)")
        if w.touch and hasattr(w, 'pinch'):
            w.pinch(x, high*.5, 40, 150)
        elif w.touch and hasattr(w, 'spread'):
            w.spread(x, high*.5)
        time.sleep(.6)
        assert w.js('visualViewport.scale') == 1, 'a pinch over a page zoomed the window'
        # A long press on a button is not a wish to copy its name.
        assert w.js("[...document.querySelectorAll('button,canvas')].every(b=>(s=>(s.webkitUserSelect||s.userSelect)==='none')(getComputedStyle(b)))"), 'text of a button can be selected'
        w.game('(panel(),1)')

    def sound(self, w):
        w.game("(toggleSound(),1)")
        w.press('audio')
        time.sleep(.5)
        if w.game('muted'):
            w.press('audio')
        w.tap(w.js('innerWidth')/2, w.js('innerHeight')*.35)
        w.wait("actx&&actx.state==='running'", 'sound after a tap', 6)
        first = w.game('actx?[actx.state,actx.currentTime,muted]:null')
        time.sleep(1)
        then = w.game('actx?[actx.state,actx.currentTime,muted]:null')
        self.tell('sound', f'{first} then {then}')
        assert then and then[0] == 'running' and not then[2], 'no sound after a tap'
        w.game("(()=>{const a=actx.createAnalyser();a.fftSize=2048;gain.connect(a);window.ear=a;bell(440,1.5);return 1})()")
        time.sleep(.4)
        loud = w.js("(()=>{const d=new Float32Array(2048);ear.getFloatTimeDomainData(d);return Math.max(...d.map(Math.abs))})()")
        self.tell('loudness of a bell', round(loud, 4))
        assert loud > .001, 'silence'

    def keeping(self, w):
        """Light, place and planet after a reload."""
        w.game("(port=0,sector(tile(-6,3)),resetFlight(200,-300),target=null,cargo=33,shards=341,saveShards&&saveShards(),saveHome(),1)")
        time.sleep(1)
        w.game('(saveHome(),1)')
        was = w.game('[home.id,stage,Math.round(cargo),shards]')
        w.reload()
        now = w.game('[home.id,stage,Math.round(cargo),shards]')
        self.tell('before and after a reload', f'{was} {now}')
        assert was[0] == now[0] and was[1] == now[1] and now[2] >= 33 and now[3] == was[3]
        w.js("(window.kept='?',navigator.storage&&navigator.storage.persisted?navigator.storage.persisted().then(v=>window.kept=String(v)):window.kept='unknown',1)")
        time.sleep(.3)
        self.tell('storage is marked to stay', w.js('kept'))

    def keys(self, w):
        w.js("(()=>{const t=performance.now();with(umbraDoor){const k=keyPair(new Uint8Array(32).fill(7)),a=performance.now();for(let i=0;i<9;i++)sign(k,new Uint8Array(99).fill(i));window.keysDone=`made in ${Math.round(a-t)} ms, signs in ${((performance.now()-a)/9).toFixed(1)}`}return 1})()")
        self.tell('a planet key', w.js('keysDone'))

    def second_planet(self, w):
        w.game("(panel(),cargo=0,hunters.length=0,enterHome(),1)")
        old = w.game('home.id')
        w.game("(panel('planets'),1)")
        w.js("(document.getElementById('another').open=true,document.getElementById('newName').value='Café Ö',document.getElementById('makePlanet').click(),1)")
        w.wait(f"home.id!=='{old}'&&home.name==='Café Ö'", 'the second planet', 10)
        self.picture(w, '14-planets')
        w.game(f"(panel(),travelTo('{old}'),1)")
        w.wait(f"home.id==='{old}'", 'the way back', 10)
        w.wait("ownKeys().address.length===52", 'keys', 10)

    def files(self, w):
        """The planet as a file, out and in again."""
        w.js("(()=>{window.saved=[];const make=URL.createObjectURL.bind(URL);URL.createObjectURL=f=>{f.text().then(t=>saved.push([f.name,t]));return make(f)};navigator.canShare=undefined;return 1})()")
        w.game("(panel('carry'),1)")
        w.wait("!$('pack').disabled", 'the copy button')
        w.click('pack')
        until(lambda: w.js('saved.length'), 'the file', 10)
        name, size = w.js('[saved[0][0],saved[0][1].length]')
        self.tell('planet file', f'{name}, {size} characters')
        assert name.endswith('.txt')
        w.js("(()=>{const i=document.getElementById('file'),d=new DataTransfer();d.items.add(new File([saved[0][1]],'planet.txt',{type:'text/plain'}));i.files=d.files;i.dispatchEvent(new Event('change'));return 1})()")
        w.wait('!!offer', 'the file opened', 10)
        self.picture(w, '15-file')
        w.game('(panel(),1)')
        w.js("(()=>{const share=[];navigator.canShare=()=>true;navigator.share=o=>{share.push(o.files[0].type+' '+o.files[0].size);return Promise.resolve()};window.pictures=share;return 1})()")
        w.game('(shareHome(),1)')
        time.sleep(2)
        self.tell('picture for a friend', w.js('JSON.stringify(pictures)+saved.length'))

    def camera(self, w):
        """The moving code goes from one canvas through a video back into the camera's reader."""
        made = w.js("(()=>{try{const c=document.createElement('canvas');c.getContext('2d');return !!(c.captureStream&&c.captureStream(20))}catch(e){return String(e)}})()")
        self.tell('camera interface', w.js("!!(navigator.mediaDevices&&navigator.mediaDevices.getUserMedia)"))
        if isinstance(w, Wired) and w.port == SAFARI:       # it has a camera of its own for tests
            w.game('(openDeal(null),1)')
            w.click('scanCode')
            time.sleep(3)
            self.tell('Safari\'s test camera', w.js("(v=>[v.videoWidth,v.videoHeight,v.paused,v.readyState].join())(document.getElementById('eye'))+' '+document.getElementById('sideNote').textContent"))
            self.picture(w, '16-own-camera')
            w.game('(panel(),1)')
        if made is not True:
            self.tell('camera', 'no canvas stream in this engine: '+str(made))
            return
        w.game("""(()=>{const note=cardNote(),c=document.createElement('canvas'),g=c.getContext('2d'),m=document.createElement('canvas');c.width=1280;c.height=720;let n=0;
            const beat=()=>{drawBig(picture(note,n++),m);g.fillStyle='#777';g.fillRect(0,0,1280,720);g.imageSmoothingEnabled=false;g.save();g.translate(640,360);g.rotate(.06);g.drawImage(m,-260,-260,520,520);g.restore()};
            beat();window.film=setInterval(beat,150);document.body.append(c);c.style.cssText='position:fixed;left:0;top:0;width:320px;opacity:.02;pointer-events:none';
            const media=navigator.mediaDevices||{};Object.defineProperty(navigator,'mediaDevices',{configurable:true,value:media});
            Object.defineProperty(media,'getUserMedia',{configurable:true,value:()=>Promise.resolve(c.captureStream(20))});return 1})()""")
        w.game('(openDeal(null),1)')
        began = time.monotonic()
        w.click('scanCode')
        time.sleep(.6)
        self.picture(w, '16-camera')
        try:
            until(lambda: 'own code' in w.text('sideNote'), 'the code read from the video', 30)
        except RuntimeError:
            raise RuntimeError(w.js("[document.getElementById('sideNote').textContent,(v=>[v.videoWidth,v.videoHeight,v.paused,v.readyState,v.hidden,v.currentTime].join())(document.getElementById('eye'))].join(' / ')")) from None
        self.tell('moving code', f'read in {time.monotonic()-began:.1f} s')
        w.js('(clearInterval(film),1)')
        w.game('(panel(),1)')

    # ---------- two of them ----------
    def meeting(self, a, b):
        for w in (a, b):
            w.meet(self.wire.url)
        for w, x in ((a, 0), (b, 260)):
            w.game(f'(panel(),cargo=0,hunters.length=0,port=0,sector(tile(-6,2)),resetFlight({x},0),homeView(true),moved=true,target=null,1)')
        other = f"pilots.get({b.game('pilotID')})"
        a.wait('!!'+other, 'the other pilot', 90)
        b.wait(f"pilots.has({a.game('pilotID')})", 'being seen', 90)
        a.wait(f'abs({other}.tX-gX()-260)<60', 'positions')
        b.game("(say('Привіт, Umbra 👋'),1)")
        a.wait(f"{other}.line&&{other}.line.s==='Привіт, Umbra 👋'", 'chat')
        self.picture(a, '17-friend')

    def visiting(self, a, b):
        b.game("(home.name='Borshch',showPlanet(),1)")
        a.wait("[...looks.values()].some(l=>l.name==='Borshch')", 'a look at the planet', 40)
        a.game("(showPlanet(),1)")
        b.wait('planets.size>0', 'the planet of the other', 40)
        a.game("(goThere([...looks.values()].find(l=>l.name==='Borshch')),1)")
        a.wait("guest&&guest.name==='Borshch'", 'arriving', 60)
        time.sleep(1)
        self.picture(a, '18-visit')
        # Through a gate with a load: to the friend, and home.
        for word, there in (('Visit', "guest&&guest.name==='Borshch'&&cargo===55"), ('Go home', 'port&&!cargo')):
            a.game("(guest=null,port=0,arrive(tile(-6,2),0,0),homeView(true),moved=true,steerTo(waygate(stage)),1)")
            a.wait('atGate()', 'the gate', 30)
            kept = a.game("(hunters.length=0,cargo=55,rare=0,openGate(),shards)")
            time.sleep(.4)
            self.picture(a, '18-gate')
            assert a.js("(s=>s.scrollWidth-s.clientWidth)(document.getElementById('panel'))") <= 0, 'the gate is wider than its page'
            a.js("([...document.querySelectorAll('#gateList button')].find(b=>b.textContent==='"+word+"').click(),1)")
            a.wait(there, word+' through a gate with a load', 30)
            if word == 'Go home':
                assert a.game('shards') >= kept+55, a.game('JSON.stringify([shards,cargo])')
        self.tell('a gate', 'leads to a friend and home with a load')

    def promising(self, a, b):
        a.game(f"(guest=null,port=0,sector(tile(-6,2)),resetFlight(0,0),moved=true,openDeal('{b.game('ownKeys().address')}'),1)")
        b.game(f"(openDeal('{a.game('ownKeys().address')}'),1)")
        time.sleep(.5)
        b.js("(()=>{const s=document.getElementById('trust');s.value='10';s.dispatchEvent(new Event('change'));return 1})()")
        until(lambda: 'owe 10' in a.text('dealNote'), 'their trust', 30)
        self.picture(a, '19-promise')
        a.js("(document.getElementById('units').value='3',1)")
        a.click('owe')
        time.sleep(.2)
        a.click('owe')
        until(lambda: re.search('owes? you 3', b.text('dealState')), 'the promise', 30)
        for w in (a, b):
            w.game('(panel(),1)')

    def writing(self, a, b):
        """Private messages, from one side of the first sun to the other."""
        for w, x in ((a, -5), (b, 5)):
            w.game(f'(guest=null,port=0,sector(tile({x},2)),resetFlight(0,0),moved=true,1)')
        for one, two, text in ((a, b, 'Чую тебе. Dusk?'), (b, a, 'On my way 🌒')):
            to, me = one.game("[...planets.keys()][0]"), one.game('ownKeys().address')
            assert one.game(f"writeLetter('{to}','{text}')&&(postNow('{to}'),true)")
            two.wait(f"lettersOf('{me}').m.some(l=>l[4]==='{text}')", 'a private message', 60)
        a.game("(openLetters([...planets.keys()][0]),1)")
        time.sleep(.5)
        self.picture(a, '19-messages')
        for w in (a, b):
            w.game('(panel(),1)')
        # A name for friends only: typed in, given to one, seen there.
        a.game("(panel('friends'),1)")
        a.js("(document.getElementById('myName').value='Василь',1)")
        a.click('nameKept')
        assert a.game('myName()') == 'Василь' and 'Василь' in a.text('nameNote'), a.text('nameNote')
        assert 'does not see your name' in a.text('friendList'), a.text('friendList')
        me = a.game('ownKeys().address')
        assert b.game(f"titleFor(planets.get('{me}'))").count('⌂') == 0
        a.js("(document.querySelector('#friendList button').click(),1)")
        b.wait(f"titleFor(planets.get('{me}')).startsWith('Василь ⌂ ')", 'the name at the friend', 60)
        until(lambda: 'sees you as Василь' in a.text('friendList'), 'the word that it is there', 20)
        self.picture(a, '19-friends')
        assert a.js("(s=>s.scrollWidth-s.clientWidth)(document.getElementById('panel'))") <= 0, 'the friends are wider than their page'
        b.game("(panel('letters'),1)")
        time.sleep(.3)
        self.picture(b, '19-friends-there')
        for w in (a, b):
            w.game('(panel(),1)')

    def linking(self, a, b):
        a.game("(panel('carry'),startPair(),1)")
        a.wait('!!pair&&lanes.has(pair.code)', 'a code')
        time.sleep(.4)
        self.picture(a, '20-link')
        b.game('(panel(),join('+json.dumps(a.game('pair.code'))+'),1)')
        b.wait('offer&&offer.chain||link&&!link.fresh', 'the other planet', 40)
        b.game("(offer&&offer.chain&&$('take').onclick(),1)")
        b.wait('link&&!link.fresh&&home.id==='+json.dumps(a.game('home.id')), 'one planet', 40)
        a.wait('resting()', 'the first one resting', 30)
        until(lambda: a.game('shards') == b.game('shards'), 'the same light on both')
        b.game("(shards+=7,home.trips++,saveLocal('shards',String(shards)),saveHome(),1)")
        light = b.game('shards')
        a.wait(f'shards==={light}', 'news from the other device', 30)
        a.click('flyHere')
        b.wait('resting()', 'the flight changing hands', 30)
        for w in (a, b):
            w.game('(panel(),leave(),1)')

    # ---------- the installed game ----------
    def installed(self, w, site, stop):
        w.go(site)
        inside = "document.querySelector('iframe').contentDocument"
        ready = f"(n=>!!n&&n.textContent.startsWith('Ready offline'))({inside}&&{inside}.getElementById('offline-status'))"
        until(lambda: w.js(ready), 'the offline copy', 40)
        until(lambda: w.js("!!navigator.serviceWorker.controller"), 'the worker', 20)
        time.sleep(1)
        self.picture(w, '21-site')
        stop()
        w.go(site)
        until(lambda: w.js(f"(d=>!!d&&!!d.getElementById('issue')&&d.getElementById('issue').hidden)({inside})"), 'the game with no server', 30)


# ---------- the servers of the test ----------
class Handler(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        name = self.path.split('?')[0].split('#')[0].rsplit('/', 1)[1]
        body = {'game': self.server.html, 'blank': b'<!doctype html><title>Umbra</title>'}.get(name)
        self.send_response(200 if body else 404)
        self.send_header('Content-Type', 'text/html; charset=utf-8')
        self.end_headers()
        self.wfile.write(body or b'')

    def log_message(self, *_):
        pass


class Files(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header('Cache-Control', 'no-store')
        super().end_headers()

    def log_message(self, *_):
        pass


def serve(handler, **more):
    server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), handler)
    server.__dict__.update(more)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server


def play(make, name, folder, only=''):
    html = GAME.read_text().replace('<style>', FIRST+'<style>', 1)
    server, wire = serve(Handler, html=html.encode()), Broker()
    trip = Trip(make, f'http://127.0.0.1:{server.server_port}/', wire, folder, name)
    began = time.monotonic()
    w = make(True)
    alone = {'start': trip.begin, 'a new player': trip.newcomer, 'pages': trip.pages, 'scenes': trip.scenes, 'a wave': trip.wave, 'a called one': trip.called, 'skills': trip.skills, 'a homecoming': trip.homecoming,
             'fingers': trip.fingers, 'sound': trip.sound, 'keys': trip.keys, 'after a reload': trip.keeping, 'a second planet': trip.second_planet,
             'files': trip.files, 'camera': trip.camera}
    if name == 'iphone':
        # Its finger comes and goes seconds late, and next to it the Mac has no strength left for a friend's window.
        alone = {k: alone[k] for k in ('start', 'scenes', 'a wave', 'a called one', 'skills', 'a homecoming', 'sound', 'keys', 'after a reload', 'a second planet', 'files', 'camera')}
        only = only or 'start scenes a wave a called one skills a homecoming sound keys after a reload a second planet files camera'
    for title, f in alone.items():
        if not only or title in only or title == 'start':
            trip.part(title, f, w)
    if not only or 'two' in only:
        other = make(False)
        trip.part('the other window', lambda v: v.open(trip.url), other)
        w.start(trip.url+'game')
        for title, f in {'one sky for everybody': trip.same_sky, 'meeting': trip.meeting, 'visiting': trip.visiting, 'promising': trip.promising, 'writing': trip.writing, 'linking': trip.linking}.items():
            trip.part(title, f, w, other)
        other.close()
    if not only or 'installed' in only:
        with tempfile.TemporaryDirectory() as temp:
            game = Path(temp, 'game.html')
            game.write_text(html)
            build(game, Path(temp, 'site/umbra'))
            site = serve(functools.partial(Files, directory=str(Path(temp, 'site'))))

            def stop():
                site.shutdown()
                site.server_close()
            trip.part('installed, with no server', lambda v: trip.installed(v, f'http://127.0.0.1:{site.server_port}/umbra/', stop), w)
    w.close()
    print(f'{name}: {len(trip.failed)} failed {trip.failed}, {time.monotonic()-began:.0f} s', flush=True)
    if folder:
        (folder/f'told-{name}.json').write_text(json.dumps(trip.told, indent=1, ensure_ascii=False))
    return trip


@contextlib.contextmanager
def driver(name, port, *more):
    process = subprocess.Popen([name, *more])
    try:
        def ready():
            try:
                with urllib.request.urlopen(f'http://127.0.0.1:{port}/status', timeout=5) as answer:
                    return json.load(answer)['value']['ready']
            except OSError:
                return False
        until(ready, name, 120)
        yield
    finally:
        process.terminate()
        process.wait(timeout=10)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('engine', choices=['chromium', 'webkit', 'firefox', 'safari', 'iphone'])
    parser.add_argument('--pictures', type=Path)
    parser.add_argument('--wide', action='store_true', help='a laptop with a mouse first')
    parser.add_argument('--only', default='', help='names of parts')
    options = parser.parse_args()
    folder, name = options.pictures, options.engine
    if folder:
        folder.mkdir(parents=True, exist_ok=True)
    phone, laptop = (390, 844), (1280, 800)
    if name in ('safari', 'iphone'):
        with driver('safaridriver', SAFARI, '-p', str(SAFARI)), driver('chromedriver', 9515, '--port=9515', '--silent'):
            wishes = {'browserName': 'Safari', 'platformName': 'iOS', 'safari:useSimulator': True, 'safari:deviceType': 'iPhone'} if name == 'iphone' else {'browserName': 'Safari'}

            def make(first):
                # Safari gives one window at a time, so the friend has Chrome.
                if first:
                    return Wired(SAFARI, wishes, name == 'iphone', None if name == 'iphone' else laptop)
                for tries in range(4):          # a Mac that is busy with an iPhone does not start Chrome at once
                    with contextlib.suppress(RuntimeError):
                        return Wired(9515, {'browserName': 'chrome', 'goog:chromeOptions': {'args': ['--headless=new', '--window-size=1280,800']}}, False)
                    time.sleep(10)
                raise RuntimeError('Chrome did not start')
            trip = play(make, name, folder, options.only)
    else:
        from playwright.sync_api import sync_playwright
        with sync_playwright() as lib:
            browser = getattr(lib, name).launch(**({'firefox_user_prefs': {'media.autoplay.default': 1}} if name == 'firefox' else {}))
            other = browser if name == 'chromium' else lib.chromium.launch()
            print('   browser:', name, browser.version, flush=True)

            def make(first):
                if first:
                    return Lively(browser, name, laptop if options.wide else phone, not options.wide)
                return Lively(other, 'chromium', phone if options.wide else laptop, options.wide)
            trip = play(make, name+('-wide' if options.wide else ''), folder, options.only)
            browser.close()
    sys.exit(bool(trip.failed or trip.told.get('errors')))


if __name__ == '__main__':
    main()
