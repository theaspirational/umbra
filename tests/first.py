# SPDX-License-Identifier: MPL-2.0
"""The first minutes in a real Chrome of the size of a phone, with real touches.

  python3 cljs.py tests && python3 tests/first.py [folder for pictures]

It needs Chrome and ChromeDriver. CHROME names another browser binary.
"""
import base64
import json
import os
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT/'pwa')]
from test_site import command, running, until  # noqa: E402

GAME = ROOT/'.dev/tests.html'


class Phone:
    def __init__(self, file=GAME, size=(390, 844), before=''):
        options = {'args': ['--headless=new', '--disable-dev-shm-usage', '--no-sandbox', '--allow-file-access-from-files'],
                   'mobileEmulation': {'deviceMetrics': {'width': size[0], 'height': size[1], 'pixelRatio': 2, 'touch': True}}}
        if os.environ.get('CHROME'):
            options['binary'] = os.environ['CHROME']
        made = command('POST', 'session', {'capabilities': {'alwaysMatch': {'browserName': 'chrome', 'goog:chromeOptions': options}}})
        self.path = 'session/'+made['sessionId']
        # Nobody else is in this sky.
        self.cdp('Page.addScriptToEvaluateOnNewDocument', source="try{localStorage.setItem('umbra/p3/rings/solo','1')}catch{};"+before)
        self.go(file)

    def cdp(self, cmd, **params):
        return command('POST', self.path+'/goog/cdp/execute', {'cmd': cmd, 'params': params})

    def go(self, file=GAME):
        command('POST', self.path+'/url', {'url': Path(file).resolve().as_uri()})
        until(lambda: self.js("document.getElementById('issue').hidden"), 'the start')

    def js(self, code):
        return command('POST', self.path+'/execute/sync', {'script': 'return '+code, 'args': []})

    def game(self, code):
        return self.js('(()=>{with(Math)with(umbraDoor){return '+code+'}})()')

    def tap(self, x, y):
        command('POST', self.path+'/actions', {'actions': [{'type': 'pointer', 'id': 'finger', 'parameters': {'pointerType': 'touch'}, 'actions': [
            {'type': 'pointerMove', 'origin': 'viewport', 'duration': 0, 'x': round(x), 'y': round(y)},
            {'type': 'pointerDown', 'button': 0}, {'type': 'pause', 'duration': 60}, {'type': 'pointerUp', 'button': 0}]}]})

    def press(self, name):
        x, y, hidden = self.js(f"(b=>{{const r=b.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2,!r.width]}})(document.getElementById({json.dumps(name)}))")
        assert not hidden, name+' is not there'
        self.tap(x, y)

    def buttons(self):
        return self.js("[...document.querySelectorAll('#buttons button')].filter(b=>b.offsetWidth).map(b=>b.id)")

    def cue(self):
        return self.game("(c=>c?[c.id,c.words,c.spot&&c.spot.x!==undefined?[sx(c.spot.x),sy(c.spot.y)]:null]:null)(cue())")

    def picture(self, folder, name):
        if folder:
            Path(folder).mkdir(parents=True, exist_ok=True)
            (Path(folder)/(name+'.jpg')).write_bytes(base64.b64decode(self.cdp('Page.captureScreenshot', format='jpeg', quality=60)['data']))

    def close(self):
        command('DELETE', self.path)


def newcomer(folder):
    p = Phone()
    began = time.monotonic()
    until(lambda: (p.cue() or [0, 0])[1] > 0.9, 'the first cue')
    p.picture(folder, '1-first')
    assert p.buttons() == ['audio', 'help'], p.buttons()
    p.tap(*p.cue()[2])
    time.sleep(1)
    p.picture(folder, '2-out')

    def enough():
        c = p.cue()
        if c and c[2] and not p.game('!!target'):
            x, y = c[2]
            p.tap(min(max(x, 40), 350), min(max(y, 130), 700))
        return c
    until(lambda: enough() and p.game('cargo'), 'the first light', 40)
    light = time.monotonic()-began
    until(lambda: (enough() or [0])[0] == 'home', 'enough light', 60)
    until(lambda: p.cue()[1] > 0.9, 'the words')
    p.picture(folder, '3-home')
    p.press('nest')
    until(lambda: (p.cue() or [0])[0] == 'first', 'light for the first familiar', 40)
    assert p.game('crewTotal()===1&&shards>=9'), 'nobody comes by themselves'
    until(lambda: p.cue()[1] > 0.9, 'the words')
    p.picture(folder, '4-first')
    p.press('crew')
    until(lambda: p.js("!document.getElementById('familiars').hidden"), 'the page of the familiars')
    p.picture(folder, '4-shop')
    was = p.game('shards')
    p.js("document.getElementById('hire').click()")
    assert p.game('crewTotal()===2&&idleCount()===1&&home.spent===9&&shards') == was-9
    p.press('close')
    time.sleep(2)
    p.picture(folder, '4-familiar')
    print(f'PASS a new player has light after {light:.0f} s and a familiar after {time.monotonic()-began:.0f} s', flush=True)
    assert 'boost' not in p.buttons() and 'crew' in p.buttons() and 'switch' not in p.buttons(), p.buttons()
    p.press('crew')
    until(lambda: p.js("!document.getElementById('familiars').hidden"), 'the page of the familiars')
    p.picture(folder, '5-jobs')
    p.js("document.querySelectorAll('#teams button')[3].click()")
    p.press('close')
    assert p.game('!idleCount()&&!visible')
    p.press('help')
    time.sleep(.4)
    wide, tall, seen = p.js("(s=>[s.scrollWidth-s.clientWidth,s.scrollHeight,s.clientHeight])(document.getElementById('panel'))")
    assert wide <= 0, 'the page is wider than the phone'
    p.picture(folder, '6-help')
    p.js("(document.querySelectorAll('#guide details').forEach(d=>d.open=true),document.getElementById('panel').scrollTop=520)")
    p.picture(folder, '7-help-open')
    p.press('close')
    for page in ('planets', 'journey', 'gate', 'carry'):
        p.game(f"panel('{page}')")
        time.sleep(.3)
        p.picture(folder, '8-'+page)
        assert p.js("(s=>s.scrollWidth-s.clientWidth)(document.getElementById('panel'))") <= 0, page
        p.game('panel()')
    until(lambda: not p.game('visible'), 'the closed page')
    # What was learned stays after a reload.
    p.game("(learn('map'),1)")
    p.go()
    assert p.game("learned.has('map')&&home.trips>0")
    p.close()
    print('PASS its pages fit the phone, and nothing is learned twice', flush=True)


def main():
    driver = subprocess.Popen(['chromedriver', '--port=9515'])
    try:
        until(running, 'ChromeDriver')
        newcomer(sys.argv[1] if len(sys.argv) > 1 else '')
    finally:
        driver.terminate()
        driver.wait(timeout=5)


if __name__ == '__main__':
    main()
