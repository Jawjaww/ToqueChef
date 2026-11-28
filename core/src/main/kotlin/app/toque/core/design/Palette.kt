package app.toque.core.design

/** Palette sémantique claire & Vert vif, testable sans Android. */
object Palette {
    val BG = 0xFFFFFFFF.toInt()
    val SURFACE = 0xFFFFFFFF.toInt()
    val SURFACE2 = 0xFFF3F6F2.toInt()
    val SURFACE3 = 0xFFF2F5F1.toInt()
    val STROKE = 0xFFDCE4DA.toInt()
    val STROKE_STRONG = 0xFF8A7C66.toInt()
    val TEXT = 0xFF3F4844.toInt()
    val TEXT2 = 0xFF636D68.toInt()
    val TEXT3 = 0xFF5C6661.toInt()
    /**
     * Encre verte unique du cerclage, des icônes, des polices d'accent et des contours.
     * C'est le juste milieu #00B85C, plus clair que l'ancien contour sombre.
     */
    val BRAND = 0xFF00B85C.toInt()
    val BRAND_PRESSED = 0xFF00A651.toInt()
    /**
     * Vert des aplats d'icônes (maison, lecture, chevrons, coches) : un cran plus lumineux
     * que l'encre, avec la même encre blanche ([ON_BLOOM]).
     */
    val BLOOM = 0xFF00C853.toInt()
    val BLOOM_PRESSED = 0xFF00B85C.toInt()
    /**
     * Vert des aplats qui portent du texte (boutons, filtres, interrupteurs, Tare) : le même
     * #00B85C que l'encre, pour que tout l'ensemble soit au même niveau.
     */
    val BLOOM_DEEP = 0xFF00B85C.toInt()
    val BLOOM_DEEP_PRESSED = 0xFF00A651.toInt()
    /** Bordure des aplats : un cran plus dense que l'encre pour garder la forme. */
    val BLOOM_BORDER = 0xFF00A651.toInt()
    val ON_BLOOM = 0xFFFFFFFF.toInt()
    /** Dégradé des pastilles d'icônes : vert lumineux, plus profond en bas. */
    val START_TOP = 0xFF00C853.toInt()
    val START_BOTTOM = 0xFF00B85C.toInt()
    val START_TOP_PRESSED = 0xFF00B85C.toInt()
    val START_BOTTOM_PRESSED = 0xFF00A651.toInt()
    /** Dégradé des boutons avec libellé : vert du milieu, plus profond en bas. */
    val CTA_TOP = 0xFF00B85C.toInt()
    val CTA_BOTTOM = 0xFF00A651.toInt()
    /** Face principale plus lumineuse, pour un dégradé franchement clair → profond. */
    val CTA_TOP_LIGHT = 0xFF20D16F.toInt()
    val CTA_BOTTOM_DEEP = 0xFF007A3D.toInt()
    /** Bas de la coque en relief : plus dense que la face. */
    val BEVEL_BOTTOM = 0xFF006B35.toInt()
    val CTA_TOP_PRESSED = 0xFF00A651.toInt()
    val CTA_BOTTOM_PRESSED = 0xFF008C45.toInt()
    /** Encre posée sur les aplats vifs : blanche, plus claire que le vert. */
    val ON_PRIMARY = ON_BLOOM
    val WASH_BRAND = 0xFFE6FFF0.toInt()
    val OK = 0xFF2E6B3E.toInt()
    val WARN = 0xFF8A5A2B.toInt()
    val DANGER = 0xFFA8322A.toInt()
    val COOL = 0xFF1F5F7A.toInt()
    /** Voile bleu clair des pastilles « impulsion / brassage » sur fond sombre. */
    val COOL_WASH = 0xFFE6F2F8.toInt()
    val DANGER_WASH = 0xFFFBE9E7.toInt()
    val WARN_WASH = 0xFFF7E8D6.toInt()
    val DISABLED_BG = 0xFFEDE5D8.toInt()
    val DISABLED_TEXT = 0xFFA79C88.toInt()
    /** Face des boutons secondaires : blanc franc, seule la pénombre le détache de l'ivoire. */
    val BUTTON_FACE = 0xFFFFFFFF.toInt()
    /** Ivoire légèrement translucide : laisse vivre le décor derrière la barre haute. */
    val BAR = 0xEBF8F1EA.toInt()
    val RIPPLE = 0x14000000
    val SCRIM = 0xCC000000.toInt()
    val RECIPE_PLACEHOLDERS = intArrayOf(
        0xFFE2E8D8.toInt(), 0xFFF0E2D2.toInt(), 0xFFE8DDD0.toInt(),
        0xFFDDE5E0.toInt(), 0xFFF0E9D9.toInt(), 0xFFE4E0D2.toInt(),
        0xFFE1E7D6.toInt(), 0xFFEEDFD5.toInt(),
    )

    /** Ratio WCAG 2.x entre deux couleurs opaques. */
    fun contrast(a: Int, b: Int): Double {
        val first = luminance(a)
        val second = luminance(b)
        return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 0xFF) / 255.0
            return if (value <= 0.04045) value / 12.92
            else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
