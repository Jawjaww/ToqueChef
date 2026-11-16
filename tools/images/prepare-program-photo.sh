#!/bin/sh
# Prépare une photo de programme pour la page de choix.
#
# Cible mesurée sur la machine : la colonne photo fait 560 x 530 unités (1024 - 24 de marge,
# 56 % de la largeur, pleine hauteur sous la barre du haut), soit un rapport 1,06:1.
# On livre donc exactement cette taille : 1 unité = 1 pixel à la densité 160.
#
#   tools/images/prepare-program-photo.sh <source> <nom>
#
# Le nom devient app/src/main/assets/programs/<nom>.webp. Les règles sont celles du
# DesignTest : 512 px de côté, fond blanc, 60 Ko maximum par fichier.
set -e
if [ $# -ne 2 ]; then
  echo "usage : $0 <source> <nom>" >&2
  exit 2
fi
SRC="$1"
NAME="$2"
DEST="$(dirname "$0")/../../app/src/main/assets/programs/$NAME.webp"
python3 - "$SRC" "$DEST" <<'PY'
import sys, os
from PIL import Image
src, dest = sys.argv[1], sys.argv[2]
W, H = 560, 530
im = Image.open(src).convert("RGB")
# Recadrage centré au bon rapport : l'image remplira la colonne sans bandes ni rognage visible.
src_ratio = im.width / im.height
want = W / H
if src_ratio > want:
    new_w = int(im.height * want)
    left = (im.width - new_w) // 2
    im = im.crop((left, 0, left + new_w, im.height))
else:
    new_h = int(im.width / want)
    top = (im.height - new_h) // 2
    im = im.crop((0, top, im.width, top + new_h))
im = im.resize((W, H), Image.LANCZOS)
im.save(dest, "WEBP", quality=80, method=6)
size = os.path.getsize(dest)
print(f"{dest} : {size // 1024} Ko")
if size > 60_000:
    sys.exit("trop lourd : réduire la qualité ou recadrer")
PY
