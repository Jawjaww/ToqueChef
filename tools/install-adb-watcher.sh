#!/usr/bin/env bash
# Installe (ou retire) un lanceur macOS qui garde l'ADB Wi-Fi du robot connecté.
# À lancer une fois depuis le dépôt :
#   tools/install-adb-watcher.sh
#   tools/install-adb-watcher.sh --uninstall
#
# Le lanceur est un LaunchAgent utilisateur (aucun droit administrateur). Il survit aux
# redémarrages du Mac et du robot, rescanne l'IP DHCP et reconnecte `adb`.
set -u
PROG="tools/install-adb-watcher.sh"
DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
LABEL="app.toquechef.adb-wifi"
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"
LOG="$HOME/Library/Logs/toquechef-adb-wifi.log"
SUPPORT="$HOME/Library/Application Support/ToqueChef"

usage() {
  cat <<'USAGE'
Usage: tools/install-adb-watcher.sh [--uninstall]
  (sans option) installe et démarre le lanceur automatique
  --uninstall    arrête et supprime le lanceur
USAGE
}
die() { echo "ERROR: $*" >&2; exit 1; }

[ "$(uname -s)" = "Darwin" ] || die "Ce lanceur est spécifique à macOS."
[ -x "$DIR/adb-wifi.sh" ] || die "tools/adb-wifi.sh introuvable ou non exécutable."

if [ "${1:-}" = "--uninstall" ]; then
  launchctl unload "$PLIST" >/dev/null 2>&1 || true
  rm -f "$PLIST"
  rm -rf "${TMPDIR:-/tmp}/toquechef-adb-wifi.lock"
  echo "Lanceur ADB Wi-Fi retiré."
  exit 0
fi

# L'ancien lanceur (app.toque) pointait sur un script et un jeton périmés : on le retire
# définitivement. Il n'est jamais conservé ni restauré en secours.
OLD_PLIST="$HOME/Library/LaunchAgents/app.toque.adb-wifi.plist"
launchctl unload "$OLD_PLIST" >/dev/null 2>&1 || true
rm -f "$OLD_PLIST"
rm -rf "$HOME/Library/Application Support/Toque"

mkdir -p "$HOME/Library/LaunchAgents" "$HOME/Library/Logs" "$SUPPORT" || die "Impossible de créer le dossier LaunchAgents."
# Le lanceur ne doit pas lire le dépôt : ~/Documents est protégé par TCC (Full Disk Access).
cp "$DIR/adb-wifi.sh" "$SUPPORT/adb-wifi.sh" || die "Impossible de copier adb-wifi.sh dans $SUPPORT."
chmod 755 "$SUPPORT/adb-wifi.sh"
cat > "$PLIST" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>$LABEL</string>
  <key>ProgramArguments</key>
  <array>
    <string>/bin/bash</string>
    <string>$SUPPORT/adb-wifi.sh</string>
    <string>--quiet</string>
  </array>
  <key>WorkingDirectory</key><string>$SUPPORT</string>
  <key>EnvironmentVariables</key>
  <dict>
    <key>PATH</key><string>$HOME/Library/Android/sdk/platform-tools:/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin</string>
  </dict>
  <key>RunAtLoad</key><true/>
  <!-- Exécution ponctuelle : launchd relance le script, il ne peut pas rester bloqué. -->
  <key>StartInterval</key><integer>30</integer>
  <key>ProcessType</key><string>Background</string>
  <key>ThrottleInterval</key><integer>10</integer>
  <key>StandardOutPath</key><string>$LOG</string>
  <key>StandardErrorPath</key><string>$LOG</string>
</dict>
</plist>
PLIST

launchctl unload "$PLIST" >/dev/null 2>&1 || true
launchctl load -w "$PLIST" || die "launchctl load a échoué ($PLIST)."
launchctl list | grep -q "$LABEL" || die "Le lanceur n'apparaît pas dans launchctl ($LABEL)."
echo "Lanceur ADB Wi-Fi installé."
echo "Journal : $LOG"
echo "Le robot sera reconnecté automatiquement après chaque redémarrage / changement d'IP."
