package app.toquechef.core

import app.toquechef.core.machine.Liquid
import app.toquechef.core.machine.PortionGuide
import app.toquechef.core.machine.RicePilot
import app.toquechef.core.machine.RiceVariety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortionGuideTest {

    @Test fun riceFollowsTheNumberOfPeople() {
        assertEquals(240, PortionGuide.riceFor(3))
        assertEquals(80, PortionGuide.riceFor(1))
        assertEquals(480, PortionGuide.riceFor(6))
    }

    @Test fun waterIsDerivedFromTheRealRiceWeight() {
        val three = PortionGuide.riceFor(3)
        // 240 g × 1,15 = 276 g d'eau, arrondis aux 5 cl : 30 cl.
        assertEquals(30, PortionGuide.waterCl(RiceVariety.JASMINE, three))
        // Le riz pesé dépasse la suggestion : l'eau suit (450 g → 518 g → 50 cl).
        assertEquals(50, PortionGuide.waterCl(RiceVariety.JASMINE, 450))
    }

    @Test fun volumesUseTheLiquidDensity() {
        assertEquals(25, PortionGuide.volumeCl(Liquid.WATER, 250))
        assertEquals(24, PortionGuide.volumeCl(Liquid.MILK, 250))
        assertEquals(27, PortionGuide.volumeCl(Liquid.OIL, 250))
    }

    @Test fun tinyAmountsAreGesturesNotWeights() {
        assertTrue(PortionGuide.isGestureOnly(Liquid.OIL, 10))
        assertFalse(PortionGuide.isGestureOnly(Liquid.WATER, 250))
        assertTrue(PortionGuide.showsVolume(Liquid.WATER, 250))
        assertFalse(PortionGuide.showsVolume(Liquid.WATER, 50))
    }

    @Test fun ricePlanStaysWithinTheBowl() {
        val plan = RicePilot.plan(RiceVariety.BASMATI, 400)
        assertTrue(plan.waterGrams in 480..520)
    }
}
