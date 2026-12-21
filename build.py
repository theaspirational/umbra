# SPDX-License-Identifier: MPL-2.0
"""Assemble the game without a package registry or a network connection."""
import argparse
import base64
import zlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MODULES = ['game', 'hud', 'duet', 'net', 'rooms', 'places', 'commons', 'atlas', 'memory', 'spirit', 'expanse', 'belt', 'lens', 'main']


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


def assets(world):
    locations = {}
    for f in sorted((ROOT/'locations').glob('*.json')):
        data = json.loads(read(f))
        if not (ROOT/'worlds'/(slug(data['world'])+'.json')).is_file():
            raise ValueError('Unknown world in '+f.name)
        if data['world'] != world:
            continue
        stage = data['stage']
        if type(stage) is not int or not 1 <= stage <= 9999:
            raise ValueError('Invalid sector')
        if any(type(data[k]) is not int or abs(data[k]) > 1950 for k in ('x','y')):
            raise ValueError('Location outside the map')
        if not re.fullmatch('#[a-fA-F0-9]{6}', data['tint']):
            raise ValueError('Invalid color')
        row = {k:data[k] for k in ['x','y','tint']}
        row.update(id=slug(f.stem), title=label(data['title'],18), author=label(data['author']))
        locations.setdefault(stage, []).append(row)
    return locations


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
    js = js.replace('/*MANTA*/', read('features/manta.js'))
    js = "'use strict';\n(()=>{\n"+js+"\n})();"
    node = meta.get('node', '')
    if node and not re.fullmatch(r"wss://[a-zA-Z0-9.-]+(?::[0-9]+)?/[-a-zA-Z0-9_/]*", node):
        raise ValueError('Invalid public relay URL')
    html = read('client/shell.html.in')
    small = lambda d: json.dumps(d,ensure_ascii=False,separators=(',',':'))
    fields = dict(NODE=node,WORLD=world,VERSION=version,POINTS=small(points),OFFSET=str(offset),
                  TITLE=label(spec['title']),ATLAS=small(assets(world)))
    def expand(source):
        return re.sub(r'__([A-Z]+)__',lambda match:fields[match[1]],source)
    js = re.sub('(?m)^// .*\n','',re.sub('(?m)^ +','',expand(js)))
    # One synchronous snapshot of the clean DOM precedes asynchronous unpacking.
    bundle = base64.b64encode(zlib.compress(js.encode(), 9)).decode()
    html = expand(html).replace('/*SOURCE*/',bundle)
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
