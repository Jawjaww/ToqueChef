package app.toquechef.core.design

/**
 * Géométrie de la page Cuisson manuelle, calculée pour le canevas **réel**.
 *
 * La page a d'abord été dessinée pour un écran large : trois molettes de 360 unités ne rentrent
 * pas dans les 1024 unités de la cible (Monsieur Cuisine Connect première version), et elles
 * étaient rognées à gauche et à droite. Tout est désormais dérivé d'un budget de place, avec un
 * plancher pour ne pas devenir illisible.
 */
data class DialGrid(
    /** Diamètre des molettes, en unités de mise en page. */
    val dial: Float,
    /** Marge au-dessus de la première molette. */
    val top: Float,
    /** Écart constant entre deux molettes. */
    val gap: Float,
    /** Distance du centre des molettes à la ligne des quatre pastilles. */
    val bandDy: Float,
    /** Diamètre des pastilles de commande. */
    val control: Float,
    /** Diamètre des pastilles d'angle (poids, température). */
    val badge: Float,
) {
    /** Largeur occupée par la rangée de molettes. */
    val rowWidth: Float get() = 3 * dial + 2 * gap

    /** Hauteur occupée par le bloc, du haut de la molette au bas des pastilles. */
    val stackHeight: Float get() = top + dial / 2f + bandDy + control
}

object DialGrids {

    const val MIN_DIAL = 220f
    const val MAX_DIAL = 320f
    /** Part de la largeur réellement utilisée : les molettes ne touchent pas les bords. */
    const val WIDTH_USE = 0.90f
    const val GAP = 32f
    /**
     * Distance du centre des molettes à la ligne des commandes, en multiples du diamètre.
     * À 0,21 les pastilles mordaient sur la couronne de crans ; il faut passer sous le crantage.
     */
    const val BAND_RATIO = 0.34f
    const val CONTROL_RATIO = 0.27f
    const val BADGE_RATIO = 0.34f

    /**
     * @param widthUnits  largeur du canevas en unités (`Ui.widthUnits`)
     * @param heightUnits hauteur du canevas en unités (`Ui.heightUnits`)
     * @param sidePad     marge gauche et droite du contenu
     * @param vPad        marge haute et basse du contenu
     * @param chrome      hauteur du décor fixe : barre du haut + barre machine
     */
    fun solve(
        widthUnits: Float,
        heightUnits: Float,
        sidePad: Float = 10f,
        vPad: Float = 8f,
        chrome: Float = 156f,
    ): DialGrid {
        val contentW = widthUnits - 2 * sidePad
        val contentH = heightUnits - chrome - 2 * vPad
        val widthBudget = (contentW - 2 * GAP) / 3f * WIDTH_USE
        // Les pastilles se posent à mi-hauteur de la molette : le bloc occupe
        // (0,5 + bandDy + control) fois le diamètre, pas le diamètre entier.
        val heightBudget = contentH / (0.5f + BAND_RATIO + CONTROL_RATIO)
        val dial = minOf(widthBudget, heightBudget).coerceIn(MIN_DIAL, MAX_DIAL)
        val bandDy = dial * BAND_RATIO
        val control = dial * CONTROL_RATIO
        val stack = dial / 2f + bandDy + control
        val top = ((contentH - stack) / 2f).coerceIn(8f, 72f)
        return DialGrid(
            dial = dial,
            top = top,
            gap = GAP,
            bandDy = bandDy,
            control = control,
            badge = dial * BADGE_RATIO,
        )
    }
}
