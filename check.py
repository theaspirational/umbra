# SPDX-License-Identifier: MPL-2.0
"""Build and check the release and forks in an offline JavaScript harness."""
import re
import subprocess
import tempfile
from pathlib import Path
from build import ROOT, render, read, metadata


def check():
    with tempfile.TemporaryDirectory() as d:
        paths=[]
        release=render()
        if (ROOT/'universe.html').read_bytes()!=release.encode():
            raise ValueError('Run python3 build.py to refresh universe.html')
        if len(release.encode())>65536 or release.count(",invite='';")!=1:
            raise ValueError('Check release size and personal invitation')
        if read('tests/v1.html.in').count("EDITION='1.0.0'")!=1:
            raise ValueError('Unexpected baseline version')
        if release.count("EDITION='"+metadata()['version']+"'")!=1:
            raise ValueError('Unexpected release version')
        worlds=sorted(p.stem for p in (ROOT/'worlds').glob('*.json') if p.stem!='umbra')
        editions=[read('tests/v1.html.in'),read('tests/v2.html.in'),render('umbra')]+[render(w) for w in worlds]
        for name,html in zip(['baseline','v2','latest']+worlds,editions):
            f=Path(d)/(name+'.html')
            f.write_bytes(html.encode())
            size=f.stat().st_size
            print(f.name,size,'bytes',flush=True)
            if 'SPDX-License-Identifier: MPL-2.0' not in html or not re.search(
                    r'<a [^>]*href="https://[^"]+/tree/v[0-9.]+"[^>]*>[^<]+</a>', html):
                raise ValueError('Missing license or source link')
            if name not in ('baseline','v2') and ('<html lang="en">' not in html or 'Source code</a>' not in html):
                raise ValueError('Expected the English release shell')
            if size>65536:
                raise ValueError('Over release budget (64 KiB)')
            if html.count("invite='';")!=1:
                raise ValueError('A release must not carry a personal invitation')
            paths.append(str(f))
        subprocess.run(['node',str(ROOT/'tests/compat.cjs'),*paths],check=True)
        subprocess.run(['node',str(ROOT/'tests/atlas.cjs'),paths[2]],check=True)
        subprocess.run(['node',str(ROOT/'tests/memory.cjs'),paths[2],*paths[3:4]],check=True)


if __name__=='__main__':
    check()
