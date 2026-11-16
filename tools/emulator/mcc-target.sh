#!/bin/sh
# Lance l'émulateur sur la cible réelle : écran 1024 × 600, fenêtre entière visible.
#
#   tools/emulator/mcc-target.sh [échelle]
#
# L'échelle (0,5 à 1) est le zoom de la *fenêtre* : elle ne change rien à la résolution de
# l'appareil, qui reste 1024 × 600. Sans elle, une fenêtre plus petite que l'écran coupe le rendu
# à droite et en bas — c'est ce qui donnait l'impression d'une application rognée.
set -e

SCALE=${1:-0.70}
AVD=${AVD:-Pixel_6_API_34}
EMU="$HOME/Library/Android/sdk/emulator/emulator"
AVD_DIR="$HOME/.android/avd/$AVD.avd"

[ -x "$EMU" ] || { echo "émulateur introuvable : $EMU" >&2; exit 2; }
# Contrôle numérique : 0,5 à 1 (au-delà, la fenêtre dépasse l'écran).
if ! awk -v v="$SCALE" 'BEGIN { exit (v >= 0.5 && v <= 1.0) ? 0 : 1 }'; then
  echo "échelle $SCALE hors de [0,5 ; 1]" >&2
  exit 2
fi

# Un arrêt brutal laisse un instantané verrouillé : l'émulateur refuse alors de démarrer.
adb emu kill >/dev/null 2>&1 || true
sleep 3
rm -rf "$AVD_DIR"/snapshots/default_boot "$AVD_DIR"/*.lock 2>/dev/null || true

# Le zoom de fenêtre ne change pas la résolution de l'appareil : il évite seulement de le rogner.
python3 - "$AVD_DIR/emulator-user.ini" "$SCALE" <<'PY'
import sys
path, scale = sys.argv[1], sys.argv[2]
lines = []
try:
    lines = open(path).read().splitlines()
except FileNotFoundError:
    pass
out = [l for l in lines if not l.startswith("window.scale")]
out.append("window.scale = %s" % ("%.6f" % float(scale)))
try:
    open(path, "w").write("\n".join(out) + "\n")
except OSError:
    # Sans droit d'écriture, on continue : la fenêtre sera simplement à 100 %.
    pass
PY

nohup "$EMU" -avd "$AVD" -skin 1024x600 -no-snapshot -no-boot-anim > /tmp/mcc-emulator.log 2>&1 &

printf "démarrage de %s en 1024x600 (fenêtre à %s)…\n" "$AVD" "$SCALE"
for _ in $(seq 1 60); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then break; fi
  sleep 5
done

adb shell wm density 160 >/dev/null 2>&1 || true
SIZE=$(adb shell wm size | tr -d '\r' | awk -F': ' '{print $2}')
echo "résolution de l'appareil : $SIZE"
[ "$SIZE" = "1024x600" ] || { echo "mauvaise résolution : attendu 1024x600" >&2; exit 1; }
adb shell am start -n app.toque/.ui.MainActivity >/dev/null 2>&1 || true
echo "prêt. Capture de référence : tools/shots/shoot.sh <nom>"
