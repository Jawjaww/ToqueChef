package app.toquechef.ui.design

import android.graphics.Typeface
import app.toquechef.core.design.Palette

/** Façade des tokens visuels ToqueChef. Dimensions exprimées dans la grille 1024×600. */
object T {
    /**
     * Plancher de lisibilité : aucun texte de l'application ne descend sous cette taille.
     * L'appareil est utilisé par des personnes âgées ; en dessous, un libellé se lit mal et le
     * `DesignTest` refuse la construction.
     */
    const val MIN_READABLE = 20f

    val BG = Palette.BG
    val SURFACE = Palette.SURFACE
    val SURFACE2 = Palette.SURFACE2
    val SURFACE3 = Palette.SURFACE3
    /** Repère de défilement : discret, mais visible sur fond blanc. */
    val SCROLL_THUMB = 0xFFC7D0C9.toInt()

    val STROKE = Palette.STROKE
    val STROKE_STRONG = Palette.STROKE_STRONG
    val TEXT = Palette.TEXT
    val TEXT2 = Palette.TEXT2
    val TEXT3 = Palette.TEXT3
    /** Gris de la face des molettes : repris pour les commandes, qui doivent s'y accorder. */
    val DIAL_FACE = 0xFFFFFFFF.toInt()
    /** Halo blanc sous le trait « barré » d'une icône (vitesse 0) : le trait reste lisible sur fond sombre. */
    val SLASH_HALO = 0xF0FFFFFF.toInt()
    /** Fond gris très clair, en dégradé vertical : plus neutre que l'ivoire d'origine. */
    val BG_TOP = 0xFFFFFFFF.toInt()
    val BG_BOTTOM = 0xFFF4F7F3.toInt()

    /** Voile posé sous un texte en surimpression d'image : sombre en bas, transparent en haut. */
    /** Blanc pur des cartes qui portent une photo : le fond des images s'y fond sans liseré. */
    /** Encart de consigne posé sur la photo : blanc translucide, lisible sur toute image. */
    val TIP_CARD = 0xE6FFFFFF.toInt()

    /** Transparent explicite, pour les fonds qu'on ne veut pas peindre. */
    val CLEAR = 0x00000000

    /** Angle quasi droit des cartes de choix et des actions principales, comme la référence. */
    const val CORNER_SHARP = 6f

    val CARD_WHITE = 0xFFFFFFFF.toInt()
    /** Même blanc de carte, en voile translucide posé sur la photo (outil, info). */
    val CARD_GLASS = 0xD9FFFFFF.toInt()

    /** Barres de cuisson : noir translucide, la photo passe dessous. */
    val BAR_DARK = 0xD90A0A0A.toInt()
    /** Fond opaque des écrans de cuisson qui n'ont pas encore de photo dédiée. */
    val BAR_SOLID = 0xFF0A0A0A.toInt()
    val BAR_TEXT = 0xFFFFFFFF.toInt()
    val BAR_MUTED = 0xFFB9C0BA.toInt()
    val BAR_BORDER = 0x33FFFFFF.toInt()
    /** Pastilles d'information de la barre machine : sombres, texte ivoire. */
    val BAR_CHIP_BG = 0x26FFFFFF.toInt()
    /** Avertissement lisible sur la barre sombre. */
    val WARN_ON_DARK = 0xFFF2C879.toInt()

    /** Étiquette posée sur une photo : assez sombre pour du texte blanc, assez clair pour laisser voir l'image. */
    val LABEL_SCRIM = 0x99000000.toInt()
    /** Même noir, mais plus transparent : pastilles posées sur une photo. */
    val LABEL_GLASS = 0x66000000.toInt()

    val SCRIM_START = 0xB3000000.toInt()
    val SCRIM_MID = 0x66000000
    val SCRIM_END = 0x00000000
    /** Voile du haut sur photo : léger, limité à la barre. */
    val SCRIM_TOP = 0x66000000
    /** Ombre des textes blancs posés sur une photo. */
    val SHADOW = 0x99000000.toInt()
    /** Numéro d'étape en filigrane sur la carte : vert très clair, jamais porteur d'information seule. */
    val STEP_GHOST = 0xFFE6FFF0.toInt()

    /** Vert vif des icônes, des liens et des accents. */
    val ACCENT = 0xFF00B85C.toInt()
    /** Encre posée sur le vert vif des aplats. */
    val ON_ACCENT = Palette.ON_PRIMARY
    val ACCENT_INK = Palette.ON_BLOOM
    val ACCENT_HI = 0xFF66FFA8.toInt()
    /** Vert profond du contour des aplats. */
    val ACCENT_LO = Palette.BRAND
    /** Gris doux des valeurs de cadran : nettement moins contrasté que le texte courant. */
    val DIAL_TEXT = 0xFF98A094.toInt()
    /** Gris de la légende des cadrans : encore plus doux que la valeur. */
    val DIAL_LEGEND = 0xFFA3AA9D.toInt()
    /**
     * Crans de molette au repos. Ils ne doivent pas lire comme un voile : c'est le gris des textes
     * secondaires de toute l'application (≈ 5,9:1 sur la face blanche), pas un gris translucide.
     */
    /** Crans d'un cadran sélectionné : à peine plus foncé que le repos, la taille suffit. */
    val TICK_IDLE = 0xFFA3ABA6.toInt()
    /** Crans des molettes non sélectionnées : gris clair, sans dominante beige. */
    val TICK_SOFT = 0xFFA7B0A9.toInt()
    /** Crans parcourus d'une molette non sélectionnée : vert moyen, lisible sans dominer. */
    val TICK_DONE_SOFT = 0xFF00A651.toInt()
    /** Crans parcourus : l'encre verte des commandes actives, la même que les icônes allumées. */
    val TICK_DONE = ACCENT

    val BRAND = Palette.BRAND
    val BRAND_PRESSED = Palette.BRAND_PRESSED
    val BLOOM = Palette.BLOOM
    val BLOOM_PRESSED = Palette.BLOOM_PRESSED
    val BLOOM_DEEP = Palette.BLOOM_DEEP
    val BLOOM_DEEP_PRESSED = Palette.BLOOM_DEEP_PRESSED
    val BLOOM_BORDER = Palette.BLOOM_BORDER
    val ON_BLOOM = Palette.ON_BLOOM
    val START_TOP = Palette.START_TOP
    val START_BOTTOM = Palette.START_BOTTOM
    val START_TOP_PRESSED = Palette.START_TOP_PRESSED
    val START_BOTTOM_PRESSED = Palette.START_BOTTOM_PRESSED
    val CTA_TOP = Palette.CTA_TOP
    val CTA_BOTTOM = Palette.CTA_BOTTOM
    val CTA_TOP_PRESSED = Palette.CTA_TOP_PRESSED
    val CTA_BOTTOM_PRESSED = Palette.CTA_BOTTOM_PRESSED
    val WASH_BRAND = Palette.WASH_BRAND
    val OK = Palette.OK
    val WARN = Palette.WARN
    val DANGER = Palette.DANGER
    val COOL = Palette.COOL
    val COOL_WASH = Palette.COOL_WASH
    val DANGER_WASH = Palette.DANGER_WASH
    val WARN_WASH = Palette.WARN_WASH
    /** Rouge délavé de la température : fond pâle, encre rouge nette. */
    val TEMP_WASH = 0xFFF6D8D3.toInt()
    val TEMP_INK = 0xFFA93226.toInt()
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
