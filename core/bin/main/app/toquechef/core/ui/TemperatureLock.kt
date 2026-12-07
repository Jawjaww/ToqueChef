package app.toquechef.core.ui

data class TemperatureTurn(val direction: Int, val levels: Int)

/**
 * Molette de température : verrou de sens avec confirmation du cran lent.
 *
 * - une phase qui arrive après un trou (≥ 400 ms) n'est d'abord qu'une **candidate** ;
 * - si des phases rapides suivent, la candidate fixe le sens et les paliers continuent ;
 * - si le calme dure 250 ms, la candidate est un vrai cran lent : elle fixe le sens et
 *   applique 1 niveau (5 °C) ;
 * - les paliers rapides valent 3 niveaux (15 °C) au plus toutes les 180 ms.
 *
 * Un cran isolé opposé ne peut donc plus inverser une rotation en cours.
 * Un micro-arrêt réarme une nouvelle session **dans le décodeur** : la première phase qui arrive
 * après [SESSION_GAP_MS] de calme ouvre une session vierge. Pas de timer, donc pas de course avec
 * le premier front du geste suivant ; l'état d'édition visuel n'est jamais touché.
 */
class TemperatureLock {
    private var lastAt = -1L
    private var lastApplyAt = -1L
    private var lockedDir = 0
    private var candidateDir = 0
    private var pending = false
    private var shortRun = 0

    fun reset() {
        lastAt = -1L
        lastApplyAt = -1L
        lockedDir = 0
        candidateDir = 0
        pending = false
        shortRun = 0
    }

    fun feed(phase: Int, at: Long): TemperatureTurn? {
        if (phase == 0) return null
        val gap = if (lastAt < 0L) Long.MAX_VALUE else at - lastAt
        if (lastAt < 0L || gap >= SESSION_GAP_MS) {
            // Nouvelle session : on oublie le sens précédent avant de traiter cette phase.
            lockedDir = 0
            lastApplyAt = -1L
            candidateDir = phase
            pending = true
            shortRun = 0
            lastAt = at
            return null
        }
        lastAt = at

        if (pending) {
            shortRun += 1
            if (shortRun < 2) return null
            // Deux phases rapides : la candidate était le début d'un geste rapide.
            if (lockedDir == 0) lockedDir = candidateDir
            pending = false
            candidateDir = 0
        }

        if (lockedDir == 0) lockedDir = phase
        if (lastApplyAt < 0L || at - lastApplyAt >= FAST_APPLY_MS) {
            lastApplyAt = at
            return TemperatureTurn(lockedDir, FAST_LEVELS)
        }
        return null
    }

    /** À appeler après le calme : confirme un cran lent candidat. */
    fun flush(at: Long): TemperatureTurn? {
        if (!pending || at - lastAt < SLOW_COMMIT_MS) return null
        val dir = candidateDir
        lockedDir = dir
        pending = false
        candidateDir = 0
        lastApplyAt = at
        return TemperatureTurn(dir, 1)
    }

    fun debug(): String =
        "dir=$lockedDir cand=$candidateDir pending=$pending short=$shortRun lastApply=$lastApplyAt"

    companion object {
        /** Micro-arrêt après lequel la phase suivante ouvre une nouvelle session. */
        const val SESSION_GAP_MS = 450L
        const val SLOW_COMMIT_MS = 250L
        const val FAST_APPLY_MS = 180L
        const val FAST_LEVELS = 3
    }
}
