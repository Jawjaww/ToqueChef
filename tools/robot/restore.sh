#!/system/bin/sh
# Gives control back to the stock Monsieur Cuisine app (run as root on the robot).
P=de.silpion.mc2
BB=""
for b in /data/adb/magisk/busybox /sbin/.magisk/busybox/busybox /system/xbin/busybox /system/bin/busybox; do
  if [ -x "$b" ]; then BB="$b"; break; fi
done
# Legacy: the app was called Toque (app.toque) before ToqueChef. Its bridge holds /dev/ttyMT0 and
# its Magisk module supervises ADB; stop and remove them too, or the port stays taken.
if [ -f /data/adb/service.d/97-toque-serial.sh ]; then
  sh /data/adb/service.d/97-toque-serial.sh stop
fi
[ -n "$BB" ] && "$BB" pkill -f /data/data/app.toque/files/serial.in 2>/dev/null
rm -f /data/adb/service.d/97-toque-serial.sh
[ -n "$BB" ] && "$BB" pkill -f /data/adb/modules/toque-adb-persist 2>/dev/null
rm -rf /data/adb/modules/toque-adb-persist
# Arrêter le pont série ToqueChef et rendre le port à l'appli d'origine.
if [ -f /data/adb/service.d/97-toquechef-serial.sh ]; then
  sh /data/adb/service.d/97-toquechef-serial.sh stop
fi
for f in /data/local/tmp/toquechef-serial-rx.pid /data/local/tmp/toquechef-serial-tx.pid; do
  [ -f "$f" ] && kill "$(cat "$f")" 2>/dev/null
  rm -f "$f"
done
[ -n "$BB" ] && "$BB" pkill -f /data/data/app.toquechef/files/serial.in 2>/dev/null
rm -f /data/data/app.toquechef/files/serial.in /data/data/app.toquechef/files/serial.out
# Restauration permanente : le pont ne doit pas revenir au prochain boot.
rm -f /data/local/tmp/toquechef-serial-supervisor.pid /data/data/app.toquechef/files/serial.request
rm -f /data/adb/service.d/97-toquechef-serial.sh /data/adb/toquechef-serial.disabled

am force-stop app.toquechef
pm enable "$P" >/dev/null 2>&1
for c in $(dumpsys package "$P" | $BB grep -oE '[A-Za-z0-9_./$]*HardwareMachineService' | $BB sort -u); do
  case "$c" in
    */*) pm enable "$c" ;;
    *) pm enable "$P/$c" ;;
  esac
done
pm disable app.toquechef >/dev/null 2>&1
echo "Stock app restored. Restart the robot."
