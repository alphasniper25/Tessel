# Self-signed HTTPS on a public IP — Build 52

Goal: use https://PUBLIC_IP/tessel on TCP 443, with no domain, no purchased or public-CA certificate, no CA installation on either phone. If the owner really requires port 433, use https://PUBLIC_IP:433/tessel and configure that exact port instead. HTTPS needs a server certificate, so this workflow creates one locally and uses its SHA-256 fingerprint as the server identity.

## Hermes: perform these steps in order
1. Inspect existing listeners: ss -ltnp. Confirm the real public IP and owner-approved test access. Do not stop or replace an unrelated service on 443. Do not change router/firewall rules without explicit authorization.
2. Extract this server folder and run: python3 -m unittest -v test_relay.py test_web_gateway.py test_selfsigned_tls.py
3. Run sudo bash deploy/install_web.sh (installs non-root gateway on 127.0.0.1:8080).
4. Run sudo bash deploy/create_selfsigned.sh PUBLIC_IP (replace placeholder with exact IP, e.g. 193.77.186.236 only if owner confirms that address). The script creates /etc/tessel-web/tls/server.crt and server.key, with IP subjectAltName, valid for 365 days. It refuses to overwrite an existing certificate.
5. Start loopback service: sudo systemctl enable --now tessel-web. Confirm local health and logs; the relay protocol is still 2, game wire 36.
6. If Nginx already serves 443, integrate the /tessel WebSocket route into the existing authorized virtual host. The server must actually present the certificate whose fingerprint is given to the phones. With numeric IP clients, SNI may be absent, so check the default TLS virtual host for this address:port. Do not overwrite another site's certificate or make a conflicting default_server. If 443 is free, the following is an example of a dedicated Nginx IP virtual host. Use the actual IP and approved port.

```nginx
server {
    listen 443 ssl;
    server_name PUBLIC_IP;
    ssl_certificate /etc/tessel-web/tls/server.crt;
    ssl_certificate_key /etc/tessel-web/tls/server.key;
    ssl_protocols TLSv1.2 TLSv1.3;
    location = /tessel {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_buffering off;
        proxy_read_timeout 30s;
        proxy_send_timeout 30s;
    }
    location = /tessel/health {
        proxy_pass http://127.0.0.1:8080;
    }
}
```
Only after reviewing the current configuration: sudo nginx -t; sudo systemctl reload nginx. If a separate existing web server handles TLS, configure equivalent WebSocket forwarding. If no reverse proxy is wanted, and the port is free, a non-root service can directly run web_gateway.py --bind APPROVED_LOCAL_IP --port 443 --path /tessel --cert /etc/tessel-web/tls/server.crt --key /etc/tessel-web/tls/server.key; give only that service CAP_NET_BIND_SERVICE via a systemd drop-in (AmbientCapabilities and CapabilityBoundingSet), never run the relay as root. Do not bind a public address that is not locally assigned; use the approved local interface behind NAT.

7. Restrict access to approved testers or VPN where possible. If external port 443 is approved, confirm NAT and firewall rules, avoid touching unrelated SSH/web rules. This is a private alpha relay, not production authentication.
8. Verify the exact external URL (including the port and path) from a tester network with: 
```sh
python3 probe_web.py https://PUBLIC_IP/tessel --ca-file /etc/tessel-web/tls/server.crt
```
Copy only the public certificate to the test machine if necessary. This checks TLS chain, IP identity, WebSocket upgrade and relay version, not just health. Do not use curl -k or a disabled verifier.
9. Get the server's fingerprint:
```sh
openssl x509 -in /etc/tessel-web/tls/server.crt -noout -fingerprint -sha256
```
The owner must receive the actual URL and this fingerprint directly from the trusted server operator. Verify the externally presented certificate is the same one; a different TLS virtual host/proxy certificate must be fixed, not silently trusted. NEVER send server.key.
10. On both Build 52 phones: Settings → Developer Options → Multiplayer server → Server URL → paste the fingerprint under Self-signed certificate fingerprint → Test server. Then Play Together → Server play → Connect, Create Room and Join Room. Keep HTTP test mode off.

Certificate changes or expiry require deliberate replacement of the saved pin. The app rejects mismatched fingerprints, expired certificates and IP/hostname mismatch. The ordinary HTTPS trust path remains available when the fingerprint is blank. No certificate needs to be installed in Android's system trust store.

Return only: actual tested URL, SHA-256 fingerprint, certificate expiry, actual service/port, test counts, and any pending real-device test. Do not report that WAN gameplay works until both phones have been tested.
