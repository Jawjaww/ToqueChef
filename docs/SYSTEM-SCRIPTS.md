# Scripts système du robot

Ce document décrit les scripts réellement présents sur le robot, leur effet, leur
désactivation et leur suppression. Il distingue les outils **manuels de développement**
des scripts que ToqueChef installait auparavant.

## État actuel

L'application ToqueChef **n'installe pas de service système**. `tools/install-robot.sh`
installe deux outils de développement root :

```text
/data/adb/service.d/97-toquechef-serial.sh              # pont série root, moteur sans su
/data/adb/modules/toquechef-adb-persist/                # superviseur ADB Wi-Fi (module Magisk)
```

Le module ADB remplace l'ancien `/data/adb/service.d/99-toquechef-adb.sh` : son watchdog
tourne en arrière-plan et disparaissait après le script de boot. Le module garde un
superviseur au premier plan.

## toquechef-adb-persist — ADB TCP 5555

Source : [tools/robot/toquechef-adb-persist/](../tools/robot/toquechef-adb-persist/).

- `service.sh` attend `sys.boot_completed=1` et une vraie IP `wlan0` (`ip -4 addr`,
  jamais `dhcp.wlan0.ipaddress`, vide sur ce robot) ;
- il force `service.adb.tcp.port=5555` et redémarre `adbd` ;
- il reste au premier plan et vérifie toutes les 10 s que le port 5555 écoute ;
- **le réveil de l'écran déclenche une vérification immédiate** (`mWakefulness=Awake` dans
  `dumpsys power`) : quand on revient devant le robot, l'ADB est déjà là ;
- **le Wi-Fi sans adresse remonte par crans**, un toutes les 30 s : `svc wifi enable`,
  puis coupure/rallumage du Wi-Fi (le seul moyen de forcer un nouveau bail DHCP), puis
  redémarrage du supplicant, puis une ligne de journal qui demande une intervention
  (câble USB ou interrupteur). Le compteur repart à zéro dès que l'adresse revient, et
  `adbd` est relancé à ce moment-là s'il ne réécoute pas ;
- il expose un **contrôle local** sur le port TCP 5556, protégé par un token généré à
  l'installation ; commande `restart-adbd` (et `status`), utile quand le port 5555 est
  ouvert mais que le protocole ADB est bloqué ;
- journal : `/data/local/tmp/toquechef-adb.log`.

L'ADB USB n'est jamais modifié : seuls `service.adb.tcp.port` et `ctl.restart adbd`
sont utilisés. Le mode USB reste la voie de secours.

### Installation

Chemin normal : `tools/install-robot.sh` installe l'APK, le pont 97 et le module ADB,
génère le token, supprime l'ancien `99-toquechef-adb.sh` et écrit le token côté Mac dans
`~/Library/Application Support/ToqueChef/adb.token`. Un redémarrage active le module.

Vérification :

```sh
adb shell su -c 'ls -l /data/adb/modules/toquechef-adb-persist/service.sh'
adb shell su -c 'cat /data/local/tmp/toquechef-adb.log'
adb shell su -c 'ps | grep toquechef-adb-persist'
tools/adb-wifi.sh
```

Contrôle local (le token est dans le fichier ci-dessus) :

```sh
printf '%s restart-adbd\n' "$(cat "$HOME/Library/Application Support/ToqueChef/adb.token")" |
  nc -w 2 10.122.29.111 5556
```

### Reconnexion automatique du Mac

`tools/install-adb-watcher.sh` installe un LaunchAgent utilisateur qui exécute
`tools/adb-wifi.sh --quiet` toutes les 30 s. Le script :

- découvre l'IP (USB, cache, scan du /24, modèle `spm188a` et paquet `app.toquechef`) ;
- en cas de transport `offline`, envoie `restart-adbd` sur 5556 puis reconnecte ;
- ne tue jamais le serveur `adb` si un robot USB est présent ;
- journalise dans `~/Library/Logs/toquechef-adb-wifi.log`.

Il ne demande pas de droits administrateur et ne lit pas le dépôt (copie dans
`~/Library/Application Support/ToqueChef/`).

### Désactivation ou suppression

Désactiver le module sans le supprimer :

```sh
adb shell su -c 'touch /data/adb/modules/toquechef-adb-persist/disable'
```

Suppression complète :

```sh
adb shell su -c 'rm -rf /data/adb/modules/toquechef-adb-persist'
adb shell su -c 'rm -f /data/adb/service.d/99-toquechef-adb.sh /data/local/tmp/toquechef-adb.token'
adb shell su -c 'setprop persist.adb.tcp.port ""'
adb shell su -c 'setprop service.adb.tcp.port ""'
```

Après suppression, ADB Wi-Fi n'est plus disponible au démarrage. On peut le réactiver
ponctuellement par USB avec `adb tcpip 5555`, ou réinstaller le module.

## 97-toquechef-serial.sh — pont série root

Le script source est [tools/robot/97-toquechef-serial.sh](../tools/robot/97-toquechef-serial.sh).
Il s'exécute en root au démarrage (sans `su`, donc sans popup Magisk), force l'arrêt de
l'appli d'origine, configure `/dev/ttyMT0` à 4800 bauds, puis crée deux FIFO dans
`/data/data/app.toquechef/files/` :

- `serial.in` : ToqueChef écrit vers la base ;
- `serial.out` : la base écrit vers ToqueChef.

Les FIFO reçoivent le contexte SELinux des fichiers de ToqueChef (`app_data_file` avec les
catégories de l'UID), sinon l'application reçoit `EACCES`. Deux `busybox cat` root font
les pompes. L'application ouvre ses propres FIFO : **le moteur ne passe plus par `su`**,
donc la base est disponible dès que l'application est active.

Installation : `tools/install-robot.sh` pousse et démarre le pont. Manuellement :

```sh
adb push tools/robot/97-toquechef-serial.sh /data/local/tmp/97-toquechef-serial.sh
adb shell su -c 'cp /data/local/tmp/97-toquechef-serial.sh /data/adb/service.d/97-toquechef-serial.sh'
adb shell su -c 'chmod 755 /data/adb/service.d/97-toquechef-serial.sh'
adb shell su -c '/data/adb/magisk/busybox setsid sh /data/adb/service.d/97-toquechef-serial.sh >/dev/null 2>&1 </dev/null &'
```

Vérification :

```sh
adb shell su -c 'ls -lZ /data/data/app.toquechef/files/serial.*'
adb shell su -c 'cat /data/local/tmp/toquechef-serial.log'
```

### Contrôle du pont

Le script n'a **pas** de superviseur permanent : il démarre le pont puis se termine.
Un processus root qui tourne indéfiniment dans `service.d` retarde le boot et l'ADB
Wi-Fi. L'application appelle directement `stop` avant l'appli d'origine et `start` au
retour ; les deux commandes sont aussi disponibles à la main :

```sh
adb shell su -c 'sh /data/adb/service.d/97-toquechef-serial.sh stop'
adb shell su -c 'sh /data/adb/service.d/97-toquechef-serial.sh start'
adb shell su -c 'sh /data/adb/service.d/97-toquechef-serial.sh status'
```

`stop` tue les pompes, retire les FIFO et pose `/data/adb/toquechef-serial.disabled` : au
prochain boot, le pont ne reprend pas le port, ce qui laisse le moteur à l'appli
d'origine. `start` efface ce drapeau et remet le pont. L'application ToqueChef utilise ce
contrôle avant d'ouvrir l'appli d'origine et au retour.

Après suppression/restauration, `restore.sh` appelle `stop`, tue les pompes, retire les
FIFO **et supprime `97-toquechef-serial.sh`** pour une restauration permanente. Une
réinstallation par `tools/install-robot.sh` réinstalle le pont et le démarre.

## Anciens scripts root retirés

Les fichiers suivants ont été installés par les versions précédentes de ToqueChef, puis
retirés lors du nettoyage 0.6.2 :

```text
/data/adb/service.d/99-toquechef-root.sh
/data/adb/post-fs-data.d/99-toquechef-root-reset.sh
/data/data/app.toquechef/files/root-boot-ok
```

Effet de l'ancien `99-toquechef-root.sh` :

- réécrivait la politique Magisk de l'UID de ToqueChef en `allow` à chaque démarrage ;
- déposait le témoin `root-boot-ok` pour autoriser les appels root automatiques.

Effet de l'ancien `99-toquechef-root-reset.sh` :

- supprimait ce témoin avant le lancement de l'interface.

Ces scripts ne sont plus installés par ToqueChef. La commande de suppression est :

```sh
adb shell su -c 'rm -f /data/adb/service.d/99-toquechef-root.sh'
adb shell su -c 'rm -f /data/adb/post-fs-data.d/99-toquechef-root-reset.sh'
adb shell su -c 'rm -f /data/data/app.toquechef/files/root-boot-ok'
```

## Ce que ToqueChef ne fait plus

- Il n'écrit plus dans `/data/adb/service.d` ni `/data/adb/post-fs-data.d`.
- Il ne réécrit plus la politique Magisk.
- Il n'installe plus de busybox.
- Il ne masque plus d'application système.
- Il ne propose plus de bouton **Démarrage ADB** ni **Masquer l'appli de test**.

Le root reste utilisé par la base moteur de cette version, comme dans l'upstream. Le
script ADB manuel ne change pas cette architecture.

Après ce nettoyage, Magisk peut redemander l'autorisation de ToqueChef au démarrage : la
politique Magisk n'est pas persistante avec la configuration actuelle. Ce n'est pas
contourné par un nouveau script ; on peut l'accorder manuellement dans Magisk, ou
traiter le sujet avec le transport série natif dans un chantier séparé.
