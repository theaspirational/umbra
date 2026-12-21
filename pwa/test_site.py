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
            build(HERE.parent / 'tests/v1.html.in', webroot, 'v1.0.0')
            with server(temp) as origin:
                post('url', {'url': origin})
                until(check_game, 'initial install')
                print('PASS first flight and offline cache', flush=True)
                shutil.copytree(site, webroot, dirs_exist_ok=True)
                if (site / 'universe.html').read_bytes() != (HERE.parent / 'tests/v1.html.in').read_bytes():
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
                    assert js("return document.querySelector('iframe').contentDocument.title.includes('1.0.0')")
                    print('PASS update preserved the running flight', flush=True)
                post('refresh')
                until(check_game, 'new flight')
                expected = (site / 'index.html').read_text().split('<title>')[1].split('</title>')[0]
                assert js('return document.title') == expected
                assert js("return document.querySelector('iframe').contentDocument.title").endswith(expected.split('v')[-1])
                print('PASS latest game starts on next launch', flush=True)
                if js("return !!document.querySelector('iframe').contentDocument.getElementById('passage')"):
                    game = """
                        const d=document.querySelector('iframe').contentDocument;
                        const el=id=>d.getElementById(id),w=d.defaultView;
                    """
                    assert js(game+"""
                        if(['galaxy','course','nav','ping'].some(el))return false;
                        if(el('audio').getAttribute('aria-pressed')!=='true')return false;
                        el('audio').click();
                        if(el('audio').getAttribute('aria-pressed')!=='false')return false;
                        el('audio').click();
                        el('crew').click();el('alone').click();el('close').click();
                        return el('audio').getAttribute('aria-pressed')==='true' && el('alone').disabled;
                    """)
                    # ChromeDriver sends both fingers in the same tick.
                    cx,cy=js(game+"""
                        const box=document.querySelector('iframe').getBoundingClientRect();
                        return [Math.round(box.x+box.width/2),Math.round(box.y+box.height/2)]
                    """)
                    def finger(side):
                        def move(dx,ms):
                            return {'type':'pointerMove','origin':'viewport','duration':ms,
                                    'x':cx+side*dx,'y':cy}
                        return {'type':'pointer','id':str(side),'parameters':{'pointerType':'touch'},
                                'actions':[move(114,0),{'type':'pointerDown','button':0},move(58,270),
                                           {'type':'pointerUp','button':0}]}
                    post('actions',{'actions':[finger(-1),finger(1)]})
                    until(lambda:js(game+"return !el('home').hidden"),'zoom by pinch')
                    js(game+"el('home').click()")
                    until(lambda:js(game+"return el('home').hidden"),'Find me')
                    print('PASS simplified controls, default sound, pinch and Find me',flush=True)
                    js(game+"""
                        el('view').dispatchEvent(new w.WheelEvent('wheel',
                            {clientX:w.innerWidth/2,clientY:w.innerHeight/2,deltaY:240}));
                    """)
                    def gate_visible():
                        return js(game+"""
                            if(el('passage').hidden){
                                w.dispatchEvent(new w.KeyboardEvent('keydown',{code:'KeyE'}));
                                w.dispatchEvent(new w.KeyboardEvent('keyup',{code:'KeyE'}));
                            }
                            return !el('passage').hidden
                        """)
                    until(gate_visible,'discovering a gate')
                    assert js(game+"""
                        if(el('gateCode').textContent!=='0001')return false;
                        el('gateDest').value='0000';el('teleport').click();
                        if(!el('gateError').textContent||el('passage').hidden)return false;
                        el('gateDest').value='0002';el('teleport').click();
                        return el('shade').hidden
                    """)
                    def arrived():
                        return js(game+"""
                            el('help').click();el('journey').click();
                            const here=el('journeyInfo').textContent.startsWith('Glass Reef');
                            el('close').click();
                            return here
                        """)
                    until(arrived,'flight through gate to Glass Reef')
                    assert gate_visible()
                    assert js(game+"return el('gateCode').textContent==='0002'")
                    js(game+"el('close').click()")
                    print('PASS gate code validation and teleport from 0001 to 0002',flush=True)
                    def has_memory():
                        return js(game+"""
                            el('help').click();el('journey').click();
                            const ok=el('memoryMode').textContent.includes('IndexedDB')&&
                              /✦ [1-9]/.test(el('memoryCount').textContent);
                            el('close').click();
                            return ok
                        """)
                    until(has_memory,'familiar lights and local storage')
                    post('refresh')
                    until(check_game,'memory reload')
                    until(has_memory,'persisted sky in Journey')
                    print('PASS Journey and IndexedDB reload',flush=True)
                if js("return !!document.querySelector('iframe').contentDocument.getElementById('galaxy')"):
                    assert js("""
                        const d=document.querySelector('iframe').contentDocument;
                        const el=id=>d.getElementById(id);
                        if(el('centerSky')){
                            if(d.documentElement.lang!=='en'||el('crew').title!=='Pilots')return false;
                            if(el('course').getAttribute('aria-label')!=='Fly to gate')return false;
                            el('galaxy').click();
                            if(el('universe').hidden||!el('dest').textContent.includes('Cinder Belt'))return false;
                            el('spiral').dispatchEvent(new d.defaultView.KeyboardEvent('keydown',{key:'ArrowRight'}));
                            if(!el('dest').textContent.startsWith('02')||el('jump').textContent!=='Fly')return false;
                            el('zoom').click();
                            if(el('ringname').textContent!=='101 × 99')return false;
                            el('centerSky').click();
                            if(el('jump').textContent!=='Resume')return false;
                        }else{
                            if(el('course')){
                                if(d.documentElement.lang!=='en' || el('crew').title!=='Pilots')return false;
                                if(el('course').getAttribute('aria-label')!=='Fly to beacon')return false;
                                el('course').click();
                            }
                            el('galaxy').click();
                            if(el('universe').hidden || el('stars').childElementCount!==5)return false;
                            el('stars').children[1].click();
                            el('jump').click();
                            if(!el('shade').hidden)return false;
                            el('galaxy').click();
                            if(!el('dest').textContent.startsWith('02'))return false;
                            el('ring').value='1999';
                            el('ring').dispatchEvent(new Event('input'));
                            if(el('stars').childElementCount!==4)return false;
                        }
                        el('close').click();
                        el('crew').click();
                        el('alone').click();
                        return el('alone').disabled && !el('everyone').disabled &&
                          (d.documentElement.lang!=='en' || el('link').textContent==='Solo flight');
                    """)
                    print('PASS Atlas navigation and solo mode', flush=True)
                    if js("return !!document.querySelector('iframe').contentDocument.getElementById('skyBook')"):
                        js('''
                            const d=document.querySelector('iframe').contentDocument;
                            d.getElementById('close').click();
                            d.getElementById('course').click();
                        ''')
                        until(lambda: js("return document.querySelector('iframe').contentDocument."
                                         "getElementById('memoryMode').textContent.includes('IndexedDB')"),
                              'IndexedDB connection')
                        def persisted():
                            return js('''
                                const d=document.querySelector('iframe').contentDocument;
                                if(d.getElementById('universe').hidden)d.getElementById('galaxy').click();
                                const lit=d.getElementById('memoryCount').textContent.match(/✦ (.+?) stars/);
                                if(lit && lit[1]!=='0')return true;
                                d.getElementById('close').click();
                                return false
                            ''')
                        until(persisted, 'a star lights automatically')
                        if js("return !!document.querySelector('iframe').contentDocument.getElementById('centerSky')"):
                            js("document.querySelector('iframe').contentDocument.getElementById('close').click()")
                            until(lambda: js("return document.querySelector('iframe').contentDocument."
                                             "getElementById('course').getAttribute('aria-label')==='Choose teleport destination'"),
                                  'reaching the gate')
                            assert js('''
                                const d=document.querySelector('iframe').contentDocument;
                                const el=id=>d.getElementById(id);
                                el('course').click();
                                el('spiral').dispatchEvent(new d.defaultView.KeyboardEvent('keydown',{key:'ArrowRight'}));
                                if(el('jump').textContent!=='Teleport')return false;
                                el('jump').click();
                                if(!el('shade').hidden)return false;
                                el('galaxy').click();
                                return el('dest').textContent.includes('Glass Reef') && el('jump').textContent==='Resume';
                            ''')
                            print('PASS gate flight and teleport to Glass Reef', flush=True)
                        post('refresh')
                        until(check_game, 'returning to the sky')
                        until(persisted, 'stars persist after reload')
                        print('PASS familiar and IndexedDB reload', flush=True)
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
