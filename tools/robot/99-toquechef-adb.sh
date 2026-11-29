#!/system/bin/sh
# ADB Wi-Fi au démarrage — outil de développement, hors ToqueChef.
# Installé dans /data/adb/service.d/99-toquechef-adb.sh par tools/install-robot.sh.
#
# - force le port ADB TCP à 5555 ;
# - garde adbd en vie : un watchdog vérifie toutes les 30 s que le port écoute ;
# - ne touche ni à ToqueChef, ni à l'IP, ni à l'écran.
#
# La policy Magisk de ToqueChef est posée par tools/robot/setup-root.sh à l'installation,
# avec notification=0 : ce script ne doit PAS relancer ToqueChef ni écrire la policy via
# `su`, sinon Magisk affiche une notification et redémarre l'application au boot.
setprop persist.adb.tcp.port 5555

log_msg() {
  log -t ToqueAdb "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> /data/local/tmp/toquechef-adb.log 2>/dev/null
}

# Sur Android 6, dhcp.wlan0.ipaddress reste vide : lire l'adresse réelle de wlan0.
wifi_ip() {
  ip -4 addr show wlan0 2>/dev/null |
    grep 'inet ' | head -n 1 |
    cut -d/ -f1 | tr -s ' ' | cut -d' ' -f3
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
# relancé avant l'IP peut écouter sans répondre au protocole ADB. On attend la vraie
# adresse de wlan0 (et non dhcp.wlan0.ipaddress, toujours vide ici), pas 120 s.
(
  trap '' HUP
  ip=""
  i=0
  while [ -z "$ip" ] && [ "$i" -lt 30 ]; do
    ip=$(wifi_ip)
    [ -n "$ip" ] || sleep 2
    i=$((i + 1))
  done
  if [ -z "$ip" ]; then
    ip=$(getprop dhcp.wlan0.ipaddress)
  fi
  if [ -n "$ip" ]; then
    sleep 2
    setprop service.adb.tcp.port 5555
    setprop ctl.restart adbd
    log_msg "adbd relancé après IP Wi-Fi ($ip)"
  else
    log_msg "adbd non relancé : aucune IP Wi-Fi après 60 s"
  fi
) </dev/null >/dev/null 2>&1 &

# Watchdog : port 5555 ou adbd perdu -> on relance. Une boucle toutes les 30 s,
# sans redémarrer adbd si le port écoute déjà.
(
  trap '' HUP
  echo $$ > /data/local/tmp/toquechef-adb-watchdog.pid 2>/dev/null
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
