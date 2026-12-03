package app.toquechef.core

import app.toquechef.core.i18n.I18n
import app.toquechef.core.machine.Accessory
import app.toquechef.core.machine.Programs
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.recipes.ExternalAction
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.Step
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
 * Ce que la base sait faire, et ce qu'on en fait quand elle ne sait pas : l'étape n'est pas
 * refusée, elle est renvoyée dehors (four, friteuse, à la main) et le déroulé continue.
 */
class RecipeCompatTest {
    @Before fun french() {
        I18n.select("fr")
    }

    private val connect = RobotProfiles.MC_CONNECT.capabilities

    private val needsNothing = Capabilities(
        features = setOf(Feature.MANUAL, Feature.STEAM),
        temperaturesC = Mcc.TEMPERATURE_LEVELS.filter { it > 0 },
    )

    @Test fun theConnectTakesEveryProgramItDeclares() {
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
        for (m in steps) assertNull("renvoyé dehors à tort : $m", RecipeCompat.externalFor(m))
    }

    @Test fun aProgramTheMachineDoesNotHaveGoesOutside() {
        val knead = StepMachine(StepProgram.KNEAD, 45)
        assertEquals(ExternalAction.OTHER, RecipeCompat.externalFor(knead, needsNothing))
        // La cuisson manuelle et la vapeur, elles, restent dans le bol.
        assertNull(RecipeCompat.externalFor(StepMachine(StepProgram.MANUAL, 60, speed = 2), needsNothing))
        assertNull(RecipeCompat.externalFor(StepMachine(StepProgram.STEAM, 600), needsNothing))
    }

    @Test fun eachMissingProgramNamesItsAppliance() {
        val bare = Capabilities(features = emptySet(), temperaturesC = listOf(60))
        assertEquals(ExternalAction.FERMENTATION, RecipeCompat.externalFor(StepMachine(StepProgram.FERMENT, 3600, tempC = 40), bare))
        assertEquals(ExternalAction.FRYER, RecipeCompat.externalFor(StepMachine(StepProgram.TOAST, 600), bare))
        assertEquals(ExternalAction.OTHER, RecipeCompat.externalFor(StepMachine(StepProgram.TURBO, pulses = 2), bare))
    }

    @Test fun aTemperatureOutsideTheTableIsNotAnAppliance() {
        // 40 °C n'est pas un palier : c'est un réglage à choisir (PermittedSetting propose 37 °C).
        // Sortir le four pour ça serait faux.
        assertNull(RecipeCompat.externalFor(StepMachine(StepProgram.MANUAL, 300, speed = 2, tempC = 40), connect))
    }

    @Test fun reverseIsNeverAReasonToGoOutside() {
        val noReverse = Capabilities(
            features = connect.features,
            temperaturesC = connect.temperaturesC,
            reverse = false,
        )
        assertNull(RecipeCompat.externalFor(StepMachine(StepProgram.MANUAL, 60, speed = 2, reverse = true), noReverse))
    }

    @Test fun theConversionMovesTheStepOutsideAndKeepsItsSetting() {
        val step = Step("Pétrir la pâte", machine = StepMachine(StepProgram.KNEAD, 300))
        val out = RecipeCompat.adapt(step, needsNothing)
        assertNull(out.machine)
        assertEquals(ExternalAction.OTHER, out.externalAction)
        assertEquals("Pétrir la pâte", out.text)
        // Le réglage demandé reste lisible : on saura combien de temps pétrir.
        assertNotNull(out.notice)
        assertTrue(out.notice!!.contains("5"))
        // Ce que la machine sait faire n'est pas touché.
        val manual = Step("Chauffer", machine = StepMachine(StepProgram.MANUAL, 60, speed = 2))
        assertEquals(manual, RecipeCompat.adapt(manual, needsNothing))
    }

    @Test fun aRecipeAnnouncesItsExternalGearOncePerAppliance() {
        val recipe = Recipe(
            id = "x", title = "T", steps = listOf(
                Step("Au four", externalAction = ExternalAction.OVEN),
                Step("Pétrir", machine = StepMachine(StepProgram.KNEAD, 300)),
                Step("Au four, encore", externalAction = ExternalAction.OVEN),
                Step("Cuire", machine = StepMachine(StepProgram.STEAM, 600)),
            ),
        )
        val out = RecipeCompat.adapt(recipe, needsNothing)
        assertEquals(3, RecipeCompat.externalSteps(out))
        assertEquals(listOf(ExternalAction.OVEN, ExternalAction.OTHER), RecipeCompat.gear(out))
        // Une recette que la machine sait suivre reste identique, objet compris.
        val easy = Recipe(id = "y", title = "U", steps = listOf(Step("Chauffer", machine = StepMachine(StepProgram.MANUAL, 60, speed = 2))))
        assertTrue(easy === RecipeCompat.adapt(easy, needsNothing))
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
