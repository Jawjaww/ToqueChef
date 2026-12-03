package app.toquechef.core

import app.toquechef.core.i18n.I18n
import app.toquechef.core.machine.Accessory
import app.toquechef.core.machine.Programs
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram
import app.toquechef.core.robot.Capabilities
import app.toquechef.core.robot.Feature
import app.toquechef.core.robot.RecipeCompat
import app.toquechef.core.robot.RobotProfiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Ce que la base sait faire, et ce qu'on dit quand elle ne sait pas : un programme absent, une
 * température hors de sa table, un sens qu'elle n'a pas. Rien n'est exécuté « autrement » en
 * silence.
 */
class RecipeCompatTest {
    @Before fun french() {
        I18n.select("fr")
    }

    private val connect = RobotProfiles.MC_CONNECT.capabilities

    @Test fun theConnectAcceptsEveryProgramItDeclares() {
        val steps = listOf(
            StepMachine(StepProgram.MANUAL, 60, speed = 2),
            StepMachine(StepProgram.MANUAL, 60, speed = 0, tempC = 90),   // chauffe sans mélange
            StepMachine(StepProgram.KNEAD, 45),
            StepMachine(StepProgram.STEAM, 1200),
            StepMachine(StepProgram.TOAST, 600),
            StepMachine(StepProgram.FERMENT, 8 * 3600, tempC = 40),
            StepMachine(StepProgram.REST, 600),
            StepMachine(StepProgram.TURBO, pulses = 3),
        )
        for (m in steps) assertNull("refusé à tort : $m", RecipeCompat.stepReason(m))
    }

    @Test fun aProgramTheMachineDoesNotHaveIsNamed() {
        val small = Capabilities(
            features = setOf(Feature.MANUAL, Feature.STEAM),
            temperaturesC = Mcc.TEMPERATURE_LEVELS.filter { it > 0 },
        )
        val knead = StepMachine(StepProgram.KNEAD, 45)
        val why = RecipeCompat.stepReason(knead, small)
        assertNotNull(why)
        assertTrue(why!!.contains(Feature.KNEAD.label))
        // La cuisson manuelle, elle, passe.
        assertNull(RecipeCompat.stepReason(StepMachine(StepProgram.MANUAL, 60, speed = 2), small))
    }

    @Test fun aTemperatureOutsideTheTableIsSaidWithTheNearest() {
        val m = StepMachine(StepProgram.MANUAL, 300, speed = 2, tempC = 40)
        val why = RecipeCompat.stepReason(m)
        assertNotNull(why)
        assertTrue("$why", why!!.contains("37"))
        // 90 °C est dans la table : rien à dire.
        assertNull(RecipeCompat.stepReason(m.copy(tempC = 90)))
    }

    @Test fun reverseIsRefusedWhenTheMachineCannotTurnThatWay() {
        val noReverse = Capabilities(
            features = setOf(Feature.MANUAL, Feature.TURBO),
            temperaturesC = listOf(37, 60, 90),
            reverse = false,
        )
        val m = StepMachine(StepProgram.MANUAL, 60, speed = 2, reverse = true)
        assertNotNull(RecipeCompat.stepReason(m, noReverse))
        assertNull(RecipeCompat.stepReason(m, noReverse.copy(reverse = true)))
        // Le Turbo n'est jamais « inverse », même sur une base sans sens inverse.
        assertNull(RecipeCompat.stepReason(StepMachine(StepProgram.TURBO, pulses = 2), noReverse))
    }

    @Test fun aWholeRecipeIsCheckedStepByStep() {
        val caps = Capabilities(features = setOf(Feature.MANUAL), temperaturesC = listOf(60))
        val ok = listOf(StepMachine(StepProgram.MANUAL, 60, speed = 2, tempC = 60))
        assertNull(RecipeCompat.recipeReason(ok, caps))
        val mixed = ok + StepMachine(StepProgram.STEAM, 600)
        assertNotNull(RecipeCompat.recipeReason(mixed, caps))
    }

    @Test fun theConnectIsTheOnlyRobotAndItIsActiveByDefault() {
        assertEquals(RobotProfiles.MC_CONNECT, RobotProfiles.active)
        assertEquals("mc-connect", RobotProfiles.byId("mc-connect")?.id)
        assertNull(RobotProfiles.byId("mc-smart"))
        assertTrue(connect.has(Feature.HEAT_NO_STIR))
        assertTrue(connect.has(Feature.YOGURT))
    }

    @Test fun theManualProgramUsesTheSteamOperationWhenTheBladeStops() {
        // Rappel du contrat posé avec la chauffe sans mélange : c'est la même règle qui décide
        // que l'étape est possible ou non.
        val job = Programs.manual(0, Mcc.levelAtMost(90), app.toquechef.core.protocol.Direction.CLOCKWISE, 600_000L)
        assertTrue(job.noStir)
        assertEquals(Feature.HEAT_NO_STIR, RecipeCompat.featureOf(StepMachine(StepProgram.MANUAL, 600, speed = 0, tempC = 90)))
        assertEquals(Feature.MANUAL, RecipeCompat.featureOf(StepMachine(StepProgram.MANUAL, 600, speed = 2, tempC = 90, accessory = Accessory.BLADE)))
    }
}
