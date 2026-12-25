# SPDX-License-Identifier: MPL-2.0
"""Two real Chrome sessions meet through the real public servers, in the Pelagos test world."""
import base64
import functools
import http.server
import json
import os
import re
import subprocess
import sys
import tempfile
import threading
import time
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT/'pwa')]
import cljs  # noqa: E402
from build import render  # noqa: E402
from test_site import command, running, until  # noqa: E402


def hooked():
    """The game with a door for the test, as tests/umbra/door.cljs makes it."""
    html = render('pelagos', cljs.compiled('tests')+"\nself.E=s=>new Function('d','with(Math)with(d){return eval('+JSON.stringify(s)+')}')(umbraDoor);")
    packed = re.search("const packed='([^']+)'", html)[1]
    js = zlib.decompress(base64.b64decode(packed)).decode().replace("'use strict';", '', 1)     # for with
    return html.replace(packed, base64.b64encode(zlib.compress(js.encode())).decode())


class Pilot:
    def __init__(self, origin, size):
        browser = command('POST', 'session', {'capabilities': {'alwaysMatch': {
            'browserName': 'chrome', 'goog:chromeOptions': {'args': [
                '--headless=new', '--window-size='+size, '--disable-dev-shm-usage', '--no-sandbox']}}}})
        self.path = 'session/'+browser['sessionId']
        command('POST', self.path+'/url', {'url': origin})
        until(lambda: self.js('return !!window.E'), 'the game')

    def js(self, script):
        return command('POST', self.path+'/execute/sync', {'script': script, 'args': []})

    def do(self, code):
        return self.js('return E('+json.dumps(code)+')')

    def close(self):
        command('DELETE', self.path)


def pictures(a, b):
    """What the pages look like, if somebody wants to see it: PICTURES=folder python3 tests/meet.py"""
    folder = os.environ.get('PICTURES')
    if not folder:
        return
    Path(folder).mkdir(parents=True, exist_ok=True)

    def take(p, name):
        time.sleep(.7)
        shot = command('GET', p.path+'/screenshot')
        Path(folder, name+'.png').write_bytes(base64.b64decode(shot))
        print('PICTURE', name, shot.replace('\n', ''), flush=True)
    for p, other, size in ((a, b, 'phone'), (b, a, 'wide')):
        address = json.dumps(other.do('ownKeys().address'))
        take(p, size+'-flight')
        p.do('openLetters(null);0')
        take(p, size+'-list')
        p.do(f'openLetters({address});0')
        take(p, size+'-talk')
        p.do('panel("journey");document.getElementById("metCount").parentNode.open=true;document.getElementById("metCount").scrollIntoView();0')
        take(p, size+'-journey')
        p.do('panel("help");0')
        take(p, size+'-help')
        p.do('panel();openTalk();0')
        take(p, size+'-chat')
        p.do('closeTalk();0')


def main():
    driver = subprocess.Popen(['chromedriver', '--port=9515'])
    pilots = []
    try:
        until(running, 'ChromeDriver')
        with tempfile.TemporaryDirectory() as folder:
            Path(folder, 'index.html').write_text(hooked())
            handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=folder)
            server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), handler)
            threading.Thread(target=server.serve_forever, daemon=True).start()
            for size in ('412,915', '1280,800'):
                pilots.append(Pilot(f'http://127.0.0.1:{server.server_port}/', size))
            a, b = pilots
            started = time.monotonic()
            other = f"pilots.get({b.do('pilotID')})"
            wait = lambda code, label, limit=25, who=a: (until(lambda: who.do(code), label, limit), time.monotonic())[1]
            t = wait('!!'+other, 'meeting')
            print(f'PASS met without a code, {t-started:.1f} s after the second page opened', flush=True)
            time.sleep(4)
            print('Servers: '+', '.join(f"{name} {'open' if up else 'NOT open'}" for name, up in zip(
                ('EMQX', 'HiveMQ'), json.loads(a.do('JSON.stringify(brokers.map(b=>!!b.open))')))), flush=True)
            for p, x in ((a, 0), (b, 300)):
                p.do(f'sector(tile(-6,2));resetFlight({x},0);port=0;homeView(true);moved=true;0')
            wait(f'!!{other}&&Math.abs({other}.tX-gX()-300)<40', 'positions')
            b.do('cargo=60;home.arm=2;steerTo({x:300,y:900})')
            wait(f'{other}.arm===2&&{other}.tail>20&&{other}.track.length>9&&{other}.tY-gY()>700', 'flight, armour and tail')
            print('PASS flight, armour and tail', flush=True)
            b.do('steerTo({x:60,y:60})')
            wait(f'Math.hypot({other}.x-gX(),{other}.y-gY())<120', 'coming back')
            sent = time.monotonic()
            b.do('say("Привіт, Umbra")')
            t = wait(f'{other}.line?.s==="Привіт, Umbra"', 'chat')
            print(f'PASS chat, {t-sent:.2f} s', flush=True)
            sent = time.monotonic()
            b.do('home.name="Borshch";showPlanet();0')
            t = wait(f'{other}.title==="Borshch"', 'the proof of a planet', 30)
            print(f'PASS planet shown and proved, {t-sent:.2f} s', flush=True)
            t = wait('[...looks.values()].some(l=>l.name==="Borshch")', 'a look at the planet', 30)
            print(f'PASS planet on the map of the friend, {t-sent:.2f} s', flush=True)
            a.do('home.name="Solanum";showPlanet();0')
            wait(f"!!pilots.get({a.do('pilotID')})?.planet", 'the other planet', 30, b)
            for p, x in ((a, 0), (b, 9000)):     # out of sight of each other
                p.do(f'sector(tile(-6,2));resetFlight({x},0);port=0;moved=true;0')
            for one, two, text in ((a, b, 'Чую тебе. Meet me at Dusk?'), (b, a, 'On my way, with armour 2')):
                known = json.dumps(two.do('ownKeys().address')), json.dumps(one.do('ownKeys().address'))
                sent = time.monotonic()
                assert one.do(f'writeLetter({known[0]},{json.dumps(text)})&&(postNow({known[0]}),true)')
                t = wait(f'lettersOf({known[1]}).m.some(l=>l[4]==={json.dumps(text)})', 'a private message', 30, two)
                wait(f'waitingFor(lettersOf({known[0]})).length===0', 'the word that it is there', 15, one)
                print(f'PASS private message, {t-sent:.2f} s', flush=True)
            pictures(a, b)
            for i, name in enumerate(('EMQX', 'HiveMQ')):
                for p in pilots:  # leave only this server to both
                    p.do(f'brokers[{1-i}].hold||=brokers[{1-i}].url;brokers[{1-i}].url="wss://127.0.0.1:1/mqtt";brokers[{1-i}].ws?.close();'
                         f'if(brokers[{i}].hold)brokers[{i}].url=brokers[{i}].hold;redial();0')
                try:
                    wait(f'brokers[{i}].open&&!brokers[{1-i}].open', name, 40)
                    wait(f'brokers[{i}].open', name, 40, b)
                    b.do(f'me.x+={50+i*37};0')
                    x = b.do('gX()')
                    wait(f'!!{other}&&Math.abs({other}.tX-({x}))<3', 'position', 25)
                    print(f'PASS {name} alone carries both pilots', flush=True)
                except RuntimeError as error:
                    print(f'NOTE {name} alone failed: {error}', flush=True)
            for p in pilots:
                p.do('brokers.forEach(b=>{b.url=b.hold});redial();0')
            # Signal lost: a lost friend fades, then comes back without a reload.
            b.do('brokers.forEach(b=>{b.url="wss://127.0.0.1:1/mqtt";b.ws?.close()});0')
            wait('!'+other, 'fading', 30)
            b.do('brokers.forEach(b=>{b.url=b.hold});redial();0')
            wait('!!'+other, 'recovery', 40)
            print('PASS lost signal, recovery without a reload', flush=True)
            # Linked devices: a code, one planet, and the flight changing hands.
            a.do('panel();cargo=0;enterHome();shards+=400;home.trips=2;saveLocal("shards",String(shards));saveHome();startPair();0')
            wait('!!pair&&lanes.has(pair.code)', 'a code')
            sent = time.monotonic()
            b.do('panel();join('+json.dumps(a.do('pair.code'))+');0')
            wait('offer?.chain||link&&!link.fresh', 'the other planet', 30, b)
            b.do("offer?.chain&&$('take').onclick();0")
            t = wait('link&&!link.fresh&&home.id==='+json.dumps(a.do('home.id')), 'one planet', 20, b)
            wait('resting()', 'the first device resting', 20)
            until(lambda: b.do('shards') == a.do('shards'), 'the same light on both')    # either may have picked some up just now
            print(f'PASS linked by a code, {t-sent:.1f} s', flush=True)
            b.do('shards+=7;home.trips++;saveLocal("shards",String(shards));saveHome();0')
            sent = time.monotonic()
            t = wait('shards==='+str(b.do('shards')), 'news from the other device', 20)
            a.do('takeTurn();0')
            wait('resting()', 'handing over', 20, b)
            print(f'PASS news in {t-sent:.2f} s, and the flight changes hands', flush=True)
            for p in pilots:
                p.do('panel();leave();0')
            other = f"pilots.get({b.do('pilotID')})"      # another planet, another callsign
            wait('!!'+other, 'both flying again', 90)    # after another planet nobody sees you for up to a minute
            old = b.do('pilotID')
            command('POST', b.path+'/refresh', {})
            gone = time.monotonic()
            t = wait(f'!pilots.has({old})', 'the old callsign leaving', 20)
            until(lambda: b.js('return !!window.E'), 'the reloaded game')
            wait(f"pilots.has({b.do('pilotID')})", 'the friend after a reload')
            print(f'PASS reload, the old callsign left after {t-gone:.1f} s', flush=True)
            print('Traffic: '+a.do('JSON.stringify({pilots:pilots.size,errors:window.oops||0})'), flush=True)
    finally:
        for p in pilots:
            p.close()
        driver.terminate()
        driver.wait(timeout=5)


if __name__ == '__main__':
    main()
