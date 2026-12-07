package app.toquechef.core

import app.toquechef.core.machine.DoughGuide
import app.toquechef.core.machine.DoughKind
import app.toquechef.core.machine.Ferment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DoughGuideTest {

    @Test fun waterDrivesFlourAtSixtyPercent() {
        val plan = DoughGuide.plan(DoughKind.PIZZA, waterG = 300, ferment = Ferment.SHORT, freshYeast = true)
        assertEquals(500, plan.flourG)
        assertEquals(0.60, plan.hydration, 0.01)
    }

    @Test fun saltIsTwoPercentOfFlour() {
        val plan = DoughGuide.plan(DoughKind.PIZZA, waterG = 300, ferment = Ferment.SHORT, freshYeast = true)
        assertEquals(10.0, plan.saltG, 0.1)
        assertEquals("2 cuillères à café rases", DoughGuide.saltGesture(plan.saltG))
    }

    @Test fun yeastFollowsFermentation() {
        val quick = DoughGuide.plan(DoughKind.BREAD, 310, Ferment.QUICK, true)
        val day = DoughGuide.plan(DoughKind.BREAD, 310, Ferment.DAY, true)
        assertTrue("la levure d'une fermentation courte doit dominer", quick.yeastG > day.yeastG * 3)
    }

    @Test fun flourIsCappedAtTheRobotLimit() {
        val plan = DoughGuide.plan(DoughKind.PIZZA, waterG = 500, ferment = Ferment.SHORT, freshYeast = true)
        assertEquals(DoughGuide.MAX_FLOUR_G, plan.flourG)
    }

    @Test fun kneadingShortensWithLessDough() {
        assertEquals(45, DoughGuide.seconds(DoughKind.PIZZA, 500))
        assertEquals(27, DoughGuide.seconds(DoughKind.PIZZA, 300))
    }

    @Test fun ballsSplitTheDough() {
        val plan = DoughGuide.plan(DoughKind.NAPOLETANA, 300, Ferment.DAY, true)
        assertEquals(3, plan.balls)
        assertTrue(plan.ballG in 250..290)
    }

    @Test fun extremeHydrationWarnsWithoutBlocking() {
        val dry = DoughGuide.assemble(DoughKind.PIZZA, flourG = 500, waterG = 180, Ferment.SHORT, true)
        assertTrue(dry.warnings.isNotEmpty())
        val wet = DoughGuide.assemble(DoughKind.PIZZA, flourG = 300, waterG = 280, Ferment.SHORT, true)
        assertTrue(wet.warnings.isNotEmpty())
        val ok = DoughGuide.assemble(DoughKind.PIZZA, 500, 300, Ferment.SHORT, true)
        assertTrue("une fournée standard ne doit rien afficher", ok.warnings.isEmpty())
    }

    @Test fun yeastGestureStaysReadable() {
        assertEquals("1 pincée", DoughGuide.yeastGesture(0.5))
        assertEquals("½ cuillère à café", DoughGuide.yeastGesture(2.0))
    }
}
