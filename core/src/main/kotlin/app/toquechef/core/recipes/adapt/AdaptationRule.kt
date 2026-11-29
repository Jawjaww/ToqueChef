package app.toquechef.core.recipes.adapt

import app.toquechef.core.robot.DeviceTarget

/** Étape brute, avant toute adaptation : le JSON source reste la vérité. */
data class RawStep(
    val mode: String?,
    val temperatureC: Int = 0,
    val seconds: Int = 0,
    val text: String = "",
)

/** Résultat d'une règle, indépendant du modèle UI. */
data class AdaptedStep(
    val temperatureC: Int = 0,
    val seconds: Int = 0,
    val delegated: Boolean = false,
    val message: String? = null,
)

interface AdaptationRule {
    val id: String
    fun applies(step: RawStep, target: DeviceTarget): Boolean
    fun apply(step: RawStep, target: DeviceTarget): List<AdaptedStep>
}
