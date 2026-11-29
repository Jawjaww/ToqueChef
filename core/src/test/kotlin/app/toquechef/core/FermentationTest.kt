package app.toquechef.core

import app.toquechef.core.machine.Programs
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.recipes.McOnline
import app.toquechef.core.recipes.RecipeCodec
import app.toquechef.core.recipes.StepProgram
import app.toquechef.core.recipes.adapt.Mc3Adapter
import app.toquechef.core.recipes.adapt.RawStep
import app.toquechef.core.robot.DeviceTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FermentationTest {
    private fun adapted(temp: Int, seconds: Int, text: String = "fermentation") =
        Mc3Adapter.adaptFermentation(RawStep("fermentation", temp, seconds, text), DeviceTarget.MC2).single()

    @Test fun fortyDegreesDefaultsToThirtySeven() {
        val a = adapted(40, 8 * 3600, "yaourt nature")
        assertEquals(37, a.temperatureC)
        assertEquals(8 * 3600, a.seconds)
        assertFalse(a.delegated)
        assertTrue(a.message!!.contains("40 à 37"))
    }

    @Test fun fortyDegreesThermophilicShortGoesToFortyFive() {
        val a = adapted(40, 4 * 3600, "yaourt bulgare thermophile")
        assertEquals(45, a.temperatureC)
        assertEquals(6 * 3600, a.seconds)
        assertTrue(a.message!!.contains("40 à 45"))
    }

    @Test fun thirtySevenAndFortyFiveStay() {
        assertEquals(37, adapted(37, 8 * 3600).temperatureC)
        assertEquals(45, adapted(45, 8 * 3600).temperatureC)
        assertNull(adapted(37, 8 * 3600).message)
        assertNull(adapted(45, 8 * 3600).message)
    }

    @Test fun outOfTableIsDelegated() {
        val a = adapted(41, 8 * 3600)
        assertTrue(a.delegated)
        assertEquals(DeviceTarget.MC3, DeviceTarget.MC3)
    }

    @Test fun durationBoundsAreClamped() {
        assertEquals(6 * 3600, adapted(40, 2 * 3600).seconds)
        assertEquals(12 * 3600, adapted(40, 20 * 3600).seconds)
        assertTrue(adapted(40, 2 * 3600).message!!.contains("6 h"))
        assertTrue(adapted(40, 20 * 3600).message!!.contains("12 h"))
    }

    @Test fun mc3TargetIsPassthrough() {
        val a = Mc3Adapter.adaptFermentation(
            RawStep("fermentation", 40, 8 * 3600, "yaourt bulgare"), DeviceTarget.MC3,
        ).single()
        assertEquals(40, a.temperatureC)
        assertFalse(a.delegated)
        assertNull(a.message)
        assertTrue(Mc3Adapter.rulesFor(DeviceTarget.MC3).isEmpty())
    }

    @Test fun yogurtProgramAndSafety() {
        for (temp in listOf(37, 45)) {
            val job = Programs.yogurt(8 * 3600_000L, temp)
            assertTrue(job.ferment)
            assertTrue(SafetyPolicy.checkJob(job, null).toString(), SafetyPolicy.checkJob(job, null).isEmpty())
            assertEquals(StepProgram.FERMENT, app.toquechef.core.recipes.StepMachine(
                StepProgram.FERMENT, 8 * 3600, tempC = temp,
            ).program)
        }
        assertTrue(SafetyPolicy.checkJob(Programs.yogurt(12 * 3600_000L, 45), null).isEmpty())
        assertTrue(SafetyPolicy.checkJob(Programs.yogurt(13 * 3600_000L, 45), null).isNotEmpty())
    }

    @Test fun parserUsesTargetForFermentation() {
        val raw = """{"data":{"recipe":{"id":900020,"name":"Yaourt","deviceTypes":["MC3.0"],"description":"yaourt nature","servingSizes":[{"steps":[{"name":"Fermenter","deviceSetting":{"mode":"fermentation","settings":[{"order":0,"temperature":40,"time":28800}]}}]}]}}}"""
        val mc2 = McOnline.parseRecipe(raw, DeviceTarget.MC2)!!
        assertEquals(37, mc2.steps.single().machine!!.tempC)
        assertEquals(DeviceTarget.MC2, mc2.target)
        val mc3 = McOnline.parseRecipe(raw, DeviceTarget.MC3)!!
        assertNull(mc3.steps.single().machine)
        assertEquals(DeviceTarget.MC3, mc3.target)
        assertEquals(raw, mc2.rawJson)
        val back = RecipeCodec.decode(RecipeCodec.encode(mc2))!!
        assertEquals(DeviceTarget.MC2, back.target)
        assertEquals(37, back.steps.single().machine!!.tempC)
    }

    @Test fun parserKeepsFortyFiveDirect() {
        val raw = """{"data":{"recipe":{"id":900021,"name":"Yaourt 45","deviceTypes":["MC3.0"],"servingSizes":[{"steps":[{"name":"Fermenter","deviceSetting":{"mode":"fermentation","settings":[{"order":0,"temperature":45,"time":28800}]}}]}]}}}"""
        val r = McOnline.parseRecipe(raw, DeviceTarget.MC2)!!
        assertEquals(45, r.steps.single().machine!!.tempC)
        assertEquals(null, r.steps.single().externalAction)
    }
}
