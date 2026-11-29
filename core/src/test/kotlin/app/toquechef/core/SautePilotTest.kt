package app.toquechef.core

import app.toquechef.core.machine.Limits
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.machine.SauteFood
import app.toquechef.core.machine.SauteLoad
import app.toquechef.core.machine.SautePilot
import app.toquechef.core.machine.StirMode
import app.toquechef.core.recipes.StepProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SautePilotTest {

    @Test fun minutesFollowFoodAndLoad() {
        assertEquals(5 * 60, SautePilot.plan(SauteFood.VEGETABLES, SauteLoad.SMALL).seconds)
        assertEquals(8 * 60, SautePilot.plan(SauteFood.VEGETABLES, SauteLoad.LARGE).seconds)
        // Défaut d'aujourd'hui : 7 minutes pour la viande hachée.
        assertEquals(7 * 60, SautePilot.plan(SauteFood.MINCED_MEAT, SauteLoad.SMALL).seconds)
        assertEquals(10 * 60, SautePilot.plan(SauteFood.MINCED_MEAT, SauteLoad.LARGE).seconds)
        assertEquals(6 * 60, SautePilot.plan(SauteFood.ONIONS, SauteLoad.SMALL).seconds)
    }

    @Test fun recipeIsAGuidedPipeline() {
        val recipe = SautePilot.recipe(SauteFood.MINCED_MEAT, SauteLoad.SMALL)
        assertEquals(1, recipe.machineSteps)
        val step = recipe.steps.first { it.machine != null }.machine!!
        assertEquals(StepProgram.TOAST, step.program)
        assertEquals(7 * 60, step.seconds)
    }

    @Test fun aromaticsAddASecondMachine() {
        val recipe = SautePilot.recipe(SauteFood.ONIONS, SauteLoad.SMALL, StirMode.PULSES, aromatics = true)
        assertEquals(2, recipe.machineSteps)
        val first = recipe.steps.first { it.machine != null }.machine!!
        assertEquals(SautePilot.AROMATICS_SECONDS, first.seconds)
    }

    @Test fun stirModesAreCarriedToTheJob() {
        val off = SautePilot.recipe(SauteFood.VEGETABLES, SauteLoad.SMALL, StirMode.OFF)
            .steps.first { it.machine != null }.machine!!.toJob("test")!!
        assertEquals(1, off.phases.size)
        assertEquals(0, off.phases[0].setting.speed)

        val slow = SautePilot.recipe(SauteFood.VEGETABLES, SauteLoad.SMALL, StirMode.SLOW)
            .steps.first { it.machine != null }.machine!!.toJob("test")!!
        assertEquals(1, slow.phases.size)
        assertEquals(1, slow.phases[0].setting.speed)

        val pulses = SautePilot.recipe(SauteFood.VEGETABLES, SauteLoad.SMALL, StirMode.PULSES)
            .steps.first { it.machine != null }.machine!!.toJob("test")!!
        assertEquals(2, pulses.phases.size)
    }

    @Test fun machineStepsPassSafety() {
        for (food in SauteFood.values()) {
            for (load in SauteLoad.values()) {
                for (stir in StirMode.values()) {
                    for (aromatics in listOf(false, true)) {
                        val recipe = SautePilot.recipe(food, load, stir, aromatics)
                        for (step in recipe.steps) {
                            val m = step.machine ?: continue
                            assertTrue(
                                "${food.name}/${load.name}/${stir.name}/$aromatics : durée ${m.seconds}",
                                m.seconds * 1000L <= Limits.MAX_MS_TOAST,
                            )
                            val job = m.toJob("test")!!
                            val violations = SafetyPolicy.checkJob(job, null)
                            assertTrue(
                                "${food.name}/${load.name}/${stir.name}/$aromatics : $violations",
                                violations.isEmpty(),
                            )
                        }
                    }
                }
            }
        }
    }
}
