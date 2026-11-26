#!/system/bin/sh
# Pont série root pour Toque — outil de développement, hors de l'application.
# Installé dans /data/adb/service.d/97-toque-serial.sh par tools/install-robot.sh.
#
# Il ouvre /dev/ttyMT0 une seule fois en root et le relie à deux FIFO dans les données
# de Toque. L'application ouvre ses propres FIFO : elle n'a plus besoin de `su` pour
# le moteur, donc plus de prompt Magisk ni de délai au démarrage.
set -u
PKG=app.toque
DIR=/data/data/$PKG/files
BB=/data/adb/magisk/busybox
LOG=/data/local/tmp/toque-serial.log
RX_PID=/data/local/tmp/toque-serial-rx.pid
TX_PID=/data/local/tmp/toque-serial-tx.pid

log_msg() {
  log -t ToqueSerial "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

[ -d /data/data/$PKG ] || exit 0
[ -x "$BB" ] || { log_msg "busybox absent"; exit 1; }
[ -e /dev/ttyMT0 ] || { log_msg "/dev/ttyMT0 absent"; exit 1; }

# Anciens pompes éventuelles.
for f in "$RX_PID" "$TX_PID"; do
  [ -f "$f" ] && kill "$(cat "$f")" 2>/dev/null
  rm -f "$f"
done

# L'appli d'origine ne doit pas tenir le port.
am force-stop de.silpion.mc2 >/dev/null 2>&1

# Tuer un éventuel ancien pont root (RootSerialTransport) encore accroché au port.
# Sans cela le nouveau pont et l'ancien `cat` se disputent /dev/ttyMT0.
for p in /proc/[0-9]*; do
  [ -d "$p" ] || continue
  for f in "$p"/fd/*; do
    [ "$("$BB" readlink "$f" 2>/dev/null)" = "/dev/ttyMT0" ] || continue
    cmd=$("$BB" tr '\000' ' ' < "$p/cmdline" 2>/dev/null)
    case "$cmd" in
      *"busybox cat /dev/ttyMT0"*|*"cat /dev/ttyMT0"*|*"D=/dev/ttyMT0"*|*"97-toque-serial"*)
        kill "${p#/proc/}" 2>/dev/null
        ;;
    esac
    break
  done
done
sleep 1

U=$(stat -c %u /data/data/$PKG 2>/dev/null)
[ -n "$U" ] || { log_msg "UID Toque introuvable"; exit 1; }

mkdir -p "$DIR"
rm -f "$DIR/serial.in" "$DIR/serial.out"
"$BB" mkfifo "$DIR/serial.in" "$DIR/serial.out" || { log_msg "mkfifo impossible"; exit 1; }
chown "$U:$U" "$DIR/serial.in" "$DIR/serial.out" 2>/dev/null
chmod 600 "$DIR/serial.in" "$DIR/serial.out" 2>/dev/null

# Un FIFO créé par root n'hérite pas des catégories SELinux de l'application : sans ce
# contexte, l'appli reçoit EACCES à l'ouverture. On copie celui d'un fichier de Toque.
CTX=$(/system/bin/ls -lZ "$DIR/journal.txt" 2>/dev/null | "$BB" awk '{print $(NF-1)}')
[ -n "$CTX" ] || CTX=$(/system/bin/ls -ldZ "$DIR" 2>/dev/null | "$BB" awk '{print $(NF-1)}')
[ -n "$CTX" ] && chcon "$CTX" "$DIR/serial.in" "$DIR/serial.out" 2>/dev/null

"$BB" stty -F /dev/ttyMT0 4800 raw -echo cs8 -cstopb -parenb -crtscts clocal cread ||
  { log_msg "stty impossible"; exit 1; }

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
