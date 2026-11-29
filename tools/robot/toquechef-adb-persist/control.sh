#!/system/bin/sh
# Handles one line from the local control port:
#   <token> restart-adbd
#   <token> status
# The port is LAN-only and protected by the token generated at install time.

TOKEN_FILE=/data/local/tmp/toquechef-adb.token
LOG=/data/local/tmp/toquechef-adb.log

log_msg() {
  log -t ToqueAdb "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

TOKEN=$(cat "$TOKEN_FILE" 2>/dev/null)
read -r token command

if [ -z "$TOKEN" ] || [ "$token" != "$TOKEN" ]; then
  log_msg "contrôle refusé : token invalide"
  exit 1
fi

case "$command" in
  restart-adbd)
    setprop persist.adb.tcp.port 5555
    setprop service.adb.tcp.port 5555
    setprop ctl.restart adbd
    log_msg "adbd redémarré (contrôle local)"
    ;;
  status)
    log_msg "status demandé : adbd=$(getprop init.svc.adbd) port=$(getprop service.adb.tcp.port)"
    ;;
  *)
    log_msg "commande de contrôle inconnue"
    exit 1
    ;;
esac
