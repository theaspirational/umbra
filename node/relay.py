# SPDX-License-Identifier: MPL-2.0
"""Ephemeral UMBRA relay. Accept only the MQTT 3.1.1 subset used by the game."""
import asyncio
import contextlib
import hashlib
import os
import re
import secrets
import time
from collections import OrderedDict
from keeper import Keeper
from websockets.asyncio.client import connect
from websockets.asyncio.server import serve, broadcast, ServerConnection
from websockets.exceptions import ConnectionClosed, WebSocketException

TOPIC = re.compile(rb'umbra/p3/([a-z][a-z0-9-]{0,31})/(map|[1-9][0-9]{0,3})')
SKY = re.compile(rb'umbra/p4/[a-z][a-z0-9-]{0,31}/sky(/[1-9])?')  # every pilot at a sun: the first one since 4.1, the others since 4.9
MEMORY = re.compile(rb'umbra/m1/([a-z][a-z0-9-]{0,31})/([1-9][0-9]{0,3})')
CONNECT = b'\x00\x04MQTT\x04\x02\x00\x1e'
PING = b'\xc0\x00'
SKIES = 3  # a pilot who crosses from sun to sun hears two of them, and three for a moment


def route(topic, parents):
    """Highest random weight. Parent order doesn't matter."""
    return max(parents, key=lambda p: hashlib.blake2s(topic + b'\0' + p.encode()).digest())


def field(data):
    return len(data).to_bytes(2, 'big') + data


def packet(header, data):
    if len(data) >= 128:
        return bytes((header, (len(data) & 127) | 128, len(data) >> 7)) + data
    return bytes((header, len(data))) + data


def split(data):
    if not isinstance(data, bytes) or len(data) < 2:
        raise ValueError()
    if data[1] >= 128:
        if len(data) < 3 or not 1 <= data[2] <= 4 or (data[1] & 127) + 128*data[2] != len(data)-3:
            raise ValueError()
        return data[0], data[3:]
    if data[1] != len(data)-2:
        raise ValueError()
    return data[0], data[2:]


def topics(request):
    kind, data = split(request)
    if kind != 130 or data[:2] != b'\0\1':
        raise ValueError()
    data = data[2:]
    result = []
    while data:
        size = int.from_bytes(data[:2], 'big')
        name, flag = data[2:2+size], data[2+size:3+size]
        if not (TOPIC.fullmatch(name) or MEMORY.fullmatch(name) or SKY.fullmatch(name)) or flag != b'\0' or len(result) >= SKIES:
            raise ValueError()
        result.append(name)
        data = data[3+size:]
    if not result or len(result) > 1 and not all(map(SKY.fullmatch, result)) and (len(result) > 2 or
            result[0].endswith(b'/map') or result[1] != result[0].rsplit(b'/', 1)[0] + b'/map'):
        raise ValueError()
    return result


def forgotten(request):
    kind, data = split(request)
    size = int.from_bytes(data[2:4], 'big')
    if kind != 162 or data[4+size:]:
        raise ValueError()
    return data[:2], data[4:]


def publication(data):
    header, body = split(data)
    size = int.from_bytes(body[:2], 'big')
    name, msg = body[2:size+2], body[size+2:]
    memory = MEMORY.fullmatch(name)
    if memory:
        if (header != 48 or len(msg) != 524 or msg[0] != 5 or msg[1] > 1
                or not any(msg[2:6]) or not any(msg[6:10])
                or int.from_bytes(msg[10:12], 'big') != int(memory[2])):
            raise ValueError()
        return name, msg[2:10]
    if SKY.fullmatch(name):
        if (header != 48 or not any(msg[2:6]) or not any(msg[6:10]) or not (
                len(msg) == 28 and msg[0] == 6 and msg[1] < 8 or 10 < len(msg) <= 330 and msg[:2] == b'\7\0')):
            raise ValueError()
        # A line of chat and a position never share a number, so this pair is unique.
        return name, msg[2:10]
    topic = TOPIC.fullmatch(name)
    if header != 48 or not topic or (len(msg), msg[:1]) != (
            (12, b'\x04') if topic[2] == b'map' else (26, b'\x03')):
        raise ValueError()
    sector = int.from_bytes(msg[10:12], 'big')
    if (msg[1] > 2 or not 1 <= sector <= 9999 or topic[2] not in (b'map', str(sector).encode())
            or not int.from_bytes(msg[2:6], 'big') or not int.from_bytes(msg[6:10], 'big')):
        raise ValueError()
    return name, msg[2:10]


class Hub:
    def __init__(self, parents=(), limit=96, keeper=None):
        self.keeper = keeper
        self.parents = parents
        self.limit = limit
        self.clients = 0
        self.subscribers = {}
        self.links = {}
        self.seen = OrderedDict()

    def dispatch(self, data, origin, allowed):
        name, stamp = publication(data)
        if name not in allowed:
            raise ValueError()
        key = name, stamp
        now = time.monotonic()
        while self.seen and next(iter(self.seen.values())) < now-20:
            self.seen.popitem(last=False)
        if key in self.seen:
            return
        self.seen[key] = now
        if len(self.seen) > 8192:
            self.seen.popitem(last=False)
        if self.keeper and MEMORY.fullmatch(name):
            self.keeper.merge(name, data[-512:])
        peers = (ws for ws in self.subscribers.get(name, ()) if ws is not origin
                 and ws.transport.get_write_buffer_size() <= 8192)
        broadcast(peers, data)

    async def replay(self, ws, name):
        if self.keeper and MEMORY.fullmatch(name):
            bits = self.keeper.get(name)
            if bits:
                sector = int(name.rsplit(b'/', 1)[1])
                stamp = (secrets.randbits(32) or 1).to_bytes(4, 'big') + (1).to_bytes(4, 'big')
                await ws.send(packet(48, field(name)+bytes([5, 0])+stamp+sector.to_bytes(2, 'big')+bits))

    async def upstream(self, name):
        parent = route(name, self.parents)
        delay = 1
        while name in self.subscribers:
            try:
                async with connect(parent, subprotocols=['mqtt'], proxy=None, compression=None,
                                   max_size=4096, open_timeout=8, close_timeout=2) as ws:
                    await ws.send(packet(16, CONNECT+field(b'ub'+secrets.token_hex(8).encode())))
                    if await asyncio.wait_for(ws.recv(), 8) != b'\x20\x02\0\0':
                        raise ValueError()
                    await ws.send(packet(130, b'\0\1'+field(name)+b'\0'))
                    if await asyncio.wait_for(ws.recv(), 8) != b'\x90\x03\0\1\0':
                        raise ValueError()
                    if name not in self.subscribers:
                        return
                    group = self.subscribers[name]
                    group.add(ws)
                    delay = 1
                    try:
                        await self.replay(ws, name)
                        while True:
                            try:
                                msg = await asyncio.wait_for(ws.recv(), 13)
                            except asyncio.TimeoutError:
                                await ws.send(PING)
                                continue
                            if msg == b'\xd0\0':
                                continue
                            with contextlib.suppress(ValueError):
                                self.dispatch(msg, ws, (name,))
                    finally:
                        group.discard(ws)
            except (OSError, WebSocketException, ValueError, asyncio.TimeoutError):
                pass
            await asyncio.sleep(delay)
            delay = min(32, delay*2)

    def join(self, ws, name, names):
        if name in names:
            return
        names.append(name)
        if name not in self.subscribers:
            self.subscribers[name] = set()
            if self.parents:
                self.links[name] = asyncio.create_task(self.upstream(name))
        self.subscribers[name].add(ws)

    def leave(self, ws, name):
        group = self.subscribers[name]
        group.discard(ws)
        if not any(isinstance(sock, ServerConnection) for sock in group):
            if name in self.links:
                self.links.pop(name).cancel()
            self.subscribers.pop(name)

    async def handle(self, ws):
        if ws.request.path != '/mqtt' or ws.subprotocol != 'mqtt' or self.clients >= self.limit:
            await ws.close(1013)
            return
        self.clients += 1
        names = []
        try:
            kind, data = split(await asyncio.wait_for(ws.recv(), 7))
            if (kind != 16 or not data.startswith(CONNECT) or not 1 <= len(data[12:]) <= 23
                    or data[10:] != field(data[12:])):
                raise ValueError()
            await ws.send(b'\x20\x02\0\0')
            for name in topics(await asyncio.wait_for(ws.recv(), 7)):
                self.join(ws, name, names)
            await ws.send(packet(144, b'\0\1'+bytes(len(names))))
            await self.replay(ws, names[0])
            # Single-topic connections multiplex the pilots of a downstream relay.
            sky = all(map(SKY.fullmatch, names))
            rate = 160 if sky or len(names) == 1 else 8
            tokens, last = rate*2, time.monotonic()
            while True:
                msg = await asyncio.wait_for(ws.recv(), 45)
                now = time.monotonic()
                tokens = min(rate*2, tokens+(now-last)*rate)-1
                last = now
                if tokens < 0:
                    raise ValueError()
                if msg == PING:
                    await ws.send(b'\xd0\0')
                elif sky and msg[:1] == b'\x82':  # on the way to another sun
                    more = topics(msg)
                    if not all(map(SKY.fullmatch, more)) or len({*names, *more}) > SKIES:
                        raise ValueError()
                    for name in more:
                        self.join(ws, name, names)
                    await ws.send(packet(144, b'\0\1'+bytes(len(more))))
                elif sky and msg[:1] == b'\xa2':
                    stamp, name = forgotten(msg)
                    if name not in names:
                        raise ValueError()
                    names.remove(name)
                    self.leave(ws, name)
                    await ws.send(b'\xb0\2'+stamp)
                else:
                    self.dispatch(msg, ws, names)
        except (ConnectionClosed, asyncio.TimeoutError):
            pass
        except ValueError:
            await ws.close(1008)
        finally:
            self.clients -= 1
            for name in names:
                self.leave(ws, name)
            if not self.clients:
                self.seen.clear()

    def serve(self, address='127.0.0.1', port=8765):
        return serve(self.handle, address, port, subprotocols=['mqtt'], compression=None,
                     max_size=600, max_queue=8, close_timeout=2, server_header=None)


async def main():
    parents = tuple(os.getenv('PARENTS', '').split())
    if any(not url.startswith('wss://') for url in parents):
        raise ValueError('PARENTS must contain operator-selected wss:// endpoints')
    db = os.getenv('KEEPER_DB')
    keeper = Keeper(db, os.getenv('KEEPER_WORLD', 'umbra')) if db else None
    snapshot = os.getenv('KEEPER_SNAPSHOT')
    if snapshot and not keeper:
        raise ValueError('Set KEEPER_DB for snapshots')
    hub = Hub(parents, int(os.getenv('LIMIT', '96')), keeper)
    async with hub.serve(os.getenv('BIND', '127.0.0.1'), int(os.getenv('PORT', '8765'))):
        if not snapshot:
            await asyncio.Future()
        while True:
            await asyncio.sleep(300)
            if keeper.changed:
                keeper.save(snapshot)


if __name__ == '__main__':
    asyncio.run(main())
