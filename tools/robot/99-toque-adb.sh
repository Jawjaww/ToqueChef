#!/system/bin/sh
# ADB Wi-Fi au démarrage — outil de développement, hors Toque.
# Installé manuellement dans /data/adb/service.d/ ; Toque ne le gère pas.
setprop persist.adb.tcp.port 5555

i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 120 ]; do
  sleep 2
  i=$((i + 1))
done

sleep 3
setprop service.adb.tcp.port 5555
setprop ctl.restart adbd
