# SPDX-License-Identifier: MPL-2.0
"""Optional M1 star storage for one world. Only public sector bitmaps go to disk."""
import argparse
import re
import sqlite3
from pathlib import Path
from sky import decode, encode, magic, replace


class Keeper:
    def __init__(self, file, world='umbra'):
        self.magic = magic(world)
        self.prefix = self.magic[:-1]
        self.db = sqlite3.connect(file)
        self.db.execute('CREATE TABLE IF NOT EXISTS sky(topic BLOB PRIMARY KEY, bits BLOB NOT NULL)')
        self.changed = False

    def get(self, topic):
        if not topic.startswith(self.prefix):
            return None
        row = self.db.execute('SELECT bits FROM sky WHERE topic=?', (topic,)).fetchone()
        return row and row[0]

    def merge(self, topic, data):
        if not topic.startswith(self.prefix):
            return
        sector = topic[len(self.prefix):]
        if len(data) != 512 or not re.fullmatch(b'[1-9][0-9]{0,3}', sector):
            raise ValueError('Invalid sector')
        if not any(data):
            return
        # Keep read/merge/write atomic across separate import and relay processes.
        with self.db:
            self.db.execute('BEGIN IMMEDIATE')
            old = self.get(topic)
            if old:
                data = bytes(x | y for x, y in zip(old, data))
            if old != data:
                self.db.execute('INSERT OR REPLACE INTO sky VALUES (?, ?)', (topic, data))
                self.changed = True

    def export(self):
        rows = self.db.execute('SELECT topic,bits FROM sky WHERE substr(topic,1,?)=?',
                               (len(self.prefix), self.prefix))
        return encode(self.magic, {int(t[len(self.prefix):]): bits for t, bits in rows})

    def save(self, file):
        path = Path(file)
        if str(path.resolve()) in {row[2] for row in self.db.execute('PRAGMA database_list')}:
            raise ValueError('Snapshot and database must have distinct paths')
        replace(path, self.export())
        self.changed = False

    def load(self, blob):
        for n, bits in decode(self.magic, blob).items():
            self.merge(self.prefix+str(n).encode(), bits)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('database')
    parser.add_argument('command', choices=['import', 'export'])
    parser.add_argument('snapshot', type=Path)
    parser.add_argument('--world', default='umbra')
    args = parser.parse_args()
    keeper = Keeper(args.database, args.world)
    try:
        if args.command == 'export':
            keeper.save(args.snapshot)
        else:
            with args.snapshot.open('rb') as f:
                keeper.load(f.read(514*9999+128))
    finally:
        keeper.db.close()
