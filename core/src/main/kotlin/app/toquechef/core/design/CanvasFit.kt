package app.toquechef.core.design

/**
 * Facteur d'échelle de la grille de mise en page.
 *
 * La référence est l'écran du Monsieur Cuisine Connect première version : 1024 × 600 paysage.
 * À cette taille, une unité de mise en page vaut exactement un pixel. Sur un écran plus grand,
 * tout grandit ensemble ; sur un écran plus petit, tout rétrécit ensemble — jamais l'un sans
 * l'autre, sinon les marges et les tailles de police divergeraient.
 */
object CanvasFit {

    const val REF_W = 1024f
    const val REF_H = 600f

    /** 1,0 sur la cible ; 0,9 si la barre d'état rogne 60 px de hauteur. */
    fun scaleFor(widthPx: Int, heightPx: Int): Float {
        val w = maxOf(widthPx, heightPx).toFloat()
        val h = minOf(widthPx, heightPx).toFloat()
        if (w <= 0f || h <= 0f) return 1f
        return minOf(w / REF_W, h / REF_H)
    }
}
