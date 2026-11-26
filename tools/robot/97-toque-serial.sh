#!/system/bin/sh
# Pont série root pour Toque — outil de développement, hors de l'application.
# Installé dans /data/adb/service.d/97-toque-serial.sh par tools/install-robot.sh.
#
# Il ouvre /dev/ttyMT0 une seule fois en root et le relie à deux FIFO dans les données
# de Toque. L'application ouvre ses propres FIFO : elle n'a plus besoin de `su` pour
# le moteur, donc plus de prompt Magisk ni de délai au démarrage.
#
# Usage : script [start|stop|status]
#   start  démarre le pont (défaut au boot s'il n'est pas désactivé)
#   stop   libère le port pour l'appli d'origine et désactive le pont au prochain boot
#   status affiche l'état
set -u
PKG=app.toque
DIR=/data/data/$PKG/files
BB=/data/adb/magisk/busybox
LOG=/data/local/tmp/toque-serial.log
RX_PID=/data/local/tmp/toque-serial-rx.pid
TX_PID=/data/local/tmp/toque-serial-tx.pid
DISABLED=/data/adb/toque-serial.disabled
SUPERVISOR_PID=/data/local/tmp/toque-serial-supervisor.pid
REQUEST="$DIR/serial.request"

log_msg() {
  log -t ToqueSerial "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

# Tue les pompes (notre pont précédent, un ancien RootSerialTransport, ou les cat
# restés accrochés au port) et retire les FIFO. Ne touche pas au drapeau.
kill_pumps() {
  for f in "$RX_PID" "$TX_PID"; do
    [ -f "$f" ] && kill "$(cat "$f")" 2>/dev/null
    rm -f "$f"
  done
  # Rapide et suffisant : les pompes, l'ancien RootSerialTransport et leurs cat
  # portent tous /dev/ttyMT0 ou le chemin du FIFO dans leur ligne de commande.
  if [ -x "$BB" ]; then
    "$BB" pkill -f "/dev/ttyMT0" 2>/dev/null
    "$BB" pkill -f "$DIR/serial.in" 2>/dev/null
  fi
  rm -f "$DIR/serial.in" "$DIR/serial.out"
}
stop_bridge() {
  kill_pumps
  mkdir -p /data/adb
  : > "$DISABLED"
  log_msg "pont série arrêté, port libéré"
}

start_bridge() {
  rm -f "$DISABLED"
  [ -d /data/data/$PKG ] || { log_msg "Toque absent"; return 1; }
  [ -x "$BB" ] || { log_msg "busybox absent"; return 1; }
  [ -e /dev/ttyMT0 ] || { log_msg "/dev/ttyMT0 absent"; return 1; }

  kill_pumps
  # L'appli d'origine ne doit pas tenir le port.
  am force-stop de.silpion.mc2 >/dev/null 2>&1
  sleep 1

  U=$(stat -c %u /data/data/$PKG 2>/dev/null)
  [ -n "$U" ] || { log_msg "UID Toque introuvable"; return 1; }

  mkdir -p "$DIR"
  "$BB" mkfifo "$DIR/serial.in" "$DIR/serial.out" || { log_msg "mkfifo impossible"; return 1; }
  chown "$U:$U" "$DIR/serial.in" "$DIR/serial.out" 2>/dev/null
  chmod 600 "$DIR/serial.in" "$DIR/serial.out" 2>/dev/null

  # Un FIFO créé par root n'hérite pas des catégories SELinux de l'application : sans ce
  # contexte, l'appli reçoit EACCES à l'ouverture. On copie celui d'un fichier de Toque.
  CTX=$(/system/bin/ls -lZ "$DIR/journal.txt" 2>/dev/null | "$BB" awk '{print $(NF-1)}')
  [ -n "$CTX" ] || CTX=$(/system/bin/ls -ldZ "$DIR" 2>/dev/null | "$BB" awk '{print $(NF-1)}')
  [ -n "$CTX" ] && chcon "$CTX" "$DIR/serial.in" "$DIR/serial.out" 2>/dev/null

  "$BB" stty -F /dev/ttyMT0 4800 raw -echo cs8 -cstopb -parenb -crtscts clocal cread ||
    { log_msg "stty impossible"; return 1; }

  # Serial -> application. Le cat bloque sur le FIFO tant que l'application ne lit pas.
  (
    trap '' HUP
    while true; do
      "$BB" cat /dev/ttyMT0 > "$DIR/serial.out"
      sleep 0.2
    done
  ) </dev/null >/dev/null 2>&1 &
  echo $! > "$RX_PID"

  # Application -> serial. Le cat bloque sur le FIFO tant que l'application n'écrit pas.
  (
    trap '' HUP
    while true; do
      "$BB" cat "$DIR/serial.in" > /dev/ttyMT0
      sleep 0.2
    done
  ) </dev/null >/dev/null 2>&1 &
  echo $! > "$TX_PID"

  log_msg "pont série prêt (uid $U, FIFO $DIR)"
  return 0
}

# Superviseur root persistant : contrairement à un démarrage depuis un shell `su`,
# il survit et peut relancer le pont quand Toque revient de l'appli d'origine.
supervise() {
  echo $$ > "$SUPERVISOR_PID"
  if [ ! -f "$DISABLED" ]; then
    start_bridge
  else
    log_msg "superviseur démarré, pont désactivé"
  fi
  while true; do
    if [ -f "$REQUEST" ]; then
      cmd=$(cat "$REQUEST" 2>/dev/null)
      rm -f "$REQUEST"
      case "$cmd" in
        stop) stop_bridge ;;
        start) start_bridge ;;
      esac
    fi
    sleep 0.5
  done
}

case "${1:-}" in
  stop)
    stop_bridge
    ;;
  start)
    start_bridge || exit 1
    ;;
  status)
    if [ -f "$DISABLED" ]; then
      echo "disabled"
    elif [ -p "$DIR/serial.in" ] && [ -p "$DIR/serial.out" ]; then
      echo "running"
    else
      echo "stopped"
    fi
    ;;
  "")
    supervise
    ;;
  *)
    echo "Usage: $0 [start|stop|status]" >&2
    exit 2
    ;;
esac
