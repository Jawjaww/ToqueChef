#!/system/bin/sh
# Démarrage d'adbd en TCP 5555 dès post-fs-data.
# Installé dans /data/adb/post-fs-data.d/98-toquechef-adb-early.sh par tools/install-robot.sh.
#
# Sur ce robot, adbd n'est pas lancé par `on boot` mais par les déclencheurs USB de
# /init.mt6580.usb.rc, qui s'exécutent après post-fs-data. Poser la propriété ici évite
# d'attendre boot_completed, et le stop/start rend le script indépendant de l'ordre :
# même si adbd tournait déjà, il repart en mode TCP.
set -u
LOG=/data/local/tmp/toquechef-adb-early.log

log_msg() {
  log -t ToqueAdbEarly "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

setprop persist.adb.tcp.port 5555
setprop service.adb.tcp.port 5555
setprop ctl.stop adbd
sleep 1
setprop ctl.start adbd
log_msg "adbd (re)démarré en TCP 5555 depuis post-fs-data"
