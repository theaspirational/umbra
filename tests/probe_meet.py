"""Temporary: how long each step of a connection to the public servers takes in real Chrome."""
import sys, time, json, tempfile, threading, functools, http.server, subprocess
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from meet import hooked, render, Pilot, running, until, command
HOOK = '''<script>window.L=[];{const W=WebSocket,t0=performance.now(),t=()=>Math.round(performance.now()-t0);window.WebSocket=class extends W{constructor(u,p){super(u,p);const n=u.includes('emqx')?'E':'H';L.push([t(),n,'new']);
this.addEventListener('open',()=>L.push([t(),n,'open']));this.addEventListener('close',e=>L.push([t(),n,'close '+e.code+' '+e.reason]));this.addEventListener('message',e=>{const u8=new Uint8Array(e.data),k=u8[0];if(k===48){let j=1;while(u8[j++]&128);j+=2+u8[j]*256+u8[j+1];const id=new DataView(u8.buffer).getUint32(j+2);if(u8[j]===6&&id===window.other&&!L.some(x=>x[1]===n&&x[2]==='FRIEND'))L.push([t(),n,'FRIEND'])}if(k!==48&&k!==208||!L.some(x=>x[1]===n&&x[2]==='m'+k))L.push([t(),n,'m'+k])})}}}</script>'''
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
    for n in range(9):
        ps = [Pilot(f'http://127.0.0.1:{server.server_port}/', '412,915') for _ in range(2)]
        a, b = ps
        ids = [p.do('pilotID') for p in ps]
        for k in (0, 1): ps[k].js(f'window.other={ids[1-k]}')
        began = time.monotonic(); met = [None, None]
        while time.monotonic()-began < 40 and None in met:
            for k in (0, 1):
                if met[k] is None and ps[k].do(f'pilots.has({ids[1-k]})'): met[k] = round(time.monotonic()-began, 1)
            time.sleep(.1)
        state = [p.do('JSON.stringify(brokers.map(b=>[b.open,b.due?Math.round(performance.now()-b.due):0,b.ws?.readyState,b.fail]))') for p in ps]
        time.sleep(max(0, 12-(time.monotonic()-began)))
        first = [p.js("return ['E','H'].map(n=>(L.find(x=>x[1]===n&&x[2]==='FRIEND')||[0])[0])") for p in ps]
        print('  friend first heard, ms, EMQX/HiveMQ:', first, flush=True)
        slow = None in met or max(met) > 2.5
        print('TRY', n, met, state, flush=True)
        if slow:
            for k in (0, 1): print('  LOG', 'ab'[k], ps[k].do('JSON.stringify(L)'), flush=True)
        for p in ps: p.close()
driver.terminate()
