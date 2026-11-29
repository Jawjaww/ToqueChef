package app.toquechef.core.recipes.adapt

import app.toquechef.core.i18n.tr
import app.toquechef.core.robot.DeviceTarget

/**
 * Règles propres au Connect. Aucune de ces règles ne doit s'appliquer à une cible MC3.
 *
 * Fermentation : le Smart décrit souvent 40 °C. Le Connect sait tenir 37 °C et 45 °C.
 * 40 °C va par défaut vers 37 °C (le plus proche, le plus doux) ; 45 °C seulement si
 * la recette désigne clairement un ferment thermophile court.
 */
object Mc2Adaptations {
    const val MIN_FERMENT_SECONDS = 6 * 60 * 60
    const val MAX_FERMENT_SECONDS = 12 * 60 * 60

    private val thermophilic = Regex("yaourt|yogourt|bulgare|thermophile")

    val rules: List<AdaptationRule> = listOf(FermentationRule)

    private object FermentationRule : AdaptationRule {
        override val id = "mc2.fermentation-temperature"

        override fun applies(step: RawStep, target: DeviceTarget): Boolean =
            target == DeviceTarget.MC2 && step.mode == "fermentation"

        override fun apply(step: RawStep, target: DeviceTarget): List<AdaptedStep> {
            if (target != DeviceTarget.MC2) return listOf(AdaptedStep(step.temperatureC, step.seconds))
            val source = step.temperatureC
            val sourceSeconds = step.seconds.coerceAtLeast(0)

            // 37 et 45 sont dans la table MC2 : aucun changement de température.
            if (source == 37 || source == 45) {
                val duration = clampDuration(sourceSeconds)
                return listOf(AdaptedStep(source, duration.seconds, false, duration.message))
            }

            // 40 °C : choix déterministe entre le plus doux (37) et le thermophile court (45).
            if (source == 40) {
                val secs = sourceSeconds
                val hot = secs > 0 && secs <= 6 * 60 * 60 && thermophilic.containsMatchIn(step.text.lowercase())
                val chosen = if (hot) 45 else 37
                val duration = clampDuration(secs)
                val base = if (hot) {
                    tr("Température ajustée de 40 à 45 °C : fermentation plus rapide ; surveillez la prise.")
                } else {
                    tr("Température ajustée de 40 à 37 °C : fermentation plus lente, résultat possiblement plus tendre ou crémeux.")
                }
                val message = if (duration.message == null) base else "$base ${duration.message}"
                return listOf(AdaptedStep(chosen, duration.seconds, false, message))
            }

            // Hors table : délégation externe, aucune commande MC2.
            return listOf(
                AdaptedStep(
                    temperatureC = source,
                    seconds = sourceSeconds,
                    delegated = true,
                    message = tr("Fermentation hors table MC2 : à réaliser dans un appareil externe."),
                ),
            )
        }

        private data class Duration(val seconds: Int, val message: String?)

        private fun clampDuration(seconds: Int): Duration {
            if (seconds <= 0) return Duration(MIN_FERMENT_SECONDS, tr("Durée de fermentation absente : 6 h appliquées."))
            if (seconds < MIN_FERMENT_SECONDS) {
                return Duration(MIN_FERMENT_SECONDS, tr("Durée de fermentation ramenée à 6 h minimum."))
            }
            if (seconds > MAX_FERMENT_SECONDS) {
                return Duration(MAX_FERMENT_SECONDS, tr("Durée de fermentation ramenée à 12 h maximum."))
            }
            return Duration(seconds, null)
        }
    }
}
