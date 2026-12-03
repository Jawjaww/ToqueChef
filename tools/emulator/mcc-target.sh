#!/bin/sh
# Lance l'émulateur de la CIBLE : tablette 1024 × 600 sous Android 6.0, bridée.
#
#   tools/emulator/mcc-target.sh
#
# Profil, calé sur le Monsieur Cuisine Connect première version :
#   - écran 1024 × 600 paysage, densité 160 (1 unité = 1 pixel),
#   - Android 6.0 (API 23), le système de la machine,
#   - 1 Go de RAM, 4 cœurs, GPU logiciel : la puissance d'un MediaTek MT6580, pas d'un téléphone
#     récent — si l'interface est fluide ici, elle le sera sur le robot.
# Aucune surcharge `wm size` / `wm density` n'est appliquée : tout vient de l'AVD.
set -e

AVD=${AVD:-ToqueMCC6}
EMU="$HOME/Library/Android/sdk/emulator/emulator"
AVD_DIR="$HOME/.android/avd/$AVD.avd"

[ -x "$EMU" ] || { echo "émulateur introuvable : $EMU" >&2; exit 2; }
[ -d "$AVD_DIR" ] || { echo "AVD $AVD absent : voir docs/DISPLAY.md" >&2; exit 2; }

# Un arrêt brutal laisse un verrou : l'émulateur refuse alors de démarrer.
adb emu kill >/dev/null 2>&1 || true
sleep 3
rm -f "$HOME"/.android/avd/*.avd/*.lock 2>/dev/null || true
rm -rf "$AVD_DIR"/snapshots 2>/dev/null || true

nohup "$EMU" -avd "$AVD" -no-snapshot -no-boot-anim > /tmp/mcc-emulator.log 2>&1 &

printf "démarrage de %s…\n" "$AVD"

# Les commandes suivantes visent CET émulateur : le robot peut très bien être connecté en Wi-Fi ADB
# en même temps, et un `adb` sans `-s` refuse alors de choisir.
EMUSERIAL=""
for _ in $(seq 1 60); do
  EMUSERIAL=$(adb devices | awk '/^emulator-[0-9]+[[:space:]]+device/ {print $1; exit}')
  [ -n "$EMUSERIAL" ] && break
  sleep 2
done
[ -n "$EMUSERIAL" ] || { echo "l'émulateur n'est pas apparu dans adb devices" >&2; exit 1; }
export ANDROID_SERIAL="$EMUSERIAL"
for _ in $(seq 1 60); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then break; fi
  sleep 5
done

SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
SIZE=$(adb shell wm size | tr -d '\r' | awk -F': ' '{print $2}')
DENSITY=$(adb shell wm density | tr -d '\r' | awk -F': ' '{print $2}')
RAM=$(adb shell cat /proc/meminfo | awk '/MemTotal/ {printf "%d Mo", $2/1024}' | tr -d '\r')

case "$SDK" in
  23) VERSION="Android 6.0" ;;
  *)  VERSION="Android API $SDK" ;;
esac
echo "appareil : $EMUSERIAL"
echo "système  : $VERSION (API $SDK) · $RAM · $SIZE · $DENSITY dpi"
[ "$SDK" = "23" ] || { echo "ATTENTION : Android $SDK au lieu de 23 (Android 6)" >&2; }
[ "$SIZE" = "1024x600" ] || { echo "ÉCHEC : résolution $SIZE au lieu de 1024x600" >&2; exit 1; }

adb shell am start -n app.toquechef/.ui.MainActivity >/dev/null 2>&1 || true
echo "prêt. Vérification : tools/shots/verify.sh · affichage : tools/emulator/view.sh"
