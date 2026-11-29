# Relay protocol v2 / game Wire.VERSION 36

Deploy matching Build 50 (alpha.18.2) and relay v2. Earlier relay v1 is incompatible; the local game wire and direct transport remain unchanged.

TLS 1.2+, certificate hostname and trust chain verified by Android. Frame = big-endian uint32 length then body, maximum 262144 bytes. Body starts with opcode. String = big-endian uint16 UTF-8 byte length then UTF-8 (<=256 bytes); IDs/sequence = uint32; install ID = signed int64. Opaque game payload retains original little-endian TS header.

Handshake: PROBE=1, CREATE=2, JOIN=3, then relay version 2 and game version 36. CREATE/JOIN then send name, installation ID; JOIN adds six-character code. PROBE returns OK=101, relay version, wire version, then closes. CREATE returns CREATED=102 + code. JOIN returns JOINED=103 + code + host name; host receives PEER=104 + peer ID + name + installation ID.

After handshake:
- SEND=4 + target ID + sequence + game bytes. Sequence 0 = reliable control or input report, no receipt. Nonzero = accepted latest-state message. Host targets a guest, guest targets 0.
- DATA=105 + sender ID + sequence + game bytes.
- RECEIPT=8 + sender ID + sequence; DELIVERED=110 + recipient ID + sequence returned to sender. Four outstanding latest packets max per target; Android uses three for snapshots, four for inputs. Backpressure returns false before acceptance so host events/client reports stay buffered. No accepted gameplay packet intentionally discarded or replaced.
- LOCK=5 host only, returns LOCKED=108; locked rooms reject late joins.
- LEAVE=6 closes connection. PING=7 -> PONG=109. GONE=106 + peer ID before lock. ERROR=107 + string for failed handshakes. ENDED=111 + reason, queued after earlier accepted frames for graceful termination.
- Only valid directional wire types; latest input/snapshot/packed snapshot only after lock. No server compression (game already compresses). Bounded TCP buffers; outbound queue <=64 entries / 1 MiB per connection; 1000 frames/s and 8 MiB/s inbound. 20 s read timeout, client keepalive every 3 s even during traffic; 12 s unacknowledged window timeout.

Host-phone authoritative private test only. Up to eight players and 32 rooms, 128 connected sockets. Locked room disconnect terminates online session; no seamless online rejoin. No trusted progression, server simulation or public matchmaking.

## Optional WebSocket transport (Build 51)
HTTP/1.1 Upgrade on the configured path (default /tessel). Exactly one binary WebSocket message contains one relay v2 body, without the outer 4-byte length prefix. Client masks frames; server frames are unmasked. No extension/compression negotiation, no fragmentation, no HTTP polling. The web gateway translates framing to the existing relay. HTTPS is normally preferred and requires trusted certificate validation. Unencrypted HTTP is explicit debug/private-network testing only.
