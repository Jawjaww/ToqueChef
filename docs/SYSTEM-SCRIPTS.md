# Scripts système du robot

Ce document décrit les scripts réellement présents sur le robot, leur effet, leur
désactivation et leur suppression. Il distingue les outils **manuels de développement**
des scripts que Toque installait auparavant.

## État après le nettoyage 0.6.2

Toque **n'installe plus aucun script** dans `/data/adb`.

Le seul script Toque restant est un outil de développement installé manuellement :

```text
/data/adb/service.d/99-toque-adb.sh
```

Il n'est pas créé, modifié ni supprimé par l'application.

## 99-toque-adb.sh — ADB TCP 5555

Contenu exact :

```sh
#!/system/bin/sh
# ADB Wi-Fi au démarrage — outil de développement, hors Toque.
# Installé manuellement dans /data/adb/service.d/ ; Toque ne le gère pas.
setprop persist.adb.tcp.port 5555

i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 120 ]; do
  sleep 2
  i=$((i + 1))
done

sleep 3
setprop service.adb.tcp.port 5555
setprop ctl.restart adbd
```

Effet :

- `persist.adb.tcp.port=5555` : le port est demandé pour les démarrages suivants ;
- le script attend `sys.boot_completed=1` au lieu d'un délai fixe ;
- après 3 secondes de marge, il applique `service.adb.tcp.port=5555` et redémarre
  `adbd` pour que le port soit réellement en écoute.

Ce script s'exécute en **root** au démarrage, via Magisk. Il ouvre un accès ADB sur le
réseau local. À utiliser uniquement sur un réseau de confiance.

### Installation manuelle

```sh
adb push tools/robot/99-toque-adb.sh /data/local/tmp/99-toque-adb.sh
adb shell su -c 'mkdir -p /data/adb/service.d'
adb shell su -c 'cp /data/local/tmp/99-toque-adb.sh /data/adb/service.d/99-toque-adb.sh'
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
adb connect <ip-du-robot>:5555
```

### Désactivation temporaire

Renommer le fichier pour que Magisk ne l'exécute plus :

```sh
adb shell su -c 'mv /data/adb/service.d/99-toque-adb.sh /data/adb/service.d/99-toque-adb.sh.disabled'
```

`chmod -x` fonctionne aussi, mais le renommage est plus explicite.

### Suppression

```sh
adb shell su -c 'rm -f /data/adb/service.d/99-toque-adb.sh'
adb shell su -c 'setprop persist.adb.tcp.port ""'
adb shell su -c 'setprop service.adb.tcp.port ""'
```

Après suppression, ADB Wi-Fi n'est plus disponible au démarrage. On peut le réactiver
ponctuellement par USB avec `adb tcpip 5555`, ou réinstaller le script.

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
