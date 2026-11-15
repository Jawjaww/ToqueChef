package app.toque.ui.design

import android.graphics.Typeface
import app.toque.core.design.Palette

/** Façade des tokens visuels Toque. Dimensions exprimées dans la grille 1024×600. */
object T {
    val BG = Palette.BG
    val SURFACE = Palette.SURFACE
    val SURFACE2 = Palette.SURFACE2
    val SURFACE3 = Palette.SURFACE3
    val STROKE = Palette.STROKE
    val STROKE_STRONG = Palette.STROKE_STRONG
    val TEXT = Palette.TEXT
    val TEXT2 = Palette.TEXT2
    val TEXT3 = Palette.TEXT3
    /** Gris de la face des molettes : repris pour les commandes, qui doivent s'y accorder. */
    val DIAL_FACE = 0xFFDFDFDC.toInt()
    /** Fond gris très clair, en dégradé vertical : plus neutre que l'ivoire d'origine. */
    val BG_TOP = 0xFFF2F2EF.toInt()
    val BG_BOTTOM = 0xFFE9E9E5.toInt()

    /**
     * Orange d'accent de la page Cuisson manuelle : les molettes et leurs commandes. Remplace le
     * vert de marque à cet endroit, pour une page plus chaleureuse et moins « logicielle ».
     */
    /**
     * Bulle de verre : la face est translucide, plus lumineuse au centre qu'au bord, et le cerne
     * est un orange très doux. C'est ce qui donne la sensation de paroi de verre plutôt que
     * d'un aplat de couleur.
     */
    val GLASS_HI = 0x8CFFFFFF.toInt()
    val GLASS_MID = 0x2EFFFFFF.toInt()
    val GLASS_TINT = 0x4DE3C09A.toInt()
    val GLASS_RIM = 0x99D9A06B.toInt()
    /** Cerne d'une commande active : l'orange se resserre, le verre reste net. */
    val GLASS_RIM_ACTIVE = 0xCCB4702A.toInt()

    val ORANGE = 0xFFD29A60.toInt()
    /** Orange clair du haut de la pastille Démarrer (dégradé de relief). */
    val ON_ORANGE = Palette.ON_ORANGE
    /** Encre orange posée sur le gris de la pastille Démarrer : 3,08:1, le plus doux qui reste lisible. */
    val ORANGE_INK = 0xFFC68F4E.toInt()
    val ORANGE_HI = 0xFFE8BB85.toInt()
    /** Orange sombre du contour de la pastille. */
    val ORANGE_LO = 0xFFB9864F.toInt()
    /** Gris doux des valeurs de cadran : nettement moins contrasté que le texte courant. */
    val DIAL_TEXT = 0xFF98A094.toInt()
    /** Gris de la légende des cadrans : encore plus doux que la valeur. */
    val DIAL_LEGEND = 0xFFA3AA9D.toInt()

    val BRAND = Palette.BRAND
    val BRAND_PRESSED = Palette.BRAND_PRESSED
    val START_TOP = Palette.START_TOP
    val START_BOTTOM = Palette.START_BOTTOM
    val START_TOP_PRESSED = Palette.START_TOP_PRESSED
    val START_BOTTOM_PRESSED = Palette.START_BOTTOM_PRESSED
    val WASH_BRAND = Palette.WASH_BRAND
    val OK = Palette.OK
    val WARN = Palette.WARN
    val DANGER = Palette.DANGER
    val COOL = Palette.COOL
    val DANGER_WASH = Palette.DANGER_WASH
    val WARN_WASH = Palette.WARN_WASH
    val DISABLED_BG = Palette.DISABLED_BG
    val DISABLED_TEXT = Palette.DISABLED_TEXT
    val BUTTON_FACE = Palette.BUTTON_FACE
    val BAR = Palette.BAR
    val RIPPLE = Palette.RIPPLE
    val SCRIM = Palette.SCRIM
    val RECIPE_PLACEHOLDERS = Palette.RECIPE_PLACEHOLDERS

    object Type {
        const val DISPLAY = 120f
        const val H1 = 40f
        const val H2 = 28f
        const val H3 = 28f
        const val H4 = 20f
        const val BODY = 18f
        const val SMALL = 16f
        const val MICRO = 15f
        const val CAPTION = 13f
        const val DIAL_VALUE = 60f
        const val DIAL_UNIT = 22f
        const val DIAL_LEGEND = 15f
    }

    object Space {
        const val S4 = 4f
        const val S8 = 8f
        const val S12 = 12f
        const val S16 = 16f
        const val S20 = 20f
        const val S24 = 24f
        const val S32 = 32f
        const val S40 = 40f
        const val S56 = 56f
    }

    object Radius {
        const val PILL = 999f
        const val CARD = 28f
        const val CARD_SM = 20f
        const val BADGE = 14f
    }

    object Line {
        const val HAIR = 1f
        const val SELECTED = 2f
        const val FOCUS = 2.5f
    }

    /** Un seul traitement du désactivé pour tout le système. */
    /** Commandes inactives : assez effacées pour se distinguer, assez lisibles pour ne pas
     *  donner l'impression d'avoir disparu. */
    const val DISABLED_ALPHA = 0.55f

    enum class TypefaceRole { DISPLAY, LIGHT, REGULAR, MEDIUM, BOLD }

    fun typeface(role: TypefaceRole): Typeface = when (role) {
        TypefaceRole.DISPLAY, TypefaceRole.LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        TypefaceRole.REGULAR -> Typeface.create("sans-serif", Typeface.NORMAL)
        TypefaceRole.MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        TypefaceRole.BOLD -> Typeface.create("sans-serif", Typeface.BOLD)
    }
}
