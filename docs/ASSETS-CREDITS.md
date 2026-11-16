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

Quatre photographies **détourées** (fond transparent) illustrent les cartes du carrelage d'accueil.
Elles sont conservées en WebP avec canal alpha, dans un carré de 512 px.

| Fichier | Carte | Source | Licence |
|---|---|---|---|
| `menus/recipes.webp` | Recettes | [5aday salad.png](https://commons.wikimedia.org/wiki/File:5aday_salad.png) — National Cancer Institute | Domaine public |
| `menus/manual.webp` | Cuisson manuelle | [Bataattivuoka.png](https://commons.wikimedia.org/wiki/File:Bataattivuoka.png) | CC BY-SA 4.0 |
| `menus/programs.webp` | Programmes | [Apricot pie.png](https://commons.wikimedia.org/wiki/File:Apricot_pie.png) | CC BY 4.0 |
| `menus/scale.webp` | Balance | « alessi kitchen scales », Openverse/Flickr | CC BY |

Aucune image ne provient de Lidl. La photo de la balance a été détourée ici (le fond blanc a été
retiré par propagation depuis les bords) ; les trois autres sont des PNG déjà détourés, seulement
recadrés et ré-encodés.

**Favoris et Réglages n'ont pas de photo**, volontairement : aucune photographie libre détourée ne
peut signifier « Favoris » ni « Réglages » — les recherches ne renvoyaient que des sujets hors
propos (plaque de signalisation, appareil photo). Ces deux cartes portent une grande icône, cadrée
dans la même zone que les photos.

Budget : `DesignTest.decorativeAssetBudgetAndCredits` impose 60 Ko par image et 260 Ko au total.

## Photos des programmes automatiques

Quatre photos illustrent les cartes de programmes, plus une pour la carte « Programmes » de
l'accueil. Elles sont **fournies par le propriétaire du projet** et ont été **générées par IA**
(Gemini pour la carte Programmes, Meta AI pour les quatre programmes). Elles ne proviennent donc
d'aucune banque d'images et ne portent aucune licence tierce : aucun crédit externe n'est à porter.

Toutes ont été ramenées à 512 × 512 en WebP ; la qualité a été réglée image par image pour rester
sous 60 Ko.

| Fichier | Sujet | Origine |
|---|---|---|
| `menus/programs.webp` | carte Programmes de l'accueil | Gemini, fournie par le propriétaire |
| `programs/knead.webp` | Pétrir | Meta AI, fournie par le propriétaire |
| `programs/steam.webp` | Cuisson vapeur | Meta AI, fournie par le propriétaire |
| `programs/saute.webp` | Sauter | Meta AI, fournie par le propriétaire |
| `programs/rice.webp` | Riz | Meta AI, fournie par le propriétaire |
| `programs/eggs-pipeline.webp` | Œufs (guide) | Fournie par le propriétaire du projet | — |
| `programs/eggs.webp` | Œufs | [Boiled eggs on a white plate.jpg](https://commons.wikimedia.org/wiki/File:Boiled_eggs_on_a_white_plate.jpg) | CC0 1.0 |
| `programs/knead.webp` | Pétrir | Fournie par le propriétaire du projet | — |
| `programs/steam.webp` | Cuisson vapeur | Fournie par le propriétaire du projet | — |
| `programs/saute.webp` | Sauter | Fournie par le propriétaire du projet | — |
| `programs/rice.webp` | Riz | Fournie par le propriétaire du projet | — |
| `programs/knead-pipeline.webp` | Pétrir (guide) | Fournie par le propriétaire du projet | — |
| `programs/steam-pipeline.webp` | Cuisson vapeur (guide) | Fournie par le propriétaire du projet | — |
| `programs/saute-pipeline.webp` | Sauter (guide) | Fournie par le propriétaire du projet | — |
| `programs/rice-pipeline.webp` | Riz (guide) | Fournie par le propriétaire du projet | — |

## Icônes

| Fichier | Source | Licence |
|---|---|---|
| `res/drawable/ic_back.xml` | [Material Symbols](https://fonts.google.com/icons) — « arrow_back » | Apache 2.0 |
| `res/drawable/ic_home.xml` | [Material Symbols](https://fonts.google.com/icons) — « home » | Apache 2.0 |

Tracés embarqués dans l'APK, teintés à l'exécution avec la couleur d'accent : aucun téléchargement,
aucun cache, l'application reste autonome hors ligne.
