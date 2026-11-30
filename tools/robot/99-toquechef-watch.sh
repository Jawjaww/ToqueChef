#!/system/bin/sh
# Watchdog ToqueChef. Installé dans /data/adb/service.d/99-toquechef-watch.sh.
#
# ToqueChef est l'application principale du robot : elle ne doit jamais rester arrêtée.
# Toutes les 5 secondes :
#   - relance l'interface si son processus a disparu ;
#   - relance l'activité sur ANR (force-stop puis start) ;
#   - protège les deux processus du LowMemoryKiller (oom_score_adj = -900).
# Limité à 10 actions par minute pour ne pas boucler.
set -u
PKG=app.toquechef
ACT=app.toquechef/.ui.MainActivity
LOG=/data/local/tmp/toquechef-watch.log

log_msg() {
  log -t ToqueWatch "$1" 2>/dev/null
  echo "$(date '+%m-%d %H:%M:%S') $1" >> "$LOG" 2>/dev/null
}

# Le nom du processus est le dernier champ de `ps` : l'ancrage évite de confondre
# l'interface (app.toquechef) avec le service (app.toquechef:machine).
pid_main() {
  ps 2>/dev/null | grep -E ' app\.toquechef$' | grep -v grep | sed -n '1p' | tr -s ' ' | sed 's/^ //' | cut -d' ' -f2
}

pid_machine() {
  ps 2>/dev/null | grep -E ' app\.toquechef:machine$' | grep -v grep | sed -n '1p' | tr -s ' ' | sed 's/^ //' | cut -d' ' -f2
}

protect() {
  pid=$1
  [ -n "$pid" ] || return 0
  echo -900 > "/proc/$pid/oom_score_adj" 2>/dev/null
}

start_ui() {
  am start -n "$ACT" >/dev/null 2>&1
}

i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 60 ]; do
  sleep 2
  i=$((i + 1))
done
log_msg "watchdog démarré"

actions=0
window=0
while true; do
  sleep 5
  window=$((window + 1))
  if [ "$window" -ge 12 ]; then
    window=0
    actions=0
  fi

  main_pid=$(pid_main)
  machine_pid=$(pid_machine)

  protect "$main_pid"
  protect "$machine_pid"

  if [ -z "$main_pid" ] && [ "$actions" -lt 10 ]; then
    start_ui
    actions=$((actions + 1))
    log_msg "interface absente : relancée"
    # L'interface démarre le service machine si besoin.
    continue
  fi

  # ANR : l'interface est vivante mais ne répond plus. Vérification toutes les 30 s.
  if [ $((window % 6)) -eq 0 ] && [ "$actions" -lt 10 ]; then
    if dumpsys activity 2>/dev/null | grep -q "ANR in $PKG"; then
      am force-stop "$PKG" >/dev/null 2>&1
      start_ui
      actions=$((actions + 1))
      log_msg "ANR détecté : interface relancée"
    fi
  fi
done
