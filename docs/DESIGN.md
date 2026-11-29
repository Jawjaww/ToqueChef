# Design system ToqueChef — Clair & Vert vif

## Périmètre

- Palette, typographie, espacements, rayons et traits centralisés.
- Composants natifs Kotlin/Canvas, sans Compose ni nouvelle dépendance.
- Refonte de Cuisson manuelle ; les autres écrans héritent des tokens via `Ui`.
- Barre supérieure et barre machine recolorées via la façade `Ui`.
- Décor photo optionnel, pré-composé dans un bitmap RGB_565 de 1024×600.
- Aucune modification de la logique moteur, du protocole, de `SafetyPolicy` ou des règles de commande.

## Tokens

La palette de référence est définie dans `core/.../design/Palette.kt` et exposée à l'application par `ui/design/Tokens.kt`.

| Token | Valeur | Usage |
|---|---|---|
| BG | #FFFFFF | fond clair |
| SURFACE | #FFFFFF | cartes et cadrans |
| SURFACE2 | #F3F6F2 | champs et surfaces secondaires |
| SURFACE3 | #F2F5F1 | appui et pistes |
| STROKE | #DCE4DA | filet décoratif |
| STROKE_STRONG | #8A7C66 | bordure de champ |
| TEXT | #3F4844 | texte principal |
| TEXT2 | #636D68 | texte secondaire |
| TEXT3 | #5C6661 | mentions |
| BRAND | #00B85C | encre unique : cerclage, icônes, polices, contours |
| BRAND_PRESSED | #00A651 | appui de l'encre |
| BLOOM | #00C853 | aplats d'icônes (maison, lecture, chevrons, coches) |
| BLOOM_PRESSED | #00B85C | appui d'un aplat d'icône |
| BLOOM_DEEP | #00B85C | aplats qui portent du texte (boutons, filtres, interrupteurs) |
| BLOOM_DEEP_PRESSED | #00A651 | appui d'un aplat avec texte |
| BLOOM_BORDER | #00A651 | contour des aplats, un cran plus dense que l'encre |
| ON_BLOOM | #FFFFFF | encre blanche posée sur un aplat |
| START_TOP / START_BOTTOM | #00C853 / #00B85C | dégradé des pastilles d'icônes |
| CTA_TOP / CTA_BOTTOM | #00B85C / #00A651 | dégradé des boutons avec libellé |
| WASH_BRAND | #E6FFF0 | fond d'icône sélectionnée, filigrane |
| ACCENT | #00B85C | icônes et libellés d'accent, même encre que BRAND |
| OK / WARN / DANGER / COOL | #2E6B3E / #8A5A2B / #A8322A / #1F5F7A | états sémantiques |

Le vert du milieu #00B85C est l'**encre unique** : `BRAND` = `ACCENT` = #00B85C, pour le cerclage
du curseur, les icônes, les polices d'accent et l'essentiel des contours. C'est le juste milieu
entre l'ancien contour sombre et la flèche claire ; le halo clair de l'overlay garde le focus
visible. L'icône ToqueChef prend l'aplat plus lumineux #00C853. Les aplats vifs portent une encre
**blanche** (`ON_BLOOM`) : `BLOOM` (#00C853) pour les aplats d'icônes et `BLOOM_DEEP` (#00B85C)
pour ceux qui portent un libellé (boutons, filtres, interrupteurs). Le blanc y tient 2,6:1, le
choix de marque pour garder l'éclat du vert ; les textes courants restent sur les fonds clairs et
respectent le seuil AA. Les couleurs d'état de sécurité restent sémantiques et ne sont pas
remplacées par la couleur de marque.

## Typographie et géométrie

Polices système Android uniquement. Grille de référence : 1024×600, mise à l'échelle par `Ui.u()`.

- Tailles : display 120, H1 40, H2 28, H3 24, H4 20, body 18, small 16, micro 15, caption 13.
- Espacements : 4, 8, 12, 16, 20, 24, 32, 40, 56.
- Rayons : pilule 999, carte 28, petite carte 20, badge 14.
- Traits : 1 px décoratif, 2 px sélection, 3 px focus.

## Composants

- `SurfaceCard` : surface opaque, filet fin, aucune ombre dynamique.
- `Dial` : cercle 216, arc 270°, 46 graduations espacées de 6°, valeur 64, légende 15. Canvas invalide uniquement si les valeurs changent.
- `RoundButton` : cercle 72, icône 28, libellé 15 sous le cercle.
- `PrimaryButton` : hauteur 68, dégradé START_TOP → START_BOTTOM, libellé blanc, focus vert profond.
- `HoldRoundButton` : action Turbo maintenue, relâchement transmis à la commande existante.
- `WeightBadge` : valeur de poids et état de connexion.
- `Focusable.states` : fond et anneau focus/selection explicites, sans highlight blanc système.

## Cuisson manuelle

Géométrie horizontale exacte dans la grille 1024 : marges 24 + zone cadrans 680 + gouttière 20 + panneau droit 276 + marge 24 = 1024.

Les trois cadrans Durée, Température et Vitesse gardent leurs actions −/+ et leur sélection par molette. Le cadran température distingue la consigne (valeur centrale) de la mesure réelle (légende et repère). Le cadran vitesse garde la consigne et représente la vitesse mesurée par un repère. Le panneau droit garde le poids mesuré, l'avertissement de sécurité et l'action Démarrer/Reprendre. Normal, Inverse, Lame, Fouet et Turbo restent disponibles ; Turbo conserve son comportement d'appui maintenu.

Le contrôle de sécurité continue d'utiliser `SafetyPolicy.checkJob`, `a.startJob`, `machine.adjust`, `machine.resume` et les callbacks existants. Aucun changement au contrôleur machine.

## Recettes

- **Catalogue** : trois colonnes, photo plein cadre, voile sombre en bas et informations (titre, note, durée) en surimpression. L'étoile de favori est une pastille claire posée sur la photo.
- **Fiche** : deux colonnes 54 / 46. La photo occupe toute la hauteur de la colonne droite, avec titre, métadonnées et auteur sur un voile ; la colonne gauche garde les actions et les ingrédients. Les étapes et les avis s'ouvrent dans des modales de 840 × 500 : la page reste une vue d'ensemble.
- **Cuisson** : la photo de la recette occupe 46 % de la largeur, la consigne 54 %. La consigne n'est **jamais ellipsée** : elle est écrite à taille fixe (28) dans une zone défilante, suivie immédiatement de la carte de réglage ; pas de grand vide entre les deux. La carte de pesée n'affiche que le poids cible (pas le libellé du pas, qui duplique la consigne) et la tare est un bouton. Précédent est une pastille chevron, sans mot.
- Aucune règle métier n'est modifiée par ces écrans : seuls les appels existants (`tare`, `startJob`, `push(CookScreen)`) sont réutilisés.

## Guidage de cuisson

Le guide applique une règle simple : **une étape, une action principale, un état lisible**.

- **États** : à faire, à vérifier (réglage importé), en cours, en pause, arrêtée, faite, passée. L'état détermine l'unique gros bouton de la zone d'action : `J'ai vérifié le réglage`, `Lancer`, `Relancer` ou `Étape faite`. Le chevron suivant reste inactif tant que l'étape n'est ni faite ni passée ; le clic explique pourquoi. Les fonctions secondaires ne sont pas des boutons pleine largeur sur la photo. La ligne explicative du réglage importé est supprimée : le bouton principal dit déjà quoi faire ; l'avertissement de sécurité, lui, reste.
- **Pied compact** : le retour est à gauche hors photo ; l'action est dans l'**angle bas droit**, en pastille arrondie (rayon 999). Il n'y a **plus de chevron suivant séparé** : quand l'action `J'ai vérifié le réglage` ou `Lancer` existe, c'est elle qui occupe la zone ; quand elle n'existe pas (étape faite ou passée), le bouton `Étape suivante` / `Terminer` prend sa place, avec son chevron à droite. Hauteur réduite à 48, libellé centré verticalement, fond arrondi forcé pour ne jamais retomber sur un rectangle selon l'appareil.
- **Consultation et exceptions** : le bouton `Sommaire` ouvre la liste complète des étapes (textes entiers, réglages, états) **sans déplacer l'étape courante**. Son pied porte les exceptions de l'étape courante : `Passer cette étape` si elle n'est pas faite, `Refaire` si elle l'est déjà, et `Annuler la recette` pour abandonner le guide. Pendant un programme, le sommaire est en lecture seule et le bandeau indique le verrouillage.
- **Progression** : la seule façon d'avancer est `Étape faite` (manuelle), la fin du programme (machine), ou `Passer cette étape` avec confirmation. `Refaire` remet une étape faite ou passée dans le circuit. Le fait, le passage et l'étape courante sont enregistrés (`guidedDone`, `guidedSkipped`, `guidedStep`) et repris après redémarrage.
- **Ajustement** : le lien discret `Modifier` de la carte de réglage ouvre l'éditeur lié à l'étape ; `Appliquer` revient au guide avec le réglage effectif, sans écrire dans la recette Lidl. `Réinitialiser` revient au réglage d'origine. On lance ensuite l'étape depuis le guide. Le réglage ajusté est conservé pour la recette en cours, puis oublié à la fin, au redémarrage de la recette ou au démarrage d'une autre recette.
- **Fin de programme** : pas de saut automatique. L'écran reste sur `Programme terminé`, le signal sonore prévient, le chevron suivant s'active quand l'utilisateur est prêt. Le message `Bon appétit !` est un bandeau vert avec un texte clair.
- **Focus** : pendant un programme actif, la navigation du guide et la sortie de l'écran sont verrouillées ; la barre machine garde Pause et Stop. Après Stop, on peut quitter et reprendre plus tard.
- **Fiche et accueil** : sur l'accueil, une **seule ligne** `Recette en cours · <recette> · étape X · Y/Z faites`, cliquable pour reprendre, avec un bouton `Annuler` à droite et 24 de marge latérale. Dans la fiche, `Reprendre · étape X` et une rangée `Recommencer` / `Annuler`. `Recommencer` repart de zéro ; `Annuler la recette` abandonne le guide (confirmation, arrêt du programme actif si besoin) sans effacer la recette, les favoris ni les notes. L'annulation existe aussi au pied du sommaire.
- Aucune règle machine n'est modifiée : le guide ne fait qu'appeler `startJob`, `tare`, et les commandes existantes.
- **Pendant un programme** : la durée ne se règle plus — la ligne `− N min +` disparaît dès le départ, seules les pastilles d'extension (`+30 s`, `+1 min`, `+2 min`) restent. L'alerte de chauffe du moteur est réservée au **pétrissage** : une cuisson lente à vitesse 1 peut tourner longtemps sans risque, elle ne doit pas afficher d'avertissement de repos.

## Fiche recette (avant cuisson)

La fiche recette suit le pattern de cuisson : photo plein écran, barre haute transparente
(`ChromeStyle.Context(recipe.title, "Recette")`), carte blanche `CookingCard` à gauche
(440 de large, hauteur du contenu, centrée sur l'écran) et informations en overlay à droite.

- La carte ne contient plus la liste d'ingrédients : **Ingrédients**, **Étapes** et **Avis**
  sont trois labels de même facture ; chacun ouvre sa modale (`modalCard` + `scrollBar`,
  840 × 500) avec le bouton vert en bas.
- Le bouton vert de la fiche **suit la progression**, sans ressort : la carte prend la hauteur
  de son contenu, comme les cartes des programmes. La progression guidée ajoute
  Recommencer / Annuler juste au-dessus.
- Les pastilles durée/personnes/difficulté et la signature sont en bas à droite sur un voile ;
  le favori reste en haut à droite.
- Les ingrédients, les étapes, les avis, le favori et le démarrage ne changent pas de logique.

## Barre haute mutualisée

Une seule barre **sans fond** pour toute l'application : la bande sombre a disparu et seuls
les contrôles se posent sur le contenu (photo ou fond clair). Les textes passent en encre
sombre, l'action en pastille claire ; la maison reste un carré vert vif à icône blanche.

- à gauche, le chevron, la destination et un « Retour » discret sur une deuxième ligne ;
- au centre, la marque « ToqueChef » sur les écrans ordinaires, ou le contexte en cours
  (titre + (titre + sous-titre) sur une cuisson ;
- à droite, une action facultative (le Sommaire d'une recette), l'état de la base, l'heure,
  un filet et un peu d'air, puis la maison. L'heure ne touche plus le bouton d'accueil ;
- la maison garde son **carré vert vif dessiné de 36 px**, à icône blanche ; seule son
  aire tactile est étendue à environ 64 × 68 par un `TouchDelegate` (16 px autour, bord droit
  rogné par l'écran). Le dessin, la position et l'anneau de molette ne bougent pas ;
- sur une **photo plein écran**, un **voile fixe de 70 px (35 %)**, complété par une
  **ombre portée sur les textes blancs**, assure le contraste ; les contrôles passent alors en blanc. C'est un simple quad dégradé statique :
  ni flou, ni couche plein écran, ni bitmap — coût négligeable, même sur le MT6580 ;
- hors photo, aucun voile : les contrôles restent en encre sombre ;
- l'action « Sommaire » est une pastille à contour fin, texte blanc sur photo et texte sombre
  sur fond clair ; l'état de la base n'apparaît que sous forme d'alerte (Démo/Prête masqués) ;
- la barre machine du bas reste, elle, sombre.

`ChromeStyle.Brand` (défaut) et `ChromeStyle.Context(titre, sous-titre, action)` choisissent le
contenu du centre. La recette est toujours en `Context` (« Recette en cours », Sommaire) ; le
mode manuel porte son titre et « Mode manuel » ; les programmes leur nom et leur phase.

## Écran recette

L'écran de recette suit le même pattern que les programmes : photo de la recette plein écran,
`CookingCard` blanche à gauche (470 de large, hauteur du contenu, centrée sur l'écran),
voile léger sur la photo. La carte porte le **numéro d'étape en filigrane** (« 03 », « 06 ») en très grand vert clair
**derrière les écritures, sans prendre de hauteur** (le titre est la première ligne), puis la
**ligne de titre** : le titre de l'étape
(premier mot, 40 px) seul. En dessous, le contexte 24 px sur **4 lignes maximum** (le texte
intégral reste dans le Sommaire) ; quand la fin de la consigne nomme un outil
(« Bol mixeur », « Pétrin », « Panier de cuisson »), il sort de la carte : un **panneau translucide à droite** (photo + nom) le montre, centré avec la
carte, et le « · outil » est retiré du contexte pour ne pas le répéter. Pour le **pétrin**, le
panneau compose le bol, le pétrin au-dessus et une flèche du pétrin vers le bol. Un pas **Turbo**
n'affiche pas ce panneau : la **lame** est intégrée dans la pastille d'impulsion. Manuel et guidé
partagent le même pipeline `TurboPress` : limite 3 s unique, remise au repos du bouton à la coupure,
même toast. Le bloc de réglages
dans la carte n'a **aucun fond** : le grand numéro reste visible derrière. « Arrêter la recette »
**efface la progression** (plus de « Recette en cours » ni de « Reprendre »). Un pas Turbo montre la **lame**.
Une étape déjà faite masque la ligne d'outil (le nom est aussi retiré du contexte). La carte n'a
**aucune ombre** ; son haut reste sous la barre (garde-fou à 82 px).
Puis le bloc « Réglages » (avec l'engrenage à sa droite) si l'étape a une machine, et le bouton
vert. Plus de badge de progression, plus de pesée ni de pied dans la carte.
La hauteur du corps est calculée explicitement : contenu + respiration + action, avec un
minimum de 226 px (numéro 150 + 12 + bouton 64) pour que le filigrane et le bouton cohabitent
sans jamais se chevaucher ni se rogner.

La **pesée** vit dans un médaillon circulaire blanc à anneau vert, posé à droite de la carte :
« PESER 300 G », la valeur live et « Tare » en **pastille verte avec ombre**. Il n'apparaît
que sur les étapes qui pèsent.

Le **pied** « Étape précédente » / « Arrêter la recette » est posé **tout en bas à gauche**,
sur une seule ligne, séparé par un **filet vertical**, en blanc sur un **voile dégradé pleine
largeur** (40 % en bas, fondu continu) — le même voile que celui du haut. « Arrêter la recette » arrête le programme et quitte la
cuisson en conservant la progression (la fiche proposera « Reprendre »).
Le Sommaire vit dans la barre haute ; la barre du bas
nomme la recette.

## Pattern d'exécution (cuisson)

L'écran d'exécution est un pattern, pas une variante du sauté :

- **Fond plein écran** : la photo dédiée du programme (1024 × 600) est posée derrière le chrome
  via `Screen.background()`. Le sauté utilise `backgrounds/rissolage.webp` ; les autres
  programmes restent sur un fond sombre opaque tant qu'un visuel dédié n'existe pas (pas de
  détourage approximatif).
- **Barre du haut sans fond** (`ChromeStyle.Context`) : plus de bande sombre, les contrôles
  se posent sur la photo, renforcés par un voile fixe de 70 px (35 %) et une ombre portée sur les textes. Destination et retour, nom du
  programme/recette et sous-titre, action « Sommaire », heure : tout passe en blanc ; la maison
  reste le bouton vert. Aucun flou, aucun plein écran alpha : le voile est un dégradé statique
  dessiné une fois. L'état « Démo »/« Prête » est masqué, seules les alertes apparaissent.
- **Carte blanche** (`CookingCard`) à gauche, **centrée verticalement** : titre en capitales en
  haut, réglage par une icône discrète à sa droite, description, pastilles température (rouge
  délavé, encre rouge) et brassage (bleu), puis « Prolonger de » et trois **pastilles rondes**
  à deux lignes (« +30 / s », « +1 / min », « +2 / min »). La hauteur suit le contenu, sans
  étirement inutile ; au-delà de la hauteur disponible, le corps de la carte défile et
  l'en-tête/l'action restent fixes. La même coque porte la préparation, le réglage, le
  programme et la fin.
- **Barre machine sombre** : nom + pastilles à gauche, « NN:NN écoulées » + « Fin à HH:MM » au
  centre, Pause (contour blanc) et Stop (rouge) à droite. En pause, l'heure de fin laisse la
  place à « En pause » ; à l'arrêt, au motif.
- **Recette guidée** : la barre haute reste transparente, la barre machine sombre s'applique
  pendant un travail machine ; la colonne de guidage reste inchangée.

Aucune règle machine n'est modifiée : le pattern ne lit que `Snapshot` et ne fait qu'appeler les
commandes existantes (Pause, Stop, `adjust`).

## Focus et navigation

Le focus est une **sélection logique de commande**, pas un curseur spatial. Deux états seulement :

- **navigation** : la rotation passe à la commande précédente/suivante ; l'appui active la commande, ou entre en édition pour un réglage continu ;
- **édition** : la rotation modifie la valeur active ; l'appui sort de l'édition, conserve le focus et ne déclenche aucune autre action.

Tous les écrans passent par le même `KnobNav` : aucune bande, carte ou grille ne réimplémente sa propre navigation. L'ordre est stable : barre haute, contenu, barre machine, avec bouclage. Le focus initial est la première commande du contenu ; la cible précédente est restaurée au retour sur un écran. Les cibles sont les vues réellement cliquables avec écouteur, ou des exceptions explicitement marquées (`Knobs.adjustable`, `Knobs.section`, `Knobs.text`, `Knobs.ignore`). `isFocusable` seul ne crée jamais une commande.

La découverte des cibles ne se fait pas à chaque snapshot. Trois mises à jour sont distinctes : valeurs (ring redessiné, index inchangé), géométrie (ring repositionné, index inchangé), commandes (rebind en conservant l'id et l'édition si possible). Une édition en cours n'est pas interrompue par une mise à jour de température, de poids ou de texte.

Une seule section a une navigation interne : la grille de recettes. Elle gère le déplacement ligne par ligne et le défilement ; à la première/dernière recette, la rotation sort vers la cible précédente/suivante. La carte d'étape de la recette guidée n'est **pas** une section : ses vraies commandes (action principale, étapes, arrêt, personnalisation, Tare, barre machine) sont dans le parcours commun.

Le focus visuel est un **ring unique**, dessiné par un overlay au-dessus de tout l'écran : contour BRAND statique qui suit la forme de la commande, lisible sur fond clair, bouton vert, pastille sélectionnée ou photo, sans déplacement de mise en page. Aucune animation à l'arrivée du focus : un unique halo clair ne part qu'après **5 s sans mouvement ni appui**, puis le contour redevient statique. L'édition ajoute une pastille statique à deux chevrons. Les composants ne peignent plus leur propre focus ; `state_selected` reste réservé aux états persistants.

Le ring est un indicateur d'usage de la molette : le tactile le masque, les snapshots/rafraîchissements/changements de disposition ne le réaffichent pas, et la fermeture du clavier ne le réaffiche pas. Il revient au prochain cran ou appui de molette ; son halo d'inactivité ne part qu'après 5 s sans mouvement. Quand il est masqué, une rotation révèle et déplace ; le premier appui révèle seulement, l'appui suivant agit. La cible logique est conservée pendant tout ce temps. Un écran/dialogue ouvert à la molette garde un focus visible ; ouvert au tactile, il n'affiche pas le ring.

La molette de température verrouille le sens sur un cran lent confirmé (F6 monte, F7 descend), applique 1 niveau (5 °C), avale le compagnon, puis accélère dans ce sens verrouillé par paliers de 3 niveaux (15 °C) toutes les 180 ms. Une phase après un trou n'est qu'une candidate : elle ne change le sens qu'après 250 ms de calme ; si des phases rapides suivent, elle est ignorée. La première phase qui arrive après 450 ms de calme ouvre une nouvelle session dans le décodeur (pas de timer : aucune course avec le premier front) : le sens verrouillé est oublié sans toucher à l'édition ni au ring, le prochain geste choisit son sens, et les phases opposées d'un même geste restent ignorées. Le cadran Durée en édition verrouille le sens sur le premier cran, filtre chaque cran décodé (les crans opposés sont ignorés même dans la même fenêtre) et applique des paliers progressifs selon le nombre cumulé de crans : 1 minute, puis 4 (2e), 8 (3e-4e) et 12 (5e+). Seulement après 12 crans, un paquet de ≥ 8 crans ou deux paquets à < 60 ms envoie au bout du cadran ; les crans opposés restent ignorés jusqu'à 650 ms de calme, qui réarme le sens et le compteur. Une rotation rapide ne peut donc plus osciller, et un arrêt permet de changer de sens sans sortir du cadran.

Le clavier système est un composant distinct : ToqueChef ne prétend pas parcourir ses touches. Les champs Hôte, Port et Recherche sont des cibles de navigation ; l'appui ouvre le clavier existant. Pendant que le clavier est visible, ToqueChef suspend sa navigation, masque son ring et ne déclenche aucune action derrière le clavier. Aucune fermeture automatique n'est ajoutée ; la saisie et la fermeture se font avec le clavier/tactile, et les limites réelles sont constatées sur l'émulateur.

La calibration du bouton rotatif mémorise le `deviceId` et les deux phases de la molette ; les touches d'un autre périphérique restent au système. Les répétitions d'appui (`repeatCount > 0`) sont ignorées. La molette calibrée envoie deux phases par cran : `F6 → F7` = droite, `F7 → F6` = gauche, une phase isolée après 200 ms = un cran dans son sens, une phase répétée = rebond ; `F5` est l'appui ; sans calibration, `F6`/`F7`/`F5` sont reconnus par défaut. Un `F5` reçu pendant la fenêtre de rotation active est ignoré comme parasite, le clic normal reste actif. La lecture se fait dans une fenêtre de 150 ms, sans direction devinée ni cran annulé. Sur le cadran Durée, chaque cran de molette avance de 15 minutes sur la grille 15, 30, 45, 60, 75, 90, 99 ; la valeur glisse vers le palier en ~220 ms et le réglage fin reste tactile. Le maximum est 99 min (15 min à vitesse > 6). Vitesse et température restent à ±1. Une pression qui ouvre un écran ou un dialogue ne peut pas activer une commande dans la nouvelle fenêtre.

## Budget graphique

- Pas de blur, glassmorphism, ombres dynamiques ni animation décorative.
- Icônes dessinées sur Canvas, aucune ressource PNG d'icône.
- Cadrans Canvas natifs ; pas d'images par valeur.
- Décor facultatif : un bitmap final RGB_565 1024×600 (1 228 800 octets, environ 1,17 Mio).
- Décodage des sources décoratives séquentiel et downsample ; images sources limitées à 60 Ko chacune, 180 Ko au total.
- En l'absence d'assets, repli sur un fond ivoire uni sans bitmap.
- Les mesures CPU/RAM/FPS et les captures 1024×600 / 1920×1080 restent à faire sur appareils.

## Contrastes et tests

`Palette.contrast` implémente le calcul WCAG. `DesignTest` vérifie texte ≥4,5:1, focus/selection ≥3:1, absence de couleurs littérales Kotlin hors `ui/design`, et budget des assets décoratifs.

Le test d'internationalisation existant `I18nTest` reste la source de vérité pour les clés `tr()`. Toute nouvelle chaîne doit exister dans `en.json`.

## Limites de cette livraison

Les trois sources photographiques CC0 sont sélectionnées et documentées dans ASSETS-CREDITS.md. Les binaires WebP optimisés ne sont pas encore intégrés ; le rendu se replie donc sur l'ivoire uni. Les captures visuelles, le D-pad réel, le bouton rotatif, les mesures thermiques et la balance doivent être testés sur le robot et sur la TV.
