package app.toquechef.core

import app.toquechef.core.machine.RicePilot
import app.toquechef.core.machine.RiceVariety
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.recipes.StepProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le pilote de riz est en Kotlin pur : l'eau calculée, les durées et la recette guidée se
 * vérifient sans Android.
 */
class RicePilotTest {

    @Test fun waterFollowsTheVarietyRatio() {
        val grams = 300
        for (v in RiceVariety.values()) {
            val plan = RicePilot.plan(v, grams)
            val ratio = plan.waterGrams.toFloat() / grams
            assertTrue(
                "ratio hors fourchette pour ${v.name} : $ratio",
                ratio >= v.waterMin - 0.01f && ratio <= v.waterMax + 0.01f,
            )
            // Arrondi au multiple de 5 : une balance de cuisine ne fait pas mieux.
            assertEquals("eau non arrondie : ${plan.waterGrams} g", 0, plan.waterGrams % 5)
        }
    }

    @Test fun jasmineReferenceCase() {
        // 300 g de jasmin : milieu de fourchette 1,15 → 345 g, cuisson médiane 13 min.
        val plan = RicePilot.plan(RiceVariety.JASMINE, 300)
        assertEquals(345, plan.waterGrams)
        assertEquals(13 * 60, plan.cookSeconds)
        assertEquals(600, plan.restSeconds)
    }

    @Test fun quantityIsClamped() {
        assertEquals(RicePilot.MIN_GRAMS, RicePilot.plan(RiceVariety.BASMATI, 10).riceGrams)
        assertEquals(RicePilot.MAX_GRAMS, RicePilot.plan(RiceVariety.BASMATI, 5000).riceGrams)
    }

    @Test fun cookTemperatureIsOneHundredDegrees() {
        assertEquals("le niveau 13 doit valoir 100 °C", 13, Mcc.levelForCelsius(100))
        assertEquals(RicePilot.cookLevel, Mcc.levelForCelsius(100))
    }

    @Test fun recipeIsAGuidedPipeline() {
        val recipe = RicePilot.recipe(RiceVariety.JASMINE, 300)
        assertEquals(5, recipe.steps.size)
        // Trois étapes de texte encadrent deux étapes machine : peser, mouiller, cuire, reposer, égrener.
        assertEquals(2, recipe.machineSteps)
        val cook = requireNotNull(recipe.steps[2].machine) { "étape de cuisson sans réglage" }
        assertEquals(StepProgram.MANUAL, cook.program)
        assertEquals(100, cook.tempC)
        assertEquals(1, cook.speed)
        assertEquals(13 * 60, cook.seconds)
        val rest = requireNotNull(recipe.steps[3].machine) { "étape de repos sans réglage" }
        assertEquals(StepProgram.REST, rest.program)
        assertEquals(600, rest.seconds)
    }

    @Test fun everyMachineStepPassesSafety() {
        for (v in RiceVariety.values()) {
            for (step in RicePilot.recipe(v, 300).steps) {
                val machine = step.machine ?: continue
                val job = requireNotNull(machine.toJob("test")) { "étape sans travail exécutable" }
                val violations = SafetyPolicy.checkJob(job, null)
                assertTrue(
                    "violations pour ${v.name}/${machine.program} : $violations",
                    violations.isEmpty(),
                )
            }
        }
    }
}
