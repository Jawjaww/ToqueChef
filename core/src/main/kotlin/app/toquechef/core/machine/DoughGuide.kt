package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import kotlin.math.roundToInt

/**
 * Dosage des pâtes : l'eau commande la farine, le reste suit.
 *
 * On pèse **deux** ingrédients — l'eau puis la farine — et le sel et la levure se mesurent à la
 * cuillère : au moment où l'on verse la levure, la balance ne bouge presque pas, et afficher un
 * poids qui ne change pas ferait douter de la machine. Les rapports viennent de la pratique
 * boulangère (60 % d'hydratation, 2 % de sel, levure selon la fermentation) ; les seules bornes
 * absolues sont celles du robot : 500 g de farine au pétrissage, 3 L de bol.
 */
enum class DoughKind(
    val label: String,
    val short: String,
    val hydration: Double,
    val saltPct: Double,
    val speed: Int,
    val secondsAtMax: Int,
    val minFlourG: Int,
    /** Ce qu'on dit à la fin : la pousse, adaptée à la pâte. */
    val rise: String,
) {
    PIZZA(tr("Pâte à pizza"), tr("Pizza"), 0.60, 0.020, 4, 45, 150,
        tr("8 h à 24 h au frais, ou 2 h à température ambiante.")),
    NAPOLETANA(tr("Pizza napolitaine"), tr("Napoli"), 0.60, 0.025, 4, 30, 200,
        tr("8 h à 24 h à température ambiante, 48 h au frais pour un goût plus profond.")),
    BREAD(tr("Pâte à pain"), tr("Pain"), 0.62, 0.020, 4, 90, 200,
        tr("1 h 30 à 2 h sous un torchon, puis 30 min après avoir façonné.")),
    LIQUID(tr("Pâte battue"), tr("Battue"), 1.00, 0.015, 3, 30, 150,
        tr("1 h à 1 h 30, le temps que la pâte double.")),
}

/** Durée de fermentation : c'est elle qui fixe la levure, pas une précision de pesée. */
enum class Ferment(val label: String, val short: String, val hours: Int, val freshYeastPct: Double) {
    QUICK(tr("2 h"), tr("2 h"), 2, 0.0040),
    SHORT(tr("8 h"), tr("8 h"), 8, 0.0030),
    DAY(tr("24 h"), tr("24 h"), 24, 0.0010),
    COLD(tr("48 h au froid"), tr("48 h froid"), 48, 0.0005),
}

/** Farines italiennes : leur force W impose une plage d'hydratation et une durée. */
enum class ItalianFlour(val label: String, val force: String, val hydration: Double) {
    CLASSICA("Classica", "W 180-200", 0.56),
    PIZZERIA("Pizzeria", "W 260-280", 0.60),
    NUVOLA("Nuvola", "W 260-280", 0.66),
    CUOCO("Cuoco", "W 300-320", 0.64),
}

data class DoughPlan(
    val kind: DoughKind,
    val flourG: Int,
    val waterG: Int,
    val saltG: Double,
    val yeastG: Double,
    val freshYeast: Boolean,
    val seconds: Int,
    val speed: Int,
    /** Poids de pâte total, pâtons de 270 g pour la pizza, 350 g pour le pain. */
    val doughG: Int,
    val balls: Int,
    val ballG: Int,
) {
    val hydration: Double get() = if (flourG == 0) 0.0 else waterG.toDouble() / flourG

    /** Cuillères à café rases de sel (une cuillère rase ≈ 5 g). */
    val saltSpoons: Double get() = saltG / 5.0

    /** Avertissements : uniquement les cas excessifs, jamais une leçon. */
    val warnings: List<String>
        get() = buildList {
            if (hydration < 0.45) add(tr("Pâte très ferme : la mie sera dense"))
            if (hydration > 0.85) add(tr("Très liquide : à battre plutôt qu'à pétrir"))
            if (flourG < kind.minFlourG) add(tr("Trop peu de pâte pour le bol"))
        }
}

object DoughGuide {
    /** Bornes du robot, pas des préférences. */
    const val MAX_FLOUR_G = 500
    const val MAX_DOUGH_G = 2500

    fun flourFor(kind: DoughKind, waterG: Int): Int = (waterG / kind.hydration).roundToInt().coerceAtMost(MAX_FLOUR_G)

    fun waterFor(kind: DoughKind, flourG: Int): Int = (flourG * kind.hydration).roundToInt()

    fun seconds(kind: DoughKind, flourG: Int): Int {
        val ratio = (flourG.toDouble() / MAX_FLOUR_G).coerceIn(0.6, 1.0)
        return (kind.secondsAtMax * ratio).roundToInt()
    }

    /** Sert une farine "eau d'abord" : on connaît l'eau, on en déduit la farine. */
    fun plan(
        kind: DoughKind,
        waterG: Int,
        ferment: Ferment,
        freshYeast: Boolean,
        flour: ItalianFlour = ItalianFlour.PIZZERIA,
    ): DoughPlan {
        val flourG = flourFor(kind, waterG)
        return assemble(kind, flourG, waterG, ferment, freshYeast)
    }

    fun assemble(
        kind: DoughKind,
        flourG: Int,
        waterG: Int,
        ferment: Ferment,
        freshYeast: Boolean,
    ): DoughPlan {
        val salt = flourG * kind.saltPct
        val yeastFresh = flourG * ferment.freshYeastPct
        // Levure sèche : un tiers du poids de la fraîche.
        val yeast = if (freshYeast) yeastFresh else yeastFresh / 3.0
        val ball = if (kind == DoughKind.BREAD) 350 else 270
        val dough = (flourG + waterG + salt + yeast).roundToInt()
        return DoughPlan(
            kind = kind,
            flourG = flourG,
            waterG = waterG,
            saltG = salt,
            yeastG = yeast,
            freshYeast = freshYeast,
            seconds = seconds(kind, flourG),
            speed = kind.speed,
            doughG = dough,
            balls = (dough / ball).coerceAtLeast(1),
            ballG = band(dough, ball),
        )
    }

    private fun band(dough: Int, ball: Int): Int = (dough.toDouble() / (dough / ball).coerceAtLeast(1)).roundToInt()

    /** Geste pour la levure : on ne pèse pas, on mesure. */
    fun yeastGesture(grams: Double): String = when {
        grams >= 3.5 -> tr("1 cuillère à café rase")
        grams >= 1.8 -> tr("½ cuillère à café")
        grams >= 0.9 -> tr("¼ de cuillère à café")
        grams >= 0.4 -> tr("1 pincée")
        else -> tr("1 pointe de couteau")
    }

    /** Geste pour le sel, exprimé en cuillères rases. */
    fun saltGesture(grams: Double): String {
        val spoons = grams / 5.0
        return when {
            spoons >= 1.75 -> tr("2 cuillères à café rases")
            spoons >= 1.25 -> tr("1½ cuillère à café")
            spoons >= 0.75 -> tr("1 cuillère à café rase")
            else -> tr("½ cuillère à café")
        }
    }
}
