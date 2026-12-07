package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram

/** Ce que l'on fait sauter : même température (130 °C), durées différentes. */
enum class SauteFood(val label: String, val short: String, val baseMinutes: Int) {
    VEGETABLES(tr("Légumes"), tr("Légumes"), 5),
    MINCED_MEAT(tr("Viande hachée"), tr("Viande hachée"), 7),
    ONIONS(tr("Oignons"), tr("Oignons"), 6),
}

/** Charge du bol : une petite poêlée n'a pas besoin du même temps qu'un grand bol. */
enum class SauteLoad(val label: String, val short: String, val bonusMinutes: Int) {
    SMALL(tr("Petite poêlée"), tr("Petite"), 0),
    LARGE(tr("Grande poêlée"), tr("Grande"), 3),
}

data class SautePlan(
    val food: SauteFood,
    val load: SauteLoad,
    val stir: StirMode,
    val aromatics: Boolean,
    val seconds: Int,
)

/**
 * Sauté guidé.
 *
 * La machine garde son réglage d'origine — 130 °C, sens inverse, vitesse 1 maximum — mais on
 * choisit le brassage : arrêté, par impulsions, ou continu. L'option oignon/ail ajoute une
 * pré-cuisson de 4 minutes, puis une pause pour ajouter le reste : deux programmes machine, que
 * le guide enchaîne.
 */
object SautePilot {

    /** Pré-cuisson de l'oignon ou de l'ail, avant d'ajouter le reste. */
    const val AROMATICS_SECONDS = 4 * 60

    fun plan(
        food: SauteFood,
        load: SauteLoad,
        stir: StirMode = StirMode.PULSES,
        aromatics: Boolean = false,
    ): SautePlan = SautePlan(food, load, stir, aromatics, (food.baseMinutes + load.bonusMinutes) * 60)

    fun recipe(
        food: SauteFood,
        load: SauteLoad,
        stir: StirMode = StirMode.PULSES,
        aromatics: Boolean = false,
    ): Recipe {
        val p = plan(food, load, stir, aromatics)
        val finalText = tr("Débarrassez le bol pendant qu'il est tiède.")
        val foodText = when (food) {
            SauteFood.VEGETABLES -> tr("Couper les légumes en morceaux réguliers et verser un filet d'huile dans le bol.")
            SauteFood.MINCED_MEAT -> tr("Émietter la viande hachée directement dans le bol.")
            SauteFood.ONIONS -> tr("Émincer les oignons finement et les verser dans le bol.")
        }
        val steps = ArrayList<Step>()
        if (aromatics) {
            steps += Step(text = tr("Émincer l'oignon (ou l'ail) et verser un filet d'huile dans le bol."))
            steps += Step(
                text = tr("Faire revenir l'oignon ou l'ail."),
                machine = StepMachine(
                    program = StepProgram.TOAST,
                    seconds = AROMATICS_SECONDS,
                    stir = StirMode.PULSES,
                ),
            )
            steps += Step(text = tr("Ajouter le reste des ingrédients, sans dépasser les deux tiers du bol."))
        } else {
            steps += Step(text = foodText)
            steps += Step(text = tr("Ne remplissez pas le bol au-delà des deux tiers : la préparation doit remuer librement."))
        }
        steps += Step(
            text = tr("Rissoler à 130 °C, couvercle fermé."),
            machine = StepMachine(program = StepProgram.TOAST, seconds = p.seconds, stir = stir),
        )
        steps += Step(text = finalText)
        return Recipe(
            id = "saute-" + food.name.lowercase() + "-" + load.name.lowercase() + "-" +
                stir.name.lowercase() + if (aromatics) "-aromes" else "",
            title = tr("Sauté %s", food.label.lowercase()),
            category = tr("Programme"),
            totalMinutes = p.seconds / 60 + (if (aromatics) AROMATICS_SECONDS / 60 else 0) + 2,
            difficulty = 1,
            source = RecipeSource.USER,
            steps = steps,
        )
    }
}
