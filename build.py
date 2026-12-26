# SPDX-License-Identifier: MPL-2.0
"""Assemble the game. Python is all it takes: no packages, no network, no compiler."""
import argparse
import base64
import zlib
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
RULES = ['common', 'familiars', 'flight', 'suns', 'rings', 'sun', 'light', 'gatherers', 'raiders', 'planet', 'defence', 'siege', 'skills', 'dark']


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


def rules():
    """The rule files as one text each, without the licence lines. Your own files come last."""
    names = RULES + sorted(p.stem for p in (ROOT/'rules').glob('*.clp') if p.stem not in RULES)
    return {slug(name): re.sub(r'\A; SPDX.*\n', '', read('rules/'+name+'.clp')).strip() for name in names}


def packed(data):
    return base64.b64encode(zlib.compress(data, 9)).decode()


def assets(world):
    locations = {}
    for f in sorted((ROOT/'locations').glob('*.json')):
        data = json.loads(read(f))
        if not (ROOT/'worlds'/(slug(data['world'])+'.json')).is_file():
            raise ValueError('Unknown world in '+f.name)
        if data['world'] != world:
            continue
        stage = data['stage']
        if type(stage) is not int or not 2 <= stage <= 361:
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


def node(address):
    """The node that every player of this edition uses, or none."""
    if address and not re.fullmatch(r'wss://[a-z0-9.-]+\.[a-z]+(:[0-9]+)?(/[a-z0-9-]+)?', address):
        raise ValueError('A node looks like wss://node.example.org/umbra')
    return address


def constants(world, rules_text=None):
    """What the code finds when it starts: the sky, its locations and the rules."""
    spec = json.loads(read('worlds/'+world+'.json'))
    offset = spec['skyOffset']
    if type(offset) is not int or not 0 <= offset <= 1000:
        raise ValueError('Invalid sky index')
    values = dict(OFFSET=offset, TITLE=label(spec['title']), ATLAS=assets(world), RULES=rules_text or rules(),
                  NODE=node(metadata().get('node', '')))
    return 'const '+','.join(k+'='+json.dumps(v,ensure_ascii=False,separators=(',',':')) for k,v in values.items())+';'


def render(world=None, code=None):
    """The game as one page. The tests put their own build of the code into it."""
    meta = metadata()
    world = slug(world or meta['world'])
    version = meta['version']
    if not re.fullmatch(r'[0-9]+\.[0-9]+\.[0-9]+', version):
        raise ValueError('Invalid version')
    js = "'use strict';(()=>{"+constants(world)+'\n'+(code or read('client/umbra.js'))+'\numbra.main.start()})();'
    fields = dict(WORLD=world,VERSION=version)
    def expand(source):
        return re.sub(r'__([A-Z]+)__',lambda match:fields[match[1]],source)
    html = read('client/shell.html.in')
    # One synchronous snapshot of the clean DOM precedes asynchronous unpacking.
    bundle = packed(js.encode())
    engine = packed((ROOT/'engine/clips.wasm').read_bytes())
    html = re.sub('<style>.*?</style>',lambda m:re.sub(r'(?<=[;{},>])\n+','',m[0]),html,flags=re.S)
    html = expand(html).replace('/*SOURCE*/',bundle).replace('/*ENGINE*/',engine)
    # One SPDX notice remains on the assembled page for all bundled modules.
    return re.sub('(?m)^// .*\n','',re.sub('(?m)^ +','',html))


def main(arguments=()):
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('world',nargs='?',help='Build a separate world into dist/')
    options=parser.parse_args(arguments)
    html=render(options.world)
    output=ROOT/'dist'/(options.world+'.html') if options.world else ROOT/'universe.html'
    output.parent.mkdir(exist_ok=True)
    output.write_bytes(html.encode())
    print(output.name,output.stat().st_size,'bytes')


if __name__=='__main__':
    main(sys.argv[1:])
