# Alpha.18.4 / Build 52 — Self-signed HTTPS
- Developer Options: optional persisted self-signed certificate SHA-256 fingerprint for the server URL. Use https://PUBLIC_IP/tessel on 443 or :433 if specifically configured. No public certificate authority, no DNS domain, no phone CA installation. Verify exact pin, IP/SAN and validity. Wrong pin/certificate rejected; normal HTTPS trust remains when blank. Reset pin when URL changes.
- Ubuntu: safe local certificate generator, exact endpoint probe with public certificate/fingerprint, reverse-proxy integration and direct TLS guidance for Hermes. No live server deployment or port changes performed.
- Game, local multiplayer, existing trees, relay v2 and wire 36 unchanged.
- JVM self-signed TLS handshake and fingerprint tests, Python real WebSocket TLS probe/rejection tests. APK must pass permanent signer verification.
