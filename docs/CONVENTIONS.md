# Conventions de code — ce qu'on tient, ce qu'on retarde

Ce document existe pour que les décisions « on verra plus tard » ne soient pas oubliées :
elles sont écrites ici, avec leur raison. À lire avant de faire une refactorisation « au grand
clean » — ce projet ne en fait pas.

## Le principe : on découpe quand on touche

Pas de projet de refactorisation de deux semaines. La règle :

> **Quand on modifie un fichier, on en sort le morceau qui n'a rien à faire dans celui-ci.**
> Petit à petit, sans récrire le reste « au passage ».

Exemple : le jour où il faut changer l'affichage du poids dans `CookScreen`, on sort ce morceau
dans son propre fichier ; le reste attend la prochaine fois qui le touchera.

## Dettes connues (à traiter au fil de l'eau)

Listé ici pour qu'il reste visible ; chaque ligne se raye quand elle est traitée.

| Dette | Où | Quand la traiter |
|---|---|---|
| Fichiers très gros (`CookScreen` ~1 460 l., `MainActivity` ~1 160 l., `Components` ~1 120 l.) | `app/.../ui` | Quand on touche le fichier concerné |
| `DrawAllocation` : allocations dans `onDraw` (7 avertissements lint) | `Components.kt`, `Icon.kt`, `KnobFocusOverlay.kt`, `NeonArrow.kt` | Quand on touche un de ces dessins, ou si une jank se manifeste |
| `ClickableViewAccessibility` : `onTouch` sans `performClick` (9 avertissements) | vues cliquables custom | Basse priorité : tablette de cuisine, pas de lecteur d'écran |
| `catch (Throwable)` larges | voir la règle ci-dessous | Audit uniquement si une zone pose problème |

## Les `catch (Throwable)` : où le filet est bon, où il est mal vu

- **Aux frontières** (réseau, port série, crash handler, transports) : le filet large est
  **voulu** — un plantage ne doit pas couper une cuisson en cours. On ne resserre pas.
- **Dans la logique métier** (protocole, sécurité, recettes) : une erreur inattendue doit
  **crier**, pas être encaissée dans le silence. Nouveau `catch (Throwable)` dans ce cas :
  à justifier ou à remplacer par un type d'exception précis.

## Le lint : allumé, exceptions une par une

`abortOnError` et `checkReleaseBuilds` sont à `true` : le lint bloque sur les erreurs et tourne
sur les builds release. Les avertissements restent visibles dans `app/build/reports`.

Règles désactivées dans `app/build.gradle.kts`, chacune avec sa raison écrite :

| Règle | Pourquoi |
|---|---|
| `ExpiredTargetSdkVersion`, `OldTargetApi` | target 28 : le robot est un Android 6, c'est la cible |
| `SetTextI18n` | l'i18n passe par `tr()` (clés = phrases françaises), pas par les ressources Android ; `I18nTest` vérifie les trads |
| `ViewConstructor` | les vues custom sont construites en code, jamais gonflées depuis du XML |

**Règle : on ne désactive jamais le lint entier.** Une nouvelle règle qui gêne s'ajoute à cette
liste, une par une, avec sa raison.

## Suppressions `@Suppress` dans le code

Même principe : chaque `@Suppress` porte sa raison en commentaire. Les existantes (volontaires,
documentées) : `ApplySharedPref` dans `Prefs.kt` (commit synchrone voulu), `SdCardPath` dans
`LidlSync.kt` (chemins de l'appli d'origine, lus via root), `CustomX509TrustManager` dans
`ExtraRoots.kt` et `ExtraTls.kt` (racines embarquées en recours, vérification jamais coupée).

## La clé de signature : jamais dans le dépôt

La clé officielle vit uniquement dans les **secrets GitHub** du dépôt
(`TOCHEF_KEYSTORE_B64`, `TOCHEF_STORE_PASSWORD`, `TOCHEF_KEY_PASSWORD`) ; le workflow
« Publish a release » la dépose avant de compiler. Un build local sans clé produit une release
non signée ; le debug utilise la clé de test standard d'Android.

**Règle : aucun fichier de clé (`.p12`, `.jks`, `.keystore`) ni mot de passe de signature ne
revient dans le dépôt**, même « juste pour tester ». Une clé qui a été publique est considérée
compromise : on en génère une nouvelle (et les robots installés avec l'ancienne doivent
réinstaller une fois).