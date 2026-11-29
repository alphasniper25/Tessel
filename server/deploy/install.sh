#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -m unittest -v test_relay.py
if [[ $EUID -ne 0 ]]; then echo "Run with sudo after approval"; exit 1; fi
if ! id tessel-relay >/dev/null 2>&1; then useradd --system --no-create-home --shell /usr/sbin/nologin tessel-relay; fi
install -d -o root -g root -m 0755 /opt/tessel-relay
install -m 0644 relay.py /opt/tessel-relay/relay.py
install -d -o root -g tessel-relay -m 0750 /etc/tessel-relay /etc/tessel-relay/tls
if [[ ! -e /etc/tessel-relay/relay.env ]]; then install -o root -g tessel-relay -m 0640 deploy/relay.env.example /etc/tessel-relay/relay.env; fi
install -m 0644 deploy/tessel-relay.service /etc/systemd/system/tessel-relay.service
systemctl daemon-reload
echo "Installed, not started. Configure TLS and private bind first; see deploy/README.md."
