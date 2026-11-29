#!/usr/bin/env python3
"""TESSEL private test relay. Standard library only, host phone runs simulation."""
import argparse
import asyncio
import contextlib
import logging
import secrets
import ssl
import socket
import struct
import time
from dataclasses import dataclass, field

RELAY, WIRE = 2, 36
MAX_FRAME = 262144
MAX_CLIENTS, MAX_ROOMS, MAX_PLAYERS = 128, 32, 8
ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
PROBE, CREATE, JOIN, SEND, LOCK, LEAVE, PING, RECEIPT = range(1, 9)
OK, CREATED, JOINED, PEER, DATA, GONE, ERROR, LOCKED, PONG, DELIVERED, ENDED = range(101, 112)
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


async def read_frame(reader, timeout=20):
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
    finishing: bool = False
    pending: set = field(default_factory=set)
    queued_bytes: int = 0

    def send(self, data):
        if self.closed or self.finishing:
            return False
        if self.queued_bytes + len(data) > 1024 * 1024:
            self.close()
            return False
        try:
            self.queue.put_nowait(data)
            self.queued_bytes += len(data)
            return True
        except asyncio.QueueFull:
            self.close()
            return False

    def finish(self, reason):
        if self.send(bytes([ENDED]) + string(reason)):
            self.finishing = True
            try:
                self.queue.put_nowait(None)
            except asyncio.QueueFull:
                self.close()

    def close(self):
        self.closed = True
        self.writer.close()

    async def pump(self):
        try:
            while not self.closed:
                data = await self.queue.get()
                if data is None: break
                self.queued_bytes -= len(data)
                await write_frame(self.writer, data)
        except (OSError, ValueError, asyncio.TimeoutError):
            pass
        finally:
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

    def remove_room(self, room, departed, reason):
        if self.rooms.get(room.code) is not room: return
        self.rooms.pop(room.code)
        for peer in room.everyone():
            if peer is not departed: peer.finish(reason)

    async def handle(self, reader, writer):
        room = peer = pump = None
        reason = 'Connection lost. Check Wi-Fi/mobile data, then create or join a new room.'
        if self.clients >= MAX_CLIENTS:
            with contextlib.suppress(Exception):
                await write_frame(writer, bytes([ERROR]) + string('Server busy. Try again shortly.'))
            writer.close()
            return
        self.clients += 1
        try:
            sock = writer.get_extra_info('socket')
            if sock is not None:
                sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                sock.setsockopt(socket.SOL_SOCKET, socket.SO_KEEPALIVE, 1)
            writer.transport.set_write_buffer_limits(high=65536, low=16384)
            first = await read_frame(reader, 8)
            if len(first) < 3 or first[1:3] != bytes([RELAY, WIRE]):
                raise ValueError("Version mismatch. Update the server and both phones.")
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
                if not room: raise ValueError("Room not found. Ask for a new code.")
                if room.locked: raise ValueError("Match already started. Ask for a new room.")
                if len(room.guests) >= MAX_PLAYERS - 1: raise ValueError("Room full. Ask the host to free a seat.")
                if any(p.install_id == install_id for p in room.everyone()): raise ValueError("Device already in room. Leave the old session.")
                seat = next(i for i in range(1, MAX_PLAYERS) if i not in room.guests)
                peer = Peer(writer, name, install_id, seat)
                room.guests[seat] = peer
                peer.send(bytes([JOINED]) + string(code) + string(room.host.name))
                room.host.send(bytes([PEER]) + number(seat) + string(name) + struct.pack("!q", install_id))
            pump = asyncio.create_task(peer.pump())
            frames = traffic = 0
            since = time.monotonic()
            while not peer.closed and not peer.finishing:
                data = await read_frame(reader)
                if peer.finishing: break
                now = time.monotonic()
                if now - since >= 1:
                    since, frames, traffic = now, 0, 0
                frames += 1
                traffic += len(data)
                if frames > 1000 or traffic > 8 * 1024 * 1024:
                    raise ValueError("Rate limit exceeded")
                op = data[0]
                if op == PING and len(data) == 1:
                    peer.send(bytes([PONG]))
                elif op == LEAVE and len(data) == 1:
                    reason = 'Host closed the room. Ask for a new room code.' if peer.seat == 0 else 'A player left. Online rooms must be restarted.'
                    break
                elif op == LOCK and len(data) == 1 and peer.seat == 0:
                    room.locked = True
                    peer.send(bytes([LOCKED]))
                elif op == RECEIPT and len(data) == 9:
                    sender, seq = struct.unpack_from('!II', data, 1)
                    origin = room.host if sender == 0 else room.guests.get(sender)
                    if origin is not None and (peer.seat, seq) in origin.pending:
                        origin.pending.remove((peer.seat, seq))
                        origin.send(bytes([DELIVERED]) + number(peer.seat) + number(seq))
                elif op == SEND and len(data) >= 13:
                    target, seq = struct.unpack_from('!II', data, 1)
                    payload = data[9:]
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
                    if seq:
                        if payload[3] not in (3, 4, 15) or not room.locked:
                            raise ValueError('Invalid receipt request')
                        key = (target, seq)
                        if key in peer.pending or sum(k[0] == target for k in peer.pending) >= 4:
                            raise ValueError('Too many unacknowledged frames')
                        peer.pending.add(key)
                    if not recipient.send(bytes([DATA]) + number(peer.seat) + number(seq) + payload):
                        reason = 'A player has a stalled connection. Check signal or switch networks.'
                        break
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
                    self.remove_room(room, peer, reason)
                elif room.guests.get(peer.seat) is peer:
                    del room.guests[peer.seat]
                    room.host.pending = {k for k in room.host.pending if k[0] != peer.seat}
                    room.host.send(bytes([GONE]) + number(peer.seat))
                if peer.finishing and pump is not None and not pump.done():
                    with contextlib.suppress(Exception):
                        await asyncio.wait_for(asyncio.shield(pump), 5)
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
