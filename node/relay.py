# SPDX-License-Identifier: MPL-2.0
"""Ephemeral UMBRA relay. Accept only the MQTT 3.1.1 subset used by open flight."""
import asyncio
import contextlib
import hashlib
import os
import re
import secrets
import time
from collections import OrderedDict
from websockets.asyncio.client import connect
from websockets.asyncio.server import serve, broadcast, ServerConnection
from websockets.exceptions import ConnectionClosed, WebSocketException

TOPIC = re.compile(rb'umbra/p3/([a-z][a-z0-9-]{0,31})/(map|[1-9][0-9]{0,3})')
CONNECT = b'\x00\x04MQTT\x04\x02\x00\x1e'
PING = b'\xc0\x00'


def route(topic, parents):
    """Highest random weight. Parent order doesn't matter."""
    return max(parents, key=lambda p: hashlib.blake2s(topic + b'\0' + p.encode()).digest())


def field(data):
    return len(data).to_bytes(2, 'big') + data


def packet(header, data):
    # The only packets we generate are short enough for a one-byte length.
    return bytes((header, len(data))) + data


def split(data):
    if not isinstance(data, bytes) or len(data) < 2 or data[1] != len(data)-2 or data[1] >= 128:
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
        if not TOPIC.fullmatch(name) or flag != b'\0' or len(result) >= 2:
            raise ValueError()
        result.append(name)
        data = data[3+size:]
    if not result or len(result) == 2 and (result[0].endswith(b'/map') or
            result[1] != result[0].rsplit(b'/', 1)[0] + b'/map'):
        raise ValueError()
    return result


def publication(data):
    header, body = split(data)
    size = int.from_bytes(body[:2], 'big')
    name, msg = body[2:size+2], body[size+2:]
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
    def __init__(self, parents=(), limit=96):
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
        peers = (ws for ws in self.subscribers.get(name, ()) if ws is not origin
                 and ws.transport.get_write_buffer_size() <= 8192)
        broadcast(peers, data)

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
            names = topics(await asyncio.wait_for(ws.recv(), 7))
            for name in names:
                if name not in self.subscribers:
                    self.subscribers[name] = set()
                    if self.parents:
                        self.links[name] = asyncio.create_task(self.upstream(name))
                self.subscribers[name].add(ws)
            await ws.send(packet(144, b'\0\1'+bytes(len(names))))
            # Single-topic connections multiplex the pilots of a downstream relay.
            rate = 160 if len(names) == 1 else 8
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
                else:
                    self.dispatch(msg, ws, names)
        except (ConnectionClosed, asyncio.TimeoutError):
            pass
        except ValueError:
            await ws.close(1008)
        finally:
            self.clients -= 1
            for name in names:
                group = self.subscribers[name]
                group.discard(ws)
                if not any(isinstance(sock, ServerConnection) for sock in group):
                    if name in self.links:
                        self.links.pop(name).cancel()
                    self.subscribers.pop(name)
            if not self.clients:
                self.seen.clear()

    def serve(self, address='127.0.0.1', port=8765):
        return serve(self.handle, address, port, subprotocols=['mqtt'], compression=None,
                     max_size=256, max_queue=8, close_timeout=2, server_header=None)


async def main():
    parents = tuple(os.getenv('PARENTS', '').split())
    if any(not url.startswith('wss://') for url in parents):
        raise ValueError('PARENTS must contain operator-selected wss:// endpoints')
    hub = Hub(parents, int(os.getenv('LIMIT', '96')))
    async with hub.serve(os.getenv('BIND', '127.0.0.1'), int(os.getenv('PORT', '8765'))):
        await asyncio.Future()


if __name__ == '__main__':
    asyncio.run(main())
