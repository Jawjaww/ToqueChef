package app.toque.core.machine

import app.toque.core.i18n.tr
import app.toque.core.recipes.Recipe
import app.toque.core.recipes.RecipeSource
import app.toque.core.recipes.Step
import app.toque.core.recipes.StepMachine
import app.toque.core.recipes.StepProgram
import app.toque.core.recipes.Weigh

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

    /**
     * Recette guidée : deux pesées (eau, farine) puis deux gestes mesurés à la cuillère.
     *
     * Le sel et la levure n'exposent aucun poids : à la levure, la balance ne bouge presque pas,
     * et un chiffre figé ferait douter de la machine. On donne le geste, pas le gramme.
     */
    fun guided(kind: DoughKind, waterG: Int, ferment: Ferment, freshYeast: Boolean): Recipe {
        val plan = DoughGuide.plan(kind, waterG, ferment, freshYeast)
        return Recipe(
            id = "petrir-" + kind.name.lowercase(),
            title = tr("Pétrir · %s", kind.label),
            category = tr("Programme"),
            totalMinutes = (plan.seconds / 60).coerceAtLeast(1),
            difficulty = 1,
            source = RecipeSource.USER,
            steps = listOf(
                Step(
                    text = tr("Verse %d g d'eau dans le bol.", plan.waterG),
                    weigh = Weigh(tr("Eau"), plan.waterG),
                ),
                Step(
                    text = tr("Ajoute jusqu'à %d g de farine.", plan.flourG),
                    weigh = Weigh(tr("Farine"), plan.flourG),
                ),
                Step(text = tr("%s de sel.", DoughGuide.saltGesture(plan.saltG))),
                Step(
                    text = tr("%s de levure %s.", DoughGuide.yeastGesture(plan.yeastG),
                        if (freshYeast) tr("fraîche") else tr("sèche")),
                ),
                Step(
                    text = tr("Pétrissage à vitesse %d.", plan.speed),
                    machine = StepMachine(
                        program = StepProgram.KNEAD,
                        seconds = plan.seconds,
                        speed = plan.speed,
                    ),
                ),
                Step(text = tr("Laissez reposer la pâte avant de la façonner.")),
            ),
        )
    }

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
