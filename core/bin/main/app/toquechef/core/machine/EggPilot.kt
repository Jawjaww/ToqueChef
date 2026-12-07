package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram

/**
 * Cuisson des œufs à la vapeur, dans le panier.
 *
 * Le calibre et la cuisson voulue déterminent le temps : un petit œuf cuit moins qu'un gros, et
 * un œuf à la coque demande deux fois moins qu'un œuf dur. Les temps sont ceux d'un panier vapeur
 * à 120 °C, le mode de cuisson que la machine utilise déjà pour la vapeur.
 */
enum class EggSize(val label: String, val minuteDelta: Int) {
    SMALL(tr("Petit"), -1),
    MEDIUM(tr("Moyen"), 0),
    LARGE(tr("Gros"), 1),
}

enum class EggDoneness(val label: String, val baseMinutes: Int) {
    SOFT(tr("À la coque"), 5),
    MEDIUM(tr("Mollet"), 7),
    HARD(tr("Dur"), 10),
}

data class EggPlan(val size: EggSize, val doneness: EggDoneness, val seconds: Int)

object EggPilot {

    const val WATER_ML = 500
    const val MAX_EGGS = 6

    fun plan(size: EggSize, doneness: EggDoneness): EggPlan {
        val minutes = (doneness.baseMinutes + size.minuteDelta).coerceAtLeast(3)
        return EggPlan(size, doneness, minutes * 60)
    }

    /** Le pipeline guidé : poser, noyer, cuire, refroidir. */
    fun recipe(size: EggSize, doneness: EggDoneness): Recipe {
        val p = plan(size, doneness)
        return Recipe(
            id = "oeufs-" + size.name.lowercase() + "-" + doneness.name.lowercase(),
            title = tr("Œufs %s", doneness.label.lowercase()),
            category = tr("Programme"),
            totalMinutes = p.seconds / 60 + 3,
            difficulty = 1,
            source = RecipeSource.USER,
            steps = listOf(
                Step(text = tr("Piquer délicatement le gros bout des œufs, puis les poser dans le panier vapeur.")),
                Step(text = tr("Verser %d ml d'eau froide dans le bol.", WATER_ML)),
                Step(
                    text = tr("Cuisson vapeur : le panier reçoit les œufs, la lame reste immobile."),
                    machine = StepMachine(program = StepProgram.STEAM, seconds = p.seconds),
                ),
                Step(text = tr("Sortez les œufs et plongez-les aussitôt dans l'eau froide pour arrêter la cuisson.")),
            ),
        )
    }
}
