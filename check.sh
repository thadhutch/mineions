#!/bin/sh
# Run after the first world finishes generating.
set -eu
cd "$(dirname "$0")"
docker compose exec -T server mc-monitor status
docker compose exec -T server mc-monitor status-bedrock -host 127.0.0.1 -protocol nethernet
echo
docker compose exec -T server rcon-cli whitelist list
