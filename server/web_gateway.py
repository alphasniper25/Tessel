#!/usr/bin/env python3
"""TESSEL WebSocket gateway. One binary WebSocket message = one relay body.

The existing Relay class still handles rooms, acknowledgements, limits and game
messages. The gateway translates framing only, not simulation or game data.
"""
import argparse
import asyncio
import base64
import contextlib
import hashlib
import itertools
import logging
import socket
import ssl
import struct
from relay import Relay, MAX_FRAME, MAX_CLIENTS, read_frame, write_frame, RELAY, WIRE

GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
LOG = logging.getLogger("tessel-web")


def accept_key(key):
    if len(base64.b64decode(key, validate=True)) != 16:
        raise ValueError("Invalid WebSocket key")
    return base64.b64encode(hashlib.sha1((key + GUID).encode("ascii")).digest()).decode("ascii")


def ws_frame(data, opcode=2, mask=None):
    if len(data) > MAX_FRAME:
        raise ValueError("WebSocket message too large")
    n = len(data)
    flag = 128 if mask is not None else 0
    header = bytes([128 | opcode])
    if n < 126:
        header += bytes([flag | n])
    elif n <= 65535:
        header += bytes([flag | 126]) + struct.pack("!H", n)
    else:
        header += bytes([flag | 127]) + struct.pack("!Q", n)
    if mask is not None:
        data = bytes(a ^ b for a, b in zip(data, itertools.cycle(mask)))
        header += mask
    return header + data


async def ws_read(reader, masked=True):
    a, b = await asyncio.wait_for(reader.readexactly(2), 25)
    opcode = a & 15
    if not a & 128 or a & 112 or bool(b & 128) != masked:
        raise ValueError("Unsupported WebSocket frame")
    n = b & 127
    if n == 126:
        n = struct.unpack("!H", await asyncio.wait_for(reader.readexactly(2), 5))[0]
    elif n == 127:
        n = struct.unpack("!Q", await asyncio.wait_for(reader.readexactly(8), 5))[0]
    if n > MAX_FRAME or (opcode >= 8 and n > 125):
        raise ValueError("Invalid WebSocket message size")
    mask = await asyncio.wait_for(reader.readexactly(4), 5) if masked else None
    data = await asyncio.wait_for(reader.readexactly(n), 10)
    if mask:
        data = bytes(a ^ b for a, b in zip(data, itertools.cycle(mask)))
    return opcode, data


class Gateway:
    def __init__(self, path="/tessel"):
        self.path = path
        self.relay = Relay()
        self.backend = None
        self.port = None
        self.clients = 0

    async def start_backend(self):
        self.backend = await asyncio.start_server(self.relay.handle, "127.0.0.1", 0)
        self.port = self.backend.sockets[0].getsockname()[1]

    async def stop(self):
        if self.backend:
            self.backend.close()
            await self.backend.wait_closed()

    async def handle(self, reader, writer):
        backend_writer = None
        tasks = []
        if self.clients >= MAX_CLIENTS:
            writer.close()
            return
        self.clients += 1
        try:
            sock = writer.get_extra_info("socket")
            if sock is not None:
                sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            raw = await asyncio.wait_for(reader.readuntil(b"\r\n\r\n"), 8)
            if len(raw) > 8192:
                raise ValueError("Headers too large")
            lines = raw.decode("ascii").split("\r\n")
            method, path, version = lines[0].split(" ")
            headers = {}
            for line in lines[1:]:
                if not line:
                    continue
                key, value = line.split(":", 1)
                key = key.strip().lower()
                if key in headers and key in ("sec-websocket-key", "sec-websocket-version", "upgrade"):
                    raise ValueError("Duplicate upgrade header")
                headers[key] = value.strip()
            if method == "GET" and path == self.path + "/health":
                body = ('{"status":"ok","relay":%d,"wire":%d}' % (RELAY, WIRE)).encode()
                writer.write(b"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\nContent-Length: " + str(len(body)).encode() + b"\r\n\r\n" + body)
                await writer.drain()
                return
            if method != "GET" or path != self.path or version != "HTTP/1.1":
                writer.write(b"HTTP/1.1 404 Not Found\r\nConnection: close\r\nContent-Length: 0\r\n\r\n")
                await writer.drain()
                return
            if headers.get("upgrade", "").lower() != "websocket" or "upgrade" not in [s.strip().lower() for s in headers.get("connection", "").split(",")] or headers.get("sec-websocket-version") != "13":
                raise ValueError("WebSocket upgrade required")
            key = accept_key(headers.get("sec-websocket-key", ""))
            backend_reader, backend_writer = await asyncio.open_connection("127.0.0.1", self.port)
            writer.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + key + "\r\n\r\n").encode("ascii"))
            await writer.drain()
            lock = asyncio.Lock()

            async def send(data, opcode=2):
                async with lock:
                    writer.write(ws_frame(data, opcode))
                    await asyncio.wait_for(writer.drain(), 5)

            async def from_web():
                while True:
                    op, data = await ws_read(reader)
                    if op == 8:
                        return
                    if op == 9:
                        await send(data, 10)
                    elif op == 10:
                        continue
                    elif op == 2 and data:
                        await write_frame(backend_writer, data)
                    else:
                        raise ValueError("Binary relay messages required")

            async def from_backend():
                while True:
                    data = await read_frame(backend_reader, 25)
                    await send(data)

            tasks = [asyncio.create_task(from_web()), asyncio.create_task(from_backend())]
            done, pending = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for task in pending:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)
        except (ValueError, UnicodeError, OSError, asyncio.TimeoutError, asyncio.IncompleteReadError, asyncio.LimitOverrunError):
            pass
        finally:
            for task in tasks:
                task.cancel()
            if backend_writer:
                backend_writer.close()
                with contextlib.suppress(Exception):
                    await asyncio.wait_for(backend_writer.wait_closed(), 2)
            writer.close()
            with contextlib.suppress(Exception):
                await asyncio.wait_for(writer.wait_closed(), 2)
            self.clients -= 1


async def serve(args):
    if bool(args.cert) != bool(args.key):
        raise SystemExit("Supply both --cert and --key")
    ctx = None
    if args.cert:
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        ctx.load_cert_chain(args.cert, args.key)
    elif args.bind not in ("127.0.0.1", "::1") and not args.allow_insecure_test:
        raise SystemExit("Plain HTTP beyond loopback requires --allow-insecure-test and an approved private test network")
    if not args.path.startswith("/") or args.path.endswith("/") or any(c.isspace() or c in "?#" for c in args.path):
        raise SystemExit("Use a path like /tessel")
    gateway = Gateway(args.path)
    await gateway.start_backend()
    opts = {"ssl_handshake_timeout": 8} if ctx else {}
    server = await asyncio.start_server(gateway.handle, args.bind, args.port, limit=8192, ssl=ctx, **opts)
    LOG.info("Listening on %s:%d%s (TLS=%s, relay=%s, wire=%s)", args.bind,args.port,args.path,bool(ctx),RELAY,WIRE)
    try:
        async with server:
            await server.serve_forever()
    finally:
        await gateway.stop()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bind", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--path", default="/tessel")
    parser.add_argument("--cert")
    parser.add_argument("--key")
    parser.add_argument("--allow-insecure-test", action="store_true")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO)
    asyncio.run(serve(args))


if __name__ == "__main__":
    main()
