#!/bin/sh
# Regarde l'écran de l'appareil dans une fenêtre qui s'adapte : c'est le seul affichage fiable.
#
#   tools/emulator/view.sh [largeur]
#
# La fenêtre de l'émulateur ne réduit pas l'image quand elle est plus petite que l'écran : elle la
# RECADRE, et on croit voir une application rognée. scrcpy, lui, reçoit le tampon d'affichage et
# met l'image entière à l'échelle de la fenêtre. Ce que tu vois est donc exactement ce que
# `adb exec-out screencap` capture.
set -e

WIDTH=${1:-820}
export PATH="/opt/homebrew/bin:$PATH"

command -v scrcpy >/dev/null 2>&1 || {
  echo "scrcpy absent : brew install scrcpy" >&2
  exit 2
}

# Le téléphone doit être visible et dans la bonne résolution.
adb wait-for-device
SIZE=$(adb shell wm size | tr -d '\r' | awk -F': ' '{print $2}' | tail -1)
echo "appareil : $SIZE"
[ "$SIZE" = "1024x600" ] || echo "attention : $SIZE au lieu de 1024x600" >&2

exec scrcpy --window-title "ToqueChef $SIZE" --window-width "$WIDTH" --no-audio --stay-awake
