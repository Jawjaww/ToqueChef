package app.toquechef.core.machine

import kotlin.math.roundToInt

/**
 * Le sous-chef calcule à la place de l'utilisateur.
 *
 * On ne demande que le nombre de personnes ; le poids réellement versé fait foi ensuite, et tout
 * le reste en découle. Les liquides s'expriment en centilitres — l'unité de la cuisine — mais
 * seulement quand la quantité est assez grande pour que la balance la voie : sous deux
 * centilitres, on ne montre plus de chiffre du tout, juste le geste.
 */
enum class Liquid(val density: Double) {
    WATER(1.00),
    STOCK(1.00),
    MILK(1.03),
    OIL(0.92),
}

object PortionGuide {

    /** Portion d'accompagnement : 80 g de riz par personne. */
    const val RICE_G_PER_PERSON = 80

    /** Sous ce volume, on ne parle plus en centilitres. */
    const val CL_MIN = 10

    /** Sous ce volume, la balance ne voit rien : on donne le geste, pas le poids. */
    const val CL_TINY = 2

    fun riceFor(people: Int): Int =
        (people * RICE_G_PER_PERSON).coerceIn(RicePilot.MIN_GRAMS, RicePilot.MAX_GRAMS)

    /** Eau nécessaire pour le riz réellement pesé, en centilitres, arrondie aux 5 cl. */
    fun waterCl(variety: RiceVariety, actualRiceG: Int): Int {
        val grams = RicePilot.plan(variety, actualRiceG).waterGrams
        return ((grams / 10.0) / 5.0).roundToInt() * 5
    }

    /** Centilitres d'un poids de liquide, d'après sa densité. */
    fun volumeCl(liquid: Liquid, grams: Int): Int =
        ((grams / liquid.density) / 10.0).roundToInt()

    /** Reconnaît un liquide dans le libellé d'une pesée importée ou générée. */
    fun liquidFor(text: String): Liquid? {
        val t = text.lowercase()
        return when {
            t.contains("lait") -> Liquid.MILK
            t.contains("huile") -> Liquid.OIL
            t.contains("bouillon") -> Liquid.STOCK
            t.contains("eau") -> Liquid.WATER
            else -> null
        }
    }

    /** Ce que l'écran doit montrer : un volume, un poids, ou rien du tout. */
    fun showsVolume(liquid: Liquid?, grams: Int): Boolean {
        if (liquid == null) return false
        return volumeCl(liquid, grams) >= CL_MIN
    }

    fun isGestureOnly(liquid: Liquid?, grams: Int): Boolean {
        if (liquid == null) return false
        return volumeCl(liquid, grams) < CL_TINY
    }

    /** Cible effective : déduite de la pesée précédente quand l'étape le demande. */
    fun resolveRizWater(variety: RiceVariety, previousNetG: Int): Int =
        RicePilot.plan(variety, previousNetG.coerceAtLeast(RicePilot.MIN_GRAMS)).waterGrams
}
