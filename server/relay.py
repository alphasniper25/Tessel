#!/usr/bin/env python3
"""TESSEL private test relay. Standard library only, host phone runs simulation."""
import argparse
import asyncio
import contextlib
import logging
import secrets
import ssl
import struct
import time
from dataclasses import dataclass, field

RELAY, WIRE = 1, 36
MAX_FRAME = 262144
MAX_CLIENTS, MAX_ROOMS, MAX_PLAYERS = 128, 32, 8
ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
PROBE, CREATE, JOIN, SEND, LOCK, LEAVE, PING = range(1, 8)
OK, CREATED, JOINED, PEER, DATA, GONE, ERROR, LOCKED, PONG = range(101, 110)
HOST_TYPES = {2, 3, 6, 7, 11, 12, 15}
GUEST_TYPES = {4, 5, 6, 13, 14}
LOG = logging.getLogger("tessel-relay")


def number(n):
    return struct.pack("!I", n)


def string(s):
    data = s.encode("utf-8")
    if len(data) > 256:
        raise ValueError("Text too long")
    return struct.pack("!H", len(data)) + data


def take_string(data, pos):
    if pos + 2 > len(data):
        raise ValueError("Short string")
    size = struct.unpack_from("!H", data, pos)[0]
    pos += 2
    if size > 256 or pos + size > len(data):
        raise ValueError("Invalid string")
    return data[pos:pos + size].decode("utf-8"), pos + size


def clean_name(name):
    name = "".join(c for c in name if c.isprintable() and c != "|").strip()
    if not name or len(name) > 24:
        raise ValueError("Invalid player name")
    return name


async def read_frame(reader, timeout=60):
    size = struct.unpack("!I", await asyncio.wait_for(reader.readexactly(4), timeout))[0]
    if not 1 <= size <= MAX_FRAME:
        raise ValueError("Invalid frame size")
    return await asyncio.wait_for(reader.readexactly(size), timeout)


async def write_frame(writer, data):
    if not 1 <= len(data) <= MAX_FRAME:
        raise ValueError("Invalid outbound frame")
    writer.write(number(len(data)) + data)
    await asyncio.wait_for(writer.drain(), 5)


@dataclass(eq=False)
class Peer:
    writer: asyncio.StreamWriter
    name: str
    install_id: int
    seat: int
    queue: asyncio.Queue = field(default_factory=lambda: asyncio.Queue(64))
    closed: bool = False

    def send(self, data):
        if self.closed:
            return False
        try:
            self.queue.put_nowait(data)
            return True
        except asyncio.QueueFull:
            self.close()
            return False

    def close(self):
        self.closed = True
        self.writer.close()

    async def pump(self):
        try:
            while not self.closed:
                await write_frame(self.writer, await self.queue.get())
        except (OSError, ValueError, asyncio.TimeoutError):
            self.close()


@dataclass
class Room:
    code: str
    host: Peer
    guests: dict = field(default_factory=dict)
    locked: bool = False

    def everyone(self):
        return [self.host, *self.guests.values()]


class Relay:
    def __init__(self):
        self.rooms = {}
        self.clients = 0

    def new_code(self):
        while True:
            code = "".join(secrets.choice(ALPHABET) for _ in range(6))
            if code not in self.rooms:
                return code

    def remove_room(self, room):
        if self.rooms.get(room.code) is room:
            self.rooms.pop(room.code)
        for peer in room.everyone():
            peer.close()

    async def handle(self, reader, writer):
        room = peer = pump = None
        if self.clients >= MAX_CLIENTS:
            writer.close()
            return
        self.clients += 1
        try:
            first = await read_frame(reader, 8)
            if len(first) < 3 or first[1:3] != bytes([RELAY, WIRE]):
                raise ValueError("Relay or game version mismatch")
            kind = first[0]
            if kind == PROBE and len(first) == 3:
                await write_frame(writer, bytes([OK, RELAY, WIRE]))
                return
            if kind not in (CREATE, JOIN):
                raise ValueError("Expected CREATE or JOIN")
            name, pos = take_string(first, 3)
            name = clean_name(name)
            if pos + 8 > len(first):
                raise ValueError("Missing identity")
            install_id = struct.unpack_from("!q", first, pos)[0]
            pos += 8
            if kind == CREATE:
                if pos != len(first) or len(self.rooms) >= MAX_ROOMS:
                    raise ValueError("Server full or invalid request")
                peer = Peer(writer, name, install_id, 0)
                room = Room(self.new_code(), peer)
                self.rooms[room.code] = room
                peer.send(bytes([CREATED]) + string(room.code))
            else:
                code, pos = take_string(first, pos)
                if pos != len(first) or len(code) != 6 or any(c not in ALPHABET for c in code):
                    raise ValueError("Invalid room code")
                room = self.rooms.get(code)
                if not room or room.locked or len(room.guests) >= MAX_PLAYERS - 1:
                    room = None
                    raise ValueError("Room unavailable")
                seat = next(i for i in range(1, MAX_PLAYERS) if i not in room.guests)
                peer = Peer(writer, name, install_id, seat)
                room.guests[seat] = peer
                peer.send(bytes([JOINED]) + string(code) + string(room.host.name))
                room.host.send(bytes([PEER]) + number(seat) + string(name) + struct.pack("!q", install_id))
            pump = asyncio.create_task(peer.pump())
            frames = traffic = 0
            since = time.monotonic()
            while not peer.closed:
                data = await read_frame(reader)
                now = time.monotonic()
                if now - since >= 1:
                    since, frames, traffic = now, 0, 0
                frames += 1
                traffic += len(data)
                if frames > 300 or traffic > 8 * 1024 * 1024:
                    raise ValueError("Rate limit exceeded")
                op = data[0]
                if op == PING and len(data) == 1:
                    peer.send(bytes([PONG]))
                elif op == LEAVE and len(data) == 1:
                    break
                elif op == LOCK and len(data) == 1 and peer.seat == 0:
                    room.locked = True
                    peer.send(bytes([LOCKED]))
                elif op == SEND and len(data) >= 9:
                    target = struct.unpack_from("!I", data, 1)[0]
                    payload = data[5:]
                    if payload[:3] != b"TS" + bytes([WIRE]):
                        raise ValueError("Invalid game frame version")
                    if peer.seat == 0:
                        if payload[3] not in HOST_TYPES:
                            raise ValueError("Invalid host frame")
                        if payload[3] == 2 and not room.locked:
                            raise ValueError("Lock room before start")
                        recipient = room.guests.get(target)
                        if recipient is None:
                            continue
                    else:
                        if target != 0 or payload[3] not in GUEST_TYPES:
                            raise ValueError("Invalid guest frame")
                        recipient = room.host
                    recipient.send(bytes([DATA]) + number(peer.seat) + payload)
                else:
                    raise ValueError("Unsupported relay operation")
        except (ValueError, UnicodeError) as exc:
            if peer is None:
                with contextlib.suppress(Exception):
                    await write_frame(writer, bytes([ERROR]) + string(str(exc)[:100]))
            else:
                LOG.info("Rejected malformed or excessive room traffic")
        except (asyncio.IncompleteReadError, OSError, asyncio.TimeoutError):
            pass
        finally:
            if peer is not None and room is not None:
                if peer.seat == 0 or room.locked:
                    # A locked room has fixed membership. End safely; no mid-match rejoin in v1.
                    self.remove_room(room)
                elif room.guests.get(peer.seat) is peer:
                    del room.guests[peer.seat]
                    room.host.send(bytes([GONE]) + number(peer.seat))
                peer.close()
            if pump is not None:
                pump.cancel()
                with contextlib.suppress(asyncio.CancelledError, Exception):
                    await pump
            writer.close()
            with contextlib.suppress(Exception):
                await asyncio.wait_for(writer.wait_closed(), 2)
            self.clients -= 1


async def serve(args):
    ssl_ctx = None
    if args.cert and args.key:
        ssl_ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ssl_ctx.minimum_version = ssl.TLSVersion.TLSv1_2
        ssl_ctx.load_cert_chain(args.cert, args.key)
    elif args.bind not in ("127.0.0.1", "::1") or not args.insecure_loopback:
        raise SystemExit("TLS certificate and key required; insecure mode is loopback-test-only")
    relay = Relay()
    opts = {"ssl_handshake_timeout": 8} if ssl_ctx else {}
    server = await asyncio.start_server(relay.handle, args.bind, args.port, ssl=ssl_ctx, **opts)
    LOG.info("Listening on %s:%d (TLS=%s, wire=%s)", args.bind, args.port, bool(ssl_ctx), WIRE)
    async with server:
        await server.serve_forever()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bind", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--cert")
    parser.add_argument("--key")
    parser.add_argument("--insecure-loopback", action="store_true")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    asyncio.run(serve(args))


if __name__ == "__main__":
    main()
