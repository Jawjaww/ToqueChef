package app.toquechef.core

import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.machine.SteamFood
import app.toquechef.core.machine.SteamLoad
import app.toquechef.core.machine.SteamPilot
import app.toquechef.core.recipes.StepProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamPilotTest {

    @Test fun minutesFollowFoodAndLoad() {
        assertEquals(10 * 60, SteamPilot.plan(SteamFood.VEGETABLES, SteamLoad.LAYER).seconds)
        assertEquals(15 * 60, SteamPilot.plan(SteamFood.VEGETABLES, SteamLoad.FULL).seconds)
        assertEquals(12 * 60, SteamPilot.plan(SteamFood.FISH, SteamLoad.LAYER).seconds)
        // Défaut d'aujourd'hui : 20 minutes pour une viande en une couche.
        assertEquals(20 * 60, SteamPilot.plan(SteamFood.MEAT, SteamLoad.LAYER).seconds)
        assertEquals(25 * 60, SteamPilot.plan(SteamFood.MEAT, SteamLoad.FULL).seconds)
    }

    @Test fun recipeIsAGuidedPipeline() {
        val recipe = SteamPilot.recipe(SteamFood.VEGETABLES, SteamLoad.FULL)
        assertEquals(1, recipe.machineSteps)
        val steamer = recipe.steps.first { it.machine != null }.machine!!
        assertEquals(StepProgram.STEAM, steamer.program)
        assertEquals(15 * 60, steamer.seconds)
    }

    @Test fun machineStepPassesSafety() {
        for (food in SteamFood.values()) {
            for (load in SteamLoad.values()) {
                val step = SteamPilot.recipe(food, load).steps.first { it.machine != null }
                val job = step.machine!!.toJob("test")!!
                val violations = SafetyPolicy.checkJob(job, null)
                assertTrue("${food.name}/${load.name} : $violations", violations.isEmpty())
            }
        }
    }
}
