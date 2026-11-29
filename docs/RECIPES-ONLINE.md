# Recettes en ligne — monsieur-cuisine.com

Ce document décrit la source des recettes du site, comment ToqueChef les récupère et ce qui
n’est **pas** disponible. La page
[`/fr/rechercher`](https://www.monsieur-cuisine.com/fr/rechercher) est une application
Vue : elle n’expose ni JSON statique, ni CSV, ni ZIP. Les données passent par une API
publique, sans compte.

## API

Base : `https://mc-api.tecpal.com`

En-têtes utiles :

```http
Accept: application/json
Accept-Language: fr-FR
device-type: web
```

`device-type: web` fait renvoyer le nom des ingrédients et le libellé des étapes.
Aucune clé, aucun cookie, aucun jeton n’est nécessaire pour les recettes publiques.

### Catalogue complet

```http
GET /api/v2/recipes/page/{page}/size/100
    ?filters[deviceTypes][]=MC2.0
    &filters[source][]=official
```

- `size/100` : 100 résumés par page.
- `source=official` : recettes officielles ; `member` : communauté ; filtre absent :
  les deux.
- `deviceTypes=MC2.0` : appareil ciblé (Monsieur Cuisine connect).
- Réponse : `data.total`, `data.totalPage`, `data.recipes[]`.
- Chaque entrée contient `id`, `lastUpdated`, `name`, `author`, `rating`,
  `totalRating`, `source`, `thumbnail`.

### Fiche complète

```http
GET /api/v2/recipes/{id}
```

Réponse : `data.recipe`, avec `servingSizes[]`, `ingredients[]`, `steps[]`,
`deviceSetting.settings[]` (mode, poids, durée, température, vitesse, sens inverse),
`thumbnail` / `detailsImage`.

### Recherche du site

La page `/fr/rechercher` utilise :

```http
GET /api/v1/recipes/search/page/{page}
    ?q=...
    &filters[deviceTypes][]=MC2.0
    &filters[source][]=official
```

- pagination **fixe de 20** par page ; `size`, `pageSize` et `limit` sont refusés
  (HTTP 422) ;
- l’enveloppe est la même que le catalogue (`data.recipes`, `data.total`,
  `data.totalPage`) ;
- le détail se lit toujours sur `/api/v2/recipes/{id}`.

Pour un import complet, ToqueChef utilise donc `/api/v2/.../size/100` (17 pages pour
1 667 recettes) plutôt que la recherche paginée à 20.

## Volumes constatés

| Périmètre | Total |
|---|---:|
| Officielles MC2.0 | 1 667 |
| Communauté MC2.0 | 105 |
| Toutes les MC2.0 | 1 772 |
| Toutes les recettes du site, tous appareils | 4 102 |

La page de recherche affiche par défaut les 4 102 recettes, y compris des recettes
MC3.0. ToqueChef ne garde que les MC2.0.

## Structure et conversion

La structure est identique à celle déjà lue par ToqueChef dans
[`McOnline.kt`](../core/src/main/kotlin/app/toquechef/core/recipes/McOnline.kt) :

- liste → `data.recipes` ;
- fiche → `data.recipe` ;
- réglages machine → `servingSizes[].steps[].deviceSetting.settings[]` ;
- balance → `mode = "scale"`, `weight` en grammes ;
- photos → URL CDN `thumbnail.landscape` / `detailsImage.landscape`.

Aucun HTML n’est scrapé. Le sitemap WordPress ne contient que des URL de pages, pas les
fiches ; il n’est pas utilisé.

## Import dans ToqueChef

`OnlineSync` télécharge le catalogue, les fiches nouvelles ou modifiées, puis les photos
manquantes. Il reprend après une interruption et espace les requêtes.

- Par défaut : **recettes officielles MC2.0** (1 667).
- Réglages › Recettes Lidl › **Inclure les recettes de la communauté** : ajoute les 105
  recettes communautaires MC2.0 (1 772 au total).
- Les recettes communautaires sont marquées `COMMUNITY` dans le modèle ; leurs réglages
  machine restent à vérifier (`needsReview`) et passent par les règles de sécurité.
- Désactiver l’option retire les recettes communautaires au sync suivant, car le
  catalogue local reste le miroir de la source.

## Formats téléchargeables

Il n’existe **pas** de ZIP, CSV ou JSON global officiel. Le site ne propose que :

- les réponses JSON de l’API (par page et par fiche) ;
- les images sur le CDN ;
- un sitemap XML de pages, sans données de recette.

ToqueChef stocke les recettes dans sa base SQLite locale ; ce n’est pas un export public.
Un export ZIP/JSON autonome serait un développement séparé, non couvert ici.

## Limites et précautions

- API publique non documentée : elle peut changer sans préavis. Le parser tolère les
  champs absents et ignore les recettes illisibles.
- Respecter le débit : ToqueChef espace les requêtes (300 ms pour la liste, 250 ms pour les
  fiches) et reprend après HTTP 429/5xx.
- Les recettes communautaires ne sont pas éditorialisées par Lidl ; ne pas lancer leurs
  réglages machine sans vérification.
- La page `/fr/rechercher` n’est pas une source de données : c’est l’interface de l’API.
