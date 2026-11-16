# Icônes : le dessin maison

Toutes les icônes de Toque sont **dessinées pour le projet**, sous forme de *vector drawables*
Android (`app/src/main/res/drawable/ic_*.xml`). Aucune icône tierce n'est utilisée, donc aucune
licence à respecter : les fichiers sont notre propriété.

## Pourquoi des formes pleines

Les premières icônes étaient **dessinées au trait fin** dans une grille de 24 unités, mise à
l'échelle de la vue. À 30 px, l'échelle vaut 1,25 : un trait de 2 px tombe alors sur 2,5 pixels,
donc **entièrement dans l'anti-aliasing** — d'où l'aspect flou, « comme une image zoomée ».
Une forme **pleine** n'a que son contour qui s'adoucit : elle reste nette à toutes les tailles.

## Règles

| Règle | Valeur |
|---|---|
| Grille | 24 × 24 unités, contenu utile entre 2 et 22 |
| Style | formes pleines (`fillColor`), **jamais de `strokeColor`** |
| Épaisseur optique | 2 unités pour les barres, 1,5 minimum pour les jours |
| Angles | rayon ≤ 1,5 pour les formes arrondies |
| Couleur | noir `#FF000000` dans le fichier, **teinté à l'exécution** (`Ui.ACCENT`) |
| Tailles | 24, 32, 36, 40, 48 — jamais de valeur impaire |

Le test `DesignTest.iconsAreFilledVectors` **fait échouer le build** si un fichier d'icône contient
un trait, n'utilise pas la grille 24 ou trahit une icône tierce.

## Ajouter une icône

1. Dessiner sur la grille 24, en aplats.
2. Créer `app/src/main/res/drawable/ic_<nom>.xml` sur le modèle des existantes.
3. Ajouter le genre dans `Icon.Kind` et la correspondance dans `Icon.VECTOR_IDS`.
4. Relire au zoom ×4 avant d'accepter.
