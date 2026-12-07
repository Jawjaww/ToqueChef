package app.toquechef.core.ui

/**
 * Pas du cadran Durée à la molette : le décodeur de crans fournit le nombre de minutes
 * (1 minute pour les cinq premiers crans, 10 ensuite). Le tactile reste à ±1 minute.
 */
object DurationStep {
    fun next(seconds: Int, dir: Int, maxSeconds: Int, minutes: Int = 1): Int {
        if (dir == 0) return seconds.coerceIn(60, maxSeconds)
        val delta = dir * minutes.coerceAtLeast(1) * 60
        return (seconds + delta).coerceIn(60, maxSeconds)
    }
}
