package app.toquechef.core.robot

import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram

/**
 * Une étape et ce que la machine sait faire : soit elle passe, soit on dit **pourquoi** elle ne
 * passe pas. Une recette du Smart peut demander un programme que le Connect n'a pas (smoothie,
 * nettoyage, sous-vide…) ; mieux vaut l'annoncer que de l'exécuter autrement sans le dire.
 */
object RecipeCompat {

    /** Le programme qu'un réglage d'étape demande à la base. */
    fun featureOf(m: StepMachine): Feature = when (m.program) {
        StepProgram.MANUAL -> if (m.speed == 0 && m.tempC > 0) Feature.HEAT_NO_STIR else Feature.MANUAL
        StepProgram.REST -> Feature.MANUAL
        StepProgram.KNEAD -> Feature.KNEAD
        StepProgram.STEAM -> Feature.STEAM
        StepProgram.TOAST -> Feature.TOAST
        StepProgram.TURBO -> Feature.TURBO
        StepProgram.FERMENT -> Feature.YOGURT
    }

    /**
     * Null : la machine sait faire cette étape. Sinon, la raison, affichable telle quelle :
     * le programme manque, ou la température demandée n'est pas dans sa table.
     */
    fun stepReason(m: StepMachine, caps: Capabilities = RobotProfiles.active.capabilities): String? {
        val f = featureOf(m)
        if (!caps.has(f)) return tr("%s : programme absent de cette machine", f.label)
        val c = m.tempC
        // Cuisson manuelle : la température doit être **dans** la table, la sécurité l'exige déjà.
        // Les autres programmes arrondissent au palier inférieur (le yaourt à 40 °C tient 37 °C) :
        // seule la plage compte.
        if (c > 0 && m.program == StepProgram.MANUAL && c !in caps.temperaturesC) {
            val below = caps.temperaturesC.filter { it <= c }.maxOrNull()
            return if (below == null) tr("%d °C : sous la plus basse température de cette machine", c)
            else tr("%d °C n'existe pas sur cette machine (%d °C au plus près)", c, below)
        }
        val lowest = caps.lowestTempC
        val highest = caps.temperaturesC.maxOrNull()
        if (c > 0 && lowest != null && highest != null && c !in lowest..highest)
            return tr("%d °C : hors de ce que cette machine sait tenir (%d à %d °C)", c, lowest, highest)
        if (m.program != StepProgram.TURBO && !caps.reverse && m.reverse) return tr("Cette machine ne tourne pas en sens inverse")
        return null
    }

    /** Une recette ne se montre que si chaque étape machine passe les capacités de la base. */
    fun recipeReason(machines: List<StepMachine>, caps: Capabilities = RobotProfiles.active.capabilities): String? =
        machines.firstNotNullOfOrNull { stepReason(it, caps) }
}
