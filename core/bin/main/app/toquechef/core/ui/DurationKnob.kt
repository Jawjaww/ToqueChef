package app.toquechef.core.ui

data class DurationTurn(val direction: Int, val minutes: Int)

/**
 * Molette Durée : un seul sens, paliers progressifs et sprint.
 *
 * Le décodeur fournit le sens de **chaque cran** de la fenêtre. Le verrou garde le sens actif
 * et ignore complètement les crans opposés, même dans le même paquet.
 *
 * Paliers selon le nombre cumulé de crans du sens actif :
 *  - 1er : 1 minute ;
 *  - 2e : 4 minutes par cran ;
 *  - 3e et 4e : 8 minutes par cran ;
 *  - 5e et plus : 12 minutes par cran.
 *
 * Très rapide : seulement après 12 crans dans la session, un paquet de ≥ 8 crans du même sens
 * ou deux paquets à < 60 ms envoie directement au bout du cadran (SPRINT_MINUTES = 99).
 *
 * Les crans opposés sont ignorés tant que 650 ms ne se sont pas écoulées sans cran ; après ce
 * calme, une nouvelle session choisit son sens et remet le compteur à zéro.
 */
class DurationKnob {
    private var direction = 0
    private var lastAt = -1L
    private var count = 0

    fun reset() {
        direction = 0
        lastAt = -1L
        count = 0
    }

    /** [notchDirections] contient le sens de chaque cran décodé, dans l'ordre. */
    fun accept(notchDirections: List<Int>, at: Long): DurationTurn? {
        val valid = notchDirections.filter { it != 0 }
        if (valid.isEmpty()) return null
        val gap = if (lastAt < 0L) Long.MAX_VALUE else at - lastAt
        lastAt = at
        val newSession = direction == 0 || gap >= SESSION_GAP_MS
        val active = if (newSession) valid.first() else direction
        val matching = valid.count { it == active }
        if (matching == 0) return null
        if (newSession) {
            direction = active
            count = 0
        }
        count += matching

        val fastPacket = matching >= SPRINT_NOTCHES || (gap < SPRINT_GAP_MS && !newSession)
        val sprint = count >= SPRINT_AFTER_CRANKS && fastPacket
        val minutes = if (sprint) SPRINT_MINUTES else matching * tierStep(count)
        return DurationTurn(active, minutes)
    }

    fun debug(): String = "dir=$direction count=$count lastAt=$lastAt"

    private fun tierStep(count: Int): Int = when {
        count < TIER_FOUR_AT -> 1
        count < TIER_EIGHT_AT -> 4
        count < TIER_TWELVE_AT -> 8
        else -> 12
    }

    companion object {
        /** Calme qui réarme le sens et le compteur. */
        const val SESSION_GAP_MS = 650L

        const val TIER_FOUR_AT = 2
        const val TIER_EIGHT_AT = 3
        const val TIER_TWELVE_AT = 5

        /** Sprint : seulement après le palier 12, sur un geste vraiment très rapide. */
        const val SPRINT_AFTER_CRANKS = 12
        const val SPRINT_NOTCHES = 8
        const val SPRINT_GAP_MS = 60L
        const val SPRINT_MINUTES = 99
    }
}
