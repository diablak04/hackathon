#!/usr/bin/env bash
# Buduje wydanie HomeDock i publikuje je na GitHubie (Git Bash na Windows albo Linux).
#
#   deploy/release.sh v1.0.0            zbuduj i opublikuj
#   deploy/release.sh v1.0.0 --dry-run  tylko zbuduj do dist/release
#
# Pliki wydania: homedock-server.jar, homedock-web.tar.gz/.zip, HomeDock.apk, install.sh, install.ps1, install-windows.ps1, SHA256SUMS.
# Front i APK są budowane BEZ adresu serwera - aplikacja pyta o niego na ekranie blokady.
# Wymaga: JDK 21, bun, Android SDK (ANDROID_HOME), gradle (GRADLE), gh (zalogowany).
set -euo pipefail
TAG="${1:?Podaj wersję, np. v1.0.0}"
DRY="${2:-}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FRONT_DIR="${FRONT_DIR:-$ROOT/../hackathon-front/frontend}"
LAUNCHER_DIR="${LAUNCHER_DIR:-$ROOT/../hackathon-launcher/launcher}"
GRADLE="${GRADLE:-gradle}"
OUT="$ROOT/dist/release"
rm -rf "$OUT"; mkdir -p "$OUT"

echo "== serwer"
(cd "$ROOT/Backend" && if command -v cmd.exe >/dev/null; then powershell.exe -NoProfile -Command ".\mvnw.cmd -q -DskipTests package"; else ./mvnw -q -DskipTests package; fi)
cp "$(ls "$ROOT"/Backend/target/hub-backend-*.jar | grep -v plain | head -1)" "$OUT/homedock-server.jar"

echo "== front (bez adresu serwera)"
WEB="$OUT/web"
(cd "$FRONT_DIR" && VITE_BACKEND_URL= bun x vite build --outDir "$WEB" --emptyOutDir >/dev/null)
if grep -rqE '"https?://[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+:8080' "$WEB/assets"; then
  echo "W zbudowanym froncie został adres IP - sprawdź .env frontu" >&2; exit 1
fi
tar -czf "$OUT/homedock-web.tar.gz" -C "$WEB" .
python -c "import shutil,sys; shutil.make_archive(sys.argv[1], 'zip', sys.argv[2])" "$OUT/homedock-web" "$WEB"

echo "== aplikacja Android"
ASSETS="$LAUNCHER_DIR/app/src/main/assets/web"
rm -rf "$ASSETS"; mkdir -p "$ASSETS"; cp -R "$WEB/." "$ASSETS/"
(cd "$LAUNCHER_DIR" && "$GRADLE" assembleDebug --no-daemon -q)
cp "$LAUNCHER_DIR/app/build/outputs/apk/debug/app-debug.apk" "$OUT/HomeDock.apk"
# assets w repozytorium launchera zostają takie, jak były
(cd "$LAUNCHER_DIR" && git checkout -- app/src/main/assets/web && git clean -fdq app/src/main/assets/web)
rm -rf "$WEB"

cp "$ROOT/install.sh" "$ROOT/install.ps1" "$ROOT/install-windows.ps1" "$OUT/"
(cd "$OUT" && sha256sum homedock-server.jar homedock-web.tar.gz homedock-web.zip HomeDock.apk install.sh install.ps1 install-windows.ps1 > SHA256SUMS)
ls -lh "$OUT"

[ "$DRY" = "--dry-run" ] && exit 0
echo "== publikacja $TAG"
gh release create "$TAG" "$OUT"/* --target "$(git -C "$ROOT" rev-parse HEAD)" --title "HomeDock $TAG" --notes-file "$ROOT/deploy/release-notes.md"
