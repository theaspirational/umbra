# SPDX-License-Identifier: MPL-2.0
"""Smoke-test the actual Pages artifact with ChromeDriver on an Ubuntu runner."""
import contextlib
import functools
import http.server
import json
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import urllib.request
from pathlib import Path

from build_site import HERE, build


def until(check, label, timeout=25):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = check()
        if result:
            return result
        time.sleep(0.25)
    raise RuntimeError('Timed out waiting for ' + label)


def command(method, path, payload=None):
    request = urllib.request.Request('http://127.0.0.1:9515/' + path,
                                     data=None if payload is None else json.dumps(payload).encode(),
                                     headers={'Content-Type': 'application/json'}, method=method)
    with urllib.request.urlopen(request, timeout=45) as response:
        return json.load(response)['value']


def running():
    try:
        return command('GET', 'status')['ready']
    except OSError:
        return False


class Handler(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        # A successful second load must come from the service worker.
        self.send_header('Cache-Control', 'no-store')
        super().end_headers()


@contextlib.contextmanager
def server(root):
    handler = functools.partial(Handler, directory=root)
    with http.server.ThreadingHTTPServer(('127.0.0.1', 0), handler) as httpd:
        thread = threading.Thread(target=httpd.serve_forever, daemon=True)
        thread.start()
        try:
            yield f'http://127.0.0.1:{httpd.server_port}/umbra/'
        finally:
            httpd.shutdown()
            thread.join()


def play(js, post):
    """Fly from home, wake a star, come back and reload. Real clicks and touches."""
    game = """
        const d=document.querySelector('iframe').contentDocument;
        const el=id=>d.getElementById(id),w=d.defaultView;
    """
    assert js(game+"""
        if(['galaxy','course','ping'].some(el)||!el('nest').hidden)return false;
        // The website may still serve a release from before 4.6, which had no familiars.
        if(el('crew')){
          el('crew').click();
          if(el('familiars').hidden||el('teams').children.length!==5||!el('crewCount').textContent.startsWith('1 '))return false;
          el('close').click()
        }
        if(el('audio').getAttribute('aria-pressed')!=='true')return false;
        el('audio').click();
        if(el('audio').getAttribute('aria-pressed')!=='false')return false;
        el('audio').click();
        return el('audio').getAttribute('aria-pressed')==='true';
    """)
    # ChromeDriver sends both fingers in the same tick.
    cx, cy = js(game+"""
        const box=document.querySelector('iframe').getBoundingClientRect();
        return [Math.round(box.x+box.width/2),Math.round(box.y+box.height/2)]
    """)

    def finger(side):
        def move(dx, ms):
            return {'type': 'pointerMove', 'origin': 'viewport', 'duration': ms,
                    'x': cx+side*dx, 'y': cy}
        return {'type': 'pointer', 'id': str(side), 'parameters': {'pointerType': 'touch'},
                'actions': [move(114, 0), {'type': 'pointerDown', 'button': 0}, move(48, 270),
                            {'type': 'pointerUp', 'button': 0}]}
    post('actions', {'actions': [finger(-1), finger(1)]})
    until(lambda: js(game+"return !el('home').hidden"), 'zoom by pinch')
    js(game+"el('home').click()")
    until(lambda: js(game+"return el('home').hidden"), 'Find me')
    print('PASS default sound, pinch and Find me', flush=True)
    # The corner of the screen is open space beyond the planet. A newcomer sees
    # the way home with the first light, or once home is far.
    tapped = [0]

    def left():
        if js(game+"return !el('nest').hidden"):
            return True
        if time.monotonic() > tapped[0] + 2:
            post('actions', {'actions': [{'type': 'pointer', 'id': 'tap', 'parameters': {'pointerType': 'touch'},
                 'actions': [{'type': 'pointerMove', 'origin': 'viewport', 'duration': 0, 'x': cx+150, 'y': cy-300},
                             {'type': 'pointerDown', 'button': 0}, {'type': 'pointerUp', 'button': 0}]}]})
            tapped[0] = time.monotonic()
        return False
    until(left, 'leaving home by a tap', 60)

    def journey(check):
        return js(game+"""
            el('help').click();el('journey').click();
            const ok=el('memoryMode').textContent.includes('IndexedDB')&&%s;
            el('close').click();
            return ok
        """ % check)
    until(lambda: journey("/✦ [1-9]/.test(el('memoryCount').textContent)"), 'a star woken in flight')
    js(game+"el('nest').click()")
    until(lambda: js(game+"return el('nest').hidden"), 'the house button leading home', 60)
    print('PASS flight from home, a first star and the way back', flush=True)
    saved = js("return localStorage.getItem('umbra/p3/rings/home')")
    number = json.loads(saved)['n']
    post('refresh')
    until(lambda: js("""return !!document.querySelector('iframe')?.contentDocument
        ?.getElementById('issue')?.hidden"""), 'reload')
    until(lambda: journey("/✦ [1-9]/.test(el('memoryCount').textContent)"), 'the sky after a reload')
    assert json.loads(js("return localStorage.getItem('umbra/p3/rings/home')"))['n'] == number
    print('PASS home and IndexedDB sky after a reload', flush=True)


def test(site):
    manifest = json.loads((site / 'manifest.webmanifest').read_text())
    assert manifest['display'] == 'standalone'
    assert manifest['lang'] == 'en'
    assert manifest['scope'] == manifest['start_url'] == './'
    for icon in manifest['icons']:
        file = (site / icon['src']).read_bytes()
        assert file.startswith(b'\x89PNG') and icon['sizes'] == 'x'.join(
            str(int.from_bytes(file[i:i + 4], 'big')) for i in [16, 20])
    driver = subprocess.Popen(['chromedriver', '--port=9515'])
    try:
        until(running, 'ChromeDriver')
        browser = command('POST', 'session', {'capabilities': {'alwaysMatch': {
            'browserName': 'chrome', 'goog:chromeOptions': {'args': [
                '--headless=new', '--window-size=390,844', '--disable-dev-shm-usage']}}}})
        session = 'session/' + browser['sessionId']

        def post(action, data=None):
            return command('POST', session + '/' + action, data or {})

        def js(script):
            return post('execute/sync', {'script': script, 'args': []})

        def check_game():
            return js("""
                const doc=document.querySelector('iframe')?.contentDocument;
                const game=doc?.getElementById('view');
                const note=doc?.getElementById('offline-status');
                return !!(game?.width && doc.getElementById('issue')?.hidden &&
                  note?.textContent.startsWith('Ready offline') &&
                  navigator.serviceWorker?.controller?.state === 'activated');
            """)

        with tempfile.TemporaryDirectory() as temp:
            webroot = Path(temp) / 'umbra'
            older = HERE.parent / 'tests/v3.html.in'
            build(older, webroot, 'v3.4.0')
            with server(temp) as origin:
                post('url', {'url': origin})
                until(check_game, 'initial install')
                print('PASS first flight and offline cache', flush=True)
                shutil.copytree(site, webroot, dirs_exist_ok=True)
                if (site / 'universe.html').read_bytes() != older.read_bytes():
                    # Chrome can coalesce a single update request with initial
                    # activation. Exercise the real reconnect hook until the next
                    # worker takes control, without refreshing the first flight.
                    def announced():
                        return js("""
                            const note=document.querySelector('iframe').contentDocument
                              .getElementById('offline-status');
                            if (note.textContent.includes('Update available')) return true;
                            if (performance.now() >= (window.nextReconnect || 0)) {
                                window.nextReconnect = performance.now() + 2500;
                                window.dispatchEvent(new Event('online'));
                            }
                            return false;
                        """)
                    until(announced, 'new version announcement')
                    assert js("return document.querySelector('iframe').contentDocument.title.includes('3.4.0')")
                    print('PASS update preserved the running flight', flush=True)
                # A returning 3.4 pilot has relics, shards and a sky on this device.
                # The open guide pauses that flight, so it cannot save over them.
                js("""
                    document.querySelector('iframe').contentDocument.getElementById('help').click();
                    localStorage.setItem('umbra/p3/umbra/relics','[2,503]');
                    localStorage.setItem('umbra/p3/umbra/shards','77');
                    const open=indexedDB.open('umbra/m1/umbra/',1);
                    open.onsuccess=()=>open.result.transaction('skies','readwrite')
                      .objectStore('skies').put(new Uint8Array(512).fill(3),9999).transaction
                      .oncomplete=()=>window.skySaved=true;
                """)
                until(lambda: js('return !!window.skySaved'), 'saving a 3.4 sky')
                post('refresh')
                until(check_game, 'new flight')
                expected = (site / 'index.html').read_text().split('<title>')[1].split('</title>')[0]
                assert js('return document.title') == expected
                assert js("return document.querySelector('iframe').contentDocument.title").endswith(expected.split('v')[-1])
                print('PASS latest game starts on next launch', flush=True)
                js("""
                    window.oldSky=null;
                    const open=indexedDB.open('umbra/m1/umbra/',1);
                    open.onsuccess=()=>{
                        const got=open.result.transaction('skies').objectStore('skies').get(9999);
                        got.onsuccess=()=>{window.oldSky=got.result?.every(v=>v===3);open.result.close()}
                    }
                """)
                until(lambda: js('return window.oldSky'), 'the 3.4 sky after the update')
                assert js("""return localStorage.getItem('umbra/p3/umbra/relics')==='[2,503]' &&
                             localStorage.getItem('umbra/p3/umbra/shards')==='77'""")
                print('PASS 3.4 relics, shards and stars survive the update', flush=True)
                if js("return !!document.querySelector('iframe').contentDocument.getElementById('nest')"):
                    play(js, post)
                    post('refresh')
                    until(check_game, 'returning home')
            # No HTTP listener is left. A working app proves offline navigation.
            post('refresh')
            until(check_game, 'offline relaunch')
            assert js('return document.title') == expected
            assert js("""
                const doc=document.querySelector('iframe').contentDocument;
                doc.getElementById('help').click();
                return !doc.getElementById('guide').hidden && !doc.getElementById('shade').hidden;
            """)
            print('PASS flight and help opened with the web server shut down')
        command('DELETE', session)
    finally:
        driver.terminate()
        driver.wait(timeout=5)


if __name__ == '__main__':
    test(Path(sys.argv[1]))
