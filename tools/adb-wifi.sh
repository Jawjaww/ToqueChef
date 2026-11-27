#!/usr/bin/env bash
# Trouve le robot Toque sur le réseau local et connecte ADB en Wi-Fi.
#
#   tools/adb-wifi.sh                  # USB si présent, sinon scan du /24
#   tools/adb-wifi.sh --serial <serial> # force le robot USB
#   tools/adb-wifi.sh --ip 10.0.0.42   # force une IP (sans scan)
#   tools/adb-wifi.sh --watch          # surveille et reconnecte
#
# L'IP du robot change avec le DHCP : ce script ne la code pas en dur.
# Il vérifie le modèle spm188a et la présence de app.toque avant de retenir
# une adresse, pour ne pas se connecter à un téléphone ou à l'émulateur.
set -u
PROG="tools/adb-wifi.sh"
PORT=5555
SERIAL=""
ONLY_IP=""
SCAN=1
WATCH=0
QUIET=0
CACHE="${XDG_CACHE_HOME:-$HOME/.cache}/toque/robot-ip"
LOCKDIR="${TMPDIR:-/tmp}/toque-adb-wifi.lock"
CONTROL_PORT=5556
TOKEN_FILE="${TOQUE_ADB_TOKEN_FILE:-$HOME/Library/Application Support/Toque/adb.token}"
LOGFILE="${TOQUE_ADB_LOG:-$HOME/Library/Logs/toque-adb-wifi.log}"

usage() {
  cat <<EOF
Usage: $PROG [--serial <serial>] [--ip <adresse>] [--port <port>] [--no-scan] [--watch]
  --serial   cible le robot USB (adb -s)
  --ip       force une IP, sans scan
  --port     port ADB (défaut : 5555)
  --no-scan  n'essaie que le cache et l'USB
  --watch    surveille la connexion et reconnecte
  --quiet    n'affiche rien (pour le lanceur automatique)
EOF
}

die() { [ "$QUIET" = 1 ] || echo "ERROR: $*" >&2; exit 1; }
say() { [ "$QUIET" = 1 ] || echo "$@"; }
say_err() { [ "$QUIET" = 1 ] || echo "$@" >&2; }
log_line() {
  mkdir -p "$(dirname "$LOGFILE")" 2>/dev/null || true
  printf '%s %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*" >> "$LOGFILE" 2>/dev/null || true
}

while [ $# -gt 0 ]; do
  case "$1" in
    --serial) [ $# -ge 2 ] && [ -n "$2" ] || die "--serial needs a value"; SERIAL=$2; shift 2 ;;
    --ip) [ $# -ge 2 ] && [ -n "$2" ] || die "--ip needs a value"; ONLY_IP=$2; SCAN=0; shift 2 ;;
    --port) [ $# -ge 2 ] && [ -n "$2" ] || die "--port needs a value"; PORT=$2; shift 2 ;;
    --no-scan) SCAN=0; shift ;;
    --watch) WATCH=1; shift ;;
    --quiet) QUIET=1; shift ;;
    -h | --help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done

ADB=${ADB:-}
if [ -z "$ADB" ]; then
  for c in "${ANDROID_HOME:-}/platform-tools/adb" "${ANDROID_SDK_ROOT:-}/platform-tools/adb" \
    "$HOME/Library/Android/sdk/platform-tools/adb"; do
    [ -x "$c" ] && { ADB=$c; break; }
  done
fi
ADB=${ADB:-adb}
command -v "$ADB" >/dev/null 2>&1 || die "adb introuvable : mettez ADB=/chemin/adb."
[ -n "$SERIAL" ] && export ANDROID_SERIAL="$SERIAL"

adb_() { "$ADB" "$@"; }
connected() { "$ADB" -s "$1:$PORT" get-state 2>/dev/null | tr -d '\r' | grep -qx "device"; }

# Redémarrage hors bande : le module Magisk du robot écoute sur 5556. Cela
# répare le cas « port 5555 ouvert mais protocole ADB muet », sans USB.
control_restart() {
  local ip=$1 token
  [ -f "$TOKEN_FILE" ] || return 1
  token=$(head -n 1 "$TOKEN_FILE" 2>/dev/null | tr -d '\r')
  [ -n "$token" ] || return 1
  command -v nc >/dev/null 2>&1 || return 1
  if [ "$(uname -s)" = "Darwin" ]; then
    nc -z -G 1 -w 1 "$ip" "$CONTROL_PORT" >/dev/null 2>&1 || return 1
  else
    nc -z -w 1 "$ip" "$CONTROL_PORT" >/dev/null 2>&1 || return 1
  fi
  printf '%s restart-adbd\n' "$token" | nc -w 2 "$ip" "$CONTROL_PORT" >/dev/null 2>&1
  log_line "ADB muet : restart-adbd demandé à $ip:$CONTROL_PORT"
  sleep 2
  return 0
}

is_robot() {
  local host=$1 model pkg
  model=$("$ADB" -s "$host:$PORT" shell getprop ro.product.model 2>/dev/null | tr -d '\r')
  [ "$model" = "spm188a" ] || return 1
  pkg=$("$ADB" -s "$host:$PORT" shell pm path app.toque 2>/dev/null | tr -d '\r')
  case "$pkg" in package:*) return 0 ;; *) return 1 ;; esac
}

remember() {
  mkdir -p "$(dirname "$CACHE")" 2>/dev/null || CACHE="${TMPDIR:-/tmp}/toque-robot-ip"
  printf '%s\n' "$1" > "$CACHE" 2>/dev/null || true
}

connect_ip() {
  local ip=$1 was=0
  [ -n "$ip" ] || return 1
  connected "$ip" && was=1
  # Un transport TCP "offline" reste collé dans le serveur adb : disconnect/reconnect ne
  # suffit pas. On tue le serveur seulement si aucun robot USB n'est branché : sinon on
  # perdrait aussi l'ADB USB, qui est la voie de récupération.
  if "$ADB" devices 2>/dev/null | awk -v t="$ip:$PORT" '$1 == t && $2 == "offline" { found = 1 } END { exit !found }'; then
    if ! usb_serial >/dev/null 2>&1; then
      "$ADB" kill-server >/dev/null 2>&1
      "$ADB" start-server >/dev/null 2>&1
    fi
  fi
  "$ADB" disconnect "$ip:$PORT" >/dev/null 2>&1
  "$ADB" connect "$ip:$PORT" >/dev/null 2>&1
  if ! connected "$ip"; then
    # Port ADB ouvert mais handshake muet : demander au superviseur du robot
    # de relancer adbd, puis retenter.
    if control_restart "$ip"; then
      "$ADB" connect "$ip:$PORT" >/dev/null 2>&1
    fi
  fi
  if connected "$ip" && is_robot "$ip"; then
    remember "$ip"
    log_line "ADB Wi-Fi connecté : $ip:$PORT"
    printf '%s:%s\n' "$ip" "$PORT"
    return 0
  fi
  # Ne pas laisser traîner une connexion vers un autre appareil (TV, téléphone…).
  [ "$was" = 0 ] && "$ADB" disconnect "$ip:$PORT" >/dev/null 2>&1
  return 1
}

usb_serial() {
  if [ -n "$SERIAL" ]; then printf '%s\n' "$SERIAL"; return 0; fi
  local s
  for s in $("$ADB" devices 2>/dev/null | awk '$2 == "device" && $1 !~ /:/ {print $1}'); do
    [ "$("$ADB" -s "$s" shell getprop ro.product.model 2>/dev/null | tr -d '\r')" = "spm188a" ] || continue
    printf '%s\n' "$s"
    return 0
  done
  return 1
}

usb_wifi_ip() {
  local serial=$1 ip
  ip=$("$ADB" -s "$serial" shell "ip -4 addr show wlan0 2>/dev/null" 2>/dev/null |
    awk '/inet /{sub(/\/.*/, "", $2); print $2; exit}')
  [ -n "$ip" ] || ip=$("$ADB" -s "$serial" shell getprop dhcp.wlan0.ipaddress 2>/dev/null | tr -d '\r')
  [ -n "$ip" ] && printf '%s\n' "$ip"
}

host_prefix() {
  local iface host
  if [ "$(uname -s)" = "Darwin" ]; then
    # Le robot est sur le LAN, pas sur un tunnel VPN : en0 d'abord.
    host=$(ipconfig getifaddr en0 2>/dev/null || true)
    if [ -z "$host" ]; then
      iface=$(route -n get default 2>/dev/null | awk '/interface:/{print $2; exit}')
      [ -n "$iface" ] && host=$(ipconfig getifaddr "$iface" 2>/dev/null || true)
    fi
  else
    iface=$(ip route show default 2>/dev/null | awk '/default/{print $5; exit}')
    [ -n "$iface" ] && host=$(ip -4 addr show dev "$iface" 2>/dev/null |
      awk '/inet /{sub(/\/.*/, "", $2); print $2; exit}')
  fi
  [ -n "${host:-}" ] || return 1
  printf '%s\n' "${host%.*}"
}

scan_lan() {
  local prefix=$1 found
  command -v nc >/dev/null 2>&1 || die "nc introuvable : impossible de scanner le réseau."
  say_err "Scan de $prefix.0/24 sur le port ${PORT}…"
  local ncflags="-z -w 1"
  [ "$(uname -s)" = "Darwin" ] && ncflags="-z -G 1 -w 1"
  # shellcheck disable=SC2086
  found=$(seq 1 254 | xargs -P 64 -I{} sh -c \
    'nc $3 "$1.{}" "$2" >/dev/null 2>&1 && echo "$1.{}"' sh "$prefix" "$PORT" "$ncflags" 2>/dev/null)
  [ -n "$found" ] || return 1
  printf '%s\n' "$found"
}

already_connected() {
  local target ip
  for target in $("$ADB" devices 2>/dev/null | awk '$2 == "device" && $1 ~ /:/ {print $1}'); do
    ip=${target%:*}
    [ "$target" = "$ip:$PORT" ] || continue
    if is_robot "$ip"; then
      remember "$ip"
      printf '%s:%s\n' "$ip" "$PORT"
      return 0
    fi
  done
  return 1
}

discover() {
  local serial ip prefix candidate
  # 0) Une connexion Wi-Fi est déjà établie (ex. adb connect manuel).
  if already_connected; then return 0; fi
  # 1) USB : on lit l'IP réelle, c'est instantané et fiable.
  if serial=$(usb_serial); then
    ip=$(usb_wifi_ip "$serial")
    if [ -n "$ip" ] && connect_ip "$ip" >/dev/null; then
      printf '%s:%s\n' "$ip" "$PORT"
      return 0
    fi
  fi
  # 2) Dernière IP connue.
  if [ -f "$CACHE" ]; then
    candidate=$(head -n 1 "$CACHE" | tr -d '\r[:space:]')
    [ -n "$candidate" ] && connect_ip "$candidate" >/dev/null && { printf '%s:%s\n' "$candidate" "$PORT"; return 0; }
  fi
  # 3) Scan du /24 du Mac.
  if [ "$SCAN" = 1 ]; then
    prefix=$(host_prefix) || return 1
    for candidate in $(scan_lan "$prefix"); do
      if connect_ip "$candidate" >/dev/null; then
        printf '%s:%s\n' "$candidate" "$PORT"
        return 0
      fi
    done
  fi
  return 1
}

# --ip explicite : on ne scanne pas, on vérifie seulement.
if [ -n "$ONLY_IP" ]; then
  connect_ip "$ONLY_IP" || die "Pas de robot Toque sur $ONLY_IP:$PORT (modèle spm188a/app.toque attendu)."
  exit 0
fi

if [ "$WATCH" = 1 ]; then
  # Un seul watcher : mkdir est atomique, contrairement à une lecture/écriture de PID.
  # Le lanceur automatique peut ainsi être relancé sans doublon.
  if ! mkdir "$LOCKDIR" 2>/dev/null; then
    old=$(cat "$LOCKDIR/pid" 2>/dev/null || true)
    if [ -n "$old" ] && [ "$old" != "$$" ] && kill -0 "$old" 2>/dev/null; then
      exit 0
    fi
    rm -rf "$LOCKDIR"
    mkdir "$LOCKDIR" 2>/dev/null || exit 0
  fi
  echo $$ > "$LOCKDIR/pid"
  trap 'rm -rf "$LOCKDIR"' EXIT INT TERM HUP

  target=$(discover) || target=""
  [ -n "$target" ] && say "Robot : $target"
  while true; do
    sleep 30
    if [ -z "$target" ] || ! connected "${target%:*}"; then
      say_err "Connexion perdue, recherche du robot…"
      target=$(discover) || target=""
      if [ -n "$target" ]; then
        say "Robot : $target"
      else
        say_err "Robot toujours introuvable."
      fi
    fi
  done
else
  target=$(discover) || die "Robot Toque introuvable sur le réseau. Vérifiez que le robot et le Mac sont sur le même Wi-Fi."
  say "Robot : $target"
fi
