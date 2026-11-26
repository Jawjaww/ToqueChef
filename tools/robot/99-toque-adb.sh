#!/system/bin/sh
# ADB Wi-Fi au démarrage — outil de développement, hors Toque.
# Installé dans /data/adb/service.d/99-toque-adb.sh par tools/install-robot.sh.
#
# - force le port ADB TCP à 5555 ;
# - garde adbd en vie : un watchdog vérifie toutes les 30 s que le port écoute ;
# - ne touche ni à Toque, ni à l'IP, ni à l'écran.
#
# La policy Magisk de Toque est posée par tools/robot/setup-root.sh à l'installation,
# avec notification=0 : ce script ne doit PAS relancer Toque ni écrire la policy via
# `su`, sinon Magisk affiche une notification et redémarre l'application au boot.
setprop persist.adb.tcp.port 5555

log_msg() {
  log -t ToqueAdb "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> /data/local/tmp/toque-adb.log 2>/dev/null
}

# Attendre la fin du boot.
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 120 ]; do
  sleep 2
  i=$((i + 1))
done

# Pas d'attente de l'IP : adbd écoute sur 0.0.0.0:5555 et devient joignable
# dès que la Wi-Fi a une adresse. Attendre ici retarderait inutilement le port.
# Le robot est presque toujours sur secteur : la Wi-Fi ne doit pas s'endormir.
settings put global wifi_sleep_policy 2 2>/dev/null

setprop service.adb.tcp.port 5555
setprop ctl.restart adbd
log_msg "adbd TCP 5555 demandé (ip=$(getprop dhcp.wlan0.ipaddress))"

# Deuxième départ une fois la Wi-Fi réellement levée : sur cette tablette, un adbd
# relancé avant l'IP peut écouter sans répondre au protocole ADB. Ce délai évite
# de devoir rebrancher l'USB après chaque démarrage.
(
  trap '' HUP
  i=0
  while [ -z "$(getprop dhcp.wlan0.ipaddress)" ] && [ "$i" -lt 60 ]; do
    sleep 2
    i=$((i + 1))
  done
  sleep 3
  setprop service.adb.tcp.port 5555
  setprop ctl.restart adbd
  log_msg "adbd relancé après IP Wi-Fi ($(getprop dhcp.wlan0.ipaddress))"
) </dev/null >/dev/null 2>&1 &

# Watchdog : port 5555 ou adbd perdu -> on relance. Une boucle toutes les 30 s,
# sans redémarrer adbd si le port écoute déjà.
(
  trap '' HUP
  echo $$ > /data/local/tmp/toque-adb-watchdog.pid 2>/dev/null
  while true; do
    sleep 30
    if [ "$(getprop service.adb.tcp.port)" != "5555" ]; then
      setprop persist.adb.tcp.port 5555
      setprop service.adb.tcp.port 5555
      setprop ctl.restart adbd
      log_msg "port ADB restauré à 5555"
      continue
    fi
    if ! grep -qi ':15B3' /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
      setprop ctl.restart adbd
      log_msg "adbd relancé : aucun écouteur sur 5555"
    fi
  done
) </dev/null >/dev/null 2>&1 &
