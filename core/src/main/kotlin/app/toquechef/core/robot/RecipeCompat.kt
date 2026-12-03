package app.toquechef.core.robot

import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.ExternalAction
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram

/**
 * Ce que la machine ne fait pas, on ne le refuse pas : on le renvoie dehors, en le disant.
 *
 * Une recette vient du site Lidl ou d'un autre modèle de robot ; elle peut demander un geste que
 * cette base-ci ne sait pas faire (un programme absent, une cuisson au four). L'étape devient
 * alors une [ExternalAction] : elle garde sa place dans le déroulé, elle porte sa consigne, et
 * l'écran de cuisson la traite comme une étape à la main (minuteur compris). Rien n'est grisé,
 * rien n'est annoncé comme « incompatible » : le plat se fait, en partie à côté du robot.
 *
 * La conversion se fait **au chargement** ([adapt]) : la recette que l'application garde est déjà
 * celle que cette machine peut suivre, et l'écran recette peut annoncer ce qu'il faut sortir du
 * placard avant de commencer.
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
     * Null : la machine sait faire ce geste. Sinon, l'appareil qui le remplace — le four pour une
     * fermentation, le bain-marie pour un sous-vide, la main pour le reste.
     *
     * Seul un **programme absent** déclenche cela. Une température hors de la table n'est pas un
     * appareil à sortir : c'est un palier à choisir, et [app.toquechef.core.recipes.PermittedSetting]
     * propose déjà le plus proche.
     */
    fun externalFor(m: StepMachine, caps: Capabilities = RobotProfiles.active.capabilities): ExternalAction? {
        if (caps.has(featureOf(m))) return null
        return when (featureOf(m)) {
            Feature.YOGURT -> ExternalAction.FERMENTATION
            Feature.SOUS_VIDE -> ExternalAction.SOUS_VIDE
            Feature.TOAST -> ExternalAction.FRYER
            else -> ExternalAction.OTHER
        }
    }

    /**
     * Ancienne formulation, figée dans les recettes déjà enregistrées : elle répète la consigne
     * qu'écrit l'écran de cuisson, on ne la garde pas.
     */
    private val LEGACY_NOTICES = listOf("Réalisez-la manuellement.", "Do it manually.")

    /** L'étape telle que cette machine peut la suivre : son réglage machine passe dehors. */
    fun adapt(step: Step, caps: Capabilities = RobotProfiles.active.capabilities): Step {
        val cleaned = if (step.notice != null && LEGACY_NOTICES.any { step.notice.contains(it) }) {
            step.copy(notice = null)
        } else {
            step
        }
        val m = cleaned.machine ?: return cleaned
        val ext = externalFor(m, caps) ?: return cleaned
        return cleaned.copy(
            machine = null,
            externalAction = cleaned.externalAction ?: ext,
            notice = cleaned.notice ?: tr("Réglage demandé : %s", m.summary),
        )
    }

    /** La recette telle que cette machine peut la suivre. La même si tout lui convient. */
    fun adapt(recipe: Recipe, caps: Capabilities = RobotProfiles.active.capabilities): Recipe =
        if (recipe.steps.none { it.machine != null && externalFor(it.machine, caps) != null }) recipe
        else recipe.copy(steps = recipe.steps.map { adapt(it, caps) })

    /** Les appareils à prévoir pour toute la recette, dans l'ordre où ils servent. */
    fun gear(recipe: Recipe): List<ExternalAction> =
        recipe.steps.mapNotNull { it.externalAction }.distinct()

    /** Combien d'étapes se font hors du robot. */
    fun externalSteps(recipe: Recipe): Int = recipe.steps.count { it.externalAction != null }
}
