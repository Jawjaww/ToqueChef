# Scripts système du robot

Ce document décrit les scripts réellement présents sur le robot, leur effet, leur
désactivation et leur suppression. Il distingue les outils **manuels de développement**
des scripts que Toque installait auparavant.

## État actuel

L'application Toque **n'installe pas de service système**. `tools/install-robot.sh`
installe deux outils de développement dans `/data/adb/service.d/` :

```text
/data/adb/service.d/97-toque-serial.sh   # pont série root, moteur sans su
/data/adb/service.d/99-toque-adb.sh      # ADB Wi-Fi + watchdog
```

Ils ne sont pas créés, modifiés ni supprimés par l'application elle-même.

## 99-toque-adb.sh — ADB TCP 5555

Le script source est [tools/robot/99-toque-adb.sh](../tools/robot/99-toque-adb.sh). Il :

- force `persist.adb.tcp.port=5555` ;
- attend `sys.boot_completed=1`, puis applique `service.adb.tcp.port=5555` et
  redémarre `adbd` ;
- applique `wifi_sleep_policy=2` (la Wi-Fi ne s'endort pas sur secteur) ;
- lance un **watchdog** qui vérifie toutes les 30 s que le port 5555 écoute et
  redémarre `adbd` sinon (PID dans `/data/local/tmp/toque-adb-watchdog.pid`,
  journal dans `/data/local/tmp/toque-adb.log`).

Il s'exécute en **root** au démarrage, via Magisk. Il ouvre un accès ADB sur le réseau
local : réseau de confiance uniquement.

### Installation

Le chemin normal est `tools/install-robot.sh` : il pousse et installe le watchdog en
même temps que l'APK. Manuellement :

```sh
adb push tools/robot/99-toque-adb.sh /data/local/tmp/99-toque-adb.sh
adb shell su -c 'mkdir -p /data/adb/service.d && cp /data/local/tmp/99-toque-adb.sh /data/adb/service.d/99-toque-adb.sh'
adb shell su -c 'chmod 755 /data/adb/service.d/99-toque-adb.sh'
```

Puis redémarrer le robot, ou lancer le script une fois :

```sh
adb shell su -c 'sh /data/adb/service.d/99-toque-adb.sh'
```

### Vérification

```sh
adb shell su -c 'ls -l /data/adb/service.d/99-toque-adb.sh'
adb shell getprop persist.adb.tcp.port
tools/adb-wifi.sh        # trouve l'IP courante (DHCP) et se connecte
adb shell su -c 'cat /data/local/tmp/toque-adb-watchdog.pid'
```

### Désactivation temporaire

Renommer le fichier pour que Magisk ne l'exécute plus :

```sh
adb shell su -c 'mv /data/adb/service.d/99-toque-adb.sh /data/adb/service.d/99-toque-adb.sh.disabled'
```

`chmod -x` fonctionne aussi, mais le renommage est plus explicite.

### Reconnexion automatique du Mac

Le port ADB du robot peut écouter alors que le serveur `adb` du Mac garde un transport
`offline` après un reboot. Un lanceur utilisateur macOS reconnecte automatiquement
(scan DHCP, `adb kill-server` si nécessaire) :

```sh
tools/install-adb-watcher.sh          # installe le LaunchAgent
tools/install-adb-watcher.sh --uninstall
```

Il ne demande pas de droits administrateur et ne lit pas le dépôt (copie dans
`~/Library/Application Support/Toque/`). Il se relance au login et après chaque arrêt.

### Suppression

```sh
adb shell su -c 'rm -f /data/adb/service.d/99-toque-adb.sh'
adb shell su -c 'setprop persist.adb.tcp.port ""'
adb shell su -c 'setprop service.adb.tcp.port ""'
```

Après suppression, ADB Wi-Fi n'est plus disponible au démarrage. On peut le réactiver
ponctuellement par USB avec `adb tcpip 5555`, ou réinstaller le script.

## 97-toque-serial.sh — pont série root

Le script source est [tools/robot/97-toque-serial.sh](../tools/robot/97-toque-serial.sh).
Il s'exécute en root au démarrage (sans `su`, donc sans popup Magisk), force l'arrêt de
l'appli d'origine, configure `/dev/ttyMT0` à 4800 bauds, puis crée deux FIFO dans
`/data/data/app.toque/files/` :

- `serial.in` : Toque écrit vers la base ;
- `serial.out` : la base écrit vers Toque.

Les FIFO reçoivent le contexte SELinux des fichiers de Toque (`app_data_file` avec les
catégories de l'UID), sinon l'application reçoit `EACCES`. Deux `busybox cat` root font
les pompes. L'application ouvre ses propres FIFO : **le moteur ne passe plus par `su`**,
donc la base est disponible dès que l'application est active.

Installation : `tools/install-robot.sh` pousse et démarre le pont. Manuellement :

```sh
adb push tools/robot/97-toque-serial.sh /data/local/tmp/97-toque-serial.sh
adb shell su -c 'cp /data/local/tmp/97-toque-serial.sh /data/adb/service.d/97-toque-serial.sh'
adb shell su -c 'chmod 755 /data/adb/service.d/97-toque-serial.sh'
adb shell su -c '/data/adb/magisk/busybox setsid sh /data/adb/service.d/97-toque-serial.sh >/dev/null 2>&1 </dev/null &'
```

Vérification :

```sh
adb shell su -c 'ls -lZ /data/data/app.toque/files/serial.*'
adb shell su -c 'cat /data/local/tmp/toque-serial.log'
```

### Contrôle du pont

Le script n'a **pas** de superviseur permanent : il démarre le pont puis se termine.
Un processus root qui tourne indéfiniment dans `service.d` retarde le boot et l'ADB
Wi-Fi. L'application appelle directement `stop` avant l'appli d'origine et `start` au
retour ; les deux commandes sont aussi disponibles à la main :

```sh
adb shell su -c 'sh /data/adb/service.d/97-toque-serial.sh stop'
adb shell su -c 'sh /data/adb/service.d/97-toque-serial.sh start'
adb shell su -c 'sh /data/adb/service.d/97-toque-serial.sh status'
```

`stop` tue les pompes, retire les FIFO et pose `/data/adb/toque-serial.disabled` : au
prochain boot, le pont ne reprend pas le port, ce qui laisse le moteur à l'appli
d'origine. `start` efface ce drapeau et remet le pont. L'application Toque utilise ce
contrôle avant d'ouvrir l'appli d'origine et au retour.

Après suppression/restauration, `restore.sh` appelle `stop`, tue les pompes, retire les
FIFO **et supprime `97-toque-serial.sh`** pour une restauration permanente. Une
réinstallation par `tools/install-robot.sh` réinstalle le pont et le démarre.

## Anciens scripts root retirés

Les fichiers suivants ont été installés par les versions précédentes de Toque, puis
retirés lors du nettoyage 0.6.2 :

```text
/data/adb/service.d/99-toque-root.sh
/data/adb/post-fs-data.d/99-toque-root-reset.sh
/data/data/app.toque/files/root-boot-ok
```

Effet de l'ancien `99-toque-root.sh` :

- réécrivait la politique Magisk de l'UID de Toque en `allow` à chaque démarrage ;
- déposait le témoin `root-boot-ok` pour autoriser les appels root automatiques.

Effet de l'ancien `99-toque-root-reset.sh` :

- supprimait ce témoin avant le lancement de l'interface.

Ces scripts ne sont plus installés par Toque. La commande de suppression est :

```sh
adb shell su -c 'rm -f /data/adb/service.d/99-toque-root.sh'
adb shell su -c 'rm -f /data/adb/post-fs-data.d/99-toque-root-reset.sh'
adb shell su -c 'rm -f /data/data/app.toque/files/root-boot-ok'
```

## Ce que Toque ne fait plus

- Il n'écrit plus dans `/data/adb/service.d` ni `/data/adb/post-fs-data.d`.
- Il ne réécrit plus la politique Magisk.
- Il n'installe plus de busybox.
- Il ne masque plus d'application système.
- Il ne propose plus de bouton **Démarrage ADB** ni **Masquer l'appli de test**.

Le root reste utilisé par la base moteur de cette version, comme dans l'upstream. Le
script ADB manuel ne change pas cette architecture.

Après ce nettoyage, Magisk peut redemander l'autorisation de Toque au démarrage : la
politique Magisk n'est pas persistante avec la configuration actuelle. Ce n'est pas
contourné par un nouveau script ; on peut l'accorder manuellement dans Magisk, ou
traiter le sujet avec le transport série natif dans un chantier séparé.
