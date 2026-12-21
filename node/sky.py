# SPDX-License-Identifier: MPL-2.0
"""Portable M1 files and static, content-addressed mirrors. No database required."""
import argparse
import hashlib
import os
import re
import tempfile
from pathlib import Path
from urllib.request import urlopen


def magic(world):
    if not re.fullmatch('[a-z][a-z0-9-]{0,31}', world):
        raise ValueError('Invalid world')
    return b'umbra/m1/' + world.encode() + b'/\n'


def checksum(data):
    h = 2166136261
    for x in data:
        h = ((h ^ x) * 16777619) & 0xffffffff
    return h.to_bytes(4, 'big')


def encode(header, sectors):
    body = header + b''.join(n.to_bytes(2, 'big') + sectors[n] for n in sorted(sectors))
    return body + checksum(body)


def decode(header, blob):
    size = len(blob)-len(header)-4
    if not (0 <= size <= 514*9999 and size % 514 == 0 and blob.startswith(header)
            and checksum(blob[:-4]) == blob[-4:]):
        raise ValueError('Damaged snapshot or different world')
    values = {}
    last = 0
    for i in range(len(header), len(blob)-4, 514):
        n = int.from_bytes(blob[i:i+2], 'big')
        if not last < n <= 9999:
            raise ValueError('Invalid sector order')
        values[n] = blob[i+2:i+514]
        last = n
    return values


def replace(path, data):
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as tmp:
        tmp.write(data)
    try:
        os.replace(tmp.name, path)
    finally:
        Path(tmp.name).unlink(missing_ok=True)


# The four hex digits of (sector - 1) select a path through four 16-way nodes.
# Each node contains sixteen SHA-256 child addresses. Zero denotes an empty subtree.
EMPTY = bytes(32)


def address(level, data):
    return hashlib.sha256(bytes([level])+data).digest()


def tree(sectors, folder=None):
    levels = []
    entries = {n-1: bits for n, bits in sectors.items() if any(bits)}
    for level in range(5):
        ids = {}
        for index, data in entries.items():
            key = ids[index] = address(level, data)
            if folder is not None:
                file = folder/key.hex()
                if not file.exists() or file.read_bytes() != data:
                    replace(file, data)
        levels.append(ids)
        blocks = {j//16: bytearray(512) for j in ids}
        for j, key in ids.items():
            start = (j % 16)*32
            blocks[j//16][start:start+32] = key
        entries = blocks
    return levels


def publish(header, sectors, folder):
    folder.mkdir(exist_ok=True, parents=True)
    head = folder/'HEAD'
    if head.exists() and not head.read_bytes().startswith(header):
        raise ValueError('Use a different folder for each world')
    root = tree(sectors, folder)[4].get(0, EMPTY)
    replace(head, header+root.hex().encode()+b'\n')
    return root.hex()


def pull(header, sectors, source):
    def fetch(name):
        if str(source).startswith(('https://', 'http://')):
            with urlopen(str(source).rstrip('/')+'/'+name, timeout=10) as response:
                return response.read(513)
        with (Path(source)/name).open('rb') as f:
            return f.read(513)

    head = fetch('HEAD')
    if not head.startswith(header) or not re.fullmatch(rb'[0-9a-f]{64}\n', head[len(header):]):
        raise ValueError('Invalid mirror or different world')
    local = tree(sectors)
    merged, cache = sectors.copy(), {}

    def visit(level, index, key):
        if key == EMPTY or key == local[level].get(index):
            return
        if index * (16**level) >= 9999:
            raise ValueError('Sector out of range')
        if key not in cache:
            data = fetch(key.hex())
            if len(data) != 512 or address(level, data) != key:
                raise ValueError('Damaged block')
            cache[key] = data
        data = cache[key]
        if level:
            for i in range(16):
                visit(level-1, index*16+i, data[i*32:i*32+32])
        else:
            old = sectors.get(index+1, bytes(512))
            merged[index+1] = bytes(x | y for x, y in zip(old, data))

    visit(4, 0, bytes.fromhex(head[len(header):].decode()))
    return merged, len(cache)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['publish', 'pull'])
    parser.add_argument('snapshot', type=Path)
    parser.add_argument('mirror', help='Directory, or trusted static HTTP(S) base URL for pull')
    parser.add_argument('--world', default='umbra')
    args = parser.parse_args()
    header = magic(args.world)
    if args.action == 'pull' and not args.snapshot.exists():
        sectors = {}
    else:
        with args.snapshot.open('rb') as f:
            sectors = decode(header, f.read(514*9999+128))
    if args.action == 'publish':
        print(publish(header, sectors, Path(args.mirror)))
    else:
        merged, count = pull(header, sectors, args.mirror)
        replace(args.snapshot, encode(header, merged))
        print(count, 'blocks fetched,', len(merged), 'sectors in union')


if __name__ == '__main__':
    main()
