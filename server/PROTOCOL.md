# Relay protocol v1 / game Wire.VERSION 36

TCP with TLS 1.2+; Android verifies the certificate hostname and trust chain. Each frame is big-endian uint32 length then body, maximum 262144 bytes. Every body starts with a one-byte opcode. String = big-endian uint16 UTF-8 byte length then UTF-8 (<=256 bytes). Integer IDs = uint32; installation ID = signed int64. Opaque game payload retains its original little-endian format and TS header.

Client first frame: PROBE=1, CREATE=2, JOIN=3, followed by relay version byte 1 and game version byte 36. CREATE/JOIN then send name, installation ID; JOIN also sends six-character code. PROBE returns OK=101, relay version, wire version, then closes. CREATE returns CREATED=102 + code. JOIN returns JOINED=103 + code + host name; host receives PEER=104 + peer ID + name + installation ID.

After handshake: SEND=4 + target peer ID + game bytes. Host routes to individual guest; guest targets 0 only. Recipient sees DATA=105 + sender ID + game bytes. LOCK=5 host only, returns LOCKED=108 after prior membership events; locked rooms reject late joins. LEAVE=6 closes connection. PING=7 -> PONG=109. GONE=106 + peer ID before lock. ERROR=107 + string for failed handshakes. Any invalid or oversized frame is rejected. Guest game frames are restricted to input/action/lobby choice/sync/bye; host to start/snapshot/roster/status/save/bye. After lock, loss of a peer closes the room safely. Relay does not implement authoritative validation of combat or economy.

Bounds: 128 clients, 32 rooms, 8 players, 64 queued outbound frames per connection, 300 frames/s and 8 MiB/s per inbound connection. Private controlled testing only. Add robust authentication, abuse monitoring, authoritative game simulation and reconnect tokens before public launch.
