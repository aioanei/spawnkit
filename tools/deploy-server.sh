#!/bin/sh
# Builds the SpawnKit server and installs it on a host prepared as in docs/arcade-hosting.md (Deploy on Azure):
# copies it to /opt/spawnkit and restarts the spawnkit service. The data in /srv/spawnkit is not touched.
# Usage: tools/deploy-server.sh azureuser@arcade.example.org
set -eu

target="${1:?Usage: tools/deploy-server.sh user@host}"
root="$(cd "$(dirname "$0")/.." && pwd)"

cd "$root"
./gradlew :server:installDist
tar -C server/build/install/server -czf "$root/server/build/spawnkit-server.tar.gz" .
scp "$root/server/build/spawnkit-server.tar.gz" "$target:/tmp/spawnkit-server.tar.gz"
ssh "$target" 'set -e
  sudo rm -rf /opt/spawnkit.new && sudo mkdir -p /opt/spawnkit.new
  sudo tar -C /opt/spawnkit.new -xzf /tmp/spawnkit-server.tar.gz && rm /tmp/spawnkit-server.tar.gz
  sudo rm -rf /opt/spawnkit.old && { [ ! -d /opt/spawnkit ] || sudo mv /opt/spawnkit /opt/spawnkit.old; }
  sudo mv /opt/spawnkit.new /opt/spawnkit
  sudo systemctl restart spawnkit
  for i in $(seq 1 30); do
    if curl -fsS http://127.0.0.1:8080/health; then echo " <- the server answers"; exit 0; fi
    sleep 2
  done
  echo "The server did not answer within a minute. See: sudo journalctl -u spawnkit -n 50" >&2
  exit 1'
