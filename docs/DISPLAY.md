# Afficher l'application à sa vraie taille

## L'émulateur de la cible

`tools/emulator/mcc-target.sh` démarre un AVD qui imite la machine réelle :

| Caractéristique | Valeur | Pourquoi |
|---|---|---|
| Système | **Android 6.0 (API 23)** | c'est le système du Monsieur Cuisine Connect première version |
| Écran | **1024 × 600**, densité 160 | la cible, 1 unité = 1 pixel |
| Mémoire | **1 Go** | comme la machine |
| Processeurs | **4 cœurs** | comme la machine |
| GPU | logiciel (SwiftShader) | tient la charge d'un Mali-400, pas d'un GPU récent |

AVD : `ToqueMCC6` (image `system-images;android-23;default;arm64-v8a`).
Aucune surcharge `wm size` / `wm density` : tout est dans l'AVD.

Trois couches se ressemblent et se confondent vite. Elles n'ont pas le même rôle.

| Couche | Valeur | Qui la fixe |
|---|---|---|
| **Résolution de l'appareil** | **1024 × 600**, densité 160 | le skin de l'AVD ; c'est la cible, l'application est dessinée pour elle |
| **Fenêtre de l'émulateur** | 1024 × 600 à **100 %** | l'émulateur ; elle doit faire au moins la taille de l'écran |
| **Zoom de fenêtre** | **aucun** | personne : nos scripts n'y touchent plus |

## Le piège à connaître

Une fenêtre **plus petite** que l'écran ne réduit pas l'image : l'émulateur la **recadre**. On voit
alors le coin haut-gauche de l'application, sans le bas ni la droite — exactement l'impression
d'une application rognée. Un `window.scale` inférieur à 1 produit le même effet : la fenêtre
rétrécit, le rendu reste à 100 % et se fait couper.

## Ce qui fait foi

1. **`adb exec-out screencap`** : le tampon d'affichage de l'appareil, sans fenêtre, sans zoom.
   C'est le rendu de l'application, point.
2. La trace `canvas 1024x600 scale 1.0` que l'application écrit au démarrage : elle dit ce que la
   vue a réellement reçu. Si elle affiche `1024x540` ou `scale 0.9`, une barre d'état n'est pas
   masquée et tout rétrécit de 10 %.

## Commandes

```sh
sh tools/emulator/mcc-target.sh   # lance l'AVD en 1024x600, fenêtre à 100 %
sh tools/shots/verify.sh          # contrôle résolution + densité + canevas de l'appli
sh tools/shots/shoot.sh accueil   # capture l'écran courant dans docs/shots/
sh tools/shots/compare.sh ma.png  # compare une capture fournie au tampon réel
```

## La façon fiable de regarder

```sh
sh tools/emulator/view.sh        # fenêtre scrcpy qui met l'écran entier à l'échelle
```

scrcpy reçoit **le tampon d'affichage**, comme `screencap`, et l'ajuste à sa fenêtre : il ne peut
pas recadrer. C'est l'affichage de référence.

## Si ton bureau est trop petit

L'émulateur ne sait pas réduire proprement sa fenêtre. Utilise **scrcpy**, qui met l'écran entier
à l'échelle de la fenêtre au lieu de le recadrer :

```sh
brew install scrcpy
scrcpy --window-width 900 --no-audio
```
