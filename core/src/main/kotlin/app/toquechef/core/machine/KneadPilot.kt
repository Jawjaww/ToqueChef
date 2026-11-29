package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.MeasureUnit
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram
import app.toquechef.core.recipes.Weigh

/**
 * Pétrissage : la recette est construite par [DoughGuide], ici on ne fait que l'assembler.
 *
 * Deux pesées (eau, farine) puis deux gestes à la cuillère (sel, levure) : à la levure, la balance
 * ne bouge presque pas, et afficher un poids figé ferait douter de la machine.
 */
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
                    text = tr("Verser %d cl d'eau dans le bol.", PortionGuide.volumeCl(Liquid.WATER, plan.waterG)),
                    weigh = Weigh(
                        tr("Eau"),
                        plan.waterG,
                        unit = MeasureUnit.CENTILITRE,
                        liquid = Liquid.WATER,
                    ),
                ),
                Step(
                    text = tr("Ajouter la farine jusqu'à %d g.", plan.flourG),
                    weigh = Weigh(tr("Farine"), plan.flourG),
                ),
                Step(
                    text = tr("Mettre %s de sel et %s de levure %s.",
                        DoughGuide.saltGesture(plan.saltG),
                        DoughGuide.yeastGesture(plan.yeastG),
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
                Step(text = tr("Mettre la pâte dans un bol, couvrir d'un torchon : %s", kind.rise)),
            ),
        )
    }
}
