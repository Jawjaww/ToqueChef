package app.toquechef.ui.screens

import app.toquechef.core.i18n.tr
import app.toquechef.ui.Icon

/**
 * Catalogue des programmes automatiques : une seule définition, partagée par la barre de cartes
 * et par l'écran de détail.
 *
 * Chaque programme porte deux textes distincts, et c'est volontaire :
 *  - [description] tient en une ligne sur la carte, elle dit *ce que fait* le programme ;
 *  - [steps] est la marche à suivre affichée dans l'écran de détail, elle dit *ce que
 *    l'utilisateur doit faire*. La répéter sur la carte était inutile.
 */
enum class Programme(
    val key: String,
    val photo: String,
    val title: String,
    val description: String,
    val steps: List<String>,
    val icon: Icon.Kind,
    /** Photo du guide de cuisson. La carte montre un plat, le guide montre le geste. */
    val pipelinePhoto: String = photo,
    /** Nom et texte du pattern d'exécution : plus doux que le titre du catalogue. */
    val runTitle: String = title,
    val runDescription: String = description,
    /**
     * Photo plein écran derrière l'écran d'exécution (1024×600 de préférence). Vide tant qu'un
     * visuel dédié n'existe pas : le pattern reste sombre, sans détourage approximatif.
     */
    val backgroundPhoto: String = "",
) {
    KNEAD(
        key = "knead",
        photo = "programs/knead.webp",
        title = tr("Pétrir"),
        description = tr("Pâtes à pain, pizza, brioche."),
        steps = listOf(
            tr("Peser l'eau d'abord : la farine s'en déduit, à 60 %."),
            tr("Mettre le sel et la levure en dernier, juste avant de pétrir."),
            tr("Ne pas dépasser 2 minutes : au-delà, la pâte se réchauffe et perd son réseau."),
        ),
        pipelinePhoto = "programs/knead-pipeline.webp",
        backgroundPhoto = "backgrounds/mixing_bowl_1024x600.webp",
        icon = Icon.Kind.KNEAD,
    ),
    STEAM(
        key = "steam",
        photo = "programs/steam.webp",
        title = tr("Cuisson vapeur"),
        description = tr("Légumes, poissons, viandes à l'étouffée."),
        steps = listOf(
            tr("Verser au moins 500 g d'eau dans le bol, jamais moins : la vapeur doit durer."),
            tr("Remplissez le panier sans tasser, et posez-le sur les supports."),
            tr("La lame reste immobile pendant toute la cuisson : c'est normal."),
        ),
        pipelinePhoto = "programs/steam-pipeline.webp",
        icon = Icon.Kind.STEAM,
    ),
    SAUTE(
        key = "saute",
        photo = "programs/saute.webp",
        title = tr("Rissoler"),
        description = tr("Viande hachée, oignons, légumes saisis à 130 °C."),
        steps = listOf(
            tr("Coupez viande hachée, oignons et légumes en morceaux réguliers, sans les écraser."),
            tr("Le brassage se fait en sens inverse, à vitesse 1, pour ne pas réduire en purée."),
            tr("Ne remplissez pas le bol au-delà des deux tiers : la préparation doit remuer librement."),
        ),
        pipelinePhoto = "programs/saute-pipeline.webp",
        runTitle = tr("Rissolage"),
        runDescription = tr("Fonds de sauce, oignons grillés, ail, herbes, épices, viande hachée, huile. Dorés et parfumés."),
        backgroundPhoto = "backgrounds/browning_1024x600.webp",
        icon = Icon.Kind.FLAME,
    ),
    RICE(
        key = "rice",
        photo = "programs/rice.webp",
        title = tr("Riz"),
        description = tr("Cuisson par absorption puis repos."),
        steps = listOf(
            tr("Rincez le riz jusqu'à ce que l'eau soit presque claire, puis égouttez-le."),
            tr("Respectez le poids d'eau indiqué pour la variété : c'est lui qui fait la cuisson."),
            tr("À la fin, laissez reposer couvercle fermé, puis égrenez à la spatule. Ne mixez pas."),
        ),
        pipelinePhoto = "programs/rice-pipeline.webp",
        backgroundPhoto = "backgrounds/rice_1024x600.webp",
        icon = Icon.Kind.POT,
    ),
    EGGS(
        key = "eggs",
        photo = "programs/eggs.webp",
        title = tr("Œufs"),
        description = tr("À la coque, mollet ou dur, au panier vapeur."),
        steps = listOf(
            tr("Piquer le gros bout des œufs, puis posez-les dans le panier vapeur."),
            tr("Verser 500 ml d'eau froide dans le bol et refermer."),
            tr("À la fin, plongez les œufs dans l'eau froide : la cuisson s'arrête net."),
        ),
        icon = Icon.Kind.POT,
        pipelinePhoto = "programs/eggs-pipeline.webp",
        backgroundPhoto = "backgrounds/eggs_1024x600.webp",
    );

    companion object {
        fun of(key: String?): Programme? = values().firstOrNull { it.key == key }
    }
}
