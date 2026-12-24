# SPDX-License-Identifier: MPL-2.0
"""Package the published game byte for byte. Never publish the repository root."""
import argparse
import hashlib
import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
STATIC = ('manifest.webmanifest', 'icon-180.png', 'icon-192.png', 'icon-512.png')


def build(asset, dest, tag=None, digest=None):
    game = asset.read_bytes()
    html = game.decode('utf-8')
    version = re.search(r"EDITION='([0-9]+\.[0-9]+\.[0-9]+)'", html)
    if not version or re.search("invite='[^']", html) or not re.search("WORLD='(umbra|rings)'", html):
        raise ValueError('Expected a public UMBRA build without an invitation')
    expected = 'v' + version[1]
    if tag is not None and tag != expected:
        raise ValueError('Release tag must match the in-game version')
    sha = hashlib.sha256(game).hexdigest()
    if digest and digest != 'sha256:' + sha:
        raise ValueError('Asset differs from the GitHub release')
    parts = {f: (HERE / f).read_bytes() for f in STATIC}
    parts['universe.html'] = game
    index = (HERE / 'index.html.in').read_text().replace('__TAG__', expected)
    worker = (HERE / 'sw.js').read_text().replace('__SHA__', sha)
    version_key = hashlib.sha256(index.encode() + worker.encode() +
                                 b''.join(parts.values())).hexdigest()[:20]
    parts['index.html'] = index.replace('__BUILD__', version_key).encode()
    parts['sw.js'] = worker.replace('__BUILD__', version_key).encode()
    dest.mkdir(parents=True, exist_ok=True)
    if any(p.name not in parts for p in dest.iterdir()):
        raise ValueError('Output directory contains unrelated files')
    for name, data in parts.items():
        (dest / name).write_bytes(data)
    print(f'UMBRA {expected}, {len(game)} bytes, site {version_key}, SHA-256 {sha}')
    return expected


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--release', type=Path, help='GitHub releases/latest JSON')
    args = parser.parse_args()
    tag = digest = None
    if args.release:
        release = json.loads(args.release.read_text())
        if release['prerelease'] or release['draft']:
            raise ValueError('Use a stable release')
        asset, = [a for a in release['assets'] if a['name'] == 'universe.html']
        tag, digest = release['tag_name'], asset.get('digest')
    build(args.game, args.output, tag, digest)
