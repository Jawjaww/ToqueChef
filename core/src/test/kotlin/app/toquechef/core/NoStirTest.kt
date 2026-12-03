package app.toquechef.core

import app.toquechef.core.i18n.I18n
import app.toquechef.core.machine.Programs
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.protocol.Direction
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.protocol.Operation
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Chauffe sans mélange : la lame reste à l'arrêt, la base chauffe par l'opération Vapeur, la
 * température est plafonnée et le sens inverse n'a pas de sens. Règles posées par l'amont
 * (v0.7.1) et reprises ici pour la cuisson manuelle et le Yaourt.
 */
class NoStirTest {
    @Before fun french() {
        I18n.select("fr")
    }

    private val maxNoStir = Mcc.celsiusForLevel(app.toquechef.core.machine.Limits.MAX_TEMP_LEVEL_NO_STIR)

    @Test fun theBaseHeatsWithTheSteamOperationWhenTheBladeStops() {
        val job = Programs.manual(0, Mcc.levelAtMost(90), Direction.CLOCKWISE, 600_000L)
        assertEquals(Operation.STEAM, job.phases.first().setting.operation)
        assertEquals(0, job.phases.first().setting.speed)
        assertTrue("le job doit être déclaré sans mélange", job.noStir)
        assertTrue(SafetyPolicy.checkJob(job, null).toString(), SafetyPolicy.checkJob(job, null).isEmpty())
        // Une vitesse normale garde l'opération standard : rien ne change pour l'existant.
        val stirred = Programs.manual(2, Mcc.levelAtMost(90), Direction.CLOCKWISE, 600_000L)
        assertEquals(Operation.STANDARD, stirred.phases.first().setting.operation)
        assertTrue(!stirred.noStir)
    }

    @Test fun theTemperatureIsCappedAndTheDirectionIsNormal() {
        // 130 °C lame à l'arrêt : refusé (120 °C au plus).
        val tooHot = Programs.manual(0, Mcc.levelForCelsius(130), Direction.CLOCKWISE, 600_000L)
        assertTrue(SafetyPolicy.checkJob(tooHot, null).any { it.code == "no_stir_temp" })
        // Le sens inverse est refusé, et forcé au sens normal par Programs.manual.
        val reverse = Programs.manual(0, Mcc.levelAtMost(90), Direction.COUNTER_CLOCKWISE, 600_000L)
        assertEquals(Direction.CLOCKWISE, reverse.phases.first().setting.direction)
        assertTrue(SafetyPolicy.checkJob(reverse, null).isEmpty())
        // Vitesse 0 sans chauffe : il ne resterait rien à faire.
        val nothing = Programs.manual(0, 0, Direction.CLOCKWISE, 600_000L)
        assertTrue(SafetyPolicy.checkJob(nothing, null).any { it.code == "speed_min" })
    }

    @Test fun aManualStepOfARecipeCanHeatWithoutStirring() {
        val m = StepMachine(StepProgram.MANUAL, seconds = 600, speed = 0, tempC = 90)
        assertTrue("${m.violations()}", m.valid)
        val job = m.toJob("étape")!!
        assertEquals(Operation.STEAM, job.phases.first().setting.operation)
        // Au-delà du plafond, l'étape reste refusée : la sécurité ne baisse pas toute seule.
        val hot = m.copy(tempC = 130)
        assertTrue(hot.violations().any { it.code == "no_stir_temp" })
    }

    @Test fun theYoghurtUsesTheSamePath() {
        val job = Programs.yogurt(8 * 3600_000L, 37)
        assertEquals(Operation.STEAM, job.phases.first().setting.operation)
        assertEquals(0, job.phases.first().setting.speed)
        assertTrue(job.ferment)
        assertTrue(SafetyPolicy.checkJob(job, null).toString(), SafetyPolicy.checkJob(job, null).isEmpty())
        // Le plafond de la fermentation reste le sien (45 °C), plus bas que celui du sans-mélange.
        assertTrue(SafetyPolicy.checkJob(Programs.yogurt(8 * 3600_000L, 50), null).isNotEmpty())
    }

    @Test fun aRecipeStepWithSpeedZeroIsReadable() {
        // Le réglage tel que la recette l'écrit, avant correction.
        val m = StepMachine(StepProgram.MANUAL, seconds = 600, speed = 0, tempC = 90)
        assertEquals("10 min · 90 °C · vitesse 0", m.summary.trim())
        assertTrue(maxNoStir >= 120)
    }
}
