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

## Règle de travail

1. une icône à la fois ;
2. dessin, puis planche de contrôle ;
3. validation visuelle ;
4. intégration ;
5. test `DesignTest.iconsAreFilledVectors` pour les fichiers vectoriels.
