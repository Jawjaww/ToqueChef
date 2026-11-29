package app.toquechef.core

import app.toquechef.core.machine.EggDoneness
import app.toquechef.core.machine.EggPilot
import app.toquechef.core.machine.EggSize
import app.toquechef.core.machine.SafetyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EggPilotTest {

    @Test fun timesFollowSizeAndDoneness() {
        // Référence : un œuf moyen à la coque demande 5 minutes, un dur 10.
        assertEquals(5 * 60, EggPilot.plan(EggSize.MEDIUM, EggDoneness.SOFT).seconds)
        assertEquals(7 * 60, EggPilot.plan(EggSize.MEDIUM, EggDoneness.MEDIUM).seconds)
        assertEquals(10 * 60, EggPilot.plan(EggSize.MEDIUM, EggDoneness.HARD).seconds)
        // Un petit œuf cuit une minute de moins, un gros une de plus.
        assertEquals(4 * 60, EggPilot.plan(EggSize.SMALL, EggDoneness.SOFT).seconds)
        assertEquals(11 * 60, EggPilot.plan(EggSize.LARGE, EggDoneness.HARD).seconds)
    }

    @Test fun neverGoesBelowThreeMinutes() {
        for (size in EggSize.values()) {
            for (done in EggDoneness.values()) {
                assertTrue(EggPilot.plan(size, done).seconds >= 3 * 60)
            }
        }
    }

    @Test fun recipeIsAGuidedPipeline() {
        val recipe = EggPilot.recipe(EggSize.MEDIUM, EggDoneness.SOFT)
        assertEquals(4, recipe.steps.size)
        assertEquals(1, recipe.machineSteps)
        val steam = recipe.steps[2].machine!!
        assertEquals(5 * 60, steam.seconds)
    }

    @Test fun machineStepPassesSafety() {
        for (size in EggSize.values()) {
            for (done in EggDoneness.values()) {
                val step = EggPilot.recipe(size, done).steps.first { it.machine != null }
                val job = step.machine!!.toJob("test")!!
                val violations = SafetyPolicy.checkJob(job, null)
                assertTrue("violations ${size.name}/${done.name} : $violations", violations.isEmpty())
            }
        }
    }
}
