# SPDX-License-Identifier: MPL-2.0
"""The few words of MQTT over WebSocket that the game speaks, for tests on one computer. No packages."""
import base64
import hashlib
import socket
import struct
import threading


def field(data, i):
    n = struct.unpack_from('>H', data, i)[0]
    return data[i+2:i+2+n].decode(), i+2+n


class Broker:
    def __init__(self):
        self.clients = {}       # connection to its topics
        self.heard = []         # every publication, for tests that repeat one
        self.lock = threading.Lock()
        self.door = socket.create_server(('127.0.0.1', 0))
        self.url = f'ws://127.0.0.1:{self.door.getsockname()[1]}/mqtt'
        threading.Thread(target=self.welcome, daemon=True).start()

    def welcome(self):
        while True:
            threading.Thread(target=self.serve, args=(self.door.accept()[0],), daemon=True).start()

    def send(self, line, data):
        n = len(data)
        with self.lock:
            line.sendall(bytes([0x82])+(bytes([n]) if n < 126 else b'\x7e'+struct.pack('>H', n))+data)

    def publish(self, topic, packet):
        for line, topics in list(self.clients.items()):
            if topic in topics:
                try:
                    self.send(line, packet)
                except OSError:
                    self.clients.pop(line, None)

    def serve(self, line):
        file = line.makefile('rb')
        try:
            head = b''.join(iter(file.readline, b'\r\n')).decode()
            key = next(row.partition(':')[2].strip() for row in head.splitlines() if row.lower().startswith('sec-websocket-key'))
            sign = base64.b64encode(hashlib.sha1((key+'258EAFA5-E914-47DA-95CA-C5AB0DC85B11').encode()).digest()).decode()
            line.sendall(('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n'
                          f'Sec-WebSocket-Accept: {sign}\r\nSec-WebSocket-Protocol: mqtt\r\n\r\n').encode())
            self.clients[line] = set()
            while True:
                kind, n = file.read(2)
                n &= 127
                n = struct.unpack('>H', file.read(2))[0] if n == 126 else struct.unpack('>Q', file.read(8))[0] if n == 127 else n
                mask, data = file.read(4), file.read(n)
                data = bytes(b ^ mask[i & 3] for i, b in enumerate(data))
                if kind & 15 == 8:
                    break
                if kind & 15 != 2:
                    continue
                i = 1
                while data[i] & 128:
                    i += 1
                i += 1
                word = data[0] >> 4
                if word == 1:
                    self.send(line, b'\x20\x02\0\0')
                elif word == 12:
                    self.send(line, b'\xd0\0')
                elif word in (8, 10):
                    i += 2
                    while i < len(data):
                        topic, i = field(data, i)
                        if word == 8:
                            self.clients[line].add(topic)
                            i += 1
                        else:
                            self.clients[line].discard(topic)
                    self.send(line, b'\x90\x03\0\1\0' if word == 8 else b'\xb0\x02\0\2')
                elif word == 3:
                    topic, _ = field(data, i)
                    self.heard = self.heard[-3000:]+[(topic, data)]
                    self.publish(topic, data)
        except (OSError, ValueError, TypeError, IndexError, struct.error, StopIteration):
            pass
        finally:
            self.clients.pop(line, None)
            line.close()
