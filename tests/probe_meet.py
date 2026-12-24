"""Temporary: how long each step of a connection to the public servers takes in real Chrome."""
import sys, time, json, tempfile, threading, functools, http.server, subprocess
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from meet import hooked, render, Pilot, running, until, command
HOOK = '''<script>window.L=[];{const W=WebSocket,t0=performance.now(),t=()=>Math.round(performance.now()-t0);window.WebSocket=class extends W{constructor(u,p){super(u,p);const n=u.includes('emqx')?'E':'H';L.push([t(),n,'new']);
this.addEventListener('open',()=>L.push([t(),n,'open']));this.addEventListener('close',e=>L.push([t(),n,'close '+e.code+' '+e.reason]));this.addEventListener('message',e=>{const k=new Uint8Array(e.data)[0];if(k!==48&&k!==208||!L.some(x=>x[1]===n&&x[2]==='m'+k))L.push([t(),n,'m'+k])})}}}</script>'''
driver = subprocess.Popen(['chromedriver', '--port=9515'])
until(running, 'ChromeDriver')
with tempfile.TemporaryDirectory() as folder:
    page = hooked(render('pelagos'))
    i = page.index('<script>')
    Path(folder, 'index.html').write_text(page[:i]+HOOK+page[i:])
    class Quiet(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a): pass
    server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), functools.partial(Quiet, directory=folder))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    for n in range(12):
        ps = [Pilot(f'http://127.0.0.1:{server.server_port}/', '412,915') for _ in range(2)]
        a, b = ps
        ids = [p.do('pilotID') for p in ps]
        began = time.monotonic(); met = [None, None]
        while time.monotonic()-began < 40 and None in met:
            for k in (0, 1):
                if met[k] is None and ps[k].do(f'pilots.has({ids[1-k]})'): met[k] = round(time.monotonic()-began, 1)
            time.sleep(.1)
        state = [p.do('JSON.stringify(brokers.map(b=>[b.open,b.due?Math.round(performance.now()-b.due):0,b.ws?.readyState,b.fail]))') for p in ps]
        slow = None in met or max(met) > 2.5
        print('TRY', n, met, state, flush=True)
        if slow:
            for k in (0, 1): print('  LOG', 'ab'[k], ps[k].do('JSON.stringify(L)'), flush=True)
        for p in ps: p.close()
driver.terminate()
