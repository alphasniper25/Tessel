# Connection troubleshooting

- No active network: enable Wi-Fi or mobile data, connect, then retry. Local Nearby play needs Bluetooth/Wi-Fi but does not require internet.
- Captive portal or unvalidated network: complete Wi-Fi sign-in; private VPN/LAN routes can still work. Do not require public internet validation for a private server.
- DNS name not found: check hostname, DNS and VPN. Use tls://hostname:8765.
- Connection refused: confirm systemd service, bind address, port and tester firewall allow-list.
- Timeout/no route: verify routing and both phones' signal, private VPN membership, and server logs. Run python3 probe.py tls://HOST:8765 from another authorized machine.
- Certificate errors: verify full chain, expiry, hostname and phone clock; never bypass certificate validation.
- Version mismatch: deploy relay v2 and use matching Build 50 phones. Game wire 36 retained locally.
- Room not found/full/started or duplicate install: ask for a new code, free a seat, or leave old session.
- Interrupted match: check network and create a fresh room. Host checkpoint can be continued via existing local save route. No automatic online reconnect yet.
- Slow connection: use stable Wi-Fi/mobile data, pause large downloads; choose nearby server. Existing compressed snapshots and RTT adaptation are unchanged; server credits bound in-flight state without dropping accepted gameplay events. Do not equate FPS with RTT.
- Server private test only; do not expose publicly or disable TLS. Review journalctl -u tessel-relay and run probe before giving endpoint to owner.
