#!/bin/sh
# Vérifie que l'application est bien dessinée pour la cible 1024 × 600.
#
#   tools/shots/verify.sh
#
# Trois contrôles, dans l'ordre où les erreurs arrivent d'habitude :
#   1. la résolution de l'appareil,
#   2. la densité (1 unité = 1 pixel),
#   3. ce que l'application a réellement reçu comme canevas (trace `canvas WxH scale S`).
set -e

SIZE=$(adb shell wm size | tr -d '\r' | awk -F': ' '{print $2}' | tail -1)
DENSITY=$(adb shell wm density | tr -d '\r' | awk -F': ' '{print $2}' | tail -1)

echo "appareil : $SIZE, densité $DENSITY"
[ "$SIZE" = "1024x600" ] || { echo "ÉCHEC : résolution $SIZE au lieu de 1024x600" >&2; exit 1; }
[ "$DENSITY" = "160" ] || { echo "ATTENTION : densité $DENSITY au lieu de 160 (l'appli reste juste, mais 1 unité ≠ 1 px)" >&2; }

# Relance l'appli pour avoir une trace fraîche, puis lit la dernière ligne.
adb shell am start -S -n app.toquechef/.ui.MainActivity >/dev/null 2>&1 || true
sleep 4
CANVAS=$(adb logcat -d -s toquechef 2>/dev/null | grep "canvas " | tail -1)

if [ -z "$CANVAS" ]; then
  echo "ÉCHEC : aucune trace 'canvas' — l'appli n'a pas démarré ?" >&2
  exit 1
fi

echo "application : $CANVAS"
case "$CANVAS" in
  *"canvas 1024x600 scale 1.0"*) echo "OK : l'appli dessine pour 1024 × 600, échelle 1" ;;
  *"scale 0.9"*) echo "ÉCHEC : la vue ne reçoit que 1024x540 — une barre d'état n'est pas masquée" >&2; exit 1 ;;
  *) echo "ÉCHEC : canevas inattendu — $CANVAS" >&2; exit 1 ;;
esac
