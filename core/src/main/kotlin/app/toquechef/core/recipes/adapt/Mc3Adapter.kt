package app.toquechef.core.recipes.adapt

import app.toquechef.core.robot.DeviceTarget

/** Sélectionne les règles selon la cible ; le JSON source n'est jamais modifié. */
object Mc3Adapter {
    fun rulesFor(target: DeviceTarget): List<AdaptationRule> = when (target) {
        DeviceTarget.MC2 -> Mc2Adaptations.rules
        DeviceTarget.MC3 -> Mc3Adaptations.rules
    }

    fun adaptFermentation(step: RawStep, target: DeviceTarget): List<AdaptedStep> {
        for (rule in rulesFor(target)) {
            if (rule.applies(step, target)) return rule.apply(step, target)
        }
        // Passthrough strict : la cible ne change rien.
        return listOf(AdaptedStep(step.temperatureC, step.seconds))
    }
}
