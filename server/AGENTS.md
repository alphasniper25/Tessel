# Hermes deployment handoff
- Treat this folder as its own service. Use relay.py and the documented framing; do not rewrite the Android game engine.
- Inspect Ubuntu version, Python, available private network/VPN, DNS and TLS certificate prerequisites. Ask the owner for the intended host address and access policy; do not guess a public address or change firewall rules without permission.
- Run unit tests, install the dedicated non-root service using deploy/install.sh, check systemd logs and confirm a TLS probe. Never copy secrets into Git or a shared ZIP.
- Send back: exact TLS endpoint, certificate hostname, service status, test log, bind/port and allowed test network. Do not send private keys. Report if device testing is outstanding.
- Room relay v2 is host-authoritative. No account authorization, durable room state, public matchmaking, mid-match reconnect or production anti-cheat. Host checkpoint remains on the host phone. An interrupted locked session ends rather than pretending to reconnect.
- No APK build, Android signing or release publishing from this server folder.

## Build 51 web gateway deployment
If the owner wants a site URL ending in /tessel, read WEB_GATEWAY.md and use web_gateway.py plus deploy/install_web.sh. Run test_relay.py and test_web_gateway.py. HTTPS must validate the certificate; use explicit unencrypted HTTP only on approved private/VPN test networks. Verify the exact URL with probe_web.py, not just the health endpoint. Return that tested URL and whether it is secure. Do not silently downgrade HTTPS.

## Build 52 self-signed IP HTTPS
Owner requests a public IP URL on HTTPS port 443 (or explicit :433). Read SELF_SIGNED.md. Generate a local certificate with deploy/create_selfsigned.sh; no public CA, no domain. Keep HTTPS encryption and exact SHA-256 pin validation. Send the actual URL and fingerprint to the owner, never the private key. Test the exact public endpoint with probe_web.py --ca-file. Do not bypass certificate checks or replace an existing 443 service without permission.
