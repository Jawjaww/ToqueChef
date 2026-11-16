#!/bin/sh
# Lance l'émulateur sur la cible réelle : écran 1024 × 600, fenêtre à 100 %.
#
#   tools/emulator/mcc-target.sh
#
# Aucun zoom de fenêtre n'est appliqué : un zoom réduit la fenêtre mais laisse l'émulateur
# RECADRER le rendu, ce qui donne l'illusion d'une application rognée. La fenêtre doit faire au
# moins 1024 × 600 ; si ton bureau est plus petit, regarde avec scrcpy (docs/DISPLAY.md).
set -e

AVD=${AVD:-Pixel_6_API_34}
EMU="$HOME/Library/Android/sdk/emulator/emulator"
AVD_DIR="$HOME/.android/avd/$AVD.avd"

[ -x "$EMU" ] || { echo "émulateur introuvable : $EMU" >&2; exit 2; }

# Un arrêt brutal laisse un instantané verrouillé : l'émulateur refuse alors de démarrer.
adb emu kill >/dev/null 2>&1 || true
sleep 3
rm -rf "$AVD_DIR"/snapshots/default_boot "$AVD_DIR"/*.lock 2>/dev/null || true

# On remet la fenêtre à l'échelle automatique : plus jamais de zoom bricolé.
if [ -f "$AVD_DIR/emulator-user.ini" ]; then
  python3 - "$AVD_DIR/emulator-user.ini" <<'PY' || true
import sys
path = sys.argv[1]
try:
    lines = [l for l in open(path).read().splitlines() if not l.startswith("window.scale")]
    lines.append("window.scale = -1.000000")
    open(path, "w").write("\n".join(lines) + "\n")
except OSError:
    # Sans droit d'écriture, on continue : le lancement reste correct.
    pass
PY
fi

nohup "$EMU" -avd "$AVD" -skin 1024x600 -no-snapshot -no-boot-anim > /tmp/mcc-emulator.log 2>&1 &

printf "démarrage de %s en 1024x600…\n" "$AVD"
for _ in $(seq 1 60); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then break; fi
  sleep 5
done

adb shell wm density 160 >/dev/null 2>&1 || true
SIZE=$(adb shell wm size | tr -d '\r' | awk -F': ' '{print $2}')
echo "résolution de l'appareil : $SIZE"
[ "$SIZE" = "1024x600" ] || { echo "mauvaise résolution : attendu 1024x600" >&2; exit 1; }
adb shell am start -n app.toque/.ui.MainActivity >/dev/null 2>&1 || true
echo "prêt. Vérification : tools/shots/verify.sh"
