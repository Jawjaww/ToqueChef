# Navigation à la molette — décision et contrat

## Deux états

- **NAVIGATION** : rotation = commande précédente/suivante ; appui court = action, ou entrée en
  édition pour un réglage continu.
- **ÉDITION** : rotation = valeur active uniquement ; appui court = sortie d'édition, focus
  conservé, appui consommé.

Aucun écran ne réimplémente cette mécanique. `Screen.onKnob`, `onKnobPress` et `onKnobRelease`
ont été supprimés : le parcours commun passe par `KnobNav` et le modèle pur `KnobModel`
(`core/.../ui/KnobModel.kt`).

## Découverte des commandes

Une vue devient une cible si elle est réellement cliquable avec un écouteur de clic, ou si elle
est marquée explicitement :

- `Knobs.adjustable(view, KnobAdjustable, id)` : réglage continu (cadrans manuels, People, durée
  d'exécution) ; les enfants ne sont pas scannés ;
- `Knobs.section(view, KnobSection, id)` : liste à navigation interne (grille de recettes) ;
- `Knobs.text(view, id)` : champ texte (Hôte, Port, Recherche) ;
- `Knobs.action(view, action, id)` : action explicite sans clic réel ;
- `Knobs.ignore(view)` : secret tactile/élément non navigable, avec ses enfants ;
- `Knobs.notTarget(view)` : la vue elle-même n'est pas une cible, ses enfants restent scannés.

`isFocusable` seul ne crée jamais une cible.

## Ordre et restauration

Groupes : `CHROME` (barre haute), `CONTENT`, `MACHINE` (barre machine). Focus initial sur la
première commande du contenu ; bouclage global ; l'id de la cible est mémorisé par écran et
restauré au retour. L'horloge de la barre haute est un secret tactile, ignoré du parcours.

Une seule section à navigation interne subsiste : la grille de recettes. Elle gère le déplacement
ligne par ligne, le défilement, et rend `false` à ses limites pour laisser le nav sortir vers la
cible précédente/suivante. La carte d'étape de la recette guidée n'est **pas** une section : ses
commandes réelles (action principale, Étape précédente, Étape suivante/Passer, Arrêter,
Personnaliser, Tare, barre machine) sont des cibles ordinaires.

## Focus pendant les mises à jour

- valeurs : `onValuesChanged` redessine le ring si nécessaire, sans changer index/édition ;
- géométrie : `onLayoutChanged` repositionne le ring, sans changer index/édition ;
- commandes : `onTargetsChanged` rebinde seulement quand la liste/visibilité réelle change,
  conserve l'id et l'édition si possible.

Aucun snapshot ne reconstruit le parcours ni ne vole le focus. Le ring suit le défilement et les
changements de disposition.

## Visibilité du ring

Le ring indique l'usage de la molette ; il n'est pas permanent. C'est un contour BRAND statique
qui suit la forme de la commande, assez visible sur un bouton vert, sans ajouter une seconde
bordure statique aux cartes. **Aucune animation ne part à l'arrivée du focus** : le contour
apparaît net après un cran ou un appui.

- après **5 s sans aucun mouvement ni appui**, un unique halo clair s'élargit puis s'efface ;
  tout cran, appui ou changement de cible annule ce halo et reporte le délai ;
- l'animation ne se répète pas tant qu'aucun mouvement ne l'a réarmée ;
- le tactile le masque ;
- la fermeture du clavier ne le réaffiche pas ;
- snapshots, rafraîchissements et changements de disposition ne le réaffichent pas ;
- il revient au prochain cran ou au prochain appui de molette, hors clavier système ;
- quand il est masqué : une rotation révèle **et** déplace ; le premier appui révèle seulement ;
  l'appui suivant agit ;
- la cible logique est conservée quand le ring est masqué ;
- un écran/dialogue ouvert à la molette garde un focus visible ; ouvert au tactile, il n'affiche
  pas le ring ;
- aucun délai de disparition automatique.

## Clavier système

Les champs Hôte, Port et Recherche sont des cibles de navigation. L'appui ouvre le clavier natif.
Pendant que le clavier est visible, ToqueChef suspend sa navigation, masque son ring et ne déclenche
aucune action derrière le clavier. Aucun geste de fermeture automatique n'est ajouté : ToqueChef ne
prétend pas parcourir un clavier système distinct. Si ses touches/commande de fermeture sont
accessibles aux événements de la molette, elles sont utilisées telles quelles ; sinon la saisie et
la fermeture se font au tactile. Aucun clavier personnalisé.

La **visibilité réelle** du clavier se mesure sur la zone visible de la fenêtre
(`getWindowVisibleDisplayFrame` + `ImeVisibility`) : un IME masque une part importante du bas de
l'écran. `InputMethodManager.isActive()` ne sert plus de signal, car il reste vrai tant qu'un
`EditText` a le focus, même clavier fermé — c'était la cause de la molette inerte sur la page
Recettes. Un champ texte ne prend plus le focus à l'ouverture d'une page : le focus va au
conteneur, qui ne dessine rien, si bien que la molette fonctionne dès l'arrivée. Le champ ne prend
le focus qu'à l'appui ou au toucher ; à la fermeture du clavier, le focus natif est rendu au
conteneur et le cran suivant navigue de nouveau.

## Événements

### Molette mécanique calibrée : deux phases = un cran

La molette envoie **deux phases par cran**, et leur ordre porte le sens :

- `F6 → F7` = un cran à droite ; `F7 → F6` = un cran à gauche ;
- une phase isolée, sans partenaire dans les 200 ms, compte pour un cran dans son propre sens
  (`F6` à droite, `F7` à gauche) ;
- une phase identique répétée est un rebond, pas un cran ;
- `F5` est l'appui de la molette ; sans calibration enregistrée, `F6`/`F7`/`F5` sont reconnus
  par défaut sur le robot. Un `F5` reçu pendant la fenêtre de rotation active est ignoré comme
  parasite, mais le clic normal reste actif.

La calibration enregistrée reste une surcharge pour un autre périphérique ; elle n'est pas
nécessaire sur le robot. Fenêtre de lecture : 150 ms. Une phase seule est finalisée dès que le délai de paire de 200 ms
est écoulé. Aucune direction n'est devinée à l'aveugle et aucun cran n'est annulé après coup.
La rotation rapide n'est plus rejetée. Le décodeur distingue un cran isolé d'un geste rapide ;
le cadran Durée applique lui-même le pas :

- paliers progressifs selon le nombre cumulé de crans du sens actif :
  - 1er cran : **1 minute** ;
  - 2e cran : **4 minutes** ;
  - 3e et 4e : **8 minutes** par cran ;
  - 5e et plus : **12 minutes** par cran ;
- **très rapide** : seulement après **12 crans** dans la session, un paquet de ≥ 8 crans du
  même sens ou deux paquets à < 60 ms va directement au bout du cadran (99 minutes, borné
  par `DurationStep`) ;
- les crans opposés sont ignorés tant que **650 ms** ne se sont pas écoulés sans cran ;
- un **calme ≥ 650 ms** réarme le sens et le compteur ;
- chaque cran décodé est filtré individuellement : un cran de sens opposé est ignoré, même
  s’il est dans le même paquet qu’un cran accepté (`KnobPhaseDecoder.lastNotchDirections`) ;
- maximum : 99 min (15 min à vitesse > 6).

Les crans sont ceux du décodeur de paires (`KnobPhaseDecoder`) ; le pas de 15 minutes et la
grille `15…99` ont disparu. Le tactile reste à ±1 minute.

Vitesse et température restent strictement à ±1 ; une pause de
plus de **1,2 s** ou un changement de sens remet la série à zéro et le cadran repasse au pas
d'une minute.

### Molette de température (troisième cadran)

La capture `temp-knob-01` montre qu'elle envoie **une phase seule F6 ou F7**, pas de F5 et pas de
paire : `F6` = un cran qui monte, `F7` = un cran qui descend. En rotation rapide, les phases se
mélangent et l'ordre des paires n'est pas fiable (41 F6→F7 contre 41 F7→F6).

Quand le cadran Température est en édition, le **premier cran lent verrouille le sens** :

- une phase après un trou (≥ 400 ms) n'est qu'une **candidate** : elle ne change le sens
  qu'après **250 ms de calme** (cran lent confirmé), et applique alors 1 niveau (**5 °C**) ;
- si des phases rapides suivent, la candidate est un parasite : le sens verrouillé est
  conservé et les paliers continuent dans ce sens ;
- en rotation rapide, les phases accélèrent dans le sens verrouillé par paliers de 3 niveaux
  (**15 °C**) au plus toutes les 180 ms ;
- la première phase qui arrive après **450 ms de calme** ouvre elle-même une nouvelle session
  dans le décodeur : le sens verrouillé est oublié, sans sortir de l'édition, sans animation de
  graduation, sans clic et sans changer le ring. Aucun timer, donc aucune course avec le premier
  front du geste suivant ; le prochain geste choisit librement son sens ;
- dans un même geste, toute phase opposée est ignorée (elle ne peut pas inverser le sens) ;
  c'est seulement le micro-arrêt de 450 ms qui autorise un nouveau sens, y compris l'inverse.

Ainsi, une rotation rapide continue de monter (ou de descendre) au lieu d'osciller, et un arrêt
permet de repartir dans l'autre sens sans quitter le cadran. Le clic `F5` reste le clic du
sélecteur ; hors édition, la molette garde la navigation.

### Verrou de sens de la Durée

Quand le cadran Durée est en édition, le même principe s'applique aux **crans décodés** par
`KnobPhaseDecoder` (pas aux phases brutes : le compagnon d'une paire ne doit pas compter) :

- le premier cran d'une session verrouille immédiatement le sens ;
- chaque cran décodé dans le sens opposé est ignoré : aucun pas, aucun `afterEdit`, aucun son,
  même s'il est mélangé à des crans du bon sens dans la même fenêtre ;
- les crans opposés sont ignorés tant que **650 ms** ne se sont pas écoulés sans cran ;
- après un **calme de 650 ms**, la session est réarmée et le premier cran suivant choisit
  librement le sens, y compris l'inverse ;
- le pas est de **1 minute pour les cinq premiers crans**, puis de **10 minutes** (`DurationKnob`
  + `DurationStep`) ; hors édition, la molette navigue normalement. Le décodeur fournit le
  nombre de crans de la fenêtre (`KnobTurn.notches`), donc cinq crans rapides comptent bien
  cinq minutes avant l'accélération.

### Chemin legacy (clavier/souris non calibré, `AXIS_SCROLL`)

- `ACTION_DOWN` avec `repeatCount == 0` = appui court ; les répétitions sont ignorées ;
- pour un clavier ou une souris non calibrés, et pour `AXIS_SCROLL`, l'ancien filtre direct reste
  utilisé : un cran par impulsion, verrou de sens de 180 ms, groupes de 2 à 4 crans sur une
  rotation rapide ;
- `ACTION_UP` consommé, jamais transformé en action dans un écran/dialogue ouvert entre-temps ;
- une pression commencée dans un écran ne déclenche rien dans la nouvelle fenêtre ;
- le maintien n'est pas utilisé pour Turbo ; Turbo reste tactile tant que le matériel réel ne l'a
  pas confirmé.

## Vérification

Tests unitaires : `KnobModelTest`, `KnobPhaseDecoderTest` (couples, témoin, crans lents, rampe),
`KnobDirectionFilterTest` (chemin legacy), `ImeVisibilityTest` (clavier réel contre petits insets),
`DesignTest` (contraste focus/sélection). Vérifications émulateur API 23 : parcours complet, sortie
de grille, accès aux commandes après une grille, Pause/Stop en recette guidée, stabilité
focus/édition pendant snapshots, absence de double action, champs texte et clavier.

Parcours Recettes à contrôler à chaque changement de navigation ou de clavier : arriver sur la page
sans toucher (pas de curseur dans la recherche, ring sur la barre), tourner jusqu'aux filtres puis
à la grille, ouvrir un poster, revenir, ouvrir la recherche, taper, fermer le clavier, puis vérifier
qu'un cran de molette navigue de nouveau. Même contrôle sur Réglages › Hôte/Port.

Les tests émulateur ne valident pas les événements physiques du robot. La molette réelle se vérifie
sur le robot : geste lent, geste rapide dans les deux sens, puis 60 min sur le cadran durée. Aucun
flash ni installation sur le robot n'est effectué par cette procédure.
