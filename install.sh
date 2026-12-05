#!/usr/bin/env bash
# HomeDock - instalator serwera (Linux, macOS, WSL)
#
#   curl -fsSL https://github.com/diablak04/hackathon/releases/latest/download/install.sh | bash
#
# Opcje (po "bash -s --" przy instalacji przez curl):
#   --dir <katalog>     gdzie zainstalować (domyślnie ~/homedock)
#   --port <port>       port serwera (domyślnie 8080)
#   --version <tag>     konkretne wydanie zamiast najnowszego
#   --yes               bez pytań: wartości domyślne + zmienne środowiskowe niżej
#   --no-service        nie rejestruj usługi, tylko zainstaluj
#   --uninstall         usuń HomeDock
#
# Klucze można podać z góry: HOMEDOCK_STT_KEY, HOMEDOCK_OPENAI_KEY, HOMEDOCK_AI (ollama|remote|openai),
# HOMEDOCK_OLLAMA_URL, HOMEDOCK_MODEL.
#
# Ponowne uruchomienie = aktualizacja. Baza (data/) i konfiguracja (.env) zostają.

set -euo pipefail

REPO="${HOMEDOCK_REPO:-diablak04/hackathon}"
VERSION="${HOMEDOCK_VERSION:-latest}"
DIR="${HOMEDOCK_DIR:-$HOME/homedock}"
PORT="${HOMEDOCK_PORT:-8080}"
ASSUME_YES=0
WITH_SERVICE=1
UNINSTALL=0
SERVICE_NAME="homedock"

while [ $# -gt 0 ]; do
  case "$1" in
    --dir) DIR="$2"; shift 2 ;;
    --port) PORT="$2"; shift 2 ;;
    --version) VERSION="$2"; shift 2 ;;
    --yes|-y) ASSUME_YES=1; shift ;;
    --no-service) WITH_SERVICE=0; shift ;;
    --uninstall) UNINSTALL=1; shift ;;
    -h|--help) sed -n '2,20p' "$0" 2>/dev/null | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "Nieznana opcja: $1" >&2; exit 2 ;;
  esac
done

# ---------------------------------------------------------------- wygląd

if [ -t 1 ] && [ -z "${NO_COLOR:-}" ]; then
  B=$'\033[1m'; D=$'\033[2m'; R=$'\033[0m'; G=$'\033[32m'; Y=$'\033[33m'; E=$'\033[31m'; C=$'\033[36m'
else
  B=""; D=""; R=""; G=""; Y=""; E=""; C=""
fi
STEP=0; STEPS=7
step() { STEP=$((STEP + 1)); printf '\n%s[%d/%d] %s%s\n' "$B" "$STEP" "$STEPS" "$1" "$R"; }
ok()   { printf '  %s✓%s %s\n' "$G" "$R" "$1"; }
info() { printf '  %s%s%s\n' "$D" "$1" "$R"; }
warn() { printf '  %s!%s %s\n' "$Y" "$R" "$1"; }
die()  { printf '\n%sBłąd:%s %s\n' "$E" "$R" "$1" >&2; exit 1; }
trap 'printf "\n%sInstalacja przerwana (linia %s).%s Napraw problem i uruchom polecenie jeszcze raz - nic się nie zepsuje.\n" "$E" "$LINENO" "$R" >&2' ERR

# Przy "curl | bash" stdin to skrypt, więc pytania czytamy z terminala.
TTY=""
if [ "$ASSUME_YES" = 0 ] && { exec 3</dev/tty; } 2>/dev/null; then TTY=1; fi

ask() { # ask "Pytanie" "domyślna" -> echo odpowiedź
  local answer=""
  if [ -n "$TTY" ]; then
    printf '  %s' "$1" >&2
    [ -n "$2" ] && printf ' %s[%s]%s' "$D" "$2" "$R" >&2
    printf ': ' >&2
    IFS= read -r answer <&3 || true
  fi
  printf '%s' "${answer:-$2}"
}
ask_secret() {
  local answer=""
  if [ -n "$TTY" ]; then
    printf '  %s: ' "$1" >&2
    IFS= read -rs answer <&3 || true
    printf '\n' >&2
  fi
  printf '%s' "$answer"
}
confirm() { # confirm "Pytanie" T|n
  local def="${2:-T}" a
  a="$(ask "$1 (t/n)" "$def")"
  case "$a" in [tTyY]*) return 0 ;; *) return 1 ;; esac
}

# ---------------------------------------------------------------- system

OS="$(uname -s)"; ARCH="$(uname -m)"
case "$OS" in
  Linux) PLATFORM=linux ;;
  Darwin) PLATFORM=mac ;;
  MINGW*|MSYS*|CYGWIN*) die "Na Windows użyj PowerShella: irm https://github.com/$REPO/releases/latest/download/install.ps1 | iex" ;;
  *) die "Nieobsługiwany system: $OS" ;;
esac
case "$ARCH" in
  x86_64|amd64) JARCH=x64 ;;
  aarch64|arm64) JARCH=aarch64 ;;
  *) die "Nieobsługiwana architektura: $ARCH" ;;
esac

SUDO=""
if [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1; then SUDO="sudo"; fi
have() { command -v "$1" >/dev/null 2>&1; }

PKG=""
for m in apt-get dnf yum pacman zypper apk brew; do have "$m" && { PKG="$m"; break; }; done

pkg_install() { # pkg_install <apt> <dnf> <pacman> <zypper> <apk> <brew>
  case "$PKG" in
    apt-get) $SUDO apt-get update -qq && $SUDO apt-get install -y -qq $1 ;;
    dnf|yum) $SUDO "$PKG" install -y -q $2 ;;
    pacman)  $SUDO pacman -S --noconfirm --needed $3 ;;
    zypper)  $SUDO zypper -q install -y $4 ;;
    apk)     $SUDO apk add -q $5 ;;
    brew)    brew install -q $6 ;;
    *) return 1 ;;
  esac
}

ram_gb() {
  if [ "$PLATFORM" = linux ]; then awk '/MemTotal/ {printf "%d", $2/1024/1024}' /proc/meminfo
  else echo $(( $(sysctl -n hw.memsize) / 1073741824 )); fi
}
lan_ip() {
  local ip=""
  if [ "$PLATFORM" = mac ]; then ip="$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || true)"
  else ip="$(ip route get 1.1.1.1 2>/dev/null | awk '{for(i=1;i<=NF;i++) if($i=="src"){print $(i+1); exit}}')"
       [ -z "$ip" ] && ip="$(hostname -I 2>/dev/null | awk '{print $1}')"; fi
  printf '%s' "${ip:-localhost}"
}
sha256() { if have sha256sum; then sha256sum "$1" | awk '{print $1}'; else shasum -a 256 "$1" | awk '{print $1}'; fi; }

has_systemd_user() { [ "$PLATFORM" = linux ] && have systemctl && systemctl --user show-environment >/dev/null 2>&1; }
is_root() { [ "$(id -u)" -eq 0 ]; }
UNIT_DIR="$HOME/.config/systemd/user"
PLIST="$HOME/Library/LaunchAgents/com.homedock.server.plist"

stop_service() {
  if is_root && [ -f "/etc/systemd/system/$SERVICE_NAME.service" ]; then systemctl stop "$SERVICE_NAME" 2>/dev/null || true
  elif has_systemd_user && [ -f "$UNIT_DIR/$SERVICE_NAME.service" ]; then systemctl --user stop "$SERVICE_NAME" 2>/dev/null || true
  elif [ "$PLATFORM" = mac ] && [ -f "$PLIST" ]; then launchctl bootout "gui/$(id -u)" "$PLIST" 2>/dev/null || true
  elif [ -f "$DIR/homedock.pid" ]; then kill "$(cat "$DIR/homedock.pid")" 2>/dev/null || true; rm -f "$DIR/homedock.pid"; fi
}

# ---------------------------------------------------------------- odinstalowanie

if [ "$UNINSTALL" = 1 ]; then
  printf '%sOdinstalowanie HomeDock z %s%s\n' "$B" "$DIR" "$R"
  stop_service
  if is_root; then
    systemctl disable "$SERVICE_NAME" 2>/dev/null || true; rm -f "/etc/systemd/system/$SERVICE_NAME.service"; systemctl daemon-reload 2>/dev/null || true
  elif has_systemd_user; then
    systemctl --user disable "$SERVICE_NAME" 2>/dev/null || true; rm -f "$UNIT_DIR/$SERVICE_NAME.service"; systemctl --user daemon-reload || true; systemctl --user reset-failed "$SERVICE_NAME" 2>/dev/null || true
  fi
  rm -f "$PLIST" "$HOME/.local/bin/homedock"
  if [ -d "$DIR/data" ] && ! confirm "Usunąć też bazę (domownicy, twarze, automatyzacje)?" n; then
    find "$DIR" -mindepth 1 -maxdepth 1 ! -name data ! -name .env -exec rm -rf {} +
    ok "Usunięto program. Baza i .env zostały w $DIR"
  else
    rm -rf "$DIR"; ok "Usunięto $DIR"
  fi
  info "Ollama i pobrane modele zostały - usuń je osobno, jeśli nie są potrzebne."
  exit 0
fi

# ---------------------------------------------------------------- start

cat <<EOF

${B}HomeDock${R} ${D}- hub domowy z asystentem AI${R}
${D}Instalacja do ${DIR} (port ${PORT}). Ponowne uruchomienie aktualizuje program, dane zostają.${R}
EOF

mkdir -p "$DIR/data" "$DIR/logs"

UPGRADE=0
[ -f "$DIR/app.jar" ] && UPGRADE=1
if [ "$UPGRADE" = 1 ]; then stop_service; fi

# ---------------------------------------------------------------- 1. Java

step "Java 21"
JAVA=""
java_ok() { "$1" -version 2>&1 | awk -F'"' '/version/ {split($2,v,"."); exit !(v[1] >= 21)}'; }
for candidate in "$DIR/jre/bin/java" "$(command -v java 2>/dev/null || true)" "${JAVA_HOME:-/nonexistent}/bin/java"; do
  if [ -n "$candidate" ] && [ -x "$candidate" ] && java_ok "$candidate"; then JAVA="$candidate"; break; fi
done
if [ -n "$JAVA" ]; then
  ok "Jest: $("$JAVA" -version 2>&1 | head -1)"
else
  info "Pobieram środowisko Java 21 (Eclipse Temurin) do $DIR/jre - bez uprawnień administratora."
  JOS="$PLATFORM"
  tmp="$(mktemp -d)"
  curl -fsSL --retry 3 "https://api.adoptium.net/v3/binary/latest/21/ga/$JOS/$JARCH/jre/hotspot/normal/eclipse" -o "$tmp/jre.tar.gz" \
    || die "Nie udało się pobrać Javy. Sprawdź internet albo zainstaluj Javę 21 samodzielnie."
  rm -rf "$DIR/jre"; mkdir -p "$DIR/jre"
  tar -xzf "$tmp/jre.tar.gz" -C "$tmp"
  home="$(dirname "$(dirname "$(find "$tmp" -type f -path '*/bin/java' | head -1)")")"
  cp -R "$home/." "$DIR/jre/"
  rm -rf "$tmp"
  JAVA="$DIR/jre/bin/java"
  java_ok "$JAVA" || die "Pobrana Java nie działa na tym systemie."
  ok "Zainstalowano: $("$JAVA" -version 2>&1 | head -1)"
fi

# ---------------------------------------------------------------- 2. Python (głos)

step "Python - głos asystenta i słowo \"Hey Jarvis\""
VOICE=1
PY=""
py_ok() { "$1" -c 'import sys; sys.exit(0 if sys.version_info >= (3, 9) else 1)' 2>/dev/null; }
for p in python3 python3.13 python3.12 python3.11 python3.10 python; do
  if have "$p" && py_ok "$(command -v "$p")"; then PY="$(command -v "$p")"; break; fi
done
make_venv() { rm -rf "$DIR/venv"; "$PY" -m venv "$DIR/venv" >/dev/null 2>&1; }
if [ -z "$PY" ]; then
  info "Brak Pythona 3.9+. Instaluję z menedżera pakietów ($PKG)."
  pkg_install "python3 python3-venv python3-pip" "python3 python3-pip" "python python-pip" "python3 python3-pip" "python3 py3-pip" "python@3.12" >/dev/null 2>&1 || true
  PY="$(command -v python3 || true)"
fi
if [ -n "$PY" ] && ! make_venv; then
  info "Doinstalowuję moduł venv."
  pkg_install "python3-venv" "python3" "python" "python3" "python3" "python@3.12" >/dev/null 2>&1 || true
  make_venv || PY=""
fi
if [ -z "$PY" ]; then
  VOICE=0
  warn "Nie udało się przygotować Pythona. Hub będzie działał, ale bez głosu asystenta i bez \"Hey Jarvis\"."
  warn "Zainstaluj python3 z modułem venv i uruchom instalator jeszcze raz."
else
  VPY="$DIR/venv/bin/python"
  info "Instaluję edge-tts i openWakeWord (to chwilę potrwa)..."
  "$VPY" -m pip install -q --upgrade pip >/dev/null 2>&1 || true
  if "$VPY" -m pip install -q edge-tts onnxruntime numpy scipy scikit-learn tqdm requests >"$DIR/logs/pip.log" 2>&1 \
     && "$VPY" -m pip install -q --no-deps openwakeword==0.6.0 >>"$DIR/logs/pip.log" 2>&1 \
     && "$VPY" -c 'import openwakeword.utils as u; u.download_models(["hey_jarvis"])' >>"$DIR/logs/pip.log" 2>&1; then
    ok "Głos (edge-tts) i model \"Hey Jarvis\" gotowe"
  else
    VOICE=0
    warn "Instalacja pakietów głosowych nie powiodła się (szczegóły: $DIR/logs/pip.log). Hub ruszy bez głosu."
  fi
fi

# ---------------------------------------------------------------- 3. konfiguracja

step "Konfiguracja i klucze"
ENV_FILE="$DIR/.env"
KEEP_ENV=0
if [ -f "$ENV_FILE" ]; then
  if [ "$ASSUME_YES" = 1 ] || confirm "Znalazłem poprzednią konfigurację. Zostawić ją?" T; then KEEP_ENV=1; ok "Zostawiam $ENV_FILE"; fi
fi

check_key() { # check_key <url> <klucz> -> 0 gdy klucz działa
  [ "$(curl -s -o /dev/null -w '%{http_code}' -m 10 -H "Authorization: Bearer $2" "$1")" = 200 ]
}

if [ "$KEEP_ENV" = 0 ]; then
  RAM="$(ram_gb)"
  DEFAULT_MODEL="qwen3:8b"; [ "$RAM" -lt 12 ] && DEFAULT_MODEL="qwen3:4b"

  port_busy() { (exec 9<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }
  while port_busy "$PORT"; do
    warn "Port $PORT jest zajęty przez inny program."
    [ -z "$TTY" ] && die "Wybierz inny port: --port <numer>"
    PORT="$(ask "Inny port" "$((PORT + 1))")"
  done

  AI="${HOMEDOCK_AI:-}"
  if [ -z "$AI" ] && [ -z "$TTY" ]; then AI=ollama; fi
  if [ -z "$AI" ]; then
    printf '\n  %sGdzie ma działać model AI?%s\n' "$B" "$R" >&2
    printf '    1) Lokalnie, przez Ollamę - nic nie wychodzi z domu %s(zalecane, ~%s GB RAM)%s\n' "$D" "$([ "$DEFAULT_MODEL" = qwen3:8b ] && echo 8 || echo 4)" "$R" >&2
    printf '    2) Ollama na innym komputerze w sieci\n' >&2
    printf '    3) OpenAI %s(klucz API, płatne)%s\n' "$D" "$R" >&2
    case "$(ask "Wybór" 1)" in 2) AI=remote ;; 3) AI=openai ;; *) AI=ollama ;; esac
  fi

  OLLAMA_URL="${HOMEDOCK_OLLAMA_URL:-http://localhost:11434}"
  MODEL="${HOMEDOCK_MODEL:-$DEFAULT_MODEL}"
  OPENAI_KEY="${HOMEDOCK_OPENAI_KEY:-}"
  case "$AI" in
    remote)
      OLLAMA_URL="$(ask "Adres Ollamy" "http://192.168.1.10:11434")"
      MODEL="$(ask "Model" "$MODEL")" ;;
    openai)
      while [ -z "$OPENAI_KEY" ]; do
        OPENAI_KEY="$(ask_secret "Klucz OpenAI (platform.openai.com/api-keys)")"
        [ -z "$TTY" ] && break
      done
      [ -z "$OPENAI_KEY" ] && die "Brak klucza OpenAI (HOMEDOCK_OPENAI_KEY)."
      if check_key https://api.openai.com/v1/models "$OPENAI_KEY"; then ok "Klucz OpenAI działa"; else warn "OpenAI nie przyjął klucza - sprawdź go później w $ENV_FILE"; fi ;;
    *)
      MODEL="$(ask "Model Ollamy" "$MODEL")" ;;
  esac

  STT_KEY="${HOMEDOCK_STT_KEY:-}"
  if [ -z "$STT_KEY" ] && [ -n "$TTY" ]; then
    printf '\n  %sRozpoznawanie mowy%s %s- Whisper przez Groq, darmowy klucz: https://console.groq.com/keys%s\n' "$B" "$R" "$D" "$R" >&2
    STT_KEY="$(ask_secret "Klucz Groq (Enter = pomiń, polecenia głosowe będą wyłączone)")"
  fi
  if [ -n "$STT_KEY" ]; then
    if check_key https://api.groq.com/openai/v1/models "$STT_KEY"; then ok "Klucz Groq działa"; else warn "Groq nie przyjął klucza - możesz go poprawić później w $ENV_FILE"; fi
  else
    warn "Bez klucza Groq asystent przyjmuje tylko polecenia tekstowe."
  fi

  SENSOR_KEY="$(od -An -tx1 -N16 /dev/urandom | tr -d ' \n')"

  umask 077
  {
    echo "# HomeDock - konfiguracja serwera ($(date '+%Y-%m-%d %H:%M'))"
    echo "# Po zmianie: homedock restart"
    echo "SERVER_PORT=$PORT"
    if [ "$AI" = openai ]; then
      echo "HUB_AI_PROVIDER=openai"
      echo "OPENAI_API_KEY=$OPENAI_KEY"
    else
      echo "HUB_AI_PROVIDER=ollama"
      echo "OLLAMA_BASE_URL=$OLLAMA_URL"
      echo "OLLAMA_MODEL=$MODEL"
    fi
    [ -n "$STT_KEY" ] && echo "STT_API_KEY=$STT_KEY"
    echo "# Ten sam klucz wpisz w esp32/secrets.h czujnika"
    echo "SENSOR_KEY=$SENSOR_KEY"
    echo "FRONTEND_DIR=$DIR/web"
    [ "$VOICE" = 1 ] && echo "hub.tts.python=$DIR/venv/bin/python"
  } >"$ENV_FILE"
  umask 022
  ok "Zapisano $ENV_FILE (tylko do odczytu dla Ciebie)"
else
  env_get() { grep -E "^$1=" "$ENV_FILE" | tail -1 | cut -d= -f2- || true; }
  AI="$(env_get HUB_AI_PROVIDER)"; AI="${AI:-ollama}"
  OLLAMA_URL="$(env_get OLLAMA_BASE_URL)"; OLLAMA_URL="${OLLAMA_URL:-http://localhost:11434}"
  MODEL="$(env_get OLLAMA_MODEL)"; MODEL="${MODEL:-qwen3:8b}"
  saved_port="$(env_get SERVER_PORT)"; PORT="${saved_port:-$PORT}"
  if [ "$AI" = ollama ]; then
    case "$OLLAMA_URL" in *localhost*|*127.0.0.1*) ;; *) AI=remote ;; esac
  fi
  if [ "$VOICE" = 1 ] && ! grep -q '^hub.tts.python=' "$ENV_FILE"; then echo "hub.tts.python=$DIR/venv/bin/python" >>"$ENV_FILE"; fi
fi

# ---------------------------------------------------------------- 4. Ollama

step "Model AI"
if [ "$AI" = ollama ]; then
  if ! curl -fs -m 3 "$OLLAMA_URL/api/tags" >/dev/null 2>&1; then
    if ! have ollama; then
      if confirm "Ollama nie jest zainstalowana. Zainstalować teraz?" T; then
        if [ "$PLATFORM" = linux ]; then curl -fsSL https://ollama.com/install.sh | sh
        elif have brew; then brew install -q ollama
        else die "Pobierz Ollamę z https://ollama.com/download i uruchom instalator ponownie."; fi
      else
        die "Bez Ollamy lokalny model nie ruszy. Wybierz OpenAI albo zainstaluj Ollamę."
      fi
    fi
    if [ "$PLATFORM" = mac ] && have brew; then brew services start ollama >/dev/null 2>&1 || true
    elif ! curl -fs -m 3 "$OLLAMA_URL/api/tags" >/dev/null 2>&1; then nohup ollama serve >"$DIR/logs/ollama.log" 2>&1 & fi
    for _ in $(seq 1 30); do curl -fs -m 2 "$OLLAMA_URL/api/tags" >/dev/null 2>&1 && break; sleep 1; done
  fi
  curl -fs -m 3 "$OLLAMA_URL/api/tags" >/dev/null 2>&1 || die "Ollama nie odpowiada pod $OLLAMA_URL"
  if curl -fs "$OLLAMA_URL/api/tags" | grep -q "\"$MODEL\""; then
    ok "Model $MODEL już jest"
  else
    info "Pobieram $MODEL - kilka GB, pierwszy raz może potrwać."
    if have ollama; then ollama pull "$MODEL" || die "Nie udało się pobrać modelu $MODEL"
    else curl -fsS -X POST "$OLLAMA_URL/api/pull" -d "{\"name\":\"$MODEL\",\"stream\":false}" >/dev/null || die "Nie udało się pobrać modelu $MODEL"; fi
    ok "Model $MODEL gotowy"
  fi
elif [ "$AI" = remote ]; then
  if curl -fs -m 5 "$OLLAMA_URL/api/tags" | grep -q "\"$MODEL\""; then ok "Ollama pod $OLLAMA_URL ma model $MODEL"
  else warn "Nie widzę modelu $MODEL pod $OLLAMA_URL - uruchom tam: ollama pull $MODEL"; fi
else
  ok "OpenAI - nic do pobrania"
fi

# ---------------------------------------------------------------- 5. program

step "Pobieranie HomeDock ($VERSION)"
if [ -n "${HOMEDOCK_BASE_URL:-}" ]; then BASE="$HOMEDOCK_BASE_URL"
elif [ "$VERSION" = latest ]; then BASE="https://github.com/$REPO/releases/latest/download"
else BASE="https://github.com/$REPO/releases/download/$VERSION"; fi
tmp="$(mktemp -d)"
for f in homedock-server.jar homedock-web.tar.gz SHA256SUMS; do
  curl -fsSL --retry 3 "$BASE/$f" -o "$tmp/$f" || die "Nie udało się pobrać $f z $BASE"
done
for f in homedock-server.jar homedock-web.tar.gz; do
  expected="$(awk -v f="$f" '$2 == f || $2 == "*"f {print $1}' "$tmp/SHA256SUMS")"
  [ -n "$expected" ] && [ "$(sha256 "$tmp/$f")" = "$expected" ] || die "Suma kontrolna $f się nie zgadza - plik uszkodzony, spróbuj ponownie."
done
ok "Pobrano i sprawdzono sumy kontrolne"
mv "$tmp/homedock-server.jar" "$DIR/app.jar"
rm -rf "$DIR/web.new"; mkdir -p "$DIR/web.new"
tar -xzf "$tmp/homedock-web.tar.gz" -C "$DIR/web.new"
rm -rf "$DIR/web"; mv "$DIR/web.new" "$DIR/web"
rm -rf "$tmp"
ok "Zainstalowano w $DIR"

# ---------------------------------------------------------------- 6. usługa

step "Uruchamianie"
HEAP=2g; [ "$(ram_gb)" -lt 8 ] && HEAP=1g
SERVICE_KIND=manual

cat >"$DIR/homedock" <<EOF
#!/usr/bin/env bash
# Sterowanie HomeDock: start | stop | restart | status | logs | update | uninstall
DIR="$DIR"; JAVA="$JAVA"; HEAP="$HEAP"; REPO="$REPO"
cd "\$DIR"
kind() {
  if [ "\$(id -u)" -eq 0 ] && [ -f /etc/systemd/system/$SERVICE_NAME.service ]; then echo system
  elif [ -f "$UNIT_DIR/$SERVICE_NAME.service" ]; then echo user
  elif [ -f "$PLIST" ]; then echo launchd
  else echo manual; fi
}
manual_start() {
  if [ -f homedock.pid ] && kill -0 "\$(cat homedock.pid)" 2>/dev/null; then echo "Już działa (pid \$(cat homedock.pid))"; return; fi
  nohup "\$JAVA" -Xmx\$HEAP -jar app.jar >>logs/homedock.log 2>&1 & echo \$! > homedock.pid
  echo "Uruchomiono (pid \$!)"
}
manual_stop() { [ -f homedock.pid ] && kill "\$(cat homedock.pid)" 2>/dev/null; rm -f homedock.pid; }
case "\${1:-status}" in
  start)   case "\$(kind)" in system) systemctl start $SERVICE_NAME ;; user) systemctl --user start $SERVICE_NAME ;; launchd) launchctl bootstrap gui/\$(id -u) "$PLIST" 2>/dev/null || launchctl kickstart gui/\$(id -u)/com.homedock.server ;; *) manual_start ;; esac ;;
  stop)    case "\$(kind)" in system) systemctl stop $SERVICE_NAME ;; user) systemctl --user stop $SERVICE_NAME ;; launchd) launchctl bootout gui/\$(id -u) "$PLIST" ;; *) manual_stop ;; esac ;;
  restart) "\$0" stop; sleep 1; "\$0" start ;;
  status)  if curl -fs -o /dev/null "http://localhost:$PORT/api/v1/household/members"; then echo "HomeDock działa: http://localhost:$PORT"; else echo "HomeDock nie odpowiada"; exit 1; fi ;;
  logs)    case "\$(kind)" in system) journalctl -u $SERVICE_NAME -f ;; user) journalctl --user -u $SERVICE_NAME -f ;; *) tail -f logs/homedock.log ;; esac ;;
  update)  curl -fsSL "https://github.com/\$REPO/releases/latest/download/install.sh" | bash -s -- --dir "\$DIR" ;;
  uninstall) curl -fsSL "https://github.com/\$REPO/releases/latest/download/install.sh" | bash -s -- --dir "\$DIR" --uninstall ;;
  *) echo "Użycie: homedock start|stop|restart|status|logs|update|uninstall"; exit 2 ;;
esac
EOF
chmod +x "$DIR/homedock"
mkdir -p "$HOME/.local/bin" && ln -sf "$DIR/homedock" "$HOME/.local/bin/homedock"

if [ "$WITH_SERVICE" = 1 ]; then
  if is_root && have systemctl && [ -d /run/systemd/system ]; then
    cat >"/etc/systemd/system/$SERVICE_NAME.service" <<EOF
[Unit]
Description=HomeDock - hub domowy z asystentem AI
After=network-online.target
Wants=network-online.target

[Service]
WorkingDirectory=$DIR
ExecStart=$JAVA -Xmx$HEAP -jar $DIR/app.jar
Restart=on-failure
RestartSec=5
SuccessExitStatus=143

[Install]
WantedBy=multi-user.target
EOF
    systemctl daemon-reload && systemctl enable --now "$SERVICE_NAME" >/dev/null 2>&1 && SERVICE_KIND=system
  elif has_systemd_user; then
    mkdir -p "$UNIT_DIR"
    cat >"$UNIT_DIR/$SERVICE_NAME.service" <<EOF
[Unit]
Description=HomeDock - hub domowy z asystentem AI
After=network-online.target

[Service]
WorkingDirectory=$DIR
ExecStart=$JAVA -Xmx$HEAP -jar $DIR/app.jar
Restart=on-failure
RestartSec=5
SuccessExitStatus=143

[Install]
WantedBy=default.target
EOF
    systemctl --user daemon-reload && systemctl --user enable --now "$SERVICE_NAME" >/dev/null 2>&1 && SERVICE_KIND=user
    # Bez "linger" usługa użytkownika gaśnie po wylogowaniu i nie wstaje po restarcie komputera.
    if [ "$(loginctl show-user "$USER" -p Linger --value 2>/dev/null || echo no)" != yes ]; then
      loginctl enable-linger "$USER" 2>/dev/null || { [ -n "$SUDO" ] && $SUDO loginctl enable-linger "$USER" 2>/dev/null; } \
        || warn "Nie udało się włączyć startu po restarcie. Uruchom raz: sudo loginctl enable-linger $USER"
    fi
  elif [ "$PLATFORM" = mac ]; then
    mkdir -p "$(dirname "$PLIST")"
    cat >"$PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>com.homedock.server</string>
  <key>ProgramArguments</key><array><string>$JAVA</string><string>-Xmx$HEAP</string><string>-jar</string><string>$DIR/app.jar</string></array>
  <key>WorkingDirectory</key><string>$DIR</string>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><dict><key>SuccessfulExit</key><false/></dict>
  <key>StandardOutPath</key><string>$DIR/logs/homedock.log</string>
  <key>StandardErrorPath</key><string>$DIR/logs/homedock.log</string>
</dict></plist>
EOF
    launchctl bootout "gui/$(id -u)" "$PLIST" 2>/dev/null || true
    launchctl bootstrap "gui/$(id -u)" "$PLIST" && SERVICE_KIND=launchd
  fi
fi
[ "$SERVICE_KIND" = manual ] && "$DIR/homedock" start >/dev/null

info "Czekam, aż serwer wstanie..."
UP=0
for _ in $(seq 1 90); do
  if [ "$(curl -s -o /dev/null -w '%{http_code}' "http://localhost:$PORT/api/v1/household/members")" = 200 ]; then UP=1; break; fi
  sleep 2
done
if [ "$UP" = 1 ]; then
  case "$SERVICE_KIND" in
    system|user) ok "Działa jako usługa systemd - wstaje sama po restarcie komputera" ;;
    launchd) ok "Działa jako usługa launchd - wstaje sama po zalogowaniu" ;;
    *) ok "Działa (bez usługi - po restarcie komputera uruchom: homedock start)" ;;
  esac
else
  warn "Serwer nie odpowiedział w 3 minuty. Ostatnie linie logu:"
  case "$SERVICE_KIND" in
    system) journalctl -u "$SERVICE_NAME" -n 25 --no-pager 2>/dev/null || true ;;
    user) journalctl --user -u "$SERVICE_NAME" -n 25 --no-pager 2>/dev/null || true ;;
    *) tail -n 25 "$DIR/logs/homedock.log" 2>/dev/null || true ;;
  esac
  die "HomeDock nie wystartował."
fi

# ---------------------------------------------------------------- 7. sieć

step "Dostęp z sieci domowej"
if [ "$PLATFORM" = linux ] && have ufw && $SUDO ufw status 2>/dev/null | grep -q "Status: active"; then
  if $SUDO ufw status | grep -qE "^$PORT(/tcp)?\s+ALLOW"; then ok "Zapora przepuszcza port $PORT"
  elif confirm "Zapora (ufw) blokuje port $PORT. Otworzyć go dla sieci domowej?" T; then
    $SUDO ufw allow "$PORT/tcp" >/dev/null && ok "Otwarto port $PORT"
  fi
elif [ "$PLATFORM" = linux ] && have firewall-cmd && $SUDO firewall-cmd --state >/dev/null 2>&1; then
  if confirm "Otworzyć port $PORT w firewalld?" T; then
    $SUDO firewall-cmd --permanent --add-port="$PORT/tcp" >/dev/null && $SUDO firewall-cmd --reload >/dev/null && ok "Otwarto port $PORT"
  fi
else
  ok "Nic do zrobienia"
fi

IP="$(lan_ip)"
trap - ERR
cat <<EOF

${G}${B}Gotowe.${R} HomeDock ${D}$( [ "$UPGRADE" = 1 ] && echo zaktualizowany || echo zainstalowany )${R}

  Panel w przeglądarce   ${C}http://$IP:$PORT${R}
  Aplikacja na tablet    ${C}https://github.com/$REPO/releases/latest${R} ${D}(HomeDock.apk)${R}
  Adres do wpisania w aplikacji: ${B}$IP:$PORT${R}

  Pierwsze uruchomienie: otwórz panel, dodaj domowników i ich twarze w Ustawieniach.
  Kamera i mikrofon w przeglądarce wymagają HTTPS albo localhost - na tablecie użyj aplikacji.

  ${D}homedock status | logs | restart | update | uninstall${R}
  ${D}Konfiguracja: $DIR/.env  ·  Baza: $DIR/data${R}
EOF
if ! printf '%s' ":$PATH:" | grep -q ":$HOME/.local/bin:"; then
  printf '  %sPolecenie homedock: dodaj ~/.local/bin do PATH albo użyj %s/homedock%s\n' "$D" "$DIR" "$R"
fi
echo
