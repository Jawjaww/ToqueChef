package app.toquechef.core

import app.toquechef.core.machine.DoughGuide
import app.toquechef.core.machine.DoughKind
import app.toquechef.core.machine.Ferment
import app.toquechef.core.machine.KneadPilot
import app.toquechef.core.machine.SafetyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KneadPilotTest {

    @Test fun guidedRecipeWeighsTwiceThenMeasuresTwice() {
        val recipe = KneadPilot.guided(DoughKind.BREAD, waterG = 310, ferment = Ferment.SHORT, freshYeast = true)
        assertEquals(5, recipe.steps.size)
        assertTrue(recipe.steps[0].weigh != null)
        assertTrue(recipe.steps[1].weigh != null)
        // Sel et levure : gestes à la cuillère, aucun poids affiché.
        // Sel et levure partagent une seule étape, sans poids affiché.
        assertTrue(recipe.steps[2].weigh == null)
        assertEquals(1, recipe.machineSteps)
    }

    @Test fun kneadingTimeFollowsTheFlourWeight() {
        val recipe = KneadPilot.guided(DoughKind.BREAD, 310, Ferment.SHORT, true)
        val flour = recipe.steps[1].weigh!!.grams
        assertEquals(DoughGuide.seconds(DoughKind.BREAD, flour), recipe.steps.first { it.machine != null }.machine!!.seconds)
    }

    @Test fun everyDoughPassesSafety() {
        for (kind in DoughKind.values()) {
            val step = KneadPilot.guided(kind, 300, Ferment.SHORT, true).steps.first { it.machine != null }
            val job = step.machine!!.toJob("test")!!
            val violations = SafetyPolicy.checkJob(job, null)
            assertTrue("violations ${kind.name} : $violations", violations.isEmpty())
        }
    }
}
