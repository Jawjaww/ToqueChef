package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram

/** Ce que l'on cuit à la vapeur : la durée de base change, comme le temps de cuisson. */
enum class SteamFood(val label: String, val short: String, val baseMinutes: Int) {
    VEGETABLES(tr("Légumes"), tr("Légumes"), 10),
    FISH(tr("Poisson"), tr("Poisson"), 12),
    MEAT(tr("Viande"), tr("Viande"), 20),
}

/** Charge du panier : une couche cuit plus vite qu'un panier plein. */
enum class SteamLoad(val label: String, val short: String, val bonusMinutes: Int) {
    LAYER(tr("Une couche"), tr("Une couche"), 0),
    FULL(tr("Panier plein"), tr("Panier plein"), 5),
}

data class SteamPlan(val food: SteamFood, val load: SteamLoad, val seconds: Int)

/**
 * Cuisson vapeur guidée.
 *
 * Le programme machine ne change pas (120 °C, lame immobile) : seul le temps dépend de ce que
 * l'on cuit et de la charge. Les paliers restent des repères, ajustables juste avant de démarrer.
 */
object SteamPilot {

    const val WATER_ML = 500

    fun plan(food: SteamFood, load: SteamLoad): SteamPlan =
        SteamPlan(food, load, (food.baseMinutes + load.bonusMinutes) * 60)

    fun recipe(food: SteamFood, load: SteamLoad): Recipe {
        val p = plan(food, load)
        return Recipe(
            id = "vapeur-" + food.name.lowercase() + "-" + load.name.lowercase(),
            title = tr("Vapeur %s", food.label.lowercase()),
            category = tr("Programme"),
            totalMinutes = p.seconds / 60 + 2,
            difficulty = 1,
            source = RecipeSource.USER,
            steps = listOf(
                Step(text = when (food) {
                    SteamFood.VEGETABLES -> tr("Couper les légumes en morceaux de taille régulière, sans tasser le panier.")
                    SteamFood.FISH -> tr("Poser les filets dans le panier, peau vers le bas, sans les superposer.")
                    SteamFood.MEAT -> tr("Disposer les morceaux de viande dans le panier, sans les entasser.")
                }),
                Step(text = tr("Verser au moins %d g d'eau dans le bol, jamais moins : la vapeur doit durer.", WATER_ML)),
                Step(
                    text = tr("Cuisson vapeur : le panier reçoit les aliments, la lame reste immobile."),
                    machine = StepMachine(program = StepProgram.STEAM, seconds = p.seconds),
                ),
                Step(text = tr("Retirer le panier avec des gants : la vapeur est brûlante.")),
            ),
        )
    }
}
