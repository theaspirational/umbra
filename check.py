# SPDX-License-Identifier: MPL-2.0
"""Rebuild the release and play it, its forks and the older editions in Node."""
import base64
import re
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path
from build import MODULES, ROOT, render, read, metadata

# Frozen copies of v1.0.0, v2.0.0 and v3.4.0 hold the older room and relay protocols still.
FROZEN = ['tests/v1.html.in', 'tests/v2.html.in', 'tests/v3.html.in']
# v4.1.0 made the same decisions in code. The rules are held against it.
LAST = 'tests/v4.html.in'
# The game promises to talk to these two servers and to nothing else.
SERVERS = ['wss://broker.emqx.io:8084/mqtt', 'wss://broker.hivemq.com:8884/mqtt']
LIMIT = 640*1024
NETWORK = r'RTCPeer|WebTransport|XMLHttpRequest|EventSource|BroadcastChannel|sendBeacon|\bfetch\(|\bimport\('


def check():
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
            if re.search('umbraDev|bench', script + boot, re.I) or '__TOKEN__' in html:
                raise ValueError('The workbench of dev.py must stay out of the game')
            if (re.search(NETWORK, script + boot) or script.count('new WebSocket(') != 1
                    or re.findall(r'wss?://[^\'"`]*', script + boot) != SERVERS):
                raise ValueError('Unexpected network access')
            names_used = re.findall(r'^(?:async )?function (\w+)', '\n'.join(
                read('client/'+m+'.js') for m in MODULES), re.M)
            if len(names_used) != len(set(names_used)):
                raise ValueError('Two modules declare the same function')
            paths.append(str(f))
        jobs = [['compat', *FROZEN], ['memory', *paths], ['move', *paths], *(['rings', p, FROZEN[2]] for p in paths), ['friends', *paths[:1]], ['sync', *paths[:1]], ['engine', paths[0], LAST], ['rules', paths[0], LAST, '8', '3']]
        for name, *files in jobs:
            subprocess.run(['node', f'tests/{name}.cjs', *files], check=True, cwd=ROOT)
        subprocess.run([sys.executable, 'tests/bench.py'], check=True, cwd=ROOT)


if __name__=='__main__':
    check()
