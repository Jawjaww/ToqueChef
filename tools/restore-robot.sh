#!/usr/bin/env bash
# Gives control back to the stock Monsieur Cuisine app (de.silpion.mc2) and stops the installed
# application. Run it before unrooting: the stock app needs root to take the motor back.
# Usage: tools/restore-robot.sh --package com.example.app [--ip 192.168.1.x] [--uninstall]
# APP_PACKAGE is read from the environment when --package is not given.
# adb: $ADB if set, else the Android SDK's, else the one on the PATH.
set -u
PROG="tools/restore-robot.sh"
PKG="${APP_PACKAGE:-}"
IP=""
UNINSTALL=0

usage() {
  echo "Usage: $PROG --package com.example.app [--ip 192.168.1.x] [--uninstall]"
  echo "  APP_PACKAGE is used when --package is not given."
  echo "  --uninstall: also remove the application (its data is erased)."
}
die() { echo "ERROR: $*" >&2; exit 1; }

while [ $# -gt 0 ]; do
  case "$1" in
    --package) [ $# -ge 2 ] && [ -n "$2" ] || die "--package needs a name"; PKG=$2; shift 2 ;;
    --ip) [ $# -ge 2 ] && [ -n "$2" ] || die "--ip needs an address"; IP=$2; shift 2 ;;
    --uninstall) UNINSTALL=1; shift ;;
    -h | --help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done

[ -n "$PKG" ] || die "No package name: set APP_PACKAGE=com.example.app or pass --package <name>."
printf '%s\n' "$PKG" | grep -Eq '^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)+$' ||
  die "APP_PACKAGE must look like com.example.app (got: $PKG)."

ADB=${ADB:-}
if [ -z "$ADB" ]; then
  for c in "${ANDROID_HOME:-}/platform-tools/adb" "${ANDROID_SDK_ROOT:-}/platform-tools/adb" \
    "$HOME/Library/Android/sdk/platform-tools/adb"; do
    [ -x "$c" ] && { ADB=$c; break; }
  done
fi
ADB=${ADB:-adb}
command -v "$ADB" > /dev/null 2>&1 || die "adb not found: set ADB=/path/to/adb."

adb_() { if [ -n "$IP" ]; then "$ADB" -s "$IP:5555" "$@"; else "$ADB" "$@"; fi; }

[ -n "$IP" ] && "$ADB" connect "$IP:5555" > /dev/null 2>&1
"$ADB" devices

stock=$(adb_ shell "pm list packages de.silpion.mc2" 2> /dev/null | tr -d '\r')
[ -n "$stock" ] || die "adb did not return Android packages: the robot must be in Android (not TWRP)."
case "$stock" in
  *"package:de.silpion.mc2"*) ;;
  *) die "The stock app de.silpion.mc2 is not installed: this is not an SKMC 1200. Nothing was changed." ;;
esac

root=$(adb_ shell "su -c 'id -u'" 2> /dev/null | tr -d '\r[:space:]')
[ "$root" = 0 ] || die "No root access: the stock app cannot take the motor back without root."

echo "Will: stop and disable $PKG; enable the stock app de.silpion.mc2; reboot the robot."
[ "$UNINSTALL" = 1 ] && echo "Then uninstall $PKG (its data is erased)."

tmp=$(mktemp "${TMPDIR:-/tmp}/mc-connect-restore.XXXXXX") || die "Could not create a temporary file."
trap 'rm -f "$tmp"' EXIT
cat > "$tmp" <<'ROBOT'
#!/system/bin/sh
APP=$1
P=de.silpion.mc2
BB=""
for b in /data/adb/magisk/busybox /sbin/.magisk/busybox/busybox /system/xbin/busybox /system/bin/busybox; do
  if [ -x "$b" ]; then BB="$b"; break; fi
done

# Libérer /dev/ttyMT0 : le pont root de ToqueChef le tient et l'appli d'origine en a besoin.
if [ -f /data/adb/service.d/97-toquechef-serial.sh ]; then
  sh /data/adb/service.d/97-toquechef-serial.sh stop
fi
for f in /data/local/tmp/toquechef-serial-rx.pid /data/local/tmp/toquechef-serial-tx.pid; do
  [ -f "$f" ] && kill "$(cat "$f")" 2>/dev/null
  rm -f "$f"
done
[ -n "$BB" ] && "$BB" pkill -f "/data/data/app.toquechef/files/serial.in" 2>/dev/null
rm -f /data/data/app.toquechef/files/serial.in /data/data/app.toquechef/files/serial.out
rm -f /data/local/tmp/toquechef-serial-supervisor.pid /data/data/app.toquechef/files/serial.request
rm -f /data/adb/service.d/97-toquechef-serial.sh /data/adb/toquechef-serial.disabled
# Neutralisation de l'appli d'origine et watchdog ToqueChef : on rend la main au robot.
rm -f /data/adb/service.d/98-toquechef-foreground.sh /data/adb/service.d/99-toquechef-watch.sh
pm enable de.silpion.mc2 > /dev/null 2>&1 || true
pm enable de.silpion.mcupdater > /dev/null 2>&1 || true
pm enable com.example.endurancetest > /dev/null 2>&1 || true

pm enable "$P" > /dev/null 2>&1 || { echo "ERROR: could not enable $P"; exit 1; }
for c in $(dumpsys package "$P" | $BB grep -oE '[A-Za-z0-9_./$]*HardwareMachineService' | $BB sort -u); do
  case "$c" in
    */*) pm enable "$c" ;;
    *) pm enable "$P/$c" ;;
  esac
done
if pm list packages "$APP" 2>/dev/null | $BB grep -q "package:$APP"; then
  am force-stop "$APP" 2>/dev/null
  pm disable "$APP" > /dev/null 2>&1 || { echo "ERROR: could not disable $APP"; exit 1; }
else
  echo "$APP is not installed: nothing to disable."
fi
echo "Stock app restored. Restart the robot."
ROBOT

adb_ push "$tmp" /data/local/tmp/mc-connect-restore.sh > /dev/null || die "Could not push the restore script."
restore_rc=0
adb_ shell "su -c 'sh /data/local/tmp/mc-connect-restore.sh $PKG'" || restore_rc=1
adb_ shell "rm -f /data/local/tmp/mc-connect-restore.sh" > /dev/null 2>&1
[ "$restore_rc" = 0 ] || die "The restore script failed (read the output above). Do not unroot or reboot blindly: run this script again once the cause is fixed."

if [ "$UNINSTALL" = 1 ]; then
  installed=$(adb_ shell "pm list packages $PKG" 2> /dev/null | tr -d '\r')
  case "$installed" in
    *"package:$PKG"*) adb_ uninstall "$PKG" || die "Could not uninstall $PKG (the stock app was restored)." ;;
    *) echo "$PKG is not installed: nothing to uninstall." ;;
  esac
fi

adb_ reboot || die "The restore succeeded but the robot could not be rebooted: reboot it by hand."
echo "Robot restarted on the stock app."
