# SPDX-License-Identifier: MPL-2.0
"""One greedy guest at a vault, and whether anything is left for the others: python3 node/crowd.py"""
import asyncio
import base64
import os
import socket
import struct
import tempfile
from pathlib import Path

import vault
from vault import CONNECT, FRAME, Shelf, Vault, field, hash16, packet

COPY = b'\x08\x01'+bytes(11628)


def frame(data):
    size = len(data)
    return (bytes([130, 128 | size]) if size < 126 else bytes([130, 254])+struct.pack('>H', size))+bytes(4)+data


def name():
    return b'umbra/b1/rings/'+os.urandom(16).hex().encode()


def leave(box, token=b'0123456789abcdef'):
    return frame(packet(49, field(box)+token+hash16(token)+COPY))


def ask(boxes):
    return frame(packet(130, b'\0\1'+b''.join(field(b)+b'\0' for b in boxes)))


async def come(port, address):
    """A guest as the server with the certificate announces them. What they say about themselves stands first."""
    reader, writer = await asyncio.open_connection('127.0.0.1', port, limit=1024)
    writer.write(b'GET /umbra HTTP/1.1\r\nUpgrade: websocket\r\nX-Forwarded-For: 9.9.9.9, '+address+b'\r\nSec-WebSocket-Protocol: mqtt\r\n'
                 b'Sec-WebSocket-Key: '+base64.b64encode(os.urandom(16))+b'\r\n\r\n')
    answer = await reader.readuntil(b'\r\n\r\n')
    if b'101' not in answer.split(b'\r\n')[0]:
        writer.close()
        return None
    writer.write(frame(packet(16, CONNECT+field(b'um1'))))
    return writer


async def run(folder):
    lines, held, welcome, write = [], [], Vault.welcome, vault.Line.write

    async def narrow(self, line):
        line.writer.get_extra_info('socket').setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 4096)
        return await welcome(self, line)

    def weighed(line, kind, data):
        write(line, kind, data)
        held.append(line.writer.transport.get_write_buffer_size())
    Vault.welcome, vault.Line.write = narrow, weighed
    node = Vault(Shelf(str(Path(folder)/'vault.db'), 200, 400), 100)
    server = await node.serve(port=0)
    port = server.sockets[0].getsockname()[1]
    # More boxes than one address may have in a day. Somebody else still finds room.
    for _ in range(3):
        line = await come(port, b'203.0.113.7')
        lines.append(line)
        for _ in range(100):
            line.write(leave(name()))
        await line.drain()
    await asyncio.sleep(1)
    assert node.shelf.count == 40, f'{node.shelf.count} boxes for one address'
    assert node.shelf.waiting <= vault.WAITING
    kept = [name() for _ in range(39)]
    friend = await come(port, b'2001:db8:1:2::5')
    for box in kept:
        friend.write(leave(box))
    neighbour = await come(port, b'2001:db8:1:2:ffff::6')    # the same household
    await asyncio.sleep(.5)
    for _ in range(3):
        neighbour.write(leave(name()))
    await asyncio.sleep(.5)
    assert node.shelf.count == 80, node.shelf.count
    # As many lines as it can get, and none of them reads what it asked for.
    greedy = [await come(port, b'203.0.113.7') for _ in range(20)]
    greedy = [g for g in greedy if g]
    assert len(greedy) == 7, f'{len(greedy)} more lines for one address'
    for g in greedy:
        g.transport.pause_reading()
        for _ in range(4):
            g.write(ask(kept))
    await asyncio.sleep(1)
    assert node.lines == 12, node.lines
    assert 2*FRAME < max(held) <= 8*FRAME, f'{max(held)} bytes wait for one line'
    other = await come(port, b'198.51.100.4')
    other.write(leave(name()))
    await asyncio.sleep(.3)
    assert other and node.shelf.count == 81
    assert b'203.0.113.7' not in (Path(folder)/'vault.db').read_bytes()
    server.close()
    node.shelf.close()
    print('PASS one address gets a part of a vault and not all of it')


with tempfile.TemporaryDirectory() as folder:
    asyncio.run(asyncio.wait_for(run(folder), 40))
