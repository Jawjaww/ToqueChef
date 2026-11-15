package app.toque.ui.screens

import app.toque.core.i18n.tr
import app.toque.ui.Icon

/**
 * Catalogue des programmes automatiques : c'est la seule définition, partagée par la barre de
 * cartes et par l'écran de détail. Ajouter un programme, c'est ajouter une entrée ici et sa photo
 * dans `assets/programs/`.
 *
 * Les photos sont fournies par le propriétaire du projet et générées par IA (voir
 * `docs/ASSETS-CREDITS.md`) : elles ne viennent d'aucune banque d'images.
 */
enum class Programme(
    val key: String,
    val photo: String,
    val title: String,
    val description: String,
    val icon: Icon.Kind,
) {
    KNEAD(
        key = "knead",
        photo = "programs/knead.webp",
        title = tr("Pétrir"),
        description = tr("Pâtes à pain, pizza, brioche. Alterne sens inverse et normal à vitesse 4."),
        icon = Icon.Kind.KNEAD,
    ),
    STEAM(
        key = "steam",
        photo = "programs/steam.webp",
        title = tr("Cuisson vapeur"),
        description = tr("Mettez au moins 500 g d'eau dans le bol. 120 °C, la lame reste immobile."),
        icon = Icon.Kind.STEAM,
    ),
    SAUTE(
        key = "saute",
        photo = "programs/saute.webp",
        title = tr("Sauter"),
        description = tr("Dorer oignons, lardons, viandes à 130 °C, avec un brassage doux en sens inverse."),
        icon = Icon.Kind.FLAME,
    ),
    RICE(
        key = "rice",
        photo = "programs/rice.webp",
        title = tr("Riz"),
        description = tr("Cuisson par absorption, puis repos couvercle fermé. Le riz ne colle pas."),
        icon = Icon.Kind.POT,
    );


}
