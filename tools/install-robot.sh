#!/usr/bin/env bash
# Installs your Android application on the Monsieur Cuisine Connect (rooted, ADB enabled).
# Usage: tools/install-robot.sh --apk path.apk --package com.example.app [--ip 192.168.1.x] [--no-start]
# APP_APK and APP_PACKAGE are read from the environment when the options are not given.
# adb: $ADB if set, else the Android SDK's, else the one on the PATH.
set -u
PROG="tools/install-robot.sh"
APK="${APP_APK:-}"
PKG="${APP_PACKAGE:-}"
IP=""
START=1

usage() {
  echo "Usage: $PROG --apk path.apk --package com.example.app [--ip 192.168.1.x] [--no-start]"
  echo "  APP_APK / APP_PACKAGE are used when --apk / --package are not given."
  echo "  --no-start: do not launch the application after installing it."
}
die() { echo "ERROR: $*" >&2; exit 1; }

while [ $# -gt 0 ]; do
  case "$1" in
    --apk) [ $# -ge 2 ] && [ -n "$2" ] || die "--apk needs a file"; APK=$2; shift 2 ;;
    --package) [ $# -ge 2 ] && [ -n "$2" ] || die "--package needs a name"; PKG=$2; shift 2 ;;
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

if [ "$START" = 1 ]; then
  if adb_ shell "monkey -p $PKG -c android.intent.category.LAUNCHER 1" > /dev/null 2>&1; then
    echo "$PKG started."
  else
    echo "Could not start $PKG automatically: start it on the robot's screen."
  fi
fi

echo ""
echo "$PKG is installed."
echo "On the robot: EMPTY bowl, lid closed; check that the application drives the machine."
echo "To give control back to the stock app: $PROG --package $PKG"
if [ "$prep" != 0 ]; then
  echo ""
  echo "WARNING: the robot-side preparation failed. $PKG is installed but may be denied root."
  echo "Fix Magisk ('android' step) and run this script again."
  exit 1
fi
