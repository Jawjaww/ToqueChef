#!/system/bin/sh
# Magisk module service: foreground supervisor for ADB over Wi-Fi.
#
# It is intentionally NOT a child process: on this tablet a background watchdog
# started from service.d disappears after the script exits. This module keeps the
# supervisor alive and exposes a local control port so the Mac can restart adbd
# when the port is open but the ADB protocol is stuck.
#
# Règles de robustesse :
#   - un seul superviseur à la fois (verrou par pid) ;
#   - l'écoute est vérifiée en état LISTEN, pas sur la simple présence du port :
#     un socket mort en TIME_WAIT faisait croire à tort qu'adbd tournait ;
#   - le Wi-Fi est réveillé et réactivé s'il perd son adresse ;
#   - toute perte de port, d'écoute ou de contrôle relance la brique concernée.
trap '' HUP

BB=/data/adb/magisk/busybox
MODDIR=${0%/*}
LOG=/data/local/tmp/toquechef-adb.log
TOKEN_FILE=/data/local/tmp/toquechef-adb.token
REQ_FILE=/data/local/tmp/toquechef-adb-control.req
PID_FILE=/data/local/tmp/toquechef-adb.pid
CONTROL_PORT=5556
PORT_HEX=15B3

log_msg() {
  log -t ToqueAdb "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

wifi_ip() {
  ip -4 addr show wlan0 2>/dev/null |
    grep 'inet ' | head -n 1 |
    cut -d/ -f1 | tr -s ' ' | cut -d' ' -f3
}

# Vrai seulement si un socket est réellement en écoute (état 0A), sur IPv4 ou IPv6.
# La simple présence du port ne suffit pas : les sessions mortes restent listées en
# 08 (CLOSE_WAIT) / 06 (TIME_WAIT) et faisaient croire à tort qu'adbd tournait.
adbd_listening() {
  for f in /proc/net/tcp /proc/net/tcp6; do
    [ -r "$f" ] || continue
    grep -Eq ':15B3[[:space:]]+[0-9A-Fa-f:]+[[:space:]]+0A[[:space:]]' "$f" && return 0
  done
  return 1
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

# Un seul superviseur : un deuxième démarrage au boot (vu sur ce robot) sortirait
# sinon en double et les deux se disputeraient adbd. Le pid seul ne suffit pas :
# après un redémarrage il peut désigner un tout autre processus, on vérifie donc
# aussi que la ligne de commande est bien la nôtre.
if [ -f "$PID_FILE" ]; then
  OLD=$(cat "$PID_FILE" 2>/dev/null)
  if [ -n "$OLD" ] && [ "$OLD" != "$$" ] && kill -0 "$OLD" 2>/dev/null &&
    grep -qa 'toquechef-adb-persist/service.sh' "/proc/$OLD/cmdline" 2>/dev/null; then
    log_msg "superviseur déjà actif (pid $OLD), sortie"
    exit 0
  fi
fi
echo $$ > "$PID_FILE"

# Wait for Android to be usable, then for the real Wi-Fi address.
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 120 ]; do
  sleep 2
  i=$((i + 1))
done

log_msg "superviseur ADB démarré (pid $$)"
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
  # Ne pas redémarrer adbd s'il écoute déjà : le forcer ajoutait ~16 s au démarrage
  # alors qu'init l'a lancé tôt avec persist.adb.tcp.port=5555.
  if adbd_listening; then
    log_msg "adbd écoute déjà sur 5555 (IP $ip)"
  else
    restart_adbd "IP $ip"
  fi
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
ticks=0
wifi_retries=0
while true; do
  sleep 10
  ticks=$((ticks + 1))

  # La politique de veille Wi-Fi peut être remise à zéro par le système : on la
  # réaffirme régulièrement, c'est gratuit.
  settings put global wifi_sleep_policy 2 2>/dev/null

  if [ "$(getprop service.adb.tcp.port)" != "5555" ]; then
    restart_adbd "port 5555 restauré"
    continue
  fi

  if ! adbd_listening; then
    restart_adbd "aucun écouteur en LISTEN sur 5555"
    continue
  fi

  # Wi-Fi sans adresse : on le réveille, au plus une fois par minute.
  if [ -z "$(wifi_ip)" ]; then
    if [ $((ticks % 6)) -eq 0 ]; then
      wifi_retries=$((wifi_retries + 1))
      log_msg "Wi-Fi sans adresse : réactivation ($wifi_retries)"
      svc wifi enable 2>/dev/null
    fi
  fi

  if [ -n "$CONTROL_PID" ] && ! kill -0 "$CONTROL_PID" 2>/dev/null; then
    control_loop &
    CONTROL_PID=$!
    log_msg "listener de contrôle relancé"
  fi
done
