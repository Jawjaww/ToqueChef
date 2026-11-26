#!/system/bin/sh
# Gives control back to the stock Monsieur Cuisine app (run as root on the robot).
P=de.silpion.mc2
BB=""
for b in /data/adb/magisk/busybox /sbin/.magisk/busybox/busybox /system/xbin/busybox /system/bin/busybox; do
  if [ -x "$b" ]; then BB="$b"; break; fi
done
# Arrêter le pont série Toque et rendre le port à l'appli d'origine.
if [ -f /data/adb/service.d/97-toque-serial.sh ]; then
  sh /data/adb/service.d/97-toque-serial.sh stop
fi
for f in /data/local/tmp/toque-serial-rx.pid /data/local/tmp/toque-serial-tx.pid; do
  [ -f "$f" ] && kill "$(cat "$f")" 2>/dev/null
  rm -f "$f"
done
[ -n "$BB" ] && "$BB" pkill -f /data/data/app.toque/files/serial.in 2>/dev/null
rm -f /data/data/app.toque/files/serial.in /data/data/app.toque/files/serial.out
# Restauration permanente : le pont ne doit pas revenir au prochain boot.
if [ -f /data/local/tmp/toque-serial-supervisor.pid ]; then
  kill "$(cat /data/local/tmp/toque-serial-supervisor.pid)" 2>/dev/null
fi
rm -f /data/local/tmp/toque-serial-supervisor.pid /data/data/app.toque/files/serial.request
rm -f /data/adb/service.d/97-toque-serial.sh /data/adb/toque-serial.disabled

am force-stop app.toque
pm enable "$P" >/dev/null 2>&1
for c in $(dumpsys package "$P" | $BB grep -oE '[A-Za-z0-9_./$]*HardwareMachineService' | $BB sort -u); do
  case "$c" in
    */*) pm enable "$c" ;;
    *) pm enable "$P/$c" ;;
  esac
done
pm disable app.toque >/dev/null 2>&1
echo "Stock app restored. Restart the robot."
