#!/bin/sh
# Prépare une photo de programme : 512x512 WebP, marges blanches, sous 60 Ko.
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
im = Image.open(src).convert("RGB")
im.thumbnail((512, 512), Image.LANCZOS)
canvas = Image.new("RGB", (512, 512), (255, 255, 255))
canvas.paste(im, ((512 - im.width) // 2, (512 - im.height) // 2))
canvas.save(dest, "WEBP", quality=82, method=6)
size = os.path.getsize(dest)
print(f"{dest} : {size // 1024} Ko")
if size > 60_000:
    sys.exit("trop lourd : réduire la qualité ou recadrer")
PY
