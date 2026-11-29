package app.toquechef.core.ui

/**
 * Décodeur de la molette mécanique : **les deux phases d'un cran vont ensemble**.
 *
 * Les captures réelles montrent des paires `F6 → F7` ou `F7 → F6` à ~20–160 ms :
 *  - `F6 → F7` = un cran à droite ;
 *  - `F7 → F6` = un cran à gauche ;
 *  - une phase seule (le second phase n'arrive pas dans les 200 ms) = un cran, dans le sens
 *    de la phase : `F6` droite, `F7` gauche ;
 *  - une répétition identique est un rebond, pas un cran.
 *
 * Le cadran Durée à la molette applique 1 minute pour les cinq premiers crans, puis 10 minutes ;
 * le réglage fin se fait aussi au tactile. Le nombre de crans de la fenêtre est exposé dans
 * [KnobTurn.notches].
 */
class KnobPhaseDecoder(
    private val ramp: IntArray = SLOW_RAMP,
) {
    private val buffer = ArrayList<Int>(16)
    private var currentDir = 0
    private var slowStreak = 0

    /** Première phase d'une paire qui continue dans la fenêtre suivante. */
    private var pendingPhase = 0

    private var lastEventAt = -1L
    private var windowFirstGap = Long.MAX_VALUE

    /** Sens de chaque cran de la dernière fenêtre, dans l'ordre décodé. */
    var lastNotchDirections: List<Int> = emptyList()
        private set

    fun feed(phase: Int, at: Long) {
        if (phase == 0) return
        if (buffer.isEmpty()) {
            windowFirstGap = if (lastEventAt < 0) Long.MAX_VALUE else at - lastEventAt
        }
        buffer += phase
        lastEventAt = at
    }

    fun flush(at: Long, windowMs: Long = WINDOW_MS): KnobTurn? {
        // Une phase laissée seule dans une fenêtre précédente ne compte qu'une fois le délai
        // de paire écoulé : c'est un cran isolé (molette tournée lentement).
        if (buffer.isEmpty() && (pendingPhase == 0 || at - lastEventAt < PAIR_GAP_MS)) return null
        val compressed = ArrayList<Int>(buffer.size)
        for (phase in buffer) {
            if (compressed.isEmpty() || compressed[compressed.size - 1] != phase) compressed += phase
        }
        buffer.clear()
        if (compressed.isEmpty() && pendingPhase == 0) return null

        val notches = ArrayList<Int>(8)
        var i = 0
        if (pendingPhase != 0) {
            if (i < compressed.size && compressed[i] != pendingPhase &&
                windowFirstGap <= PAIR_GAP_MS
            ) {
                notches += pairDir(pendingPhase, compressed[i])
                i += 1
            } else {
                notches += pendingPhase
            }
            pendingPhase = 0
        }
        while (i < compressed.size) {
            if (i + 1 < compressed.size) {
                notches += pairDir(compressed[i], compressed[i + 1])
                i += 2
            } else {
                pendingPhase = compressed[i]
                i += 1
            }
        }
        if (notches.isEmpty()) {
            lastNotchDirections = emptyList()
            return null
        }
        lastNotchDirections = notches.toList()

        if (windowFirstGap > ACCEL_GAP_MS) slowStreak = 0
        var total = 0
        for (dir in notches) {
            if (dir != currentDir) {
                currentDir = dir
                slowStreak = 0
            }
            slowStreak += 1
            total += ramp[(slowStreak - 1).coerceIn(0, ramp.lastIndex)]
        }
        return KnobTurn(currentDir, total.coerceAtMost(MAX_STEPS), notches.size)
    }

    fun hasPending(): Boolean = buffer.isNotEmpty() || pendingPhase != 0

    fun currentDirection(): Int = currentDir

    fun reset() {
        buffer.clear()
        currentDir = 0
        slowStreak = 0
        pendingPhase = 0
        lastEventAt = -1L
        windowFirstGap = Long.MAX_VALUE
        lastNotchDirections = emptyList()
    }

    private fun pairDir(first: Int, second: Int): Int = when {
        first == 1 && second == -1 -> 1
        first == -1 && second == 1 -> -1
        else -> first
    }

    companion object {
        const val WINDOW_MS = 400L

        /** Délai au-delà duquel une phase seule est un cran complet. */
        const val PAIR_GAP_MS = 200L

        /** Au-delà, la série de crans est interrompue et le pas revient à 1. */
        const val ACCEL_GAP_MS = 1_200L

        const val MAX_STEPS = 90

        val SLOW_RAMP = intArrayOf(
            1, 2, 3, 5, 8,
            15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90,
        )
    }
}
