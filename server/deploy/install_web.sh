#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -m unittest -v test_relay.py test_web_gateway.py
if [[ $EUID -ne 0 ]]; then echo "Run with sudo after approval"; exit 1; fi
if ! id tessel-relay >/dev/null 2>&1; then useradd --system --no-create-home --shell /usr/sbin/nologin tessel-relay; fi
install -d -o root -g root -m 0755 /opt/tessel-web
install -m 0644 relay.py web_gateway.py /opt/tessel-web/
install -d -o root -g tessel-relay -m 0750 /etc/tessel-web
if [[ ! -e /etc/tessel-web/web.env ]]; then install -o root -g tessel-relay -m 0640 deploy/web.env.example /etc/tessel-web/web.env; fi
install -m 0644 deploy/tessel-web.service /etc/systemd/system/tessel-web.service
systemctl daemon-reload
echo "Installed, not started. Default loopback only; configure an approved reverse proxy and see WEB_GATEWAY.md."
