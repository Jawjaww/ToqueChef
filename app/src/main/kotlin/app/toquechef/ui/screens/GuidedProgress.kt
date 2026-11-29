package app.toquechef.ui.screens

import app.toquechef.Prefs
import app.toquechef.core.machine.Accessory
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram

/**
 * État du guide de recette, conservé dans les préférences pour reprendre exactement où l'on était.
 *
 * Ce n'est que de l'état d'interface : les recettes Lidl ne sont jamais modifiées. Un réglage
 * ajusté est une valeur d'exécution pour cette cuisson ; il se réinitialise avec la recette.
 */
object GuidedProgress {

    fun isActive(p: Prefs, recipeId: String): Boolean = p.guidedRecipe == recipeId

    fun running(p: Prefs): Int = p.guidedRunningStep

    fun setRunning(p: Prefs, step: Int) {
        p.guidedRunningStep = step
    }

    fun clearRunning(p: Prefs) {
        p.guidedRunningStep = -1
    }

    fun done(p: Prefs): MutableSet<Int> = parseSet(p.guidedDone)

    fun skipped(p: Prefs): MutableSet<Int> = parseSet(p.guidedSkipped)

    fun complete(p: Prefs, step: Int) {
        val d = done(p)
        d += step
        p.guidedDone = encodeSet(d)
        val s = skipped(p)
        if (s.remove(step)) p.guidedSkipped = encodeSet(s)
    }

    fun skip(p: Prefs, step: Int) {
        val s = skipped(p)
        s += step
        p.guidedSkipped = encodeSet(s)
        val d = done(p)
        if (d.remove(step)) p.guidedDone = encodeSet(d)
    }

    fun redo(p: Prefs, step: Int) {
        val d = done(p)
        if (d.remove(step)) p.guidedDone = encodeSet(d)
        val s = skipped(p)
        if (s.remove(step)) p.guidedSkipped = encodeSet(s)
    }

    /** Démarre une recette à [step], en remettant à zéro la progression si c'en est une autre. */
    fun start(p: Prefs, recipeId: String, step: Int) {
        if (p.guidedRecipe != recipeId) {
            p.guidedDone = ""
            p.guidedSkipped = ""
            p.guidedAdjustments = ""
            p.guidedTurboPulses = ""
            p.guidedRunningStep = -1
        }
        p.guidedRecipe = recipeId
        p.guidedStep = step
    }

    fun reset(p: Prefs) {
        p.guidedRecipe = ""
        p.guidedStep = 0
        p.guidedDone = ""
        p.guidedSkipped = ""
        p.guidedRunningStep = -1
        p.guidedAdjustments = ""
        p.guidedTurboPulses = ""
    }

    /** Impulsions déjà données sur un pas Turbo, conservées avec la progression. */
    fun turboPulses(p: Prefs, step: Int): Int {
        for (entry in p.guidedTurboPulses.split(';')) {
            val f = entry.split('|')
            if (f.size == 2 && f[0].toIntOrNull() == step) return f[1].toIntOrNull() ?: 0
        }
        return 0
    }

    fun setTurboPulses(p: Prefs, step: Int, count: Int) {
        val map = LinkedHashMap<Int, Int>()
        for (entry in p.guidedTurboPulses.split(';')) {
            val f = entry.split('|')
            val s = f.getOrNull(0)?.toIntOrNull() ?: continue
            val n = f.getOrNull(1)?.toIntOrNull() ?: continue
            map[s] = n
        }
        map[step] = count
        p.guidedTurboPulses = map.toSortedMap().entries.joinToString(";") { "${it.key}|${it.value}" }
    }

    fun adjustments(p: Prefs): MutableMap<Int, StepMachine> {
        val out = LinkedHashMap<Int, StepMachine>()
        for (entry in p.guidedAdjustments.split(';')) {
            if (entry.isBlank()) continue
            val f = entry.split('|')
            if (f.size != 6) continue
            val step = f[0].toIntOrNull() ?: continue
            val seconds = f[1].toIntOrNull() ?: continue
            val tempC = f[2].toIntOrNull() ?: continue
            val speed = f[3].toIntOrNull() ?: continue
            val reverse = f[4] == "1"
            val accessory = runCatching { Accessory.valueOf(f[5]) }.getOrNull() ?: Accessory.BLADE
            out[step] = StepMachine(
                program = StepProgram.MANUAL,
                seconds = seconds,
                speed = speed,
                tempC = tempC,
                reverse = reverse,
                accessory = accessory,
            )
        }
        return out
    }

    fun setAdjustment(p: Prefs, step: Int, machine: StepMachine) {
        val map = adjustments(p)
        map[step] = machine
        saveAdjustments(p, map)
    }

    fun clearAdjustment(p: Prefs, step: Int) {
        val map = adjustments(p)
        if (map.remove(step) != null) saveAdjustments(p, map)
    }

    private fun saveAdjustments(p: Prefs, map: Map<Int, StepMachine>) {
        p.guidedAdjustments = map.toSortedMap().entries.joinToString(";") { (step, m) ->
            listOf(
                step.toString(),
                m.seconds.toString(),
                m.tempC.toString(),
                m.speed.toString(),
                if (m.reverse) "1" else "0",
                m.accessory.name,
            ).joinToString("|")
        }
    }

    private fun parseSet(s: String): MutableSet<Int> =
        s.split(',').mapNotNull { it.trim().toIntOrNull() }.toMutableSet()

    private fun encodeSet(s: Set<Int>): String = s.sorted().joinToString(",")
}

/**
 * Demande confirmation avant d'abandonner la recette guidée, puis efface la progression.
 * La recette elle-même, ses favoris et ses notes ne sont pas touchés. Si un programme tourne
 * encore (redémarrage de l'app sur l'accueil), il est arrêté avant l'effacement.
 */
fun confirmCancelRecipe(a: app.toquechef.ui.MainActivity, onDone: () -> Unit) {
    val active = a.snapshot.jobActive || a.snapshot.turboActive
    val message = if (active) {
        app.toquechef.core.i18n.tr("Le programme en cours sera arrêté. La progression sera perdue. La recette restera disponible.")
    } else {
        app.toquechef.core.i18n.tr("La progression sera perdue. La recette restera disponible.")
    }
    a.confirm(
        app.toquechef.core.i18n.tr("Annuler la recette ?"),
        message,
        app.toquechef.core.i18n.tr("Annuler la recette"),
        no = app.toquechef.core.i18n.tr("Continuer"),
        danger = true,
    ) {
        if (active) a.machine.stop()
        GuidedProgress.reset(a.prefs)
        a.toast(app.toquechef.core.i18n.tr("Recette annulée"), app.toquechef.ui.Ui.OK)
        onDone()
    }
}
