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

Les cartes de l'accueil portent leurs visuels en WebP, tous affichés **au bord de la carte** comme
les photos de programmes. Aucun n'est détouré : ce sont des scènes pleines, ou pour Cuisson manuelle
un recadrage de l'écran.

| Fichier | Carte | Source | Licence |
|---|---|---|---|
| `menus/recipes.webp` | Recettes | Gemini, fournie par le propriétaire | — |
| `menus/manual.webp` | Cuisson manuelle | Capture de l'écran Cuisson manuelle de ToqueChef | — |
| `menus/programs.webp` | Programmes | Fournie par le propriétaire | — |
| `menus/scale.webp` | Balance | Fournie par le propriétaire | — |

Aucune image ne provient de Lidl. Recettes est une scène recadrée en 4:5 ; Programmes et Balance
sont ré-encodées en 512 × 512 (qualité ajustée pour rester sous 60 Ko) ; Cuisson manuelle est un
recadrage de l'écran (molette centrale entière, molettes gauche et droite partielles), avec la barre
du haut neutralisée.

**Réglages n'a pas de photo**, volontairement : aucune photographie ne peut signifier « Réglages ».
La carte porte une grande icône, cadrée dans la même zone que les photos. Les **favoris** n'ont plus
de carte d'accueil : ils restent un onglet de l'écran Recettes, où l'étoile d'une recette les gère.

Budget : `DesignTest.decorativeAssetBudgetAndCredits` impose 60 Ko par image et 260 Ko au total.

## Photos des programmes automatiques

Quatre photos illustrent les cartes de programmes, plus une pour la carte « Programmes » de
l'accueil. Elles sont **fournies par le propriétaire du projet** et ont été **générées par IA**
(Gemini pour la carte Programmes, Meta AI pour les quatre programmes). Elles ne proviennent donc
d'aucune banque d'images et ne portent aucune licence tierce : aucun crédit externe n'est à porter.

Toutes ont été ramenées à 512 × 512 en WebP ; la qualité a été réglée image par image pour rester
sous 60 Ko.

Les cinq visuels de guide (`programs/*-pipeline.webp`) ont en plus leur **fond blanc retiré** :
ils sont livrés en WebP avec canal alpha, les blancs internes (évents du panier, reflets, riz)
restant opaques et l'ombre de pose conservée.

| Fichier | Sujet | Origine |
|---|---|---|
| `menus/programs.webp` | carte Programmes de l'accueil | Gemini, fournie par le propriétaire |
| `programs/knead.webp` | Pétrir | Meta AI, fournie par le propriétaire |
| `programs/steam.webp` | Cuisson vapeur | Meta AI, fournie par le propriétaire |
| `programs/saute.webp` | Rissoler | Meta AI, fournie par le propriétaire |
| `programs/rice.webp` | Riz | Meta AI, fournie par le propriétaire |
| `programs/eggs-pipeline.webp` | Œufs (guide) | Fournie par le propriétaire du projet | — |
| `programs/eggs.webp` | Œufs | [Boiled eggs on a white plate.jpg](https://commons.wikimedia.org/wiki/File:Boiled_eggs_on_a_white_plate.jpg) | CC0 1.0 |
| `programs/knead.webp` | Pétrir | Fournie par le propriétaire du projet | — |
| `programs/steam.webp` | Cuisson vapeur | Fournie par le propriétaire du projet | — |
| `programs/saute.webp` | Rissoler | Fournie par le propriétaire du projet | — |
| `programs/rice.webp` | Riz | Fournie par le propriétaire du projet | — |
| `programs/knead-pipeline.webp` | Pétrir (guide) | Fournie par le propriétaire du projet | — |
| `programs/steam-pipeline.webp` | Cuisson vapeur (guide) | Fournie par le propriétaire du projet | — |
| `programs/saute-pipeline.webp` | Rissoler (guide) | Fournie par le propriétaire du projet | — |
| `programs/rice-pipeline.webp` | Riz (guide) | Fournie par le propriétaire du projet | — |

## Fonds d'exécution

Photo plein écran derrière la carte de cuisson, 1024 × 600.

| Fichier | Sujet | Source | Licence |
|---|---|---|---|
| `backgrounds/browning.webp` | Rissolage (fond) | Fournie par le propriétaire du projet | — |
| `backgrounds/browning_1024x600.webp` | Rissolage (fond 1024 × 600) | Fournie par le propriétaire du projet | — |
| `backgrounds/kneading_1024x600.webp` | Pétrir (fond) | Fournie par le propriétaire du projet | — |
| `backgrounds/mixing_bowl_1024x600.webp` | Pétrir : bol et ingrédients (fond) | Fournie par le propriétaire du projet | — |
| `backgrounds/rice_1024x600.webp` | Riz (fond) | Fournie par le propriétaire du projet | — |
| `backgrounds/eggs_1024x600.webp` | Œufs (fond) | Fournie par le propriétaire du projet | — |

## Icônes

| Fichiers | Source | Licence |
|---|---|---|
| `res/drawable/ic_back.xml`, `ic_home.xml`, `ic_star.xml`, `ic_star_filled.xml` | [Material Symbols](https://fonts.google.com/icons), style *outlined filled*, normalisés sur grille 24 | Apache 2.0 |
| Tous les autres pictogrammes | dessins du projet (`Icon.kt`) | — |


## Miniatures de plats (tuiles de configuration)

Neuf photographies carrées de 256 px illustrent les tuiles de choix des programmes. Elles viennent
de Wikimedia Commons, recadrées au centre, redimensionnées en 256 × 256 et ré-encodées en WebP
(qualité 80) ; chacune pèse moins de 25 Ko. Aucune image ne provient de Lidl.

| Fichier | Sujet | Source | Auteur | Licence |
|---|---|---|---|---|
| `foods/legumes.webp` | Légumes | [Vegetable platter including carrots broccoli cauliflower.jpg](https://commons.wikimedia.org/wiki/File:Vegetable_platter_including_carrots_broccoli_cauliflower.jpg) | Tomwsulcer | CC0 1.0 |
| `foods/poisson.webp` | Poisson | [Raw salmon fillets.jpg](https://commons.wikimedia.org/wiki/File:Raw_salmon_fillets.jpg) | FULVIO_TOGNON | CC0 1.0 |
| `foods/viande.webp` | Viande | [Beef steak (8718075995).jpg](https://commons.wikimedia.org/wiki/File:Beef_steak_(8718075995).jpg) | pelican (Tokyo) | CC BY-SA 2.0 |
| `foods/viande-hachee.webp` | Viande hachée | [Minced meat.jpg](https://commons.wikimedia.org/wiki/File:Minced_meat.jpg) | Erwin | CC0 1.0 |
| `foods/oignons.webp` | Oignons | [Mixed onions.jpg](https://commons.wikimedia.org/wiki/File:Mixed_onions.jpg) | Colin | CC BY-SA 3.0 |
| `foods/pizza.webp` | Pizza | [Margherita pizza on plate.jpg](https://commons.wikimedia.org/wiki/File:Margherita_pizza_on_plate.jpg) | Shisma | CC BY 4.0 |
| `foods/napoli.webp` | Pizza napolitaine | [Pizza Napoletana (33247617972).jpg](https://commons.wikimedia.org/wiki/File:Pizza_Napoletana_(33247617972).jpg) | Thomas | CC BY 2.0 |
| `foods/pain.webp` | Pain | [Baguette mie.jpg](https://commons.wikimedia.org/wiki/File:Baguette_mie.jpg) | Popo le Chien | CC BY-SA 4.0 |
| `foods/battue.webp` | Pâte battue | [Batter for pancakes.jpg](https://commons.wikimedia.org/wiki/File:Batter_for_pancakes.jpg) | Drywontonmee (en.wikipedia) | CC BY 2.5 |
| `foods/oeuf-coque.webp` | Œuf à la coque | [Soft boiled egg cut in half in Japan (2024)](https://commons.wikimedia.org/wiki/File:Soft_boiled_egg_cut_in_half_in_Japan_-_2024_July_9.jpeg) | Nesnad | CC BY 4.0 |
| `foods/oeuf-mollet.webp` | Œuf mollet | [Soft boiled egg with black lava salt from hawaii.jpg](https://commons.wikimedia.org/wiki/File:Soft_boiled_egg_with_black_lava_salt_from_hawaii.jpg) | Hannnnemannnn | CC BY-SA 3.0 |
| `foods/oeuf-dur.webp` | Œuf dur | [Boiled Egg - Crossection.jpg](https://commons.wikimedia.org/wiki/File:Boiled_Egg_-_Crossection.jpg) | Ramesh NG | CC BY-SA 2.0 |

## Bol du médaillon de pesée

| Fichier | Usage | Source | Licence |
|---|---|---|---|
| `accessories/mixing_bowl_512.webp` | Bol du médaillon, page Balance et recettes | Fournie par le propriétaire du projet | — |
