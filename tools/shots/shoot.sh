#!/bin/sh
# Capture l'écran courant de l'émulateur dans docs/shots/<nom>.png, à la taille cible.
#
#   tools/shots/shoot.sh accueil
#
# L'appareil doit être réglé sur la cible 1024 × 600 ; le script refuse une autre taille,
# sinon une mise en page fausse passerait pour bonne.
set -e
NAME=${1:?usage : $0 <nom>}
DEST="$(dirname "$0")/../../docs/shots/$NAME.png"
SIZE=$(adb shell wm size | tr -d '\r' | awk -F': ' '{print $2}')
if [ "$SIZE" != "1024x600" ]; then
  echo "taille $SIZE au lieu de 1024x600 : lancer l'émulateur avec -skin 1024x600" >&2
  exit 2
fi
adb exec-out screencap -p > "$DEST"
echo "$DEST"
