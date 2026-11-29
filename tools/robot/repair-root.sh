#!/usr/bin/env bash
# Réapplique la policy Magisk de ToqueChef et vérifie busybox, sans réinstaller l'APK.
# À utiliser après un `adb install -r` direct (qui contourne tools/install-robot.sh).
#
#   tools/robot/repair-root.sh --serial MC20201913018924
#   ANDROID_SERIAL=... tools/robot/repair-root.sh
#
# Le premier `su` peut demander une autorisation Magisk pour le shell : acceptez-la.
set -u
PROG="tools/robot/repair-root.sh"
PKG=app.toquechef
SERIAL=""
RESTART=1

usage() {
  echo "Usage: $PROG [--serial <serial>] [--package <pkg>] [--no-restart]"
}
die() { echo "ERROR: $*" >&2; exit 1; }

while [ $# -gt 0 ]; do
  case "$1" in
    --serial) [ $# -ge 2 ] && [ -n "$2" ] || die "--serial needs a value"; SERIAL=$2; shift 2 ;;
    --package) [ $# -ge 2 ] && [ -n "$2" ] || die "--package needs a value"; PKG=$2; shift 2 ;;
    --no-restart) RESTART=0; shift ;;
    -h | --help) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done

[ -n "$SERIAL" ] && export ANDROID_SERIAL="$SERIAL"

ADB=${ADB:-}
if [ -z "$ADB" ]; then
  for c in "${ANDROID_HOME:-}/platform-tools/adb" "${ANDROID_SDK_ROOT:-}/platform-tools/adb" \
    "$HOME/Library/Android/sdk/platform-tools/adb"; do
    [ -x "$c" ] && { ADB=$c; break; }
  done
fi
ADB=${ADB:-adb}
command -v "$ADB" >/dev/null 2>&1 || die "adb introuvable : mettez ADB=/chemin/adb."

adb_() { "$ADB" "$@"; }

DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
SETUP="$DIR/setup-root.sh"
[ -f "$SETUP" ] || die "setup-root.sh introuvable à côté de ce script."

"$ADB" devices >/dev/null 2>&1 || true
root=$(adb_ shell "su -c 'id -u'" 2>/dev/null | tr -d '\r[:space:]')
[ "$root" = "0" ] || die "Root refusé. Autorisez le shell dans Magisk une fois, puis relancez."

uid=$(adb_ shell "stat -c %u /data/data/$PKG" 2>/dev/null | tr -d '\r[:space:]')
[ -n "$uid" ] || die "$PKG n'est pas installé."

tmp=$(mktemp "${TMPDIR:-/tmp}/toquechef-setup-root.XXXXXX") || die "mktemp impossible."
trap 'rm -f "$tmp"' EXIT
cp "$SETUP" "$tmp"
adb_ push "$tmp" /data/local/tmp/toquechef-setup-root.sh >/dev/null || die "push impossible."
adb_ shell "su -c 'sh /data/local/tmp/toquechef-setup-root.sh'" || die "La préparation root a échoué."
adb_ shell "rm -f /data/local/tmp/toquechef-setup-root.sh" >/dev/null 2>&1 || true

policy=$(adb_ shell "su -c 'magisk --sqlite \"SELECT uid,policy,until FROM policies WHERE uid=$uid\"'" 2>/dev/null | tr -d '\r')
echo "Policy Magisk pour $PKG (uid $uid) : ${policy:-absente}"
printf '%s\n' "$policy" | grep -q "uid=$uid|policy=2|until=0" || die "Policy Magisk incorrecte : attendu uid=$uid|policy=2|until=0."

if [ "$RESTART" = 1 ]; then
  adb_ shell "am force-stop $PKG" >/dev/null 2>&1 || true
  adb_ shell "am start -n $PKG/.ui.MainActivity" >/dev/null 2>&1 || true
  echo "ToqueChef relancé."
fi

echo "OK : $PKG est autorisé dans Magisk ; busybox vérifié par setup-root.sh."
