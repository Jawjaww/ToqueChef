package app.toque.core

import app.toque.core.machine.DoughType
import app.toque.core.machine.KneadPilot
import app.toque.core.machine.SafetyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KneadPilotTest {

    @Test fun breadKneadsLongerThanPizzaAndLiquidIsShortest() {
        assertTrue(DoughType.BREAD.seconds > DoughType.PIZZA.seconds)
        assertTrue(DoughType.PIZZA.seconds > DoughType.LIQUID.seconds)
    }

    @Test fun liquidDoughIsKneadedMoreGently() {
        assertTrue(DoughType.LIQUID.speed < DoughType.PIZZA.speed)
        assertEquals(DoughType.PIZZA.speed, DoughType.BREAD.speed)
    }

    @Test fun recipeHasTwoPrepStepsThenTheMachineThenTheAdvice() {
        val recipe = KneadPilot.recipe(DoughType.BREAD)
        assertEquals(4, recipe.steps.size)
        assertEquals(1, recipe.machineSteps)
        assertEquals(90, recipe.steps[2].machine!!.seconds)
        assertTrue(recipe.steps[3].machine == null)
    }

    @Test fun everyDoughPassesSafety() {
        for (type in DoughType.values()) {
            val step = KneadPilot.recipe(type).steps.first { it.machine != null }
            val job = step.machine!!.toJob("test")!!
            val violations = SafetyPolicy.checkJob(job, null)
            assertTrue("violations ${type.name} : $violations", violations.isEmpty())
            // La vitesse voyage bien jusqu'au programme.
            val kneadPhases = job.phases.filter { it.setting.speed == type.speed }
            assertTrue("vitesse absente pour ${type.name}", kneadPhases.isNotEmpty())
        }
    }
}
