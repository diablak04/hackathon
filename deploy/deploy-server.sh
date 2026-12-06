#!/usr/bin/env bash
# Wgranie huba na serwer domowy (Git Bash na Windows albo Linux).
#   deploy/deploy-server.sh            - backend (jar)
#   deploy/deploy-server.sh --front    - backend + zbudowany front (FRONT_DIR, domyslnie ../hackathon-front/frontend)
# Wymaga: alias ssh "hubserver" (~/.ssh/config) i usluga uzytkownika hub.service na serwerze (patrz deploy/README.md).
# Baza (~/hub/data) i .env na serwerze NIE sa nadpisywane.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FRONT_DIR="${FRONT_DIR:-$ROOT/../hackathon-front/frontend}"

echo "== backend: build"
(cd "$ROOT/Backend" && if command -v cmd.exe >/dev/null; then powershell.exe -NoProfile -Command ".\mvnw.cmd -q -DskipTests package"; else ./mvnw -q -DskipTests package; fi)
JAR="$(ls "$ROOT"/Backend/target/hub-backend-*.jar | head -1)"
scp -q "$JAR" hubserver:hub/app.jar.new

if [ "${1:-}" = "--front" ]; then
  echo "== front: build ($FRONT_DIR)"
  (cd "$FRONT_DIR" && bun run build)
  ssh hubserver 'rm -rf ~/hub/front.new && mkdir -p ~/hub/front.new'
  scp -qr "$FRONT_DIR/dist/." hubserver:hub/front.new/
  ssh hubserver 'rm -rf ~/hub/front.old && mv ~/hub/front ~/hub/front.old && mv ~/hub/front.new ~/hub/front'
fi

echo "== restart"
ssh hubserver 'cd ~/hub && mv app.jar.new app.jar && systemctl --user restart hub &&
  for i in $(seq 1 60); do c=$(curl -s -o /dev/null -w "%{http_code}" localhost:8080/api/v1/household/members); [ "$c" = 200 ] && break; sleep 2; done;
  echo "backend: $c, front: $(curl -s -o /dev/null -w "%{http_code}" localhost:8080/)"'
