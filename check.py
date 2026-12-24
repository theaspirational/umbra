# SPDX-License-Identifier: MPL-2.0
"""Rebuild the release and play it, its forks and the older editions in Node."""
import base64
import re
import subprocess
import tempfile
import zlib
from pathlib import Path
from build import ROOT, render, read, metadata

# Frozen copies of v1.0.0, v2.0.0 and v3.4.0. They hold the room and relay
# protocols still while the current game has no network code of its own.
FROZEN = ['tests/v1.html.in', 'tests/v2.html.in', 'tests/v3.html.in']
NETWORK = r'WebSocket|RTCPeer|XMLHttpRequest|EventSource|BroadcastChannel|sendBeacon|\bfetch\(|\bimport\(|wss?://'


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
            print(f.name, size, 'bytes,', 65536-size, 'left', flush=True)
            if size > 65536:
                raise ValueError('Over release budget (64 KiB)')
            if '<html lang="en">' not in html or 'SPDX-License-Identifier: MPL-2.0' not in html or not re.search(
                    r'<a [^>]*href="https://[^"]+/tree/v[0-9.]+"[^>]*>Source code</a>', html):
                raise ValueError('Missing license or source link')
            script = zlib.decompress(base64.b64decode(re.search("const packed='([^']+)'", html)[1])).decode()
            if re.search(NETWORK, script + html.split('<script>')[1].split('const packed=')[0]):
                raise ValueError('This edition promises to stay offline')
            paths.append(str(f))
        jobs = [['compat', *FROZEN], ['memory', *paths], *(['rings', p, FROZEN[2]] for p in paths)]
        for name, *files in jobs:
            subprocess.run(['node', f'tests/{name}.cjs', *files], check=True, cwd=ROOT)


if __name__=='__main__':
    check()
