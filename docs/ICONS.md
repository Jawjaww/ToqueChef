# Icônes

Deux familles, et une seule règle : **ne jamais livrer une icône sans l'avoir regardée**.

## 1. Les pictogrammes du projet (31)

Dessinés au trait dans `Icon.kt`, sur la grille de 24 unités, avec une épaisseur arrondie au pixel
entier pour éviter le flou. C'est le jeu historique, celui qui est validé visuellement.

Le dessin au trait reste imparfait aux petites tailles : un trait de 2 unités vaut 2,5 px à 30 px,
donc il s'adoucit. Toute migration vers un fichier vectoriel doit être faite **une icône à la
fois**, contrôlée sur la planche ci-dessous, pas en série.

## 2. Les icônes de navigation et l'étoile (4)

`res/drawable/ic_back.xml`, `ic_home.xml`, `ic_star.xml`, `ic_star_filled.xml` : tracés
**Material Symbols** (Apache 2.0), normalisés sur la grille 24, teintés à l'exécution. Ce sont les
quatre qui étaient les plus visibles et les plus ratées au trait.

## Contrôle avant livraison

```sh
python3 tools/icons/render.py docs/icon-sheet.png
```

La planche rastérise les fichiers vectoriels à 24, 32 et 40 px, sur fond blanc puis gris. Le
moteur de rendu maison ne sait pas encore lire tous les tracés Material ; il sert surtout aux
prochains dessins maison.

## Redessiner le jeu : la planche à fournir

Une planche **unique**, découpée ensuite automatiquement.

| Caractéristique | Valeur |
|---|---|
| Image | **1024 × 640 px**, PNG |
| Grille | **8 colonnes × 5 rangées** = 40 cases (37 utilisées, 3 libres) |
| Case | **112 × 112 px**, gouttière **16 px**, marge **8 px** |
| Zone de dessin | **96 × 96 px** centrée dans la case (8 px de chaque côté) |
| Fond | blanc ou transparent |
| Couleur | une seule, sombre ou l'accent `#00A651` (teinte appliquée à l'exécution de toute façon) |
| Style | formes pleines, pas de trait fin : c'est ce qui reste net à 30 px |

**Ordre des cases** (gauche → droite, haut → bas), un fichier par case :

| Rang | Cases |
|---|---|
| 1 | back, search, play, pause, stop, thermo, speed, clock |
| 2 | reverse, scale, book, star, star_filled, settings, plus, minus |
| 3 | check, close, knead, steam, flame, bolt, sync, lid |
| 4 | warning, home, whisk, egg, chevron, link, info, pot |
| 5 | timer, blade, menu, chef_hat, wrench, libre, libre, libre |

La planche de référence, avec chaque nom sous son icône, est produite par
`python3 tools/icons/grid.py` dans `docs/icon-grid.png`. Elle n'est **pas versionnée** : c'est un
document de travail régénéré à la demande, pas un écran pour la personne qui cuisine. De même
`docs/icon-sheet.png` et `docs/icons/` sortent des outils et ne sont pas commités.

## Découpe

```sh
python3 tools/icons/slice.py ma-planche.png docs/icons
```

Le script découpe selon la géométrie ci-dessus et nomme chaque fichier `ic_<nom>.png`. Si la
planche est en **SVG** (un fichier par icône, ou un SVG unique), c'est encore mieux : chaque
tracé devient un vector drawable, donc net à toutes les tailles, sans passer par du bitmap.

## Règle de travail

1. une icône à la fois ;
2. dessin, puis planche de contrôle ;
3. validation visuelle ;
4. intégration ;
5. test `DesignTest.iconsAreFilledVectors` pour les fichiers vectoriels.
