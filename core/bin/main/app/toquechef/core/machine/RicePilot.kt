package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.Derive
import app.toquechef.core.recipes.MeasureUnit
import app.toquechef.core.recipes.StepProgram
import app.toquechef.core.recipes.Weigh

/**
 * Pilotage de la cuisson du riz.
 *
 * Un riz asiatique ne se cuit pas comme un riz étuvé au panier : on met **la juste quantité
 * d'eau** dans le bol, on chauffe jusqu'à absorption, puis on laisse reposer sans ouvrir. C'est le
 * repos qui finit la cuisson et évite les grains collants. Les ratios ci-dessous sont ceux des
 * repères usuels du riz au cuiseur, environ 1 volume de riz pour 1 à 1,25 volume d'eau.
 *
 * Tout est ici, en Kotlin pur : les durées, l'eau calculée et la recette guidée se vérifient sans
 * Android.
 */
enum class RiceVariety(
    val label: String,
    /** Grammes d'eau par gramme de riz, fourchette basse et haute. */
    val waterMin: Float,
    val waterMax: Float,
    val cookMinSeconds: Int,
    val cookMaxSeconds: Int,
) {
    JASMINE(tr("Jasmin / thaï"), 1.10f, 1.20f, 12 * 60, 14 * 60),
    BASMATI(tr("Basmati"), 1.20f, 1.30f, 12 * 60, 15 * 60),
    LONG_GRAIN(tr("Long grain"), 1.20f, 1.30f, 14 * 60, 16 * 60),
    SUSHI(tr("Riz à sushi"), 1.05f, 1.15f, 12 * 60, 14 * 60);

}

data class RicePlan(
    val variety: RiceVariety,
    val riceGrams: Int,
    val waterGrams: Int,
    val cookSeconds: Int,
    val restSeconds: Int,
)

object RicePilot {

    /** Le repos est toujours de 10 minutes : c'est lui qui finit la cuisson, il ne se raccourcit pas. */
    const val REST_SECONDS = 10 * 60
    const val MIN_GRAMS = 50
    const val MAX_GRAMS = 1000
    const val STEP_GRAMS = 50

    /** Température de cuisson : 100 °C, soit le niveau 13 de la table de la machine. */
    val cookLevel: Int get() = Mcc.levelForCelsius(100)

    fun plan(variety: RiceVariety, riceGrams: Int): RicePlan {
        val grams = riceGrams.coerceIn(MIN_GRAMS, MAX_GRAMS)
        // Milieu de la fourchette, arrondi à 5 g : plus juste qu'un extrême, et lisible à l'écran.
        val ratio = (variety.waterMin + variety.waterMax) / 2f
        val water = ((grams * ratio) / 5f).toInt() * 5
        val cook = (variety.cookMinSeconds + variety.cookMaxSeconds) / 2
        return RicePlan(variety, grams, water, cook, REST_SECONDS)
    }

    /**
     * Le pipeline guidé, dans l'ordre où l'utilisateur le suit : peser, mouiller, cuire, reposer,
     * égrener. Les deux étapes machine s'enchaînent seules dans l'écran de cuisson.
     */

    /**
     * Recette guidée par le poids : on annonce le riz pour le nombre de personnes, puis l'eau se
     * déduit du riz réellement versé. Aucune formule n'apparaît à l'écran.
     */
    fun guided(variety: RiceVariety, people: Int): Recipe {
        val rice = PortionGuide.riceFor(people)
        val minutes = (plan(variety, rice).cookSeconds / 60).coerceAtLeast(1)
        return Recipe(
            id = "riz-" + variety.name.lowercase().replace('_', '-') + "-" + people,
            title = tr("Riz %s", variety.label.lowercase()),
            category = tr("Programme"),
            totalMinutes = minutes + REST_SECONDS / 60,
            difficulty = 1,
            source = RecipeSource.USER,
            steps = listOf(
                Step(
                    text = tr("Rincer %d g de riz, puis l'égoutter.", rice),
                ),
                Step(
                    text = tr("Pour %d personnes, mettre %d g de riz.", people, rice),
                    weigh = Weigh(tr("Riz"), rice),
                ),
                Step(
                    text = tr("Ajouter l'eau."),
                    weigh = Weigh(
                        label = tr("Eau"),
                        grams = plan(variety, rice).waterGrams,
                        unit = MeasureUnit.CENTILITRE,
                        derive = Derive.WATER_FROM_PREVIOUS,
                    ),
                ),
                Step(
                    text = tr("Cuisson par absorption : couvercle fermé, on n'ouvre pas."),
                    machine = StepMachine(
                        program = StepProgram.MANUAL,
                        seconds = plan(variety, rice).cookSeconds,
                        speed = 1,
                        tempC = 100,
                    ),
                ),
                Step(text = tr("Laisser reposer 10 minutes avant d'ouvrir.")),
            ),
        )
    }

    fun recipe(variety: RiceVariety, riceGrams: Int): Recipe {
        val p = plan(variety, riceGrams)
        val minutes = p.cookSeconds / 60
        return Recipe(
            id = "riz-" + variety.name.lowercase().replace('_', '-') + "-" + p.riceGrams,
            title = tr("Riz %s", variety.label.lowercase()),
            category = tr("Programme"),
            totalMinutes = minutes + REST_SECONDS / 60,
            difficulty = 1,
            source = RecipeSource.USER,
            steps = listOf(
                Step(
                    text = tr(
                        "Rincez %d g de riz jusqu'à ce que l'eau soit presque claire, puis égouttez-le.",
                        p.riceGrams,
                    ),
                ),
                Step(
                    text = tr(
                        "Verser le riz dans le bol et ajouter %d g d'eau, soit %.2f fois son poids.",
                        p.waterGrams, p.waterGrams.toFloat() / p.riceGrams,
                    ),
                ),
                Step(
                    text = tr("Cuisson par absorption : couvercle fermé, on n'ouvre pas."),
                    machine = StepMachine(
                        program = StepProgram.MANUAL,
                        seconds = p.cookSeconds,
                        speed = 1,
                        tempC = 100,
                    ),
                ),
                Step(
                    text = tr("Repos : la machine s'arrête, laissez le couvercle fermé 10 minutes."),
                    machine = StepMachine(
                        program = StepProgram.REST,
                        seconds = p.restSeconds,
                    ),
                ),
                Step(text = tr("Égrenez délicatement à la spatule. Ne mixez pas, ne remuez pas.")),
            ),
        )
    }
}
