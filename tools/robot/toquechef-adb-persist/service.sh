#!/system/bin/sh
# Magisk module service: foreground supervisor for ADB over Wi-Fi.
#
# It is intentionally NOT a child process: on this tablet a background watchdog
# started from service.d disappears after the script exits. This module keeps the
# supervisor alive and exposes a local control port so the Mac can restart adbd
# when the port is open but the ADB protocol is stuck.
trap '' HUP

BB=/data/adb/magisk/busybox
MODDIR=${0%/*}
LOG=/data/local/tmp/toquechef-adb.log
TOKEN_FILE=/data/local/tmp/toquechef-adb.token
REQ_FILE=/data/local/tmp/toquechef-adb-control.req
CONTROL_PORT=5556

log_msg() {
  log -t ToqueAdb "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

wifi_ip() {
  ip -4 addr show wlan0 2>/dev/null |
    grep 'inet ' | head -n 1 |
    cut -d/ -f1 | tr -s ' ' | cut -d' ' -f3
}

adbd_listening() {
  grep -qi ':15B3' /proc/net/tcp /proc/net/tcp6 2>/dev/null
}

restart_adbd() {
  setprop persist.adb.tcp.port 5555
  setprop service.adb.tcp.port 5555
  setprop ctl.restart adbd
  log_msg "adbd redémarré ($1)"
}

control_loop() {
  while true; do
    : > "$REQ_FILE"
    if [ -x "$BB" ]; then
      "$BB" nc -l -p "$CONTROL_PORT" > "$REQ_FILE" 2>/dev/null
    else
      nc -l -p "$CONTROL_PORT" > "$REQ_FILE" 2>/dev/null
    fi
    if [ -s "$REQ_FILE" ]; then
      "$MODDIR/control.sh" < "$REQ_FILE" >/dev/null 2>&1
    fi
    sleep 1
  done
}

# Wait for Android to be usable, then for the real Wi-Fi address.
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 120 ]; do
  sleep 2
  i=$((i + 1))
done

log_msg "superviseur ADB démarré"
settings put global wifi_sleep_policy 2 2>/dev/null
setprop persist.adb.tcp.port 5555
setprop service.adb.tcp.port 5555

ip=""
i=0
while [ -z "$ip" ] && [ "$i" -lt 150 ]; do
  ip=$(wifi_ip)
  [ -n "$ip" ] || sleep 2
  i=$((i + 1))
done

if [ -n "$ip" ]; then
  restart_adbd "IP $ip"
else
  log_msg "aucune IP Wi-Fi après 300 s"
fi

# The control listener is useful only if a token exists. It must survive even
# when adbd is stuck, so it is a child of this foreground supervisor.
CONTROL_PID=""
if [ -s "$TOKEN_FILE" ]; then
  control_loop &
  CONTROL_PID=$!
  log_msg "contrôle local actif sur $CONTROL_PORT"
else
  log_msg "contrôle local désactivé : token absent"
fi

# Persistent supervisor. It never exits, so Magisk keeps this process.
while true; do
  sleep 10

  if [ "$(getprop service.adb.tcp.port)" != "5555" ]; then
    restart_adbd "port 5555 restauré"
    continue
  fi

  if ! adbd_listening; then
    restart_adbd "aucun écouteur sur 5555"
    continue
  fi

  if [ -n "$CONTROL_PID" ] && ! kill -0 "$CONTROL_PID" 2>/dev/null; then
    control_loop &
    CONTROL_PID=$!
    log_msg "listener de contrôle relancé"
  fi
done
