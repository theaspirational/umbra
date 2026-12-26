# SPDX-License-Identifier: MPL-2.0
"""Compile the game again, rebuild the release, and play it and the older editions in Node."""
import base64
import os
import re
import subprocess
import sys
import tempfile
import zlib
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import cljs
from build import ROOT, render, read, metadata

# Frozen copies of v1.0.0, v2.0.0 and v3.4.0 hold the older room and relay protocols still.
FROZEN = ['tests/v1.html.in', 'tests/v2.html.in', 'tests/v3.html.in']
# v4.1.0 made the same decisions in code. The rules are held against it.
LAST = 'tests/v4.html.in'
# The game promises to talk to these two servers and to nothing else, but for a node
# that release.json names or the player chose.
SERVERS = ['wss://broker.emqx.io:8084/mqtt', 'wss://broker.hivemq.com:8884/mqtt']
LIMIT = 640*1024
# In a workshop (workshop.py) friends run what their host sends. The published game has no way to:
# it compiles from src/ alone, takes no message from another page and turns no text into code.
WORKSHOP = r'umbra/w\d|umbraLoad|\bUMBRA\.|\bGATE\.|srcdoc|sandbox|postMessage|\bonmessage="|["\']message["\']'
TEXT_TO_CODE = r'(?<!\*)\beval\b(?!\*)|\bnew Function\b|\bFunction\(["\'`]|["\'`]script["\'`]|importScripts|\bWorker\(|javascript:'
NETWORK = r'RTCPeer|WebTransport|XMLHttpRequest|EventSource|BroadcastChannel|sendBeacon|\bfetch\(|\bimport\('


def check():
    cljs.libraries()
    if strangers := [str(f) for f in (ROOT/'src').rglob('*.clj*') if re.search(r'umbra\.(bench|gate|guest|pack|workshop|dev)\b', f.read_text(encoding='utf-8'))]:
        raise ValueError('The game must know nothing of the workbench and the workshop: '+', '.join(strangers))
    with ThreadPoolExecutor(2) as pool:
        game, tests = pool.map(cljs.compiled, ('game', 'tests'))
    if game != read('client/umbra.js'):
        raise ValueError('Run python3 cljs.py: client/umbra.js is not what src/ gives')
    (cljs.WORK/'tests.html').write_text(render(code=tests), encoding='utf-8')
    release = render()
    if (ROOT/'universe.html').read_bytes() != release.encode():
        raise ValueError('Run python3 build.py to refresh universe.html')
    if release.count("EDITION='"+metadata()['version']+"'") != 1:
        raise ValueError('Unexpected release version')
    names = sorted(p.stem for p in (ROOT/'worlds').glob('*.json'))
    names.sort(key=lambda w: w != metadata()['world'])
    with tempfile.TemporaryDirectory() as d:
        paths = []
        for name in names:
            html = render(name)
            f = Path(d)/(name+'.html')
            f.write_bytes(html.encode())
            size = f.stat().st_size
            print(f.name, size, 'bytes,', LIMIT-size, 'left', flush=True)
            if size > LIMIT:
                raise ValueError('Over release budget (640 KiB)')
            if '<html lang="en">' not in html or 'SPDX-License-Identifier: MPL-2.0' not in html or not re.search(
                    r'<a [^>]*href="https://[^"]+/tree/v[0-9.]+"[^>]*>Source code</a>', html):
                raise ValueError('Missing license or source link')
            script = zlib.decompress(base64.b64decode(re.search("const packed='([^']+)'", html)[1])).decode()
            boot = html.split('<script>')[1].split('const packed=')[0]
            if re.search(r'umbraDoor|umbra-bench|UMBRA\.live|goog\.require|\beval\(', script + boot):
                raise ValueError('The workbench and the tests must stay out of the game')
            if found := re.search(WORKSHOP+'|'+TEXT_TO_CODE, script + boot.replace("createElement('script')", '', 1)):
                raise ValueError('The game must not run what others send: '+found[0])
            if (re.search(NETWORK, script + boot) or script.count('new WebSocket(') != 1
                    or re.findall(r'wss?://[^\'"`]*', script + boot) != [n for n in [metadata().get('node')] if n] + SERVERS):
                raise ValueError('Unexpected network access')
            f.write_text(render(name, tests), encoding='utf-8')
            paths.append(str(f))
        jobs = [['rules', paths[0], LAST, '8', '3'], ['compat', *FROZEN], ['memory', *paths], ['move', *paths],
                *(['rings', p, FROZEN[2]] for p in paths), ['friends', paths[0], LAST], ['suns', paths[0]], ['sync', *paths[:1]], ['keys', *paths[:1]], ['estate', *paths[:1]], ['passport', paths[0], LAST],
                *([name, paths[0]] for name in ('first', 'buttons', 'mix', 'gatherers', 'defence', 'foes', 'aid', 'homecoming', 'visit', 'shop', 'stores', 'promises', 'parley', 'flicker', 'kem', 'wing')), ['engine', paths[0], LAST],
                *(['siege', paths[0], part] for part in ('play', 'pages')),
                *(['skills', paths[0], part] for part in ('tree', 'sync', 'flight', 'friends')),
                *(['stranger', paths[0], part] for part in ('sky', 'door', 'room')),
                *(['names', paths[0], part] for part in ('friends', 'liars', 'planets', 'older', 'linked', 'mixed', 'joined')),
                *(['letters', paths[0], part] for part in ('talk', 'forged', 'rules', 'noise', 'node', 'keys', 'linked', 'broken', 'crowd', 'joined'))]
        jobs = [['node', f'tests/{name}.cjs', *files] for name, *files in jobs]+[[sys.executable, 'tests/bench.py'], [sys.executable, 'node/crowd.py']]

        def run(job):
            done = subprocess.run(job, cwd=ROOT, capture_output=True, text=True)
            print(done.stdout+(done.stderr if done.returncode else ''), end='', flush=True)
            return done.returncode
        with ThreadPoolExecutor(min(4, os.cpu_count() or 1)) as pool:
            if any(pool.map(run, jobs)):
                raise ValueError('A test failed')


if __name__=='__main__':
    check()
