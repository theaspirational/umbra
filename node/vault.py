# SPDX-License-Identifier: MPL-2.0
"""Umbra vault: a node that keeps sealed copies of planets.

  python3 vault.py                 on this computer, port 8766, copies in vault.db
  python3 vault.py --help

It needs Python 3.9 or newer and nothing else. Put a server with a certificate
in front of it, such as Caddy, because browsers insist on wss. NODE.md has the
steps.

A game opens a box by its address, 128 random-looking bits, and gets the last
message left there. The message is sealed, and the node has no key. To replace a
message takes a token that only its owner can compute. The node keeps the hash of
the token, the message and the day, and writes down nothing about who came. So
that nobody can fill it alone, one network address gets a tenth of the lines and
of the new boxes a day.

Spoken is a small part of MQTT 3.1.1 over WebSocket. The formats are in
PROTOCOL.md, "Скринька b1".
"""
import argparse
import asyncio
import base64
import contextlib
import hashlib
import ipaddress
import re
import secrets
import signal
import sqlite3
import time

BOX = re.compile(rb'umbra/b1/[a-z][a-z0-9-]{0,31}/[0-9a-f]{32}')
CONNECT = b'\x00\x04MQTT\x04\x02\x00\x1e'
LONGEST = 12 * 1024          # of a sealed message
FRAME = LONGEST + 256
OPEN = 64                    # boxes that one connection may have open
IDLE = 45                    # seconds without a word, then the line is dropped
SHARE = 10                   # one address gets a tenth of the lines and of the new boxes a day
WAITING = 8 << 20            # bytes in memory, then they go to the disk before the minute is over
KEEP = 400                   # days without a change or a visit, then a box is given up


def hash16(data):
    return hashlib.sha256(data).digest()[:16]


def today():
    return int(time.time() // 86400)


class Shelf:
    """The boxes in SQLite. What changes waits in memory for a minute, which spares an SD card."""

    def __init__(self, file, megabytes=1024, new_a_day=5000):
        self.db = sqlite3.connect(file)
        self.db.execute('PRAGMA journal_mode=WAL')
        self.db.execute('CREATE TABLE IF NOT EXISTS box'
                        '(name BLOB PRIMARY KEY, lock BLOB NOT NULL, data BLOB NOT NULL, day INTEGER NOT NULL) WITHOUT ROWID')
        self.most, self.new_a_day = megabytes << 20, new_a_day
        self.fresh = {}      # name to (lock, data, day), not on the disk yet
        self.waiting = 0     # bytes in there, or a little more
        self.by = {}         # new boxes of today by who left them, see Vault.source
        self.count, self.size = self.db.execute('SELECT count(*), coalesce(sum(length(data)), 0) FROM box').fetchone()
        self.new, self.day = 0, today()

    def get(self, name):
        """Lock, message and day, or None."""
        return self.fresh.get(name) or self.db.execute('SELECT lock, data, day FROM box WHERE name=?', (name,)).fetchone()

    def open(self, name):
        """The message for somebody who opens the box. Empty if there is none."""
        row = self.get(name)
        if not row:
            return b''
        if row[2] < today() - 30:    # still in use: remember that, but not when exactly
            self.fresh[name] = row[0], row[1], today()
            self.waiting += len(row[1])
        return row[1]

    def leave(self, name, token, lock, data, who=b''):
        """Replaces a message. The first one to leave something sets the lock."""
        row = self.get(name)
        if row and hash16(token) != row[0]:
            return False
        grows = len(data) - (len(row[1]) if row else 0)
        if self.size + max(0, grows) > self.most:
            return False
        if not row:
            if self.day != today():
                self.new, self.day = 0, today()
                self.by.clear()
            if self.new >= self.new_a_day or self.by.get(who, 0) >= self.new_a_day // SHARE:
                return False
            self.by[who] = self.by.get(who, 0) + 1
            self.new += 1
            self.count += 1
        self.size += grows
        self.fresh[name] = lock, data, today()
        self.waiting += len(data) + 200
        if self.waiting > WAITING:
            self.flush()
        return True

    def flush(self):
        """To the disk, in one go."""
        if self.fresh:
            with self.db:
                self.db.executemany('INSERT OR REPLACE INTO box VALUES (?, ?, ?, ?)',
                                    [(n, *row) for n, row in self.fresh.items()])
            self.fresh.clear()
            self.waiting = 0

    def clear_out(self):
        """Gives up boxes that nobody has opened for more than a year."""
        self.flush()
        with self.db:
            self.db.execute('DELETE FROM box WHERE day<?', (today() - KEEP,))
        self.count, self.size = self.db.execute('SELECT count(*), coalesce(sum(length(data)), 0) FROM box').fetchone()

    def close(self):
        self.flush()
        self.db.close()


# ---------- the few words of MQTT ----------
def field(data):
    return len(data).to_bytes(2, 'big') + data


def packet(head, data):
    size, out = len(data), bytearray([head])
    while True:
        out.append(size & 127 | (128 if size > 127 else 0))
        size >>= 7
        if not size:
            return bytes(out) + data


def split(data):
    """Kind and body of one packet that fills one message."""
    size = shift = 0
    for i in range(1, min(len(data), 5)):
        size |= (data[i] & 127) << shift
        shift += 7
        if data[i] < 128:
            if size != len(data) - i - 1:
                break
            return data[0], data[i+1:]
    raise ValueError('Not a packet')


def words(data):
    """The fields of a body, one after the other."""
    while data:
        size = int.from_bytes(data[:2], 'big')
        if len(data) < size + 2:
            raise ValueError('Cut short')
        yield data[2:size+2], data[size+2:]
        data = data[size+2:]


# ---------- WebSocket, the server's side (RFC 6455) ----------
class Line:
    """One connection. Reads whole messages and never lets a slow reader pile up more than a few."""

    def __init__(self, reader, writer):
        self.reader, self.writer = reader, writer
        self.boxes = set()
        self.who = b''
        self.closed = False

    async def frame(self):
        a, b = await self.reader.readexactly(2)
        size = b & 127
        if size > 125:
            size = int.from_bytes(await self.reader.readexactly(2 if size == 126 else 8), 'big')
        if a & 112 or not b & 128 or size > FRAME or (a & 8 and size > 125):
            raise ValueError('Not a frame')
        mask = await self.reader.readexactly(4)
        data = await self.reader.readexactly(size)
        long_mask = (mask * (size // 4 + 1))[:size]
        return a & 128, a & 15, (int.from_bytes(data, 'big') ^ int.from_bytes(long_mask, 'big')).to_bytes(size, 'big')

    async def message(self):
        """The next message, or None at the end. Answers pings on the way."""
        whole = b''
        first = True
        while True:
            last, kind, data = await self.frame()
            if kind == 8:
                self.write(8, data[:2])
                return None
            if kind == 9:
                self.write(10, data)
            elif kind == 10:
                pass
            elif kind != (2 if first else 0) or len(whole) + len(data) > FRAME:
                raise ValueError('Not a message')
            else:
                first, whole = False, whole + data
                if last:
                    return whole

    def write(self, kind, data):
        if self.closed or self.writer.transport.is_closing():
            return
        if self.writer.transport.get_write_buffer_size() > 8 * FRAME:
            self.end()
            return
        size = len(data)
        head = bytes([128 | kind, size]) if size < 126 else bytes([128 | kind, 126]) + size.to_bytes(2, 'big')
        self.writer.write(head + data)

    def send(self, data):
        self.write(2, data)

    def end(self):
        self.closed = True
        self.writer.close()


class Vault:
    def __init__(self, shelf, limit=500):
        self.shelf, self.limit = shelf, limit
        self.lines = 0
        self.open = {}       # name to the lines that have the box open
        self.salt = secrets.token_bytes(16)
        self.by = {}         # lines by who holds them

    def source(self, writer, has):
        """Who shares one part of what the node has to give, so that nobody takes all of it.

        A hash of the network address that only this process can make. It stays in
        memory and is never written down. If a server with a certificate stands in
        front, it says whose words it passes on."""
        def read(text):
            ip = ipaddress.ip_address(text.strip().partition('%')[0])
            return getattr(ip, 'ipv4_mapped', None) or ip
        who = read((writer.get_extra_info('peername') or ['::'])[0])
        if who.is_private:
            with contextlib.suppress(ValueError):
                who = read(has.get('x-forwarded-for', '').rpartition(',')[2])
        if who.version == 6:         # a household has at least so many of them
            who = ipaddress.ip_network((int(who), 64), strict=False)
        return hash16(self.salt + str(who).encode())

    async def welcome(self, line):
        """HTTP first. A browser gets a line of text, a game gets a WebSocket."""
        head = await line.reader.readuntil(b'\r\n\r\n')
        first, *rows = head.decode('latin-1').split('\r\n')
        has = {k.strip().lower(): v.strip() for k, _, v in (r.partition(':') for r in rows)}
        key = has.get('sec-websocket-key', '')
        if not re.fullmatch(r'GET /\S* HTTP/1\.1', first):
            return False
        if has.get('upgrade', '').lower() != 'websocket' or len(key) != 24:
            text = f'An Umbra vault. {self.shelf.count} sealed copies, {self.shelf.size / 1e6:.1f} MB.\n'.encode()
            line.writer.write(b'HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nConnection: close\r\n'
                              b'Content-Length: %d\r\n\r\n' % len(text) + text)
            return False
        line.who = self.source(line.writer, has)
        if self.lines >= self.limit or self.by.get(line.who, 0) >= max(8, self.limit // SHARE) or 'mqtt' not in [p.strip() for p in has.get('sec-websocket-protocol', '').split(',')]:
            line.writer.write(b'HTTP/1.1 503 Service Unavailable\r\nConnection: close\r\nContent-Length: 0\r\n\r\n')
            return False
        accept = base64.b64encode(hashlib.sha1(key.encode() + b'258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest())
        line.writer.write(b'HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n'
                          b'Sec-WebSocket-Protocol: mqtt\r\nSec-WebSocket-Accept: ' + accept + b'\r\n\r\n')
        return True

    async def subscribe(self, line, body):
        names = []
        for name, rest in self.asked(body[2:]):
            if not BOX.fullmatch(name):
                raise ValueError('No such topic')
            names.append(name)
        if not names or len(line.boxes | set(names)) > OPEN:
            raise ValueError('Too many boxes')
        line.send(packet(144, body[:2] + bytes(len(names))))
        for name in names:
            line.boxes.add(name)
            self.open.setdefault(name, set()).add(line)
            # Always an answer, so that the game knows when a box is empty.
            line.send(packet(49, field(name) + self.shelf.open(name)))
            await asyncio.wait_for(line.writer.drain(), IDLE)    # who does not read gets no more
        return len(names)

    @staticmethod
    def asked(data):
        while data:
            size = int.from_bytes(data[:2], 'big')
            if len(data) < size + 3 or data[size+2]:
                raise ValueError('Not a subscription')
            yield data[2:size+2], data
            data = data[size+3:]

    def unsubscribe(self, line, body):
        for name, _ in words(body[2:]):
            self.forget(line, name)
        line.send(packet(176, body[:2]))

    def forget(self, line, name):
        line.boxes.discard(name)
        group = self.open.get(name)
        if group:
            group.discard(line)
            if not group:
                del self.open[name]

    def publish(self, body, who=b''):
        size = int.from_bytes(body[:2], 'big')
        name, data = body[2:size+2], body[size+2:]
        token, lock, sealed = data[:16], data[16:32], data[32:]
        if not BOX.fullmatch(name) or len(lock) != 16 or len(sealed) > LONGEST or sealed and (
                len(sealed) < 46 or sealed[:2] != b'\x08\x01'):
            raise ValueError('Not a copy')
        # A wrong token gets no answer. The sender hears its own message when it is kept.
        if self.shelf.leave(name, token, lock, sealed, who):
            for peer in tuple(self.open.get(name, ())):
                peer.send(packet(48, field(name) + sealed))

    async def talk(self, line):
        kind, body = split(await asyncio.wait_for(line.message(), 10) or b'')
        if kind != 16 or not body.startswith(CONNECT):
            raise ValueError('Not a greeting')
        line.send(b'\x20\x02\0\0')
        tokens, last = 240.0, time.monotonic()
        while True:
            data = await asyncio.wait_for(line.message(), IDLE)
            if data is None:
                return
            now = time.monotonic()
            tokens = min(240, tokens + (now - last) * 8) - 1
            last = now
            if tokens < 0:
                raise ValueError('Too fast')
            kind, body = split(data)
            if kind == 192:
                line.send(b'\xd0\0')
            elif kind == 130:
                tokens -= await self.subscribe(line, body) - 1
            elif kind == 162:
                self.unsubscribe(line, body)
            elif kind == 49:
                self.publish(body, line.who)
            elif kind == 224:
                return
            else:
                raise ValueError('Not for a vault')
            await asyncio.wait_for(line.writer.drain(), IDLE)

    async def handle(self, reader, writer):
        line = Line(reader, writer)
        try:
            if await asyncio.wait_for(self.welcome(line), 10):
                self.lines += 1
                self.by[line.who] = self.by.get(line.who, 0) + 1
                try:
                    await self.talk(line)
                finally:
                    self.lines -= 1
                    self.by[line.who] -= 1
                    if not self.by[line.who]:
                        del self.by[line.who]
        except (ValueError, OSError, asyncio.TimeoutError, asyncio.IncompleteReadError, asyncio.LimitOverrunError):
            pass                         # nothing is written down about anybody
        finally:
            for name in tuple(line.boxes):
                self.forget(line, name)
            with contextlib.suppress(OSError):
                writer.close()

    async def serve(self, address='127.0.0.1', port=8766):
        return await asyncio.start_server(self.handle, address, port, limit=2 * FRAME)

    async def housekeeping(self, every=60):
        day = None
        while True:
            if day != today():
                day = today()
                self.shelf.clear_out()
            await asyncio.sleep(every)
            self.shelf.flush()


async def main():
    parser = argparse.ArgumentParser(description='A node that keeps sealed copies of Umbra planets.')
    parser.add_argument('--address', default='127.0.0.1', help='where to listen. 0.0.0.0 inside a container')
    parser.add_argument('--port', type=int, default=8766)
    parser.add_argument('--file', default='vault.db', help='where the copies are kept')
    parser.add_argument('--megabytes', type=int, default=1024, help='the most that all copies together may take')
    parser.add_argument('--limit', type=int, default=500, help='connections at a time')
    options = parser.parse_args()
    vault = Vault(Shelf(options.file, options.megabytes), options.limit)
    server = await vault.serve(options.address, options.port)
    print(f'Umbra vault on {options.address}:{options.port}, {vault.shelf.count} copies in {options.file}', flush=True)
    stop = asyncio.Event()
    for name in (signal.SIGINT, signal.SIGTERM):
        with contextlib.suppress(NotImplementedError):
            asyncio.get_running_loop().add_signal_handler(name, stop.set)
    keeper = asyncio.create_task(vault.housekeeping())
    try:
        await stop.wait()
    finally:
        keeper.cancel()
        server.close()
        vault.shelf.close()


if __name__ == '__main__':
    with contextlib.suppress(KeyboardInterrupt):
        asyncio.run(main())
