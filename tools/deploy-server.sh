#!/bin/sh
# Builds the SpawnKit server on this computer and installs it on a host prepared as in docs/arcade-hosting.md
# (Deploy on Azure): streams it to the host's root-owned spawnkit-install-v2, which swaps it into /opt/spawnkit,
# restarts the service and waits for /health. The data in /srv/spawnkit and the settings in /etc/spawnkit.env stay.
# The GitHub workflow "deploy" does the same from the Actions tab.
# Usage: sh tools/deploy-server.sh deploy@arcade.example.org   (or an SSH alias such as "spawnkit")
#        sh tools/deploy-server.sh deploy@arcade.example.org --rollback
set -eu

target="${1:?Usage: tools/deploy-server.sh user@host [--rollback]}"
if [ "${2:-}" = "--rollback" ]; then
  exec ssh -- "$target" sudo -n /usr/local/bin/spawnkit-install-v2 --rollback
fi
root="$(cd "$(dirname "$0")/.." && pwd)"

cd "$root"
./kotlin build -m webPlayer -v release
./kotlin test -m server
./kotlin package -m server
archive="$root/build/spawnkit-server.zip"
python3 tools/server-distribution.py "$archive"
ssh -- "$target" sudo -n /usr/local/bin/spawnkit-install-v2 < "$archive"
