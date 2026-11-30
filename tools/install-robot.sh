#!/usr/bin/env bash
# Installs your Android application on the Monsieur Cuisine Connect (rooted, ADB enabled).
# Usage: tools/install-robot.sh --apk path.apk --package com.example.app [--serial <adb-serial>] [--ip 192.168.1.x] [--no-start]
# APP_APK and APP_PACKAGE are read from the environment when the options are not given.
# adb: $ADB if set, else the Android SDK's, else the one on the PATH.
set -u
PROG="tools/install-robot.sh"
DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
APK="${APP_APK:-}"
PKG="${APP_PACKAGE:-}"
IP=""
SERIAL=""
START=1

usage() {
  echo "Usage: $PROG --apk path.apk --package com.example.app [--serial <adb-serial>] [--ip 192.168.1.x] [--no-start]"
  echo "  APP_APK / APP_PACKAGE are used when --apk / --package are not given."
  echo "  --serial: target the USB robot (adb -s); use this when several devices are connected."
  echo "  --no-start: do not launch the application after installing it."
}
die() { echo "ERROR: $*" >&2; exit 1; }

while [ $# -gt 0 ]; do
  case "$1" in
    --apk) [ $# -ge 2 ] && [ -n "$2" ] || die "--apk needs a file"; APK=$2; shift 2 ;;
    --package) [ $# -ge 2 ] && [ -n "$2" ] || die "--package needs a name"; PKG=$2; shift 2 ;;
    --serial) [ $# -ge 2 ] && [ -n "$2" ] || die "--serial needs a value"; SERIAL=$2; shift 2 ;;
    --ip) [ $# -ge 2 ] && [ -n "$2" ] || die "--ip needs an address"; IP=$2; shift 2 ;;
    --no-start) START=0; shift ;;
    -h | --help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done

[ -n "$APK" ] || die "No APK: set APP_APK=/path/to/app.apk or pass --apk <file>."
[ -f "$APK" ] || die "APK not found: $APK"
[ -n "$PKG" ] || die "No package name: set APP_PACKAGE=com.example.app or pass --package <name>."
printf '%s\n' "$PKG" | grep -Eq '^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)+$' ||
  die "APP_PACKAGE must look like com.example.app (got: $PKG)."

[ -n "$SERIAL" ] && export ANDROID_SERIAL="$SERIAL"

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

root=$(adb_ shell "su -c 'id -u'" 2> /dev/null | tr -d '\r[:space:]')
[ "$root" = 0 ] || die "No root access: install Magisk first (see docs/INSTALLATION-MACOS.md)."

echo "APK: $APK"
echo "Package expected: $PKG"
echo "Installing $PKG..."
adb_ install -r "$APK" || die "Installation failed. If the APK is signed differently from the installed one, uninstall it first (this erases its data)."

pkgs=$(adb_ shell "pm list packages" 2> /dev/null | tr -d '\r')
printf '%s\n' "$pkgs" | grep -qx "package:$PKG" ||
  die "$PKG is not listed by 'adb shell pm list packages'. The APK may declare another package; check APP_PACKAGE."

# Robot-side preparation: allow the application in Magisk's database (the on-screen prompt closes
# after 10 seconds and then refuses for good) and make sure Magisk's busybox is in /data/adb/magisk
# (the application uses it for the serial port). Pushed as a temporary file, run as root, removed.
tmp=$(mktemp "${TMPDIR:-/tmp}/mc-connect-prepare.XXXXXX") || die "Could not create a temporary file."
trap 'rm -f "$tmp"' EXIT
cat > "$tmp" <<'ROBOT'
#!/system/bin/sh
PKG=$1
U=$(stat -c %u "/data/data/$PKG" 2>/dev/null)
[ -n "$U" ] || { echo "ERROR: $PKG is not installed"; exit 1; }
if magisk --sqlite "REPLACE INTO policies (uid,policy,until,logging,notification) VALUES($U,2,0,0,0)"; then
  echo "Magisk: $PKG allowed"
else
  echo "WARNING: could not allow $PKG in Magisk's database"
fi
if [ ! -x /data/adb/magisk/busybox ]; then
  for b in /data/app/com.topjohnwu.magisk*/lib/arm*/libbusybox.so; do
    [ -f "$b" ] || continue
    mkdir -p /data/adb/magisk
    cp "$b" /data/adb/magisk/busybox && chmod 755 /data/adb/magisk/busybox
    chcon u:object_r:magisk_file:s0 /data/adb/magisk/busybox 2>/dev/null
    echo "Magisk busybox installed"
    break
  done
fi
[ -x /data/adb/magisk/busybox ] || echo "WARNING: no busybox in /data/adb/magisk (install the Magisk app first)"
ROBOT

echo "Preparing the robot (Magisk permission and busybox)..."
adb_ push "$tmp" /data/local/tmp/mc-connect-prepare.sh > /dev/null || die "Could not push the preparation script."
prep=0
adb_ shell "su -c 'sh /data/local/tmp/mc-connect-prepare.sh $PKG'" || prep=1
adb_ shell "rm -f /data/local/tmp/mc-connect-prepare.sh" > /dev/null 2>&1

# Legacy install: the fork was called Toque (app.toque) before ToqueChef. Its serial bridge keeps
# /dev/ttyMT0 open and its Magisk module supervises ADB, so both must go before the new ones —
# otherwise the ToqueChef bridge cannot open the port and two supervisors fight over 5555.
adb_ shell "su -c 'if [ -f /data/adb/service.d/97-toque-serial.sh ]; then sh /data/adb/service.d/97-toque-serial.sh stop; fi'" > /dev/null 2>&1 || true
adb_ shell "su -c 'for b in /data/adb/magisk/busybox /system/xbin/busybox /system/bin/busybox; do [ -x \$b ] && \$b pkill -f /data/data/app.toque/files/serial.in; done'" > /dev/null 2>&1 || true
adb_ shell "su -c 'rm -f /data/adb/service.d/97-toque-serial.sh /data/local/tmp/toque-serial-rx.pid /data/local/tmp/toque-serial-tx.pid'" > /dev/null 2>&1 || true
adb_ shell "su -c 'for b in /data/adb/magisk/busybox /system/xbin/busybox /system/bin/busybox; do [ -x \$b ] && \$b pkill -f /data/adb/modules/toque-adb-persist; done'" > /dev/null 2>&1 || true
adb_ shell "su -c 'rm -rf /data/adb/modules/toque-adb-persist'" > /dev/null 2>&1 || true
if adb_ shell "pm list packages app.toque" 2>/dev/null | tr -d '\r' | grep -qx 'package:app.toque'; then
  echo "NOTE: the old app.toque is still installed (a separate app now). Remove it when you are"
  echo "      ready — its data is erased: adb shell pm uninstall app.toque"
fi

# Serial bridge: root opens /dev/ttyMT0 once and exposes it as two FIFO in ToqueChef's data.
# The app then needs no `su` for the motor (no Magisk prompt, no 60 s wait).
BRIDGE="$DIR/robot/97-toquechef-serial.sh"
if [ "$prep" = 0 ] && [ -f "$BRIDGE" ]; then
  echo "Installing the root serial bridge..."
  # L'ancienne application peut recréer serial.in en boucle pendant que le pont
  # remplace les FIFO : on la coupe avant de démarrer le pont.
  adb_ shell "am force-stop $PKG" > /dev/null 2>&1 || true
  adb_ push "$BRIDGE" /data/local/tmp/97-toquechef-serial.sh > /dev/null || die "Could not push the serial bridge."
  if adb_ shell "su -c 'mkdir -p /data/adb/service.d && cp /data/local/tmp/97-toquechef-serial.sh /data/adb/service.d/97-toquechef-serial.sh && chmod 755 /data/adb/service.d/97-toquechef-serial.sh && chown 0:0 /data/adb/service.d/97-toquechef-serial.sh; rm -f /data/local/tmp/97-toquechef-serial.sh; /data/adb/magisk/busybox setsid sh /data/adb/service.d/97-toquechef-serial.sh start >/dev/null 2>&1 </dev/null &'" > /dev/null 2>&1; then
    echo "Serial bridge installed and started."
  else
    echo "WARNING: could not install/start the serial bridge; motor falls back to su."
  fi
fi

# ADB Wi-Fi persistence: a Magisk module with a foreground supervisor and a local
# control port. It replaces the old service.d watchdog, whose background process
# disappears after the boot script exits.
PERSIST="$DIR/robot/toquechef-adb-persist"
if [ "$prep" = 0 ] && [ -d "$PERSIST" ]; then
  echo "Installing the ADB Wi-Fi persistence module..."
  TOKEN=$(od -An -N16 -tx1 /dev/urandom 2>/dev/null | tr -d ' \n')
  [ -n "$TOKEN" ] || TOKEN="toquechef-$(date +%s)-$$"
  tmp_token=$(mktemp "${TMPDIR:-/tmp}/toquechef-adb-token.XXXXXX") || die "Could not create a token file."
  printf '%s\n' "$TOKEN" > "$tmp_token"

  adb_ push "$PERSIST" /data/local/tmp/toquechef-adb-persist > /dev/null || die "Could not push the ADB persistence module."
  adb_ push "$tmp_token" /data/local/tmp/toquechef-adb.token > /dev/null || die "Could not push the ADB persistence token."

  if adb_ shell "su -c 'rm -rf /data/adb/modules/toquechef-adb-persist && mkdir -p /data/adb/modules && cp -R /data/local/tmp/toquechef-adb-persist /data/adb/modules/toquechef-adb-persist && chown -R 0:0 /data/adb/modules/toquechef-adb-persist && chmod 755 /data/adb/modules/toquechef-adb-persist/service.sh /data/adb/modules/toquechef-adb-persist/control.sh && chmod 644 /data/adb/modules/toquechef-adb-persist/module.prop && chmod 600 /data/local/tmp/toquechef-adb.token && chown 0:0 /data/local/tmp/toquechef-adb.token && rm -f /data/adb/modules/toquechef-adb-persist/disable && test -x /data/adb/modules/toquechef-adb-persist/service.sh && rm -f /data/adb/service.d/99-toquechef-adb.sh'" > /dev/null 2>&1; then
    echo "ADB Wi-Fi persistence module installed."
    if [ "$(uname -s)" = "Darwin" ]; then
      support="$HOME/Library/Application Support/ToqueChef"
      mkdir -p "$support" || die "Could not create $support."
      printf '%s\n' "$TOKEN" > "$support/adb.token" || die "Could not write the ADB control token."
      chmod 600 "$support/adb.token" || die "Could not protect the ADB control token."
      [ -s "$support/adb.token" ] || die "The ADB control token is empty."
      echo "ADB control token written to $support/adb.token.".
    fi
  else
    echo "WARNING: could not install the ADB Wi-Fi persistence module (root refused?)."
  fi
  adb_ shell "rm -rf /data/local/tmp/toquechef-adb-persist" > /dev/null 2>&1 || true
  rm -f "$tmp_token"
fi

# adbd en TCP dès post-fs-data : avant les déclencheurs USB qui le lancent normalement.
EARLY="$DIR/robot/98-toquechef-adb-early.sh"
if [ "$prep" = 0 ] && [ -f "$EARLY" ]; then
  adb_ push "$EARLY" /data/local/tmp/98-toquechef-adb-early.sh > /dev/null || die "Could not push the early adbd script."
  if adb_ shell "su -c 'mkdir -p /data/adb/post-fs-data.d && cp /data/local/tmp/98-toquechef-adb-early.sh /data/adb/post-fs-data.d/98-toquechef-adb-early.sh && chmod 755 /data/adb/post-fs-data.d/98-toquechef-adb-early.sh && chown 0:0 /data/adb/post-fs-data.d/98-toquechef-adb-early.sh; rm -f /data/local/tmp/98-toquechef-adb-early.sh'" > /dev/null 2>&1; then
    echo "Early adbd script installed (active at the next boot)."
  else
    echo "WARNING: could not install the early adbd script (root refused?)."
  fi
fi

# Neutralisation de l'appli d'origine + watchdog ToqueChef : deux scripts de démarrage.
FOREGROUND="$DIR/robot/98-toquechef-foreground.sh"
WATCH="$DIR/robot/99-toquechef-watch.sh"
if [ "$prep" = 0 ] && [ -f "$FOREGROUND" ] && [ -f "$WATCH" ]; then
  echo "Installing the stock-app neutralisation and the ToqueChef watchdog..."
  adb_ push "$FOREGROUND" /data/local/tmp/98-toquechef-foreground.sh > /dev/null || die "Could not push the foreground script."
  adb_ push "$WATCH" /data/local/tmp/99-toquechef-watch.sh > /dev/null || die "Could not push the watchdog script."
  if adb_ shell "su -c 'mkdir -p /data/adb/service.d && cp /data/local/tmp/98-toquechef-foreground.sh /data/adb/service.d/98-toquechef-foreground.sh && cp /data/local/tmp/99-toquechef-watch.sh /data/adb/service.d/99-toquechef-watch.sh && chmod 755 /data/adb/service.d/98-toquechef-foreground.sh /data/adb/service.d/99-toquechef-watch.sh && chown 0:0 /data/adb/service.d/98-toquechef-foreground.sh /data/adb/service.d/99-toquechef-watch.sh; rm -f /data/local/tmp/98-toquechef-foreground.sh /data/local/tmp/99-toquechef-watch.sh; sh /data/adb/service.d/98-toquechef-foreground.sh >/dev/null 2>&1 </dev/null &'" > /dev/null 2>&1; then
    echo "Stock-app neutralisation and watchdog installed (active at the next boot)."
    adb_ shell "su -c '/data/adb/magisk/busybox setsid sh /data/adb/service.d/99-toquechef-watch.sh >/dev/null 2>&1 </dev/null &'" > /dev/null 2>&1 || true
  else
    echo "WARNING: could not install the foreground/watchdog scripts (root refused?)."
  fi
fi

if [ "$START" = 1 ]; then
  if adb_ shell "monkey -p $PKG -c android.intent.category.LAUNCHER 1" > /dev/null 2>&1; then
    echo "$PKG started."
  else
    echo "Could not start $PKG automatically: start it on the robot's screen."
  fi
fi

echo ""
echo "$PKG is installed."
# Écran d'accueil : Android 6 interdit à une appli de se désigner elle-même. Le choix se fait une
# fois, sur l'écran du robot, et il est définitif : ensuite le robot démarre directement dessus.
home=$(adb_ shell "dumpsys activity" 2> /dev/null | grep -m1 mHomeProcess | tr -d '\r')
case "$home" in
  *"$PKG"*) echo "Home app: $PKG (already set)." ;;
  *)
    adb_ shell "am start -a android.settings.HOME_SETTINGS" > /dev/null 2>&1 || true
    echo "On the robot, choose $PKG in that list: it will then boot straight into it, never"
    echo "showing the stock app. (One time only; Android does not let an app set itself.)"
    ;;
esac
echo "On the robot: EMPTY bowl, lid closed; check that the application drives the machine."
echo "To give control back to the stock app: $PROG --package $PKG"
if [ "$prep" != 0 ]; then
  echo ""
  echo "WARNING: the robot-side preparation failed. $PKG is installed but may be denied root."
  echo "Fix Magisk ('android' step) and run this script again."
  exit 1
fi
