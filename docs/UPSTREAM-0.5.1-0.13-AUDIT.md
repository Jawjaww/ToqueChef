# Audit amont v0.5.1 → v0.13.0 et écart du fork

## Méthode

- Base commune : `v0.5.1` (`fd5661b`).
- Fork actuel : `main`, HEAD `054b14a`, 322 commits hors merge depuis `v0.5.1`.
- Amont : `v0.13.0` (`6fc6227`, 28/11/2026), 206 commits hors merge, dont 57 entre `v0.11.0` et `v0.13.0`.
- Les deux parties sont gardées : la table `0.5.1 → 0.11.0` (revue déjà faite) puis la table `0.11.0 → 0.13.0`.
- Chemins moteur : `core/**`, `recipes`, `machine`, `protocol`, `robot`, synchronisation, installation.
- Chemins d’habillage : `app/.../ui`, design, langues, README.
- La catégorie « mixte » est retenue quand un commit touche les deux.
- Les pertinences sont une première passe ; les commits mixtes demandent une revue fichier par fichier.
- Les pertinences de la seconde table tiennent compte de ce que le fork fait **déjà** (voir [Ce que le fork couvre déjà](#ce-que-le-fork-couvre-déjà)).

## Table amont v0.5.1 → v0.11.0

| Commit | Catégorie | Pertinence | Sujet | Stratégie |
|---|---|---|---|---|

| `a09cf03` | mixte | non | Settings: option to invert the bowl sensor | ignorer |
| `45e69e7` | mixte | partiel | Recipes: personal note and adjusted quantities that follow through the steps | port sélectif |
| `8af7e4e` | habillage | non | Standby: dim the screen to a clock after a few idle minutes, like the stock app | ignorer |
| `87bb05a` | moteur | partiel | Recipes: import the "ramp" mode as manual speed stages instead of a manual-only step | port sélectif |
| `25a5cc6` | moteur | partiel | Recipes: carry favourites and notes over to the same recipe from the other source | port sélectif |
| `40d9866` | habillage | non | Settings: drop-down menus show the value just picked | ignorer |
| `8df6e1a` | habillage | partiel | Home: a close button to abandon the recipe in progress | port sélectif |
| `f83f836` | habillage | non | Time: set the clock right after power-on, also with a manually chosen zone | ignorer |
| `43a224b` | habillage | non | Standby: the knob light breathes slowly in white | ignorer |
| `8f34bcb` | habillage | non | Veille : molette en veilleuse fixe plutôt qu'une respiration | ignorer |
| `7fcf4d2` | habillage | non | toque-setup.ps1: don't abort on adb's stderr under Windows PowerShell 5.1 | ignorer |
| `7d7f0b0` | habillage | non | Veille : veilleuse de la molette plus faible (3 au lieu de 8) | ignorer |
| `a59e87f` | habillage | partiel | README: describe standby, recipe notes and quantities, ramp steps, abandoning a recipe, clock at power-on and the bowl sensor option | port sélectif |
| `3ec172b` | moteur | non | 0.5.2-pierok13: updates come from the pierok13 fork's releases | ignorer |
| `10fbed2` | habillage | partiel | Cooking: weighing bell, recipe-end tune, remembered checks, panel layout | port sélectif |
| `2fe6080` | habillage | non | 0.5.3-pierok13 | ignorer |
| `1fa4b6d` | habillage | oui | Updates: trust ISRG Root X1 so the APK download works on Android 6 | cherry-pick/port |
| `253e35e` | habillage | non | 0.5.4-pierok13 | ignorer |
| `f984016` | habillage | non | HTTPS: bundle the newer roots sites are moving to, for every connection | ignorer |
| `1b9d07c` | habillage | partiel | Settings: "Ouvrir l'appli d'origine" no longer cut; recipe count once loaded | port sélectif |
| `956ef7f` | habillage | oui | Updates: trust ISRG Root X1 so the APK download works on Android 6 | cherry-pick/port |
| `b8d404e` | habillage | non | HTTPS: bundle the newer roots sites are moving to, for every connection | ignorer |
| `596b77d` | habillage | non | 0.5.5-pierok13 | ignorer |
| `6d3eca7` | mixte | partiel | Recipes: "Récentes" and "Fréquentes" lists, with shortcuts on the home screen | port sélectif |
| `bebb7c3` | habillage | non | Look: night-blue gradient background, centred home tiles with larger icons | ignorer |
| `d62933a` | habillage | non | Home: no "Toque" title, no subtitle on the manual cooking and settings tiles | ignorer |
| `dc2fe3a` | habillage | non | Home: icon badges at the same height in every tile, text hangs below | ignorer |
| `4980871` | habillage | non | 0.5.6-pierok13 | ignorer |
| `85a6afa` | habillage | non | i18n: drop the English text of the removed manual-cooking subtitle | ignorer |
| `0e9e1a7` | habillage | partiel | Recipe: numeric keypad to adapt a quantity, fractions included | port sélectif |
| `70c721c` | habillage | non | 0.5.7-pierok13 | ignorer |
| `28185ab` | habillage | oui | README: recent and frequent lists, night-blue look, numeric keypad, Android 6 roots | cherry-pick/port |
| `4b449bd` | moteur | non | Upstream: updates from Wuki60's releases again, version left to the maintainer | ignorer |
| `828e7dd` | moteur | non | twrp-root.sh: tolerate unzip error caused by the APK signing block | ignorer |
| `59802ff` | habillage | non | Ajout de la traduction allemande (de.json) | ignorer |
| `b704f38` | habillage | non | Add Spanish translation (es.json) | ignorer |
| `1b93435` | habillage | oui | Rotary knob: recognise the robot's keys, guided setup, reminder on Home | cherry-pick/port |
| `f4de3db` | habillage | non | fix(setup): accept USB device for the wifi step and correct SP Flash Tool download docs | ignorer |
| `e0785b4` | habillage | non | fix(install): make demo mode explicit after install | ignorer |
| `0ed68b9` | habillage | non | fix(setup): keep the wifi step re-runnable and clarify the .rar docs | ignorer |
| `51c8b50` | habillage | non | fix(install): verify the machine mode instead of only printing it | ignorer |
| `2d280c7` | habillage | non | fix(setup): reject a wifi step on a non-Android adb device | ignorer |
| `eef3ccd` | habillage | non | chore(ui): make the badge mode branch exhaustive and tighten the criterion | ignorer |
| `4b3bccd` | habillage | oui | fix(setup): check the flashed boot partition without Magisk's busybox | cherry-pick/port |
| `46398f1` | habillage | non | Translations: German and Spanish for the texts added by the merged PRs | ignorer |
| `3f319ff` | moteur | oui | 0.6.0: install fixes from the reports, docs for every tested robot | cherry-pick/port |
| `78ac82c` | habillage | oui | publish-release.ps1: -Prerelease and -Promote, to test a version before robots are offered it | cherry-pick/port |
| `837e714` | habillage | non | Veille : molette normale, plus légère ou éteinte | ignorer |
| `7d85d74` | mixte | partiel | 0.7.0: my recipes, servings, other languages, cleaning, update alert | port sélectif |
| `1579572` | habillage | non | 0.7.0: fixes from the emulator tour | ignorer |
| `3fa0fa6` | habillage | non | 0.7.0: editor polish from the emulator tour | ignorer |
| `edc449f` | moteur | non | 0.7.0: counted ingredients agree in number when the servings change | ignorer |
| `7b8d9c7` | habillage | non | 0.7.0: warn before changing the number of people | ignorer |
| `9d0c612` | habillage | oui | SKMC 1100 A1: build TWRP around the robot's own kernel (step own-twrp) | cherry-pick/port |
| `eda2478` | moteur | oui | Keep Toque allowed in Magisk after a restart | cherry-pick/port |
| `7b75238` | habillage | non | Manual cooking: the target mark on the ring follows the setting at once | ignorer |
| `24539da` | habillage | oui | Android 6: the press highlight follows the rounded shape of buttons | cherry-pick/port |
| `0269c6e` | habillage | non | Top bar: back and home as round buttons, clock in a chip | ignorer |
| `2eb6bcc` | habillage | partiel | gitignore: keep the recipes source folders visible on Windows and macOS | port sélectif |
| `1678a75` | mixte | partiel | Settings: the recipe sync progress survives leaving the screen | port sélectif |
| `d02af35` | mixte | partiel | Settings: stop button for the recipe sync, sync buttons off while it runs | port sélectif |
| `1ff383f` | mixte | partiel | Manual cooking: heat without stirring (speed 0 with a temperature) | port sélectif |
| `6a46e5f` | mixte | partiel | Heat without stirring: 120 °C at most, always the normal direction | port sélectif |
| `708d132` | habillage | non | Settings: a second press on a drop-down box closes its list | ignorer |
| `07a5d53` | moteur | non | Test: the no-stirring limit is the Steam program's level | ignorer |
| `dd5b78c` | habillage | non | Catalan translation for Toque 0.7 | ignorer |
| `a9e12ca` | mixte | partiel | Let the recipe catalogue follow a chosen language (ca → es-ES) | port sélectif |
| `23b10cd` | moteur | partiel | fix(recipes): support Unicode letters in search and remove artificial catalog limit | port sélectif |
| `a719ddc` | habillage | non | Catalan: name the language file ca.json (the code comes from the file name) | ignorer |
| `decacee` | habillage | oui | 0.7.1: heat without stirring, Catalan, SKMC 1100 A1 install, Magisk and sync fixes | cherry-pick/port |
| `6d5ca1b` | habillage | non | Accent colours, real on/off switches, clock only once set | ignorer |
| `8427574` | habillage | non | Add light/dark theme alongside accent colours | ignorer |
| `1b51ced` | mixte | oui | TEST - Monsieur Cuisine Smart: robot profiles, recipes filtered by robot | cherry-pick/port |
| `406dc8f` | mixte | oui | TEST - Smart: the demo follows the chosen robot, hot-content text, credit | cherry-pick/port |
| `c0c223e` | habillage | oui | TEST - Smart: exact target °C on screen, program cards, Lidl text | cherry-pick/port |
| `7ccc749` | habillage | oui | TEST - Smart: hide the stock-app import, Settings follow the robot change | cherry-pick/port |
| `c5e8c26` | moteur | partiel | fix(recipes): strip apostrophes only between Cyrillic letters to preserve French/Italian elisions | port sélectif |
| `298e33c` | moteur | partiel | fix(core): compute scale stability in software from weight jitter | port sélectif |
| `84f2bfb` | moteur | non | Fall back to the stock DB's dominant language on import | ignorer |
| `c7f5333` | habillage | non | i18n: add Ukrainian translation for Toque 0.7 (uk.json) | ignorer |
| `3a099a9` | habillage | oui | docs(install): add tips for silencing Magisk toasts and clarify Wi-Fi ADB key authentication | cherry-pick/port |
| `e354ccd` | habillage | partiel | Remove the Catalan→Spanish recipe-language hint from Settings | port sélectif |
| `84fc48f` | habillage | partiel | i18n: add translations for Toque 0.7.1 (heat without stirring and sync controls) | port sélectif |
| `c837c0d` | mixte | oui | TEST - Smart: 200 ms frames, base return code and echoes checked | cherry-pick/port |
| `f6d63bb` | moteur | partiel | Recipes from other languages: category names in the recipe language | port sélectif |
| `a1dee8c` | habillage | non | Ukrainian: drop 41 texts that Toque does not use (they came from a fork) | ignorer |
| `6065e19` | moteur | partiel | Scale stability test: allow 2 g, the simulated scale only tends to 500 g | port sélectif |
| `a6e00c4` | moteur | non | Search: Cyrillic apostrophes with an explicit range, compiled once | ignorer |
| `3a85a77` | moteur | oui | 0.8.0: one APK per robot (Connect, Smart), each robot's updater takes its own | cherry-pick/port |
| `855c854` | habillage | oui | Translations: Smart texts and today's settings in German, Spanish, Catalan and Ukrainian | cherry-pick/port |
| `18286b5` | habillage | oui | README and guides: supported robots and how to install each one | cherry-pick/port |
| `0d7be6a` | moteur | oui | Smart APK named Toque-smart-x.y.z.apk: it comes after the Connect's both by upload order and by name | cherry-pick/port |
| `757cfbf` | habillage | oui | AGENTS.md: start by identifying the robot (Connect or Smart) and follow its own procedure | cherry-pick/port |
| `a3b0847` | mixte | partiel | Speed shown when the base does not measure it (issue #10) | port sélectif |
| `998f110` | mixte | oui | toqueapp.org in the robot app: community recipes, optional Toque account | cherry-pick/port |
| `6bcfbb2` | mixte | partiel | 0.8.1: site messages in the app's language, last sync line never in an old language | port sélectif |
| `fc9d0df` | habillage | partiel | README: community recipes and the optional Toque account on toqueapp.org | port sélectif |
| `93d4b7b` | habillage | non | README: introduce the community site toqueapp.org | ignorer |
| `aca4afe` | mixte | partiel | Scale: auto tare on weighing steps, zero when the empty bowl is put back | port sélectif |
| `eead6bc` | mixte | oui | Robot: site photos as banners, Refresh button in Favorites, "Recipes" on the home tile | cherry-pick/port |
| `863067e` | habillage | partiel | 0.8.2: scale texts in German, Spanish, Catalan and Ukrainian; version 16 | port sélectif |
| `6d0c68e` | habillage | non | i18n: refine and humanize Ukrainian translations for Toque 0.8.2 | ignorer |
| `6e9c4d8` | moteur | non | fix(time): skip HTTPS zone lookup until the clock is plausible | ignorer |
| `c46d2fc` | mixte | oui | Chien de garde de la boucle machine | cherry-pick/port |
| `18cda22` | mixte | non | Tell a removed bowl from an open lid | ignorer |
| `0ebac8c` | moteur | oui | Android 6: carrying favourites over to a replaced recipe no longer crashes | cherry-pick/port |
| `52b759b` | moteur | non | Core tests run again when a language file or a text of the app changes | ignorer |
| `cca87e6` | moteur | oui | Setup: recognise the robot, check what each flash wrote, check the install | cherry-pick/port |
| `f6f6405` | mixte | oui | Link to the base: the port check takes 0.2 s instead of 8 | cherry-pick/port |
| `6ea841a` | mixte | partiel | Startup screen: the toque and a turning ring until the base is ready | port sélectif |
| `da55cac` | habillage | non | Manual cooking: no second resume button while paused; the machine bar as a card with even margins | ignorer |
| `795d2fc` | mixte | partiel | Top bar and Home: larger buttons, "Base prête", "--:--" until the clock is set, knob ring colours, hot-bowl warning | port sélectif |
| `d9903bc` | mixte | partiel | Settings ordered by use, readable help texts, larger controls in the recipe editor | port sélectif |
| `72acdbf` | mixte | partiel | Recipe list and recipe page: combined filters, sort, the rotary knob everywhere, ingredients and steps in tabs | port sélectif |
| `2e303e7` | mixte | non | Colours: Home badges filled with the chosen colour, and a colour wheel for any readable accent | ignorer |
| `d329ee6` | mixte | non | Guided cooking: offer the nearest permitted setting for a refused step; show a setting to check in full | ignorer |
| `bdf1984` | mixte | partiel | Guided cooking: kitchen timers, a useful panel for hand steps, end of recipe, stop the recipe | port sélectif |
| `bbeb45f` | habillage | non | Light theme: readable state colours, alert bar and photo badges | ignorer |
| `3ac47c1` | habillage | partiel | feat: weighing history panel, auto-recording and recipe integration for scale | port sélectif |
| `3904076` | habillage | non | Settings: a menu of families on the left, one page at a time | ignorer |
| `527195e` | mixte | oui | Chien de garde : une boucle rattrapée doit pouvoir repiloter | cherry-pick/port |
| `e334fc8` | moteur | oui | macOS install tools: mtkclient serial fixes, TWRP flasher and shell scripts | cherry-pick/port |
| `05514c7` | habillage | non | docs: add dedicated macOS guides and minimal pointers in AGENTS.md and README | ignorer |
| `4b10350` | habillage | non | PR #76 : tare immédiate, historique borné à 50 pesées, texte inutilisé retiré | ignorer |
| `5c093e1` | moteur | non | PR #35 : une seule date plausible (1er janvier 2025) pour l'heure et le fuseau | ignorer |
| `e96e5eb` | habillage | non | Fusion : deux anciennes clés ukrainiennes retirées (renommées par #93) | ignorer |
| `a93af86` | habillage | non | Fusion #89/#90 : accolade manquante dans CookScreen | ignorer |
| `dbdc17d` | habillage | non | 0.9.0: version 17 | ignorer |
| `16443eb` | habillage | oui | README: credits for 0.9.0 (@badrbelhaj1, @phanex, @McSoda, @Locodice67, @julienperrault, @flexbox) | cherry-pick/port |
| `ea466f0` | habillage | non | Settings: a drop-down list opens whole on the screen | ignorer |
| `435ced0` | mixte | oui | Recipe list ready in about a second, stars without a rebuild, automatic sync only when the robot is idle | cherry-pick/port |
| `f84c79d` | habillage | partiel | RecipeRepoTest, with a Robolectric test setup for app/ | port sélectif |
| `2280f9e` | mixte | oui | Toque Compagnon, robot side: pairing, a local server for paired phones, a recipe received on Home | cherry-pick/port |
| `e3ba4cc` | habillage | non | macOS: run on the stock bash 3.2, and stop flash-twrp on a spm188a board without own-twrp | ignorer |
| `889f96b` | mixte | oui | Connect: Yaourt program, 37 °C without stirring for 6 to 12 h | cherry-pick/port |
| `5404f0c` | moteur | oui | Yaourt: carry the ferment flag from the screen to the machine service (Ipc) | cherry-pick/port |
| `1641ad8` | habillage | non | Home: keep main's comment above the tile badge | ignorer |
| `f260072` | mixte | oui | Yaourt: 12 h limit kept in the manual screen during a yogurt, and the Programs tile names it | cherry-pick/port |
| `f700599` | habillage | oui | Yaourt: shorter Programs tile text, so it fits on two lines | cherry-pick/port |
| `a925bee` | habillage | partiel | feat(ui): move recipe result count to TopBar title subtitle | port sélectif |
| `861ee10` | habillage | non | feat(ui): make TopBar Back button + title a single clickable Back target | ignorer |
| `ffbac9b` | mixte | oui | Toque Compagnon: the Smart side, a get-the-app line on the pairing screen, Ukrainian texts | cherry-pick/port |
| `b2bfe1c` | habillage | non | 0.10.0: version 18 | ignorer |
| `dca04d5` | habillage | non | README: Toque Compagnon, the phone and tablet app (what it does, where to get it, how to pair) | ignorer |
| `f1865f8` | habillage | oui | README: support link and Toque Compagnon under the introduction; Sponsor button | cherry-pick/port |
| `b757066` | mixte | oui | Mealie: self-hosted recipes on the robot, read-only, with suggested settings | cherry-pick/port |
| `3889e55` | habillage | partiel | Test: TopBar.setTitle takes the recipe counter since #104 (named canGoBack) | port sélectif |
| `4a0e418` | habillage | partiel | Settings: Recipes keeps Lidl, toqueapp.org, My recipes, Stock app; Mealie moves to a new "Others" family | port sélectif |
| `1d27462` | habillage | non | 0.11.0: version 19 | ignorer |

## Table amont v0.11.0 → v0.13.0 (57 commits)

Amont `v0.11.0` (`1d27462`) → `v0.13.0` (`6fc6227`). Même grille que la table précédente.

| Commit | Catégorie | Pertinence | Sujet | Stratégie |
|---|---|---|---|---|

| `5ea85f0` | habillage | non | Accueil : traits d'icônes plus nets sur l'écran du robot | ignorer (nos icônes) |
| `05bf603` | habillage | partiel | i18n : traduction polonaise de l'interface (`pl.json`) | copier le fichier quand les textes portés existent |
| `c74cdfe` | moteur | partiel | Recettes : lire les durées polonaises dans le texte des étapes | vient avec `StepDurations` (vague 1) |
| `b1ed414` | moteur | partiel | Recettes : reconnaître les ingrédients polonais dans le texte des étapes | vient avec `StepDurations`/`QuantityLinks` |
| `5a70b7b` | habillage | non | Test : exiger une traduction polonaise complète | ignorer (lié à leur jeu de langues) |
| `3812fac` | habillage | non | README : citer le polonais | ignorer |
| `c001090` | habillage | non | i18n : polonais plus naturel | ignorer |
| `cd43b65` | habillage | non | i18n : polonais de la molette, des copies et des menus | ignorer |
| `377376f` | habillage | non | Molette : navigation à 3 niveaux limitée à l'écran Programmes | ignorer (notre `KnobNav`) |
| `bae4b9d` | mixte | partiel | SKMC 1100 A1 : « < 37 °C » pour un 0 par paliers | avec `Capabilities` (température mini par robot) |
| `f570a23` | habillage | partiel | Clavier : bouton « masquer » et écrans d'entrée au-dessus du clavier | port sélectif (bouton + cadre visible) |
| `a0daa94` | habillage | non | i18n : polonais de Mealie, yaourt et toqueapp.org | ignorer |
| `ed324e5` | habillage | non | README | ignorer |
| `3d4bc29` | moteur | partiel | Perf : chemins chauds CPU/RAM, fuites de cycle de vie, R8 | port sélectif des correctifs (`Json`, `RecipeRepo`, `ImageLoader`, cycle de vie) ; R8 déjà actif ici |
| `a55ac5e` | moteur | partiel | Tests : Smart 40 °C, `Json` rapide, cycle de vie, historique balance, `ImageLoader` | reprendre avec `3d4bc29` |
| `33125a9` | habillage | non | Programmes : la carte montre toujours le bouton Start entier | ignorer |
| `95b9056` | mixte | partiel | Écran de la lumière de molette ; Mealie en onglet Recettes ; téléphones appairés | séparer : lumière de molette (habillage), Mealie et Compagnon = vagues 2/3 |
| `781888f` | habillage | partiel | Réglages › Avancé : ouvrir Magisk, avec « Retour à Toque » | petit, à reprendre dans notre page Outils |
| `01e44a7` | moteur | partiel | Revue de PR : isolement API 26, `writeLock`, cache `RecipeRepo`, `KnobScreen.onHide`, R8 découpé | correctifs à reprendre avec `3d4bc29` |
| `e6920a6` | habillage | non | Build : activer R8 en release | déjà fait dans le fork |
| `e8978ba` | habillage | partiel | Clavier : un appui à côté du champ le ferme, les cartes de saisie ne bougent pas | port sélectif |
| `c7de741` | moteur | non | Mealie : réglage machine du propriétaire par étape | vague 3 (Mealie) |
| `5e9c109` | moteur | non | Compagnon : un téléphone se renomme ; origine de la recette envoyée | vague 3 (Compagnon) |
| `e6b5bea` | moteur | non | Compagnon : un téléphone donne le réglage d'une étape Mealie | vague 3 (Compagnon) |
| `d03bfaf` | habillage | non | Barre machine : pas de Stop pendant Turbo | ignorer (notre barre) |
| `00949bc` | habillage | non | Turbo : l'éclair blanchit pendant l'appui | ignorer |
| `bd1d3eb` | mixte | partiel | Barre machine : pendant Turbo, secondes restantes et ligne qui se vide | logique de compte à rebours seule, si besoin |
| `63ebd29` | moteur | partiel | `Snapshot.bowlTempText` : température la plus basse du robot, calculée une fois par profil | avec `Capabilities` (vague 1) |
| `e0b1f4f` | habillage | non | Barre machine : Stop maintenu pendant Turbo, texte au seconde | ignorer |
| `61fd312` | habillage | non | Accueil : sous-titres sur deux lignes dans toutes les langues | ignorer |
| `8c50352` | habillage | partiel | Clavier : cadre visible demandé seulement champ actif ou clavier ouvert | port sélectif |
| `8d63078` | habillage | partiel | Réglages : famille « Soutien » avec tasse et QR vers buymeacoffee.com | page à refaire ; `core/qr/QrCode.kt` portable |
| `e99e8e3` | habillage | non | Test : page Soutien, sa ligne et son QR relu | ignorer |
| `643e28f` | habillage | non | Polonais : textes des PR #121 à #127 et du Soutien | ignorer |
| `93a08dd` | habillage | partiel | Smart : rotation système verrouillée sur le paysage | 3 lignes si on veut verrouiller aussi sur Connect |
| `7c699ef` | moteur | non | Compagnon : ce qu'il faut à un tableau de bord (`suspendedSession`, `weightValid`, `heating`) | vague 3 (Compagnon) |
| `bbd55dd` | habillage | partiel | Docs : SKMC 1200 D4 et certains C3 en carte spm188a ; Smart C1 non pris en charge | docs d'installation utiles |
| `863975b` | habillage | non | 0.12.0 : version 20 | ignorer |
| `c0651b0` | habillage | partiel | Clavier : le focus est lu depuis la fenêtre | port sélectif |
| `a08c6eb` | moteur | non | Attendre 2 s après un stop sur les cartes qui ne mesurent pas la vitesse | déjà couvert (watchdog + arrêt 2 s) |
| `056a6f7` | habillage | non | Installation Linux de bout en bout | hors périmètre (Windows/macOS ici) |
| `53789fc` | habillage | non | Programmes : surbrillance de la carte en édition | ignorer |
| `23ddab9` | habillage | non | AGENTS.md : installer depuis Linux | ignorer |
| `a1ac964` | habillage | oui | Programmes : masquer un programme de l'écran Programmes | petit et utile dès que la liste s'allonge |
| `62bd6c2` | habillage | non | Réglages : choisir le clavier du robot et ouvrir ses réglages | déjà : `Keyboards.list()` / `use()` |
| `5af7f24` | mixte | oui | Veille matérielle (relais au repos) et extinction totale de l'écran | vague 2 : logique seule, visuel à nous ; touche le chemin machine |
| `e02219a` | habillage | non | i18n uk : micro-textes Balance, Sécurité, Téléphone, Mealie, Yaourt | ignorer |
| `c4c1cf8` | moteur | non | Compagnon : fermentation reconnue, nom par défaut | vague 3 (Compagnon) |
| `06e2d27` | habillage | partiel | Veille pendant un programme : d'abord l'affaiblissement, puis l'étape et son temps restant | avec `5af7f24` |
| `022c452` | habillage | non | Programmes : 1 à 3 cartes gardent un quart de largeur | ignorer (notre grille) |
| `d9187d2` | mixte | partiel | Barre du haut : icône verte seule quand la base est prête ; Mealie : sens inverse et pesées | garder l'idée de la barre, Mealie en vague 3 |
| `97456e7` | moteur | partiel | Tests : les trames de veille lisent l'octet d'opération | avec `5af7f24` |
| `c45fe65` | habillage | non | Docs : ce que Toque lit dans les étapes Mealie | ignorer |
| `40d61cb` | moteur | non | Mealie : « abocar » aussi ; docs : mode pétrin | vague 3 (Mealie) |
| `af983fb` | habillage | non | 0.13.0 : version 21 ; README veille et extinction | ignorer |
| `3e02e66` | habillage | non | Docs Compagnon : le refus de démarrer en veille profonde | ignorer |
| `6fc6227` | habillage | non | Extinction totale : l'aperçu de veille tient en entier sur la page Écran | ignorer |

### Ce que le fork couvre déjà

Vérifié dans le code du fork, pour ne pas rejouer ce que l'amont vient d'ajouter :

| Sujet | Où, dans le fork |
|---|---|
| R8 / shrinking release | `app/build.gradle.kts` (`isMinifyEnabled = true`) |
| Choix du clavier du robot | `keyboard/Keyboards.kt` (`list()`, `use()`) |
| Synchro nocturne des recettes | `recipes/SyncService.kt` (alarme 03 h 30 + reprise) |
| Arrêt 2 s / watchdog de boucle | `core/machine/MachineLoop.kt` + `MachineLoopWatchdogTest` |
| Enchaînement des étapes machine | `Prefs.chainSteps` |
| Montée progressive à chaud | `Prefs.hotRamp` |
| Limites « chauffe sans mélange » | `core/machine/Safety.kt` (`allowNoStir`, `MAX_TEMP_LEVEL_NO_STIR`) — **non exposé à l'écran** |
| Yaourt / fermentation | `Safety.kt` `JobSpec.yogurt()`, `StepProgram.FERMENT` — **pas de tuile programme** |
| Adaptation MC3 → MC2 | `core/recipes/adapt/**` |

### Priorités révisées (0.11.0 → 0.13.0)

1. **Minuteurs de cuisine** : `core/time/KitchenTimers.kt` (+ `Timers.kt`, `TimerPanel`) ; `StepDurations` en dépend et apporte `c74cdfe`/`b1ed414` gratuitement.
2. **Réglage permis le plus proche** : `core/recipes/PermittedSetting.kt`, à raccorder à notre `StepMachine`.
3. **Chauffe sans mélange** : aucune logique à écrire, seulement le cadran vitesse au cran 0 et `allowNoStir = true`.
4. **Quantités et portions** : `recipes/Adjustments.kt`, `Portions.kt`, `OwnStepSettings.kt` ; `Ingredient` et `IngredientGroup` sont **identiques** aux nôtres.
5. **Capacités par robot** : `Feature`/`Capabilities`/`RecipeCompat` débloquent `63ebd29`, `bae4b9d` et remplacent notre `DeviceTarget` à deux valeurs.
6. **Veille et extinction** : `5af7f24`, `06e2d27`, `97456e7` — visuel à refaire, règle « rien ne démarre avant le réveil » à écrire.
7. **Programmes masqués** : `a1ac964`.
8. **Perf et cycle de vie** : `3d4bc29`, `01e44a7`, `a55ac5e`.
9. **Soutien / QR** : `8d63078` + `core/qr/QrCode.kt`.
10. **Clavier** : `f570a23`, `e8978ba`, `8c50352`, `c0651b0` — après revue de `Keyboards.kt`.

### Fait dans le fork (vague 1)

| Élément amont | État | Où |
|---|---|---|
| `time/KitchenTimers.kt` | porté, testé | `core/.../time/KitchenTimers.kt` + `KitchenTimersTest` |
| `recipes/StepDurations.kt` | porté, testé | `core/.../recipes/StepDurations.kt` + `StepDurationsTest` |
| `recipes/PermittedSetting.kt` | porté, adapté à notre `StepMachine` (sans `RobotProfiles`, table `Mcc`) | `core/.../recipes/PermittedSetting.kt` + `PermittedSettingTest` |
| Réglage permis proposé à l'écran | branché | `CookScreen.buildAction()` : bouton « Cuisiner avec %s » qui enregistre un ajustement d'étape |
| Chauffe sans mélange | exposée | cran 0 du cadran vitesse en chauffe (`ManualScreen`), `JobSpec.noStir`, `Programs.manualOperation`/`manualDirection` (opération Vapeur, sens normal) |
| Yaourt | aligné sur le chemin sans mélange | `Programs.yogurt` passe par `Programs.manual` (donc opération Vapeur) |
| Textes | 7 clés ajoutées | `app/src/main/assets/lang/en.json` |

Reste de la vague 1 : **panneau de minuteurs à l'écran** (`Timers.kt`, `TimerPanel`, proposition d'un minuteur sur une étape à la main via `StepDurations`), `Feature`/`Capabilities`.

### Fait — quantités et portions (`Adjustments`/`Portions`)

| Élément amont | État | Où |
|---|---|---|
| `recipes/Adjustments.kt` | porté, sans les réglages d'étape du propriétaire (`steps`/`OwnStepSettings`, venu du Compagnon/Mealie en 0.12) | `core/.../recipes/Adjustments.kt` + `AdjustmentsTest` |
| `recipes/Portions.kt` + `Recipe.forServings` | porté ; la langue vient de `Recipe.language`, à défaut de l'interface | `core/.../recipes/Portions.kt` + `PortionsTest` |
| `Ingredient.originalQty`, `Weigh.originalGrams`, `Recipe.language` | ajoutés au modèle (non enregistrés dans le fichier) | `core/.../recipes/Recipe.kt` |
| Stockage | table `adjustments` (base v3) + `adjustmentsOf` / `setAdjustments` / `onAdjusted` / `getAdjusted` | `app/.../recipes/RecipeRepo.kt` |
| Écran recette | stepper « Personnes − n + » dans la modale Ingrédients, ingrédients et étapes affichés adaptés, « recette : 400 g » rappelé, pastille personnes cliquable | `app/.../ui/screens/RecipeScreen.kt` |
| Cuisson | la recette passée à `CookScreen` est la recette adaptée (quantités et pesées suivent) | `RecipeScreen.startCooking()` |

## Priorités de cherry-pick (0.5.1 → 0.11.0)

1. **Yaourt / fermentation** : `889f96b`, `5404f0c`, `f260072`.
2. **RobotProfiles / RecipeCompat / SmartProgram** : `1b51ced`, `3a85a77`, `c837c0d`.
3. **Heat without stirring** : `1ff383f`, `6a46e5f`, `07a5d53`.
4. **Watchdog / reprise boucle** : `c46d2fc`, `527195e`.
5. **Port check rapide** : `f6f6405`.
6. **Partiels** : `435ced0` (repo), `0ebac8c` (favoris), `a9e12ca`/`f6d63bb`/`23b10cd`/`a6e00c4`/`84f2bfb` (langues/catégories), `d02af35`/`1678a75` (sync).
7. **Non repris** : Compagnon (`2280f9e`, `ffbac9b`), Mealie (`b757066`).

## Écart du fork

Le fork a 322 commits hors merge depuis `v0.5.1`, dont 53 touchant les chemins moteur. Les modifications moteur principales sont :

- ADB/root/serial/Magisk ;
- balance, Tare, WeighDial, TurboPress ;
- import MC3, raw JSON, adaptation recettes ;
- UI de cuisson/pesée.

Ces modifications ne sont pas un simple thème : la couche 2 (programmes/robot) et la couche 3 (adaptation) sont déjà touchées. Une fusion UI amont est exclue.

## Architecture en couches

Voir le plan : couche 1 noyau amont, couche 2 programmes/robot fork, couche 3 adaptation recettes fork, couche 4 UI fork.

### Frictions

- `CookScreen` et `RecipeScreen` touchent le moteur et l’UI.
- `Recipe`, `Safety`, `Prefs` sont modifiés des deux côtés.
- `McOnline` contenait des adaptations MC2 en dur.
- `StepProgram`, `RecipeCompat`, `RobotProfiles` amont ne sont pas encore dans le fork.

### Recommandation

**Réconciliation progressive par couches** :

- noyau amont v0.11.0 comme référence ;
- cherry-picks moteur ciblés ;
- adaptations et programmes fork isolés dans les couches 2/3 ;
- UI fork inchangée ;
- pas de fork long terme, pas de thème pur.

Un fork long terme perdrait le Yaourt, RobotProfiles, SmartProgram, le watchdog et les corrections de sécurité. Une fusion complète immédiate est irréaliste avec 149 commits amont et 293 commits fork.


## Commits moteur du fork (53)

| Commit | Sujet |
|---|---|

| `05bc75d` | feat(design): add ivory botanical design foundations |
| `9660842` | feat(ui): apply focus states across screens and harden design tokens |
| `f6dcef1` | test(core): declare external test inputs and enforce decor budget |
| `6ed7f98` | feat(ui): align dials, buttons and chrome on the reference design |
| `b033cd2` | fix(ui): real soft shadows, tucked steppers and seamless decor |
| `eb6b5bb` | feat(manual): dominant dials, speed in the middle, rebuilt soft buttons |
| `be0f21f` | design: freeze the grey/orange visual language |
| `f107350` | feat(home): horizontal menu carousel with cut-out photos |
| `148530f` | feat(home): the carousel is the whole page |
| `825b4b0` | feat(programs): photo cards, a detail screen, and a guided rice pipeline |
| `166f5bc` | style: white base with a green accent |
| `7b8036e` | style: energetic green, white surfaces, no overlay |
| `b40f196` | style: grey text, reworked top bar, larger card text |
| `fbf386a` | feat(programs): guidance steps, eggs programme, bare top bar |
| `c0f82fb` | fix(a11y): one navigation, a readable floor enforced by tests |
| `f989a2e` | feat(eggs): dish photo for the card, basket photo for the guide |
| `60615bd` | fix(layout): make every screen fit the real 1024x600 target |
| `d255b31` | chore(display): remove the window zoom, prove the canvas instead |
| `d23ae9a` | style(manual): rebalance the dial page |
| `aa30954` | style(manual): lower the control row, invert the start button |
| `fa3ecd9` | fix(programs): keep the original photos for the guided steps |
| `3881142` | feat(knead): choose the dough, and one command to cook |
| `68e610a` | feat(icons): our own filled vector icons |
| `d03447f` | revert(icons): back to the hand-drawn set, four vectors only |
| `ebab8ee` | feat(icons): the project SVGs take over, book for recipes, cleaner arrow |
| `13546e9` | feat(dough): guided kneading by two weighings, spoons for salt and yeast |
| `0f238c1` | feat(dough): the guided recipe on screen, spoons without weights |
| `e3b59c3` | fix(dough): no spoon talk before the step, and the rise at the end |
| `d0c4310` | feat(dough): one screen per gesture |
| `8c0e6b1` | fix(dough): say nothing until it is time |
| `0f990e4` | feat(dough): four squares in a 2x2 grid, and the trade name for liquid dough |
| `cbe0f30` | feat(programmes): time only on the ready screen, and every programme can be extended |
| `ac49567` | feat(rice): the app asks for people, weighs, and deduces the water in cl |
| `5f522c4` | feat(run): press +10 s as often as you like, it adds up |
| `90c6ad0` | feat: simplify guided cooking and add saute/steam pilots |
| `668cd33` | feat(tools): macOS install chain for the SKMC 1200 |
| `7ad00ef` | feat(home): programmes and balance cards, drop the favourites card |
| `8693135` | feat(run): one clear header, a 6-second impulse warning, and round buttons |
| `3a28e09` | feat(cooking): dark chrome, white card and full-bleed pattern |
| `932fef4` | feat(programmes): the sauté programme is called Rissoler |
| `a3e6f9b` | assets(cooking): new browning background |
| `cf5f8ab` | build(tools): install a local APK on Windows too, no download |
| `895816a` | feat: ivory controls and reliable physical knob navigation |
| `9d09e70` | feat: start motor immediately via root serial bridge; clarify base status; tighten step gear |
| `aeac21f` | fix(motor): release the root serial bridge when returning to the stock app |
| `ed2f0b6` | fix(adb): reconnect Wi-Fi ADB reliably after each reboot |
| `a62bede` | fix(adb): wait for the real Wi-Fi IP before restarting adbd |
| `ae46cad` | feat(adb): supervise adbd from a Magisk module with local restart control |
| `9b7751d` | feat(recipes): show liquids in cl and reflow the weigh readout |
| `1d5dc3c` | fix(ui): bevel buttons with a lighter face and gradient rim |
| `0bae708` | Revert "fix(ui): bevel buttons with a lighter face and gradient rim" |
| `588455e` | feat(recipes): add opt-in community catalogue from the site API |
| `e2eed03` | feat(recipes): import and adapt MC3 recipes for the MC2 |


## Annexe — tous les commits du fork (293)

| Commit | Catégorie | Sujet | Stratégie |
|---|---|---|---|

| `05bc75d` | mixte | feat(design): add ivory botanical design foundations | garder/porter |
| `d0bd3c2` | habillage | refactor(ui): route existing screens through botanical tokens | UI fork |
| `57ca809` | habillage | feat(ui): redesign manual cooking with ivory botanical system | UI fork |
| `cd3b0e8` | habillage | feat(ui): complete manual cooking and ivory botanical theme | UI fork |
| `9660842` | mixte | feat(ui): apply focus states across screens and harden design tokens | garder/porter |
| `62d5580` | habillage | fix(ui): preserve manual controls and focus chrome actions | UI fork |
| `15b11d4` | habillage | fix(ui): remove duplicate focus helper import | UI fork |
| `cbb755e` | habillage | fix(input): distinguish rotary device from TV D-pad | UI fork |
| `f6dcef1` | moteur | test(core): declare external test inputs and enforce decor budget | garder/porter |
| `b7d5a55` | habillage | feat(decor): ship the three CC0 photographs | UI fork |
| `20b3b27` | habillage | fix(ui): reuse the original wording, fix dials and fill the screen height | UI fork |
| `6ed7f98` | mixte | feat(ui): align dials, buttons and chrome on the reference design | garder/porter |
| `7ba7aa2` | habillage | feat(manual): merge paired controls into single state toggles | UI fork |
| `b033cd2` | mixte | fix(ui): real soft shadows, tucked steppers and seamless decor | garder/porter |
| `eb6b5bb` | mixte | feat(manual): dominant dials, speed in the middle, rebuilt soft buttons | garder/porter |
| `eb027d9` | habillage | feat(ui): keep the live readouts above Start, fix the square shadows | UI fork |
| `6697156` | habillage | feat(manual): right-hand readout column, larger controls and bottom strip | UI fork |
| `c797fd3` | habillage | feat(manual): copy the reference grid, contact shadows only underneath | UI fork |
| `2d5ff6b` | habillage | fix(ui): give the steppers their full outer size | UI fork |
| `ad0964f` | habillage | fix(ui): restore two behaviours that had drifted from the origin | UI fork |
| `b4026a8` | habillage | feat(dial): raise the steppers and cast their shadow onto the dial | UI fork |
| `22fb62a` | habillage | feat(manual): size the dials and the value card from the real grid | UI fork |
| `c8a8d53` | habillage | feat(manual): pack the controls, add the scale shortcut, drop the strip | UI fork |
| `e774015` | habillage | fix(ui): stop clipping the shadows at the view bounds | UI fork |
| `e348fb5` | habillage | fix(ui): shadows follow the circle, not a rectangle | UI fork |
| `b7e5316` | habillage | fix(manual): take the hint out of the layout flow | UI fork |
| `6028ab3` | habillage | fix(ui): let the steppers cast their shadow on the dial | UI fork |
| `b7881fc` | habillage | feat(manual): dashboard layout, uniform graduations, giant dials | UI fork |
| `efda814` | habillage | feat(manual): bigger dials, bigger controls in the hollows, Start in the corner | UI fork |
| `bccb7b5` | habillage | feat(manual): big readouts, controls on the flanks below the -/+ row | UI fork |
| `fe67c9f` | habillage | feat(manual): dials at 300 with their internals scaled | UI fork |
| `231f4b2` | habillage | feat(manual): push the outer buttons to the screen edges, dials at 320 | UI fork |
| `4a2df73` | habillage | feat(manual): adopt the reference's visual language, keep every function | UI fork |
| `62cab10` | habillage | feat(manual): reference symmetry, round play under the middle dial | UI fork |
| `c42748d` | habillage | feat(manual): real rotary knobs, graduations outside, no -/+ row | UI fork |
| `949a3ca` | habillage | fix(manual): scale the dial readout to the real disc and enlarge the icons | UI fork |
| `f2fbf46` | habillage | feat(knob): manufactured material, integrated notch, eased pointer | UI fork |
| `78aa537` | habillage | fix(manual): replace the overstyled dials with clean rotary knobs | UI fork |
| `b2079f6` | habillage | fix(shadow): make the cache key cover every parameter, keep the dial shadow | UI fork |
| `24981e2` | habillage | feat(knob): real relief, double contour, shaded graduations | UI fork |
| `61475ce` | habillage | feat(knob): deeper gradient, cupped edge, stronger tick shadows | UI fork |
| `07fbfe5` | habillage | feat(knob): a band you can read, a groove that sinks, a shadow that lifts | UI fork |
| `18ac1e9` | habillage | fix(knob): light from above, and a groove that reads as a recess | UI fork |
| `826cf82` | habillage | fix(knob): slim the band so it frames instead of swallowing the face | UI fork |
| `25968ac` | habillage | fix(knob): a linear dome instead of a shaded flat face | UI fork |
| `be0f21f` | mixte | design: freeze the grey/orange visual language | garder/porter |
| `f107350` | mixte | feat(home): horizontal menu carousel with cut-out photos | garder/porter |
| `148530f` | mixte | feat(home): the carousel is the whole page | garder/porter |
| `bd1d69a` | habillage | feat(manual): the physical knob picks a dial, its icon shows which | UI fork |
| `d90973b` | habillage | feat(manual): immediate selection, a lifted crown, and a click | UI fork |
| `8a569bf` | habillage | fix(manual): the knob press is its own pipeline again | UI fork |
| `45e7c2c` | habillage | fix(manual): the finger gets the same feedback as the knob | UI fork |
| `42a7415` | habillage | feat(manual): a lift you can actually see | UI fork |
| `c7048ff` | habillage | style(manual): bring the control row closer to the bottom | UI fork |
| `bb344cf` | habillage | fix(manual): reverse is the normal icon, mirrored | UI fork |
| `5a9ed08` | habillage | style: warm the orange back out of brown | UI fork |
| `f7b307e` | habillage | style: apricot, not orange, not brown | UI fork |
| `ec7fc20` | habillage | style: the tick colour becomes the accent | UI fork |
| `af339ce` | habillage | style: half a step deeper on the accent | UI fork |
| `825b4b0` | mixte | feat(programs): photo cards, a detail screen, and a guided rice pipeline | garder/porter |
| `2f1cbff` | habillage | fix(programs): the chooser is only a chooser | UI fork |
| `c4a601e` | habillage | chore(i18n): drop the Turbo hint that left with the button | UI fork |
| `aa5fb85` | habillage | feat(programs): card strip with bowl crops, split configuration screen | UI fork |
| `8e891e1` | habillage | chore(i18n): drop the two keys the list screen no longer uses | UI fork |
| `1733887` | habillage | fix(programs): show the photos whole, stop cropping | UI fork |
| `b2631e9` | habillage | style(cards): white surfaces so the photos belong to their card | UI fork |
| `166f5bc` | mixte | style: white base with a green accent | garder/porter |
| `61206ba` | habillage | style(programs): larger type | UI fork |
| `e7d331b` | habillage | style(programs): fill the panel, enlarge the photos | UI fork |
| `7b8036e` | mixte | style: energetic green, white surfaces, no overlay | garder/porter |
| `ed7302d` | habillage | style: pure white pills, stronger dial shadow | UI fork |
| `c32278f` | habillage | fix(carousels): let the strip bleed to the screen edge | UI fork |
| `b40f196` | mixte | style: grey text, reworked top bar, larger card text | garder/porter |
| `8912e03` | habillage | style(programs): option tiles like the Smart reference | UI fork |
| `fbf386a` | mixte | feat(programs): guidance steps, eggs programme, bare top bar | garder/porter |
| `2e8a4a6` | habillage | feat(eggs): show the computed cooking time | UI fork |
| `21b2529` | habillage | chore(i18n): translate the cooking time label | UI fork |
| `19c7b80` | habillage | feat(programs): one question per screen, tips over the photo | UI fork |
| `c0f82fb` | mixte | fix(a11y): one navigation, a readable floor enforced by tests | garder/porter |
| `6fb3665` | habillage | fix(programs): one screen per programme, photo takes its place | UI fork |
| `852b086` | habillage | style(cook): the photo takes half the screen, navigation sits on it | UI fork |
| `f989a2e` | mixte | feat(eggs): dish photo for the card, basket photo for the guide | garder/porter |
| `b71b758` | habillage | feat(programs): checkbox pipeline, whole photos, flush layout | UI fork |
| `821b721` | habillage | fix(programs): one Start, a ring that goes all the way round | UI fork |
| `73d07d4` | habillage | fix(programs): square photo column so the button matches it | UI fork |
| `8183618` | habillage | fix(programs): the selection photo fills its half again | UI fork |
| `60615bd` | mixte | fix(layout): make every screen fit the real 1024x600 target | garder/porter |
| `4bf6305` | habillage | chore(emulator): one launcher for the target screen | UI fork |
| `d255b31` | mixte | chore(display): remove the window zoom, prove the canvas instead | garder/porter |
| `f66805c` | habillage | fix(display): the app was laying out for 1024x540, not 1024x600 | UI fork |
| `7b33267` | habillage | feat(view): scrcpy mirror as the reliable way to look at the screen | UI fork |
| `3f7b0a1` | habillage | chore(emulator): target-faithful AVD — Android 6, 1024x600, 1 GB, 4 cores | UI fork |
| `d23ae9a` | moteur | style(manual): rebalance the dial page | garder/porter |
| `4131928` | habillage | style(dials): dish the face, lit from the right | UI fork |
| `aa30954` | mixte | style(manual): lower the control row, invert the start button | garder/porter |
| `a19c642` | habillage | style: square option tiles and a green start button | UI fork |
| `745a258` | habillage | style: square tips, icon-only start, cleaner bar icons | UI fork |
| `680deb6` | habillage | style(manual): slim start button, centred at the bottom | UI fork |
| `01d0857` | habillage | style(manual): thinner, longer start button | UI fork |
| `3fb0b44` | habillage | feat(manual): live temperature badge, weight only when it means something | UI fork |
| `4807f52` | habillage | feat(manual): the temperature badge tells the truth | UI fork |
| `ba21407` | habillage | feat(assets): program photos at the size they are displayed | UI fork |
| `61acc95` | habillage | feat(programs): real dish photos, round arrow to continue | UI fork |
| `fa3ecd9` | mixte | fix(programs): keep the original photos for the guided steps | garder/porter |
| `3881142` | mixte | feat(knead): choose the dough, and one command to cook | garder/porter |
| `d022097` | habillage | feat(settings): drawers instead of one catch-all page | UI fork |
| `2788239` | habillage | style(settings): compact tiles, spaced grid, updates on their own page | UI fork |
| `299fac8` | habillage | style(settings): complete rows 2+2+3 and real vertical gaps | UI fork |
| `e276172` | habillage | style(settings): icon above the title, three full rows | UI fork |
| `3d1f709` | habillage | style(bar): lighter back and home icons, no repeated version text | UI fork |
| `fec5aa8` | habillage | style(bar): green, compact back and home glyphs | UI fork |
| `4f5258c` | habillage | feat(bar): the back block names its destination and is clickable | UI fork |
| `ce4f352` | habillage | fix(icons): integer stroke widths, no outline around the back block | UI fork |
| `56734b9` | habillage | feat(icons): sliders for settings, crossed tools for the toolbox | UI fork |
| `3d0c442` | habillage | feat(bar): Material vector drawables for back and home | UI fork |
| `68e610a` | mixte | feat(icons): our own filled vector icons | garder/porter |
| `721bbbe` | habillage | feat(icons): 33 project-drawn vector icons, checked on a contact sheet | UI fork |
| `d03447f` | mixte | revert(icons): back to the hand-drawn set, four vectors only | garder/porter |
| `a02823f` | habillage | feat(icons): a reference grid file for redrawing the set | UI fork |
| `7160467` | habillage | feat(icons): eight redrawn pictograms | UI fork |
| `8490913` | habillage | feat(icons): refine the blade and the whisk | UI fork |
| `ebab8ee` | mixte | feat(icons): the project SVGs take over, book for recipes, cleaner arrow | garder/porter |
| `88e08e2` | habillage | feat(egg): a wider, rounder egg with the yolk low | UI fork |
| `b612e7e` | habillage | feat(eggs): one icon per doneness, bigger yolk | UI fork |
| `039a92d` | habillage | feat(egg-cup): rebuild the soft-egg icon as a real egg cup | UI fork |
| `13546e9` | mixte | feat(dough): guided kneading by two weighings, spoons for salt and yeast | garder/porter |
| `0f238c1` | mixte | feat(dough): the guided recipe on screen, spoons without weights | garder/porter |
| `e3b59c3` | mixte | fix(dough): no spoon talk before the step, and the rise at the end | garder/porter |
| `d0c4310` | mixte | feat(dough): one screen per gesture | garder/porter |
| `8c0e6b1` | mixte | fix(dough): say nothing until it is time | garder/porter |
| `0f990e4` | mixte | feat(dough): four squares in a 2x2 grid, and the trade name for liquid dough | garder/porter |
| `cbe0f30` | mixte | feat(programmes): time only on the ready screen, and every programme can be extended | garder/porter |
| `ac49567` | mixte | feat(rice): the app asks for people, weighs, and deduces the water in cl | garder/porter |
| `35e3777` | habillage | fix(run): a stopped programme says so | UI fork |
| `5f522c4` | mixte | feat(run): press +10 s as often as you like, it adds up | garder/porter |
| `d9f5433` | habillage | fix(run): count from the machine, quietly | UI fork |
| `fb8c367` | habillage | fix(run): the two-minute cap is per run, and it says so | UI fork |
| `7fd615d` | habillage | feat(run): a word about the motor, never an order | UI fork |
| `d739811` | habillage | fix(run): +10 s after the end adds ten seconds, and the guide gets a Back button | UI fork |
| `90c6ad0` | mixte | feat: simplify guided cooking and add saute/steam pilots | garder/porter |
| `668cd33` | moteur | feat(tools): macOS install chain for the SKMC 1200 | garder/porter |
| `2c96b3e` | habillage | feat(ui): programmes-style home card, round start button, readable dial ticks | UI fork |
| `096b7fb` | habillage | feat(home): the manual card shows a crop of the manual screen | UI fork |
| `7ad00ef` | mixte | feat(home): programmes and balance cards, drop the favourites card | garder/porter |
| `a0519f5` | habillage | feat(home): show Programmes before Cuisson manuelle | UI fork |
| `ff85063` | habillage | feat(home): programmes-sized cards, physical knob navigation | UI fork |
| `c8e30c5` | habillage | feat(programs): cut out the white background of the guide photos | UI fork |
| `9dbc149` | habillage | fix(run): hide the time row while a programme runs, keep rest advice for kneading | UI fork |
| `d6a7770` | habillage | feat(run): a discreet “Impulsion en cours” while the blade pulses | UI fork |
| `8693135` | mixte | feat(run): one clear header, a 6-second impulse warning, and round buttons | garder/porter |
| `4b7aa79` | habillage | feat(run): softer wording for the sauté, blade pulse in the machine bar | UI fork |
| `f6a5372` | habillage | feat(machine): the bar returns to the running job and keeps its name | UI fork |
| `80b10f1` | habillage | feat(bar): show elapsed time over the programme total | UI fork |
| `bd93309` | habillage | style(run): space out the title, the counter and the impulse line | UI fork |
| `8128ae1` | habillage | feat(bar): give the recipe name the width, scroll it, move the counter next to Pause | UI fork |
| `2ca4093` | habillage | style(bar): smaller destination title, chips next to the job state | UI fork |
| `3a28e09` | mixte | feat(cooking): dark chrome, white card and full-bleed pattern | garder/porter |
| `56d3252` | habillage | style(cooking): rounded inner bar corners, red temperature, padded pills | UI fork |
| `30b55f8` | habillage | style(cooking): center the card and round the extension pills | UI fork |
| `f0991cc` | habillage | style(bar): read the centre clock as elapsed over total | UI fork |
| `932fef4` | mixte | feat(programmes): the sauté programme is called Rissoler | garder/porter |
| `a3e6f9b` | moteur | assets(cooking): new browning background | garder/porter |
| `57bef77` | habillage | feat(chrome): mutualise the dark top bar and give recipes the cooking pattern | UI fork |
| `a8a069f` | habillage | fix(chrome): let long recipe titles scroll inside their column | UI fork |
| `628da42` | habillage | fix(chrome): scroll long names through the end without stutter | UI fork |
| `7144af2` | habillage | feat(app): render a 1024x600 viewport on any screen | UI fork |
| `66a7b70` | habillage | feat(recipe): bring the recipe sheet into the cooking pattern | UI fork |
| `c2f2935` | habillage | assets(programmes): full-bleed backgrounds for the four programmes | UI fork |
| `10af128` | habillage | feat(recipe): redesign the step card around status and context | UI fork |
| `1b105d8` | habillage | style(recipe): compact step card and free the top bar | UI fork |
| `2e97165` | habillage | style(recipe): give the step card a clear rhythm and progress | UI fork |
| `2aaee0c` | habillage | style(chrome): drop the dark top band, keep the controls | UI fork |
| `75dd692` | habillage | style(chrome): legible photo chrome with a static top scrim | UI fork |
| `d5aec38` | habillage | style(chrome): tighten the photo scrim behind the top bar | UI fork |
| `67b8421` | habillage | style(chrome): reduce the photo veil to a light bar-only scrim | UI fork |
| `163dcfa` | habillage | style(chrome): set the photo veil to 35% | UI fork |
| `970d27e` | habillage | style(chrome): pure white labels on photo chrome | UI fork |
| `6f9d763` | habillage | style(recipe): size the recipe card to its content | UI fork |
| `8a65668` | habillage | style(recipe): larger step context and screen-centred cards | UI fork |
| `b5a009a` | habillage | fix(recipe): cap tall step cards and scroll their body | UI fork |
| `6994a30` | habillage | feat(recipe): giant step numeral, weighing medallion and outside footer | UI fork |
| `00d8234` | habillage | fix(recipe): overlay the step numeral behind the card text | UI fork |
| `232d4da` | habillage | style(recipe): pill Tare and white footer over a veil | UI fork |
| `2a4cddf` | habillage | fix(recipe): align the weighing dial with the card centre | UI fork |
| `b62197e` | habillage | style(recipe): progressive 40% veil under the card | UI fork |
| `1c62573` | habillage | style(recipe): full-width 70px bottom veil, same as the top | UI fork |
| `04b287e` | habillage | style(recipe): rounded card-width veil behind the footer | UI fork |
| `4ecb904` | habillage | style(recipe): progressive footer shade, closer numeral, button breathing room | UI fork |
| `21cfb1a` | habillage | style(recipe): full-width veil with bottom-left footer and separator | UI fork |
| `409c29b` | habillage | fix(recipe): keep the step numeral inside the card | UI fork |
| `1bc46bc` | habillage | fix(recipe): minimum card height so the numeral never runs under the button | UI fork |
| `1bd0f9e` | habillage | style(recipe): tighten the card height under the numeral | UI fork |
| `3a6cc66` | habillage | fix(recipe): action pinned at the card bottom without clipping | UI fork |
| `bdfbe7f` | habillage | fix(recipe): measure the step card body so content and action never overlap | UI fork |
| `78ce24c` | habillage | feat(recipe): turbo impulses with counter and redo shortcut | UI fork |
| `b6d340e` | habillage | style(recipe): turbo pill outside the card, no duration hint | UI fork |
| `8db1dad` | habillage | fix(recipe): turbo dial circle and no crash on continuous press | UI fork |
| `c45c957` | habillage | style(recipe): turbo pastille with counter, haptics and hidden bar | UI fork |
| `87fe5d0` | habillage | style(recipe): align card, dial and turbo pastille on the screen centre | UI fork |
| `7bfc60e` | habillage | style(recipe): shift turbo pastille right and document card geometry | UI fork |
| `a1b311e` | habillage | style(recipe): turbo offset shadow and further right | UI fork |
| `8476842` | habillage | style(recipe): reuse the manual dial soft shadow on the turbo pastille | UI fork |
| `8c0a69c` | habillage | style(recipe): soften the turbo cast shadow | UI fork |
| `8bfe477` | habillage | style(recipe): directional elliptical turbo shadow | UI fork |
| `44079b7` | habillage | fix(recipe): remove the extra left shadow on the turbo pastille | UI fork |
| `43621da` | habillage | style(recipe): keep the turbo shadow strictly under the pill | UI fork |
| `b880aca` | habillage | style(recipe): gear beside Réglages and minimum gap between buttons | UI fork |
| `5df1872` | habillage | fix(recipe): restore the settings gear and align the dial with the card | UI fork |
| `f2aa10c` | habillage | style(recipe): put the settings gear right beside Réglages | UI fork |
| `37c7a28` | habillage | style(recipe): gear at the right of the settings row | UI fork |
| `5d7782c` | habillage | style(home): lift the in-progress recipe card under the bar | UI fork |
| `a02b116` | habillage | feat(recipe): show the tool pictogram inline in the step context | UI fork |
| `aadc5be` | habillage | style(recipe): larger accessory photo and blade on turbo steps | UI fork |
| `9a5218c` | habillage | fix(recipe): hide the tool photo when the done actions show | UI fork |
| `3d34e05` | habillage | feat(recipe): 56px tool photo when useful, skip button, shadowless card | UI fork |
| `b5c964f` | habillage | feat(recipe): inline step title with the body, skip advances | UI fork |
| `8f49cda` | habillage | style(recipe): move the tool pill out of the card to the bottom right | UI fork |
| `c699377` | habillage | style(recipe): bigger tool photo and tighter step line spacing | UI fork |
| `b94f69c` | habillage | style(recipe): large tool photo with animated drop arrow | UI fork |
| `ff9622d` | habillage | style(recipe): 180px bowl, neon arrow, panel centred on the card | UI fork |
| `aba65ed` | habillage | style(recipe): drop the Réglages label, tighten lines, green neon arrow | UI fork |
| `f3877bf` | habillage | style(recipe): plain solid green arrow | UI fork |
| `4c880a6` | habillage | style(recipe): translucent white behind the tool, opaque contents | UI fork |
| `b669ffb` | habillage | feat(recipe): knead-into-bowl tool, real cancel, transparent settings | UI fork |
| `5b55c8b` | habillage | style(recipe): lower bottom veil, no shadow on the action label | UI fork |
| `5083b7f` | habillage | style(recipes): rating and time top right, title at the poster bottom | UI fork |
| `7b5512c` | habillage | style(recipes): light glass rating chip | UI fork |
| `2b205f7` | habillage | style(ui): more transparent dark labels, same black | UI fork |
| `7b30fb4` | habillage | style(recipe): blade inside the turbo pastille, no overlapping tool panel | UI fork |
| `7e0a2c6` | habillage | style(recipe): 70% larger blade in the turbo pastille | UI fork |
| `d29d2a6` | habillage | refactor(ui): one TurboPress pipeline for manual and guided impulses | UI fork |
| `cf7edc0` | habillage | fix(ui): count a short turbo pulse even when the verdict arrives late | UI fork |
| `16b2032` | habillage | style(chrome): drop the Retour word, keep the back chevron | UI fork |
| `73d522d` | habillage | feat(recipe): weigh medallion bowl+tare, live grams on the card | UI fork |
| `5576fd9` | habillage | fix(recipe): initialize the weigh line to stop the cook screen crash | UI fork |
| `a365b5f` | habillage | style(recipe): arrow above the bowl, compact Tare | UI fork |
| `0e0ee2f` | habillage | fix(recipe): keep the bowl on weigh steps, translucent medallion | UI fork |
| `849c295` | habillage | refactor(weigh): reuse the WeighDial in programme run and balance | UI fork |
| `105cc72` | habillage | fix(balance): single Tare in the shared medallion | UI fork |
| `18a5846` | habillage | style(balance): grams on the left, bowl on the right, one visual axis | UI fork |
| `0e6bd21` | habillage | style(balance): align Stable with the Tare axis | UI fork |
| `8d919da` | habillage | style(balance): raise both columns | UI fork |
| `caec1e7` | habillage | style(balance): one shared raise keeps both columns aligned | UI fork |
| `f40ebd4` | habillage | style(balance): bowl raised so its centre matches the number's centre | UI fork |
| `34e91ef` | habillage | style(balance): settle the bowl slightly below the number centre | UI fork |
| `71d1058` | habillage | style(recipe): centre the live weight line on the step card | UI fork |
| `c56d738` | habillage | style(recipes): grid veil stops at the top of the title | UI fork |
| `81c444d` | habillage | fix(recipes): round the grid veil corners so the photo shows through | UI fork |
| `7163a2d` | habillage | fix(chrome): hide the machine bar outside machine screens | UI fork |
| `b0d9521` | habillage | fix(chrome): square machine bar top, no white corner arcs | UI fork |
| `55eccee` | habillage | feat(chrome): dismiss the finished machine bar after 10 s or on page change | UI fork |
| `44a27ae` | habillage | refactor(ui): remove the icon sheet screen from settings | UI fork |
| `cf5f8ab` | moteur | build(tools): install a local APK on Windows too, no download | garder/porter |
| `63c9c1d` | habillage | docs: one install procedure per computer, Windows or macOS | UI fork |
| `895816a` | mixte | feat: ivory controls and reliable physical knob navigation | garder/porter |
| `9d09e70` | mixte | feat: start motor immediately via root serial bridge; clarify base status; tighten step gear | garder/porter |
| `bc5174c` | habillage | fix(cook): outline the customize gear and give it proper spacing | UI fork |
| `aeac21f` | mixte | fix(motor): release the root serial bridge when returning to the stock app | garder/porter |
| `7ac586d` | habillage | fix(knob): elliptical focus ring that matches the Tare pill | UI fork |
| `8f84239` | habillage | fix(knob): Tare focus ring as a stadium, not an ellipse | UI fork |
| `ed2f0b6` | moteur | fix(adb): reconnect Wi-Fi ADB reliably after each reboot | garder/porter |
| `e6b3e52` | habillage | fix(balance): align the Tare focus ring and remove its shadow | UI fork |
| `7c690de` | habillage | feat(scale): show the supplied bowl photo with the arrow above it | UI fork |
| `efcc835` | habillage | fix(knead): use the bowl photo as the knead program background | UI fork |
| `caf445e` | habillage | fix(knead): keep only Tare and center a larger ingredient arrow | UI fork |
| `8022886` | habillage | feat(knead): neon ingredient arrow, Tare under the engraved mark, pill buttons | UI fork |
| `9d5a1f2` | habillage | fix(knead): shorter, thicker ingredient arrow inside the bowl; lower Tare | UI fork |
| `b933eef` | habillage | fix(knead): tapered ingredient arrow ending inside the bowl | UI fork |
| `faab783` | habillage | feat(knead): give the ingredient arrow elegant curved sides | UI fork |
| `65a9b8f` | habillage | feat(knead): use the supplied neon arrow artwork | UI fork |
| `fd89414` | habillage | fix(knead): remove the white outline from the neon arrow | UI fork |
| `94b9eb9` | habillage | fix(knead): redraw the arrow without any white outline | UI fork |
| `a62bede` | moteur | fix(adb): wait for the real Wi-Fi IP before restarting adbd | garder/porter |
| `b993724` | habillage | feat(balance): use the higher-resolution bowl and enlarge the dial | UI fork |
| `10e22dd` | habillage | docs: make USB ADB the recovery channel | UI fork |
| `9e0d667` | habillage | docs: require permanent USB ADB when changing Wi-Fi ADB | UI fork |
| `3e90a65` | habillage | docs: never permanently break USB ADB when changing Wi-Fi ADB | UI fork |
| `f19e550` | habillage | fix(adb): preserve USB ADB and make the Mac watcher periodic | UI fork |
| `bff1508` | habillage | fix(adb): reconnect the Mac watcher every 30 seconds | UI fork |
| `ae46cad` | moteur | feat(adb): supervise adbd from a Magisk module with local restart control | garder/porter |
| `a147769` | habillage | fix(adb): avoid killing the host adb server and keep the module supervisor | UI fork |
| `a0ce28d` | habillage | fix(knead): clean flat arrow and align Tare with Continuer | UI fork |
| `daa6665` | habillage | feat(knead): neon gradient arrow with aligned Tare | UI fork |
| `52fe4ca` | habillage | fix(ui): add breathing room around the program card and home button | UI fork |
| `9b7751d` | mixte | feat(recipes): show liquids in cl and reflow the weigh readout | garder/porter |
| `81e5457` | habillage | feat(ui): simplify the weigh readout to grams | UI fork |
| `597a1b4` | habillage | feat(ui): add cached neon rims and tactile button feedback | UI fork |
| `1d5dc3c` | mixte | fix(ui): bevel buttons with a lighter face and gradient rim | garder/porter |
| `0bae708` | mixte | Revert "fix(ui): bevel buttons with a lighter face and gradient rim" | garder/porter |
| `fd6a99d` | habillage | Revert "feat(ui): add cached neon rims and tactile button feedback" | UI fork |
| `588455e` | mixte | feat(recipes): add opt-in community catalogue from the site API | garder/porter |
| `e2eed03` | mixte | feat(recipes): import and adapt MC3 recipes for the MC2 | garder/porter |
| `02e888d` | habillage | feat(recipes): surface MC3 adaptation warnings before cooking | UI fork |
