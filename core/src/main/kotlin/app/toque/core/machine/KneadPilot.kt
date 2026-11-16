package app.toque.core.machine

import app.toque.core.i18n.tr
import app.toque.core.recipes.Recipe
import app.toque.core.recipes.RecipeSource
import app.toque.core.recipes.Step
import app.toque.core.recipes.StepMachine
import app.toque.core.recipes.StepProgram

/**
 * Pétrissage selon la pâte.
 *
 * Une pâte à pizza se travaille moins qu'une pâte à pain, qui doit développer son réseau ; une
 * pâte liquide n'a besoin ni d'autant de temps ni d'autant de vitesse. Le type choisi commande
 * donc la durée **et** la vitesse, plutôt que de laisser l'utilisateur deviner un nombre de
 * secondes.
 */
enum class DoughType(val label: String, val seconds: Int, val speed: Int) {
    PIZZA(tr("Pâte à pizza"), 45, 4),
    BREAD(tr("Pâte à pain"), 90, 4),
    LIQUID(tr("Pâte liquide"), 30, 3),
}

object KneadPilot {

    fun recipe(type: DoughType): Recipe = Recipe(
        id = "petrir-" + type.name.lowercase(),
        title = tr("Pétrir · %s", type.label),
        category = tr("Programme"),
        totalMinutes = (type.seconds / 60).coerceAtLeast(1),
        difficulty = 1,
        source = RecipeSource.USER,
        steps = listOf(
            Step(text = tr("Versez la farine puis les liquides dans le bol, dans cet ordre.")),
            Step(text = tr("Le pétrissage alterne sens inverse puis sens normal, à vitesse %d.", type.speed)),
            Step(
                text = tr("Pétrissage en cours."),
                machine = StepMachine(program = StepProgram.KNEAD, seconds = type.seconds, speed = type.speed),
            ),
            Step(text = tr("Laissez reposer la pâte avant de la façonner.")),
        ),
    )
}
