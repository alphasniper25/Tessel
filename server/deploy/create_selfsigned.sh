#!/usr/bin/env bash
# Generate a self-signed IP certificate. No domain, CA or external service.
set -euo pipefail
if [[ $EUID -ne 0 ]]; then echo "Run with sudo, after owner approval."; exit 1; fi
if [[ $# -ne 1 ]]; then echo "Usage: sudo bash deploy/create_selfsigned.sh PUBLIC_IP"; exit 1; fi
ip="$(python3 -c 'import ipaddress,sys; print(ipaddress.ip_address(sys.argv[1]))' "$1")"
if ! id tessel-relay >/dev/null 2>&1; then useradd --system --no-create-home --shell /usr/sbin/nologin tessel-relay; fi
dir=/etc/tessel-web/tls
install -d -o root -g tessel-relay -m 0750 "$dir"
if [[ -e "$dir/server.crt" || -e "$dir/server.key" ]]; then
    echo "Existing certificate/key will not be overwritten. Inspect the certificate or plan explicit rotation."
    if [[ -f "$dir/server.crt" ]]; then openssl x509 -in "$dir/server.crt" -noout -subject -dates -ext subjectAltName -fingerprint -sha256; fi
    exit 1
fi
umask 077
tmp="$(mktemp -d "$dir/.new.XXXXXX")"
trap 'rm -rf -- "$tmp"' EXIT
openssl req -x509 -newkey rsa:3072 -sha256 -nodes -days 365 \
    -subj "/CN=$ip" \
    -addext "subjectAltName=IP:$ip" \
    -addext "basicConstraints=critical,CA:FALSE" \
    -addext "keyUsage=critical,digitalSignature,keyEncipherment" \
    -addext "extendedKeyUsage=serverAuth" \
    -keyout "$tmp/server.key" -out "$tmp/server.crt"
install -o root -g tessel-relay -m 0640 "$tmp/server.key" "$dir/server.key"
install -o root -g tessel-relay -m 0644 "$tmp/server.crt" "$dir/server.crt"
echo "Public certificate identity (send fingerprint, NEVER the key):"
openssl x509 -in "$dir/server.crt" -noout -subject -dates -ext subjectAltName -fingerprint -sha256
echo "Created certificate only; no service, proxy, firewall or listener changes made."
