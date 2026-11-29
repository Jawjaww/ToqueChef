# Modèle des boutons rotatifs

![Référence officielle des molettes — Monsieur Cuisine Connect](rotary-dial-reference-clean.jpg)

La photographie ci-dessus est **le modèle visuel de référence** des trois boutons rotatifs de ToqueChef.
Elle est conservée dans la documentation, jamais dans les ressources de l'application : le dessin
reste vectoriel/procédural et s'adapte aux dimensions de l'écran.

## Caractéristiques à reproduire

- Une face circulaire claire et unie au centre ; pas de boule, de dôme ou de reflet diffuseur.
- Un chanfrein net formé de deux arêtes concentriques : face plane, bande de chanfrein puis paroi
  extérieure. Les transitions sont géométriques, jamais un dégradé arrondi sur toute la largeur.
- Une ombre de pose diffuse, surtout visible à gauche et sous le disque, sans rectangle ni halo
  sombre uniforme autour de la molette.
- Une couronne de graduations grises **toutes identiques**, rectangulaires et nettement séparées
  du disque. Seule la couleur distingue la progression ; longueur et épaisseur ne changent pas.
- Un curseur métallique sur la face, à 0,73 de son rayon. Il orbite pendant la rotation du
  bouton. Son rendu vient d'un **relevé** de la référence : disque conique (clair en bas à droite,
  sombre en haut), gorge sombre à son pourtour, et paroi de godet éclairée en bas à gauche. Le
  champ de luminance mesuré (15 rayons × 36 angles) est rejoué par interpolation, pas réinventé.
- Un petit repère inférieur fixe et discret.
- Une typographie fine et une icône sous la valeur, comme sur le modèle.

Les interactions, valeurs, seuils de sécurité, annonces TalkBack et contrôles moteur ne font pas
partie de cette référence graphique et restent régis par le code existant.

## État figé — novembre 2026

Ce document décrit le modèle visuel **en vigueur**. Les décisions prises en le construisant :

- **Fond** : dégradé vertical gris très clair (`#F2F2EF` → `#E9E9E5`), plus neutre que l'ivoire
  d'origine ; il s'accorde avec la face des molettes.
- **Accents** : orange (`#D9954A`), et non plus le vert botanique. Le vert ne subsiste que pour les
  états sémantiques (succès, alerte).
- **Commandes** : quatre disques dans les espaces libres entre les molettes, plus le bouton
  Démarrer. Motif commun — une face au dégradé doux, un liseré fin, **aucune ombre portée**,
  **aucun chanfrein**, **aucun reflet**. Deux tracés par bouton.
- **Pastilles d'angle** (poids, température) : disques **opaques** gris, sans relief et non
  cliquables — ce sont des afficheurs, pas des commandes.
- **Aucun élément de la page ne bouge** quand un programme démarre ou s'arrête : seule la barre
  machine apparaît, et le bouton Démarrer disparaît pendant une cuisson.
- Toute couleur vit dans `app/src/main/kotlin/app/toquechef/ui/design/` ; `DesignTest` fait échouer la
  construction sinon.
