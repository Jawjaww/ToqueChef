# Crédits des images décoratives

## État actuel : aucune image

Le fond photographique flouté (basilic, tomates, poivre) a été **retiré** : l'interface repose
désormais sur un fond ivoire uni (`Ui.BG`). Aucun fichier de `app/src/main/assets/decor/` ne subsiste
et plus aucun bitmap de décor n'est composé au démarrage.

`DesignTest.decorativeAssetBudgetAndCredits` continue de garder ce fichier et le budget : si un jour
des images décoratives sont réintroduites, chacune devra être créditée ici et rester sous 60 Ko
(180 Ko au total, jeu complet de trois images ou aucun).

## Historique (pour mémoire)

Sources vérifiées le 13 novembre 2026 via l'API Wikimedia Commons. Les trois photographies étaient
publiées sous **CC0 1.0 Universal Public Domain Dedication** par leurs auteurs respectifs : aucune
attribution n'était exigée, elle est conservée ici par correction. Aucune image ne provenait de Lidl.

| Ancien fichier | Source d'origine | Auteur | Licence |
|---|---|---|---|
| `basil.webp` | [Sweet basil leaves.jpg](https://commons.wikimedia.org/wiki/File:Sweet_basil_leaves.jpg) | TheTechnician27 | CC0 1.0 |
| `tomatoes.webp` | [Fresh Tomatoes and pepper.jpg](https://commons.wikimedia.org/wiki/File:Fresh_Tomatoes_and_pepper.jpg) | Eunice Ameh | CC0 1.0 |
| `pepper.webp` | [Tellicherry Black Peppercorns.jpg](https://commons.wikimedia.org/wiki/File:Tellicherry_Black_Peppercorns.jpg) | Misterneedlemouse | CC0 1.0 |

Transformation qui avait été appliquée : recadrage centré au format de la zone d'affichage,
redimensionnement à 480 px de large, flou gaussien de rayon 14 cuit dans le fichier, fondu alpha
elliptique cuit dans le fichier, conversion WebP méthode 6. Les photographies étaient dessinées à
65 % d'opacité sous un voile ivoire en dégradé radial.

## Images des menus de l'accueil

Six photographies **détourées** (fond transparent) illustrent les cartes du carrousel d'accueil.
Elles sont conservées en WebP avec canal alpha, redimensionnées dans un carré de 512 px.

| Fichier | Sujet de la carte | Source | Licence |
|---|---|---|---|
| `menus/recipes.webp` | Recettes | [5aday salad.png](https://commons.wikimedia.org/wiki/File:5aday_salad.png) — National Cancer Institute | Domaine public |
| `menus/manual.webp` | Cuisson manuelle | [Bataattivuoka.png](https://commons.wikimedia.org/wiki/File:Bataattivuoka.png) | CC BY-SA 4.0 |
| `menus/programs.webp` | Programmes | [Apricot pie.png](https://commons.wikimedia.org/wiki/File:Apricot_pie.png) | CC BY 4.0 |
| `menus/scale.webp` | Balance | [Bell pepper.png](https://commons.wikimedia.org/wiki/File:Bell_pepper.png) | CC BY-SA 4.0 |
| `menus/favorites.webp` | Favoris | [Avocado.png](https://commons.wikimedia.org/wiki/File:Avocado.png) | CC BY-SA 4.0 |
| `menus/settings.webp` | Réglages | [Basil.png](https://commons.wikimedia.org/wiki/File:Basil.png) | CC BY-SA 3.0 |

Aucune image ne provient de Lidl. La transformation appliquée est un simple recadrage sur le sujet,
une réduction et un ré-encodage WebP : les détourages sont ceux des fichiers d'origine.

Budget : `DesignTest.decorativeAssetBudgetAndCredits` impose 60 Ko par image et 260 Ko pour le jeu
complet de six.
