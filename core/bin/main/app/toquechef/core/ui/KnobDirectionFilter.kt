package app.toquechef.core.ui

/** Une rotation acceptée : direction et nombre de crans logiques à appliquer. */
data class KnobTurn(val direction: Int, val steps: Int, val notches: Int = 1)

/**
 * Décodeur de rafale simple, conservé pour le **chemin legacy** : clavier ou souris non
 * calibrés, et événements `AXIS_SCROLL`. La molette mécanique calibrée du robot est traitée
 * directement dans `MainActivity` : une impulsion `F6`/`F7` = un cran, sans fenêtre ni calcul.
 *
 * Le sens est verrouillé pendant une rafale. Les impulsions opposées sont totalement ignorées
 * et ne modifient pas l'horloge de silence. La rafale se termine après 180 ms sans impulsion du
 * sens actif. Les impulsions rapides du même sens sont regroupées par deux, avec un mouvement de
 * 2 à 4 crans. Aucun saut, aucune inertie, aucun mouvement différé.
 */
class KnobDirectionFilter(
    private val silenceMs: Long = BURST_SILENCE_MS,
    private val fastGapMs: Long = FAST_GAP_MS,
    private val groupSize: Int = FAST_GROUP_SIZE,
) {
    private var burstDirection = 0
    private var lastActiveAt = 0L
    private var pendingFast = 0

    /** Retourne la rotation à exécuter, ou null pour une impulsion ignorée ou en attente. */
    fun accept(direction: Int, eventTimeMs: Long): KnobTurn? {
        if (direction == 0) return null

        if (burstDirection == 0) {
            start(direction, eventTimeMs)
            return KnobTurn(direction, 1)
        }

        if (direction != burstDirection) {
            // Le sens opposé ne compte pas et ne prolonge pas la rafale.
            if (eventTimeMs - lastActiveAt >= silenceMs) {
                start(direction, eventTimeMs)
                return KnobTurn(direction, 1)
            }
            return null
        }

        if (eventTimeMs - lastActiveAt >= silenceMs) {
            start(direction, eventTimeMs)
            return KnobTurn(direction, 1)
        }

        val gap = eventTimeMs - lastActiveAt
        lastActiveAt = eventTimeMs

        if (gap > fastGapMs) {
            pendingFast = 0
            return KnobTurn(direction, 1)
        }

        pendingFast++
        if (pendingFast < groupSize) return null
        pendingFast = 0
        return KnobTurn(direction, stepsForGap(gap))
    }

    fun reset() {
        burstDirection = 0
        lastActiveAt = 0L
        pendingFast = 0
    }

    private fun start(direction: Int, eventTimeMs: Long) {
        burstDirection = direction
        lastActiveAt = eventTimeMs
        pendingFast = 0
    }

    private fun stepsForGap(gapMs: Long): Int = when {
        gapMs <= 60L -> 4
        gapMs <= 90L -> 3
        else -> 2
    }

    companion object {
        /** Silence depuis la dernière impulsion active. */
        const val BURST_SILENCE_MS = 180L

        /** Au-delà, rotation lente. */
        const val FAST_GAP_MS = 130L

        /** Deux impulsions rapides forment un groupe. */
        const val FAST_GROUP_SIZE = 2
    }
}
