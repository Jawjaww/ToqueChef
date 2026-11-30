#!/system/bin/sh
# Neutralisation de l'appli d'origine au démarrage.
# Installé dans /data/adb/service.d/98-toquechef-foreground.sh par tools/install-robot.sh.
#
# Objectifs : libérer la RAM (l'appli d'origine prend ~85 Mo), empêcher qu'elle reprenne
# l'écran, et garantir que ToqueChef est la seule application d'accueil utilisable.
# La réactivation se fait uniquement depuis ToqueChef (Réglages › Outils), et elle est
# re-neutralisée au retour puis à chaque démarrage.
#
# Idempotent : ne fait rien si tout est déjà neutralisé. Ne re-neutralise jamais en cours
# de session (l'utilisateur peut réactiver l'appli d'origine à la demande).
set -u
PKG=de.silpion.mc2
UPDATER=de.silpion.mcupdater
TESTAPP=com.example.endurancetest
LOG=/data/local/tmp/toquechef-foreground.log

log_msg() {
  log -t ToqueFore "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

is_disabled() {
  pm list packages -d 2>/dev/null | grep -q "^package:$1\$"
}

disable_pkg() {
  pkg=$1
  if is_disabled "$pkg"; then
    log_msg "$pkg déjà désactivé"
    return 0
  fi
  if pm disable-user --user 0 "$pkg" >/dev/null 2>&1; then
    log_msg "$pkg désactivé"
    return 0
  fi
  if pm disable "$pkg" >/dev/null 2>&1; then
    log_msg "$pkg désactivé (disable)"
    return 0
  fi
  log_msg "$pkg : désactivation refusée"
  return 1
}

i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 60 ]; do
  sleep 2
  i=$((i + 1))
done

log_msg "neutralisation de l'appli d'origine"

if ! disable_pkg "$PKG"; then
  if pm disable "$PKG/activity.MainActivity" >/dev/null 2>&1; then
    log_msg "$PKG/activity.MainActivity désactivé (repli : accueil retiré)"
  fi
fi
disable_pkg "$UPDATER" || true
disable_pkg "$TESTAPP" || true

am force-stop "$PKG" >/dev/null 2>&1
am force-stop "$UPDATER" >/dev/null 2>&1
am force-stop "$TESTAPP" >/dev/null 2>&1

pm enable app.toquechef >/dev/null 2>&1
log_msg "fin : appli d'origine neutralisée, ToqueChef activé"
