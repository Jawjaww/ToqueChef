# Installer une application Android sur le Monsieur Cuisine Connect (SKMC 1200) depuis macOS

Ce guide décrit la chaîne **macOS** ajoutée au dépôt : sauvegarde des partitions, TWRP, root
Magisk, puis installation de **votre** APK. Il ne contient aucune logique métier, aucun écran et
aucune ressource d'application : uniquement les outils d'installation.

Pour un agent IA, la procédure complète est dans [AGENTS.md](../AGENTS.md) ; ce guide est la
version humaine, pas à pas.

> **Modèle concerné : SKMC 1200 Monsieur Cuisine Connect uniquement.** Le Monsieur Cuisine Smart
> (SKMS 1200) n'est pas concerné. Une erreur peut rendre la tablette du robot inutilisable : lisez
> tout avant de commencer, et ne flashez jamais sans sauvegarde vérifiée.

## 1. Ce que fait la chaîne, et ce qu'elle ne fait pas

Elle sauvegarde `boot` et `recovery`, écrit TWRP, patche le `boot` d'origine avec Magisk, écrit le
`boot` patché, vérifie chaque écriture par relecture, puis installe votre APK avec `adb install -r`.

Elle ne modifie **pas** :

- votre `AndroidManifest.xml`, votre launcher, votre package ou votre interface ;
- vos recettes, programmes ou presets ;
- votre code Android, Gradle ou vos ressources.

Elle ne télécharge **jamais** d'APK : `APP_APK` doit pointer vers le vôtre.

## 2. Prérequis

- Un Mac (Apple silicon ou Intel) avec Internet et [Homebrew](https://brew.sh).
- Python 3.10 ou plus récent et libusb :
  ```
  brew install python libusb
  ```
- `git` (outils en ligne de commande Apple) :
  ```
  xcode-select --install
  ```
- Un câble **USB-A mâle ↔ USB-A mâle** de données. Un câble USB-C ↔ USB-A ne fonctionne **pas** :
  le port du robot est un port device. Sur un Mac sans USB-A, utilisez un **adaptateur USB-C vers
  USB-A femelle** ou un hub USB.
- Un petit tournevis Torx (couvercle de maintenance sous le robot).
- Le robot à portée du Mac, branché sur secteur, et le mot de passe Wi-Fi du domicile (pour la fin).
- Votre APK déjà construit et signé, avec son nom de package (`applicationId`) exact.

Aucun pilote à installer, aucun SP Flash Tool, aucune modification de la sécurité macOS.

## 3. Variables à renseigner

| Variable | Obligatoire | Rôle |
|---|---|---|
| `APP_APK` | pour l'étape `install` | Chemin absolu ou relatif de votre APK. Jamais téléchargé. |
| `APP_PACKAGE` | pour l'étape `install` | Nom de package attendu, par exemple `app.toquechef` pour ce dépôt. Vérifié par `adb shell pm list packages`. |
| `ADB` | non | Chemin d'adb ; sinon le script cherche `$ANDROID_HOME`, `$ANDROID_SDK_ROOT`, `~/Library/Android/sdk/platform-tools/adb`, puis le `PATH`. |

Exemple :

```bash
export APP_APK="$HOME/build/mon-application.apk"
export APP_PACKAGE="app.toquechef"
```

Pour ce dépôt, le package est `app.toquechef` (voir `applicationId` dans `app/build.gradle.kts`).
Remplacez-le seulement si vous installez une variante qui déclare un autre package.

Options utiles du script principal :

| Option | Effet |
|---|---|
| `--work DIR` | Dossier de travail (défaut `~/mc-connect`). |
| `--apk FILE` | Remplace `APP_APK`. |
| `--package NAME` | Remplace `APP_PACKAGE`. |
| `--ip 192.168.1.x` | Passe par adb Wi-Fi (`IP:5555`). |
| `--yes` | Supprime la confirmation interactive d'une étape qui écrit. À utiliser seulement après avoir lu ce que l'étape va écrire. |
| `--download-mode` | Pour `unroot` : restaure les partitions en mode download au lieu de TWRP. |
| `--libusb` | Fait passer mtkclient par libusb au lieu du driver série macOS (secours). |
| `--wait-seconds N` | Attente d'adb (défaut 180 s). |
| `--mtk-timeout N` | Attente du mode download (défaut 1800 s). |

## 4. Téléchargements exacts

`prepare` affiche cette liste **avant** de télécharger. Aucun autre fichier n'est téléchargé.

| Fichier | Source | Vérification |
|---|---|---|
| adb (platform-tools macOS) | <https://dl.google.com/android/repository/platform-tools-latest-darwin.zip> | Aucun checksum (dernière version Google, HTTPS) |
| Magisk v31.0 | <https://github.com/topjohnwu/Magisk/releases/download/v31.0/Magisk-v31.0.apk> | SHA-256 `2c8a488b9a5293e578e95ae4f07e3c57aba4feec4a52ca4dd852a2692d6dd4e8` |
| TWRP `recovery.img` | <https://github.com/EliasKotlyar/Monsieur-Cuisine-Connect-Hack/archive/refs/heads/master.zip> | SHA-256 `fc9ac999fc3b0a6c0cb563f39359084a6fcc211aeb42e7b754990afa4b543d3e`, taille `11452416` octets |
| Scatter `l706_dfbh_v_695scatter.txt` | même ZIP | SHA-256 `13b8260dba9e4efba874c09e35803af43cc69556ba0f1937226240b0ab318364` |
| mtkclient | <https://github.com/bkerler/mtkclient>, tag `v2.1.4.1` | commit `5a863eece86fcaa97cb8325cf747e0aae3c307e4`, puis application de `tools/setup/mtkclient-macos-serial.patch` |
| Packages Python | PyPI, via `tools/setup/mtkclient-requirements.txt` | `pyusb 1.3.1`, `pyserial 3.5`, `pycryptodome 3.24.1`, `pycryptodomex 3.24.1`, `colorama 0.4.6`, hashes SHA-256 épinglés |
| Votre APK | vous | Aucun téléchargement ; son SHA-256 est affiché et consigné |

Le ZIP du dépôt hack est récupéré depuis `master` (branche principale de ce dépôt) : ce sont **ses
contenus** qui sont vérifiés par SHA-256, pas le ZIP lui-même.

## 5. Procédure complète

Toutes les commandes se lancent depuis la racine du dépôt. Le script est
[`tools/setup/mc-connect-macos-install.sh`](../tools/setup/mc-connect-macos-install.sh).

### 5.1 État des lieux

```bash
bash tools/setup/mc-connect-macos-install.sh status
```

Affiche le dossier de travail, les étapes déjà faites, Python, libusb, mtkclient, adb,
`APP_APK` et `APP_PACKAGE`. N'écrit rien sur le robot.

### 5.2 Préparation du Mac

```bash
bash tools/setup/mc-connect-macos-install.sh prepare
```

Télécharge adb, Magisk, TWRP, le scatter, mtkclient et ses dépendances Python, vérifie les
SHA-256 et le commit mtkclient, applique les correctifs série macOS. Ne touche pas au robot.

### 5.3 Sauvegarde de `boot` et `recovery` (mode download)

```bash
bash tools/setup/mc-connect-macos-install.sh backup
```

1. Robot **éteint** par l'interrupteur arrière, sur secteur.
2. Dévisser le couvercle de maintenance (Torx).
3. Brancher le câble USB-A ↔ USB-A sur le port **droit**, marqué **« Android USB »**, et sur le
   Mac. **Jamais l'autre port : il peut détruire la carte.**
4. Lancer la commande, puis allumer le robot dès que mtkclient dit qu'il attend l'appareil.
5. Le script lit `boot` et `recovery` (16 Mio chacun), vérifie l'en-tête `ANDROID!`, la taille, et
   que les deux images diffèrent. Il écrit `~/mc-connect/backup/boot-original.img` et
   `recovery-original.img`, puis les passe en lecture seule.

> Pendant l'attente, mtkclient affiche « Handshake failed, retrying... » environ toutes les
> 10 secondes : c'est normal avec le driver série macOS.

**Sauvegarde = seule voie de retour.** Copiez immédiatement `~/mc-connect/backup/` sur deux
supports différents (clé USB, cloud) et notez les SHA-256 affichés.

### 5.4 Écriture de TWRP dans `boot`

```bash
bash tools/setup/mc-connect-macos-install.sh flash-twrp
```

Le script affiche ce qu'il va écrire (partition, image, SHA-256) puis demande `YES` (ou exige
`--yes`). Il écrit TWRP dans `boot` en mode download et **relit la partition** pour comparer.

Ensuite : robot **éteint**, câble **débranché**, allumé → TWRP apparaît (écran bleu/noir).
La première fois, TWRP demande **Keep System Read only?** : appuyez sur **Keep Read Only**.
Rebrancher le câble une fois TWRP affiché. Allumé avec le câble branché, le robot s'arrête sur un
écran de batterie : éteindre, débrancher, rallumer, rebrancher.

### 5.5 Root Magisk (dans TWRP)

```bash
bash tools/setup/mc-connect-macos-install.sh root
```

Avec TWRP à l'écran et adb en mode `recovery`, l'étape :

1. patche **hors ligne** le `boot` d'origine avec Magisk (aucune écriture de partition) ;
2. ajoute les réglages ADB à `/system/build.prop` ;
3. supprime `/system/recovery-from-boot.p` (sinon le recovery d'origine écraserait TWRP) ;
4. autorise la clé ADB du Mac si `~/.android/adbkey.pub` existe ;
5. récupère `~/mc-connect/boot-magisk.img` et les originaux de `/system` dans
   `~/mc-connect/system-originals/`.

Les originaux de `/system` sont copiés avant modification : conservez-les.

### 5.6 Écriture du `boot` Magisk et de TWRP dans `recovery`

```bash
bash tools/setup/mc-connect-macos-install.sh flash-root
```

Toujours dans TWRP. Le script vérifie d'abord que `recovery` contient bien ce qui est attendu
(original ou TWRP) et que `boot` contient TWRP ou le boot Magisk ; sinon **il n'écrit rien**. Puis :

- `recovery` ← TWRP ;
- `boot` ← `boot-magisk.img` ;
- relecture et comparaison SHA-256 des deux partitions.

Ensuite : éteindre, débrancher, rallumer → l'application d'origine démarre. Rebrancher le câble.

### 5.7 Vérification de Magisk et d'Android

```bash
bash tools/setup/mc-connect-macos-install.sh android
```

Vérifie que Magisk tourne, installe son application si nécessaire, demande d'appuyer sur
**GRANT** (Autoriser) sur l'écran du robot pour `Shell` dans les 10 secondes, puis vérifie que la
partition `boot` correspond bien à `boot-magisk.img`.

### 5.8 Installation de votre APK

```bash
export APP_APK="$HOME/build/mon-application.apk"
export APP_PACKAGE="app.toquechef"
bash tools/setup/mc-connect-macos-install.sh install
```

L'étape :

1. refuse de commencer si `APP_APK` ou `APP_PACKAGE` manque, si l'APK est absent ou si le package
   est invalide ;
2. exécute `adb install -r "$APP_APK"` ;
3. vérifie `adb shell pm list packages` et la présence exacte de `package:$APP_PACKAGE` ;
4. autorise votre package dans Magisk et installe busybox dans `/data/adb/magisk` si nécessaire ;
5. tente de démarrer l'application (`monkey`) et signale un échec sans bloquer, puis
6. consigne `app-package` et le SHA-256 de l'APK dans `~/mc-connect/state.txt`.

Si l'APK s'installe mais que `APP_PACKAGE` ne correspond pas, l'étape s'arrête : corrigez
`APP_PACKAGE` et relancez. Vérifiez le package avec votre build avant de venir.

### 5.9 ADB Wi-Fi (optionnel)

```bash
bash tools/setup/mc-connect-macos-install.sh wifi
```

Le robot doit être sur le Wi-Fi. Ouvrez les réglages Android depuis votre application (ou revenez à
l'application d'origine et touchez l'horloge en haut à droite 5 fois rapidement), connectez le
robot au réseau, puis relancez la commande. Le script active `persist.adb.tcp.port 5555` et vérifie
que `su` répond en root sur `IP:5555`.

Ensuite, le câble n'est plus nécessaire : remettez le couvercle de maintenance.

### 5.10 Mettre à jour l'application par ADB

Une fois `wifi` passé, le robot écoute sur le port 5555 après chaque redémarrage
(`persist.adb.tcp.port 5555`). **L'adresse IP est donnée par le DHCP et change** : ne la codez
pas en dur. Utilisez le script de découverte, qui lit l'IP par USB si le câble est branché, sinon
scanne le /24 du Mac et vérifie le modèle `spm188a` et le paquet `app.toquechef` :

```bash
tools/adb-wifi.sh            # macOS/Linux
tools/adb-wifi.sh --watch    # reconnexion automatique
```

Il affiche la cible `adb`. Ensuite :

```bash
adb -s <ip>:5555 install -r app/build/outputs/apk/release/app-release.apk
adb -s <ip>:5555 shell am start -n app.toquechef/.ui.MainActivity
```

`-s <ip>:5555` évite l'erreur « more than one device/emulator » quand le câble est encore branché.
L'APK doit être signé avec la clé du projet ; sinon `INSTALL_FAILED_UPDATE_INCOMPATIBLE` : reconstruisez
correctement, ou désinstallez l'ancienne version avec l'accord de la personne (ses données sont
effacées). Si ToqueChef a été désactivé par `restore-robot.sh`, faites `adb shell pm enable app.toquechef`
avant de le démarrer. Réglages › Mises à jour suit les versions publiées de ce dépôt
(`Jawjaww/ToqueChef`) et non l'application d'origine : tant qu'aucune version n'est
publiée ici, il ne propose rien. ADB sur 5555 donne accès à tout ordinateur autorisé,
avec un shell root tant que Magisk est installé : réseau domestique uniquement.

## 6. Confirmation avant écriture et codes de sortie

Les étapes `flash-twrp`, `root`, `flash-root` et `unroot` affichent les partitions et les images
concernées, puis :

- en terminal : demandent de taper `YES` ;
- sans terminal : s'arrêtent en **code 3** et demandent de relancer avec `--yes` ;
- toute autre réponse : **rien n'est écrit**, code 3.

Avec `--yes`, la confirmation est considérée comme donnée pour **cette invocation uniquement**.

| Code | Sens |
|---|---|
| `0` | étape terminée et vérifiée |
| `2` | `STOP:` échec signalé : le script s'arrête ; lisez le message et ne poursuivez pas à l'aveugle |
| `3` | action humaine nécessaire, ou confirmation absente ; relancer ensuite |

Lignes `OK:`, `HUMAN:`, `STOP:` : `HUMAN:` est une action réservée à la personne (câble,
interrupteur, écran, autorisation macOS).

## 7. Commandes réellement exécutées sur le robot

| Outil | Usage |
|---|---|
| mtkclient | `backup` : `ro` sur `boot` et `recovery` ; `flash-twrp` : `wo` puis `ro` sur `boot` ; `unroot --download-mode` : `wo` puis `ro` sur `boot` et `recovery`. **Aucun autre accès aux partitions.** |
| adb | `devices`, `connect`, `install -r`, `shell`, `push`, `pull`, `reboot recovery`, `tcpip 5555` |
| adb shell | `pm list packages`, `dumpsys package`, `su -c 'id -u'`, `monkey`, `rm -rf` sur des fichiers temporaires de `/tmp` et `/data/local/tmp` |
| TWRP | `unzip`, `sha256sum`, `stat`, `blockdev`, `dd`, `sync`, `mount`, `chcon`, `magisk --sqlite`, `pm enable/disable`, `am force-stop` |

**Aucun `fastboot`. Aucun SP Flash Tool sur macOS.** Les partitions écrites sont uniquement `boot` et
`recovery` ; l'étape `root` modifie en plus des fichiers de `/system` (`build.prop`, suppression de
`recovery-from-boot.p`).

## 8. Fichiers générés

Dans `~/mc-connect` (modifiable par `--work`) :

```
downloads/                     adb, Magisk, ZIP du dépôt hack
backup/                        boot-original.img, recovery-original.img (16 Mio, lecture seule)
hack/                          recovery.img (TWRP), l706_dfbh_v_695scatter.txt
boot-magisk.img                boot patché Magisk
system-originals/              copies de build.prop, recovery-from-boot.p, adb_keys
mtkclient/                     dépôt, environnement Python, sorties mtkclient
platform-tools/                adb
state.txt                      étapes faites, SHA-256, package installé
setup-log.txt                  journal horodaté
mtk-<étape>-out.txt            sortie détaillée de mtkclient
```

Fichiers temporaires sur le robot : `/tmp/magisk/`, `/tmp/orig/`, `/tmp/boot.img`,
`/tmp/magisk.apk`, `/tmp/adbkey.pub`, `/tmp/twrp-root.sh`, `/tmp/mc-connect-flash/`,
`/data/local/tmp/mc-connect-prepare.sh` et `/data/local/tmp/mc-connect-restore.sh` (les deux
derniers sont supprimés après usage).

## 9. Checklist de sauvegarde

Avant de flasher quoi que ce soit :

- [ ] Le robot est bien un **SKMC 1200 Monsieur Cuisine Connect**.
- [ ] Câble **USB-A mâle ↔ USB-A mâle** ; port **droit « Android USB »** uniquement.
- [ ] `backup` terminé sans `STOP:`.
- [ ] `~/mc-connect/backup/boot-original.img` et `recovery-original.img` font **16 777 216 octets**
      chacun.
- [ ] Les deux fichiers commencent par `ANDROID!` :
      `head -c 8 ~/mc-connect/backup/boot-original.img` → `ANDROID!`.
- [ ] Les SHA-256 sont dans `~/mc-connect/state.txt` et ont été notés.
- [ ] Copie des deux images et de `state.txt` sur **deux supports différents**.
- [ ] `boot-original.img` et `recovery-original.img` ne sont pas identiques.
- [ ] `~/mc-connect` ne sera pas supprimé avant la fin de l'opération.

Après `root`, conservez aussi :

- [ ] `~/mc-connect/boot-magisk.img` et son SHA-256.
- [ ] `~/mc-connect/system-originals/` (originaux de `build.prop`, etc.).

Vérification manuelle :

```bash
shasum -a 256 ~/mc-connect/backup/*.img
ls -l ~/mc-connect/backup/
head -c 8 ~/mc-connect/backup/boot-original.img; echo
```

## 10. Checklist de récupération

| Situation | Action |
|---|---|
| Échec pendant une écriture TWRP | **Ne pas éteindre le robot** : TWRP tourne encore. Relancer la même étape. |
| Écran batterie au démarrage | Éteindre, débrancher le câble, rallumer, rebrancher après le démarrage. |
| TWRP n'apparaît pas après `flash-twrp` | Vérifier câble/port ; `boot` contient TWRP, donc éteindre puis rallumer sans câble. |
| Android ne démarre plus | `unroot --download-mode` : robot éteint, câble branché, lancer la commande, allumer le robot ; le script restaure `boot` et `recovery` d'origine et relit les partitions. |
| Rien ne démarre et le mode download ne répond pas | Vérifier câble, port et adaptateur ; réessayer avec le robot vraiment éteint. En dernier recours, un PC Windows avec SP Flash Tool peut réécrire `boot` et `recovery` à partir des sauvegardes (Download Only, uniquement ces deux partitions). |
| L'application ne pilote pas la machine | `tools/restore-robot.sh --package "$APP_PACKAGE"` pour rendre la main à l'application d'origine, puis vérifier Magisk/busybox. |
| Magisk a refusé l'application | Relancer `install` (il réautorise le package), ou Magisk › Superuser › autoriser. |
| Le robot répond mais l'application est bloquée | `adb shell am force-stop "$APP_PACKAGE"`, puis relancer. |

Avant `unroot`, exécutez :

```bash
bash tools/restore-robot.sh --package "$APP_PACKAGE"
```

ou, pour la retirer complètement (données effacées) :

```bash
bash tools/restore-robot.sh --package "$APP_PACKAGE" --uninstall
```

`restore-robot.sh` vérifie d'abord que l'application d'origine `de.silpion.mc2` est bien présente,
puis la réactive, réactive ses composants `HardwareMachineService`, arrête et désactive votre
application, et redémarre le robot. Si votre application n'est plus installée, il réactive quand
même l'application d'origine.

## 11. Désinstallation complète

1. Rendre la main à l'application d'origine :
   `bash tools/restore-robot.sh --package "$APP_PACKAGE" --uninstall`.
2. Restaurer `boot` et `recovery` d'origine :
   `bash tools/setup/mc-connect-macos-install.sh unroot`.
   Si le robot ne démarre plus : `unroot --download-mode`.
3. Vérifier que le robot redémarre sur l'application d'origine, sans TWRP ni root.

Le script `unroot` compare les sauvegardes à celles validées par `backup` avant d'écrire : si elles
ont changé, il s'arrête. Il refuse aussi de continuer s'il ne connaît pas le package de
l'application (ni `APP_PACKAGE`, ni l'état enregistré par `install`) : passez `--package app.toquechef`
dans ce cas.

### 11.1 Revenir à l'appli d'origine sans désinstaller ToqueChef

- Depuis ToqueChef : **Réglages › Outils › Appli d'origine › Revenir**. ToqueChef libère le moteur, ouvre
  l'appli Monsieur Cuisine d'origine et ne s'ouvre plus au démarrage (mode Démo). ToqueChef reste
  installé : relancez-le pour revenir, puis **Réglages › Machine › Machine réelle › Appliquer**.
- Depuis le Mac : `bash tools/restore-robot.sh --package app.toquechef` rend le moteur à
  `de.silpion.mc2` et désactive ToqueChef. Pour le réactiver : `adb shell pm enable app.toquechef`. Pour le
  retirer aussi : ajoutez `--uninstall` (données effacées).
- Faites-le **avant** `unroot` : l'appli d'origine a besoin du root pour reprendre le moteur.

## 12. Dépannage

| Symptôme | Cause probable | Action |
|---|---|---|
| mtkclient attend indéfiniment | Câble USB-C↔A, mauvais port, adaptateur absent, robot déjà allumé | Câble A↔A, port droit, adaptateur USB-C→A ; robot éteint puis allumé pendant l'attente |
| « Handshake failed, retrying... » toutes les 10 s | Normal pendant l'attente du driver série | Allumer le robot une fois |
| mtkclient voit le robot puis « Sync error » / « Failed to upload da » | Correctifs macOS absents, ou robot déjà en mode download | `status` doit dire « mtkclient: v2.1.4.1 + macOS serial fixes » ; sinon `prepare`, puis réessayer avec le robot éteint |
| Écran noir et `/dev/cu.usbmodem…` toujours présent après une étape download | Le robot reste en mode download après une session mtkclient | Éteindre le robot |
| macOS demande « Autoriser l'accessoire à se connecter ? » | Sécurité des accessoires Apple silicon | Cliquer **Autoriser**, puis éteindre et rallumer le robot |
| `prepare` : Python ou libusb manquant | Homebrew | `brew install python libusb`, puis relancer |
| adb ne voit rien dans TWRP | Câble branché avant TWRP | Débrancher/rebrancher après l'apparition de TWRP ; `status` |
| `root` échoue pendant le patch Magisk | Mauvais boot ou sauvegarde corrompue | Rien n'a été flashé ; vérifier `~/mc-connect/backup` et refaire `backup` |
| `flash-root` : « holds something unexpected » | La partition ne contient ni l'original ni TWRP/le boot Magisk | Rien n'a été écrit ; ne pas continuer, vérifier `status` et les sauvegardes |
| `flash-root` : écriture ou relecture différente | Erreur d'écriture sous TWRP | **Ne pas éteindre** ; relancer `flash-root` |
| `android` : `su` ne renvoie rien | Invite Magisk manquée (10 s) | Appuyer sur **GRANT** rapidement ; sinon Magisk › Superuser › Shell › autoriser |
| `install` : `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Signature différente d'une version déjà installée | Désinstaller l'ancienne version (données perdues) avec votre accord, puis réessayer |
| `install` : package absent de `pm list packages` | `APP_PACKAGE` ne correspond pas à l'APK | Corriger `APP_PACKAGE`, relancer `install` |
| Après `wifi`, adb liste le robot deux fois | Le câble est encore branché et `IP:5555` est aussi connecté | `adb disconnect <ip>:5555`, ou débrancher le câble, pour les commandes sans `--ip` |
| L'application n'a pas accès au port série | busybox Magisk ou autorisation Magisk manquante | Relancer `install` ; vérifier `/data/adb/magisk/busybox` |

## 13. Risques et points à vérifier avant de flasher

- **Garantie annulée** et risque de rendre la tablette inutilisable.
- **Port droit uniquement** : l'autre port peut détruire la carte.
- **Câble USB-A mâle ↔ USB-A mâle** de données ; un câble de charge ne suffit pas.
- **Sauvegardes vérifiées et copiées** avant tout flash : sans elles, aucun retour.
- **Scatter et offsets** : `boot` à `0x1d20000`, `recovery` à `0x2d20000`, 16 Mio chacun, région
  `EMMC_USER`. Le scatter est vérifié avant les écritures en mode download ; les écritures depuis
  TWRP vérifient la taille et le contenu attendu de chaque partition.
- **Correctifs série mtkclient** validés par le projet flexbox sur un robot et un Mac (15 novembre
  2026, Apple silicon, SKMC 1200 C3). La chaîne macOS adaptée de **ce dépôt** n'a pas encore été
  rejouée de bout en bout sur un robot : traitez le mode download comme le point à confirmer en
  premier. Si le mode download ne répond pas, le secours Windows avec SP Flash Tool reste possible.
- **ZIP du dépôt hack non épinglé** (branche `master`) : seuls les contenus sont vérifiés.
- **platform-tools** sans checksum (dernière version Google).
- **APK** : vérifiez son package et sa signature avant de venir ; l'APK n'est pas téléchargé par le
  script et son SHA-256 n'est pas comparé à une valeur connue.
- **`--yes`** contourne la confirmation : ne l'utilisez qu'après avoir lu les lignes affichées.
- **ADB Wi-Fi** : reste sur le réseau domestique ; le port 5555 est ouvert au réseau local.

## 14. Provenance

Les outils de cette chaîne sont adaptés de
<https://github.com/flexbox/MrCuisineVibeConnect> (branche `main`, commit de référence
`a26d9d7b7da24cd5d1abba014ef914bb1bdf6cbd`) : script d'orchestration macOS, patch série mtkclient,
dépendances Python épinglées, scripts TWRP, installation et restauration. Les mécanismes de
sauvegarde, de vérification de checksums, de contrôle des partitions et de relecture après écriture
sont conservés.

Adaptations locales, volontaires : nom du script et dossier `~/mc-connect`, APK fourni localement
(`APP_APK`/`APP_PACKAGE`) au lieu d'une release téléchargée, confirmation `YES`/`--yes` avant chaque
écriture, option `--package` pour l'application, et retrait du support Linux. Depuis `a26d9d7`, le
dépôt flexbox n'a ajouté que le support Linux et un autre dossier de travail : aucun correctif
macOS nouveau n'a été manqué.
