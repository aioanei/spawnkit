#!/bin/sh
# Builds the SpawnKit server on this computer and installs it on a host prepared as in docs/arcade-hosting.md
# (Deploy on Azure): uploads it and runs the host's root-owned spawnkit-install, which swaps it into /opt/spawnkit,
# restarts the service and waits for /health. The data in /srv/spawnkit and the settings in /etc/spawnkit.env stay.
# The GitHub workflow "deploy" does the same from the Actions tab.
# Usage: tools/deploy-server.sh azureuser@arcade.example.org   (or an SSH alias such as "spawnkit")
#        tools/deploy-server.sh azureuser@arcade.example.org --rollback   (puts the previous build back)
set -eu

target="${1:?Usage: tools/deploy-server.sh user@host [--rollback]}"
if [ "${2:-}" = "--rollback" ]; then
  exec ssh "$target" sudo /usr/local/bin/spawnkit-install --rollback
fi
root="$(cd "$(dirname "$0")/.." && pwd)"

cd "$root"
./gradlew :server:installDist
tar -C server/build/install/server -czf "$root/server/build/spawnkit-server.tar.gz" .
scp "$root/server/build/spawnkit-server.tar.gz" "$target:/tmp/spawnkit-server.tar.gz"
ssh "$target" sudo /usr/local/bin/spawnkit-install
