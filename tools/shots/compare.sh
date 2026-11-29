#!/bin/sh
# Compare une capture fournie au tampon d'affichage réel de l'appareil.
#
#   tools/shots/compare.sh ~/Desktop/ma-capture.png
#
# Répond factuellement à « ta capture ne montre pas ce que je vois » : affiche les deux tailles,
# l'écart moyen par pixel et le pourcentage de pixels identiques, et écrit une image de différence.
set -e
THEIRS=${1:?usage : $0 <image>}
MINE=$(mktemp /tmp/toquechef-frame-XXXXXX.png)
adb exec-out screencap -p > "$MINE"
python3 - "$MINE" "$THEIRS" <<'PY'
import sys
from PIL import Image, ImageChops
import numpy as np
mine = Image.open(sys.argv[1]).convert("RGB")
theirs = Image.open(sys.argv[2]).convert("RGB")
print("tampon de l'appareil :", mine.size)
print("capture fournie     :", theirs.size)
if mine.size != theirs.size:
    print("=> tailles différentes : ce n'est pas le même rendu, ou la capture est un recadrage")
if mine.size == theirs.size:
    a = np.asarray(mine, dtype=np.int16)
    b = np.asarray(theirs, dtype=np.int16)
    d = np.abs(a - b)
    print("écart moyen par pixel      : %.2f /255" % float(d.mean()))
    print("pixels identiques (<=2)    : %.1f %%" % (float((d.max(axis=2) <= 2).mean()) * 100))
    Image.fromarray(np.clip(d.max(axis=2) * 8, 0, 255).astype("uint8")).save("/tmp/toquechef-difference.png")
    print("différence écrite dans /tmp/toquechef-difference.png")
PY
rm -f "$MINE"
