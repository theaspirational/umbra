# SPDX-License-Identifier: MPL-2.0
"""Assemble the game without a package registry or a network connection."""
import argparse
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MODULES = ['sky', 'game', 'hud', 'duet', 'net', 'rooms', 'main']


def read(path):
    return (ROOT/path).read_text(encoding='utf-8')


def slug(s):
    if not re.fullmatch('[a-z][a-z0-9-]{0,31}', s):
        raise ValueError('Use a lowercase name with optional digits or hyphens')
    return s


def label(s, maximum=16):
    if not re.fullmatch(r"[\w’ -]{1,"+str(maximum)+"}", s):
        raise ValueError('Invalid label: '+str(s))
    return s


def metadata():
    return json.loads(read('release.json'))


def render(world=None):
    meta = metadata()
    world = slug(world or meta['world'])
    version = meta['version']
    if not re.fullmatch(r'[0-9]+\.[0-9]+\.[0-9]+', version):
        raise ValueError('Invalid version')
    spec = json.loads(read('worlds/'+world+'.json'))
    offset = spec['skyOffset']
    if type(offset) is not int or not 0 <= offset <= 1000:
        raise ValueError('Invalid sky index')
    points = spec['beacons']
    if not isinstance(points,list) or len(points) != 5:
        raise ValueError('Expected five beacons')
    for i,p in enumerate(points):
        if not isinstance(p,list) or len(p)!=2 or any(type(a)!=int for a in p):
            raise ValueError('Each position needs two integers')
        x,y=p
        if not 160**2 < x*x+y*y < 1260**2 or any((x-a)**2+(y-b)**2<160**2 for a,b in points[:i]):
            raise ValueError('Keep the beacons apart and away from the origin')
    js = '\n'.join(read('client/'+m+'.js') for m in MODULES)
    js = "'use strict';\n(()=>{\n"+js+"\n})();"
    html = read('client/shell.html.in').replace('/*SOURCE*/',js)
    small = lambda d: json.dumps(d,ensure_ascii=False,separators=(',',':'))
    fields = dict(WORLD=world,VERSION=version,POINTS=small(points),OFFSET=str(offset),
                  TITLE=label(spec['title']))
    html = re.sub(r'__([A-Z]+)__',lambda match:fields[match[1]],html)
    # One SPDX notice remains on the assembled page for all bundled modules.
    return re.sub('(?m)^// .*\n','',re.sub('(?m)^ +','',html))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('world',nargs='?',help='Build a separate world into dist/')
    options=parser.parse_args()
    html=render(options.world)
    output=ROOT/'dist'/(options.world+'.html') if options.world else ROOT/'universe.html'
    output.parent.mkdir(exist_ok=True)
    output.write_bytes(html.encode())
    print(output.name,output.stat().st_size,'bytes')
