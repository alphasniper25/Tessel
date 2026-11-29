# TESSEL Ubuntu relay — private alpha test

This is a **host-phone authoritative TLS relay**, not an authoritative simulation server. The Android app's existing game wire protocol (36), relay protocol v2 is forwarded between the host and up to seven guests. No sign-in, purchase, ads, account storage, public matchmaking, or wallet endpoints are present. Only private six-character room codes.

## Hermes agent — start here
Read AGENTS.md in this directory, then PROTOCOL.md and deploy/README.md. Do not copy any Android signing material, access unrelated accounts, open public ports without owner approval, or change the game's wire version. Run the Python tests before deployment. Use Ubuntu 22.04/24.04 with Python 3.10+ and a trusted TLS certificate whose DNS name the Android phone can validate. No pip dependencies. The client address is `tls://YOUR-HOSTNAME:8765`. For remote testing, prefer an owner-approved private VPN; the DNS name still needs a certificate trusted by Android.

Quick local verification: `cd server && python3 -m unittest -v test_relay.py`. Plain TCP is supported only with `--bind 127.0.0.1 --insecure-loopback` for local tests, never for Android Internet access.

Deployment instructions: deploy/README.md. No live server is included or deployed by this repository. Do not mark the handoff complete until tests and actual two-device play pass.

## Build 50 networking update
Deploy the matching v2 relay. It uses per-recipient acknowledgement windows, bounded buffers and graceful close. The local protocol is unchanged. Read TROUBLESHOOTING.md for connection errors and test guidance.

## Build 51: HTTP(S) URL support
See [WEB_GATEWAY.md](WEB_GATEWAY.md) for the path-based `/tessel` WebSocket gateway, standalone non-root service installer and `probe_web.py`. Existing TLS relay v2 / wire 36 remains supported; no change to local Nearby networking.

## Build 52
See [SELF_SIGNED.md](SELF_SIGNED.md) for certificate generation, TCP 443 or explicit 433, and self-signed HTTPS fingerprint onboarding. The relay protocol is unchanged.
