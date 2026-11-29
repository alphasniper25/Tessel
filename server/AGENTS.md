# Hermes deployment handoff
- Treat this folder as its own service. Use relay.py and the documented framing; do not rewrite the Android game engine.
- Inspect Ubuntu version, Python, available private network/VPN, DNS and TLS certificate prerequisites. Ask the owner for the intended host address and access policy; do not guess a public address or change firewall rules without permission.
- Run unit tests, install the dedicated non-root service using deploy/install.sh, check systemd logs and confirm a TLS probe. Never copy secrets into Git or a shared ZIP.
- Send back: exact TLS endpoint, certificate hostname, service status, test log, bind/port and allowed test network. Do not send private keys. Report if device testing is outstanding.
- Room relay v1 is host-authoritative. No account authorization, durable room state, public matchmaking, mid-match reconnect or production anti-cheat. Host checkpoint remains on the host phone. An interrupted locked session ends rather than pretending to reconnect.
- No APK build, Android signing or release publishing from this server folder.
