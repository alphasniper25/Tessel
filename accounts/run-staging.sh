#!/usr/bin/env bash
set -eu
umask 077
: "${TESSEL_ACCOUNT_DB:?Set an absolute database path outside the source tree}"
: "${TESSEL_GOOGLE_AUDIENCE:?Set the web OAuth client ID}"
if [[ $EUID == 0 || $TESSEL_ACCOUNT_DB != /* ]]; then
  echo "Run as a dedicated unprivileged user with an absolute database path." >&2
  exit 2
fi
cd "$(dirname "$0")"
exec gunicorn --bind 127.0.0.1:8872 --workers 2 --timeout 25 --error-logfile - 'service:create_app()'
