package app.toquechef.core.machine

/**
 * Prolongation d'un programme terminé.
 *
 * Une cuisson peut être trop courte ; on relance le même travail avec le temps ajouté. Les
 * plafonds ne sont pas des préférences : ils viennent de [Limits], donc de la machine.
 */
data class ProlongRule(val stepsSeconds: List<Int>, val maxTotalSeconds: Int)

object Prolong {

    fun ruleFor(kind: JobKind): ProlongRule = when (kind) {
        JobKind.KNEAD -> ProlongRule(
            stepsSeconds = listOf(10, 30),
            maxTotalSeconds = (Limits.MAX_MS_KNEAD / 1000L).toInt(),
        )
        JobKind.REST, JobKind.STEAM, JobKind.TOAST -> ProlongRule(
            stepsSeconds = listOf(30, 60, 120),
            maxTotalSeconds = (Limits.MAX_MS_TOAST / 1000L).toInt(),
        )
        else -> ProlongRule(
            stepsSeconds = listOf(30, 60, 120),
            maxTotalSeconds = (Limits.MAX_MS_DEFAULT / 1000L).toInt(),
        )
    }

    /** Pastilles encore utiles : celles qui ne dépassent pas le plafond du programme. */
    fun available(kind: JobKind, baseSeconds: Int, addedSeconds: Int = 0): List<Int> {
        val rule = ruleFor(kind)
        return rule.stepsSeconds.filter { baseSeconds + addedSeconds + it <= rule.maxTotalSeconds }
    }

    /** Durée totale d'une prolongation, bornée par le plafond. */
    fun extend(kind: JobKind, baseSeconds: Int, extraSeconds: Int): Int =
        (baseSeconds + extraSeconds).coerceIn(1, ruleFor(kind).maxTotalSeconds)
}
