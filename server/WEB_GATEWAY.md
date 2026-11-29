# Path-based multiplayer server (Build 51+)

The Android client supports:
- tls://HOST:8765 (original direct TLS relay; unchanged)
- https://HOST/tessel (WebSocket upgrade to encrypted WSS, verified certificate)
- http://HOST/tessel (debug-only, explicitly allow unencrypted HTTP in Developer Options).

HTTPS **always** requires a valid certificate; do not disable certificate checks or pretend an HTTPS IP is encrypted without a certificate. A certificate for a DNS hostname or IP must be trusted by Android and match the exact URL. For certificate-free testing use the HTTP URL on a private VPN or access-restricted network. HTTP carries room codes, player names, install IDs and gameplay without encryption. Never use public unrestricted HTTP for release or accounts/purchases.

## Hermes quick setup

Read AGENTS.md, PROTOCOL.md, and this file. From server/:
```sh
python3 -m unittest -v test_relay.py test_web_gateway.py
python3 -m py_compile relay.py web_gateway.py
python3 web_gateway.py --bind 127.0.0.1 --port 8080 --path /tessel
```
This runs an isolated relay behind the WebSocket bridge. Do not mix rooms between separate relay processes. Both phones must use the same endpoint.

If you already operate a reverse proxy, route the exact URL path /tessel to this loopback service using HTTP/1.1 Upgrade. Example Nginx location block, **merge into the existing authorized virtual host**; do not replace unrelated configuration:
```nginx
location = /tessel {
    proxy_pass http://127.0.0.1:8080;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_read_timeout 30s;
    proxy_send_timeout 30s;
    proxy_buffering off;
}
location = /tessel/health {
    proxy_pass http://127.0.0.1:8080;
}
```
Use an existing trusted HTTPS virtual host if available. For direct private testing without a reverse proxy, after owner approval, run:
```sh
python3 web_gateway.py --bind ACTUAL_PRIVATE_IP --port 8080 --path /tessel --allow-insecure-test
```
Then enter http://ACTUAL_PRIVATE_IP:8080/tessel in Settings → Developer Options → Multiplayer server. Enable the HTTP test toggle, then press Test server and use Play Together → Server play. Do not expose ports or modify firewall rules without approval. Use the existing service account for a persistent service, adapt the supplied systemd hardening, and confirm the exact network route and port. The gateway also supports direct TLS using --cert and --key. HTTPS reverse proxy termination is normally simpler.

## What the site serves

GET /tessel must return HTTP 101 Switching Protocols for a valid RFC6455 WebSocket upgrade. One binary WebSocket message is one relay protocol v2 body (no outer four-byte length in the WS message). The gateway adds/removes the raw relay length prefix internally. The existing relay handles PROBE, CREATE, JOIN, SEND, RECEIPT, LOCK, LEAVE and PING unchanged. GET /tessel/health returns JSON for basic service health only; health is not proof of gameplay connectivity. Never use HTTP polling or JSON gameplay. No per-packet logs.

## Acceptance

Run all tests. Verify the exact URL from both phones; report TLS or unencrypted status accurately. Create a room, join, ready, play, test disconnection. No automatic online reconnect yet. The host phone remains simulation authority. Never publish keys or claim real WAN tests passed without performing them.

## Persistent loopback WebSocket gateway
For an existing Nginx/Apache reverse proxy, run `sudo bash deploy/install_web.sh`, then `sudo systemctl enable --now tessel-web`. Default bind is 127.0.0.1:8080. Verify the approved proxy URL with `python3 probe_web.py https://HOST/tessel` (for an authorized private HTTP test, `python3 probe_web.py http://HOST/tessel --allow-http`). Keep the original raw TLS relay separate. Both phones must use the same gateway URL.

## Self-signed public IP HTTPS (Build 52+)
Read [SELF_SIGNED.md](SELF_SIGNED.md). Use the generated IP certificate, trusted fingerprint in Developer Options and exact HTTPS URL. No public CA/domain or Android CA installation required. Normal HTTPS still works without a pin.
