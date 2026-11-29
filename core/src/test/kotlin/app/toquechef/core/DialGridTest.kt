package app.toquechef.core

import app.toquechef.core.design.DialGrids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La page Cuisson manuelle doit tenir dans le canevas de la cible, quel que soit l'écran :
 * trois molettes de 360 unités ne rentrent pas dans 1024, c'est ce qui les faisait rogner.
 */
class DialGridTest {

    private val target = DialGrids.solve(1024f, 600f)

    @Test fun fitsTheTargetWidth() {
        assertTrue(
            "rangée trop large : ${target.rowWidth} pour 1004 utiles",
            target.rowWidth <= 1004f,
        )
    }

    @Test fun fitsTheTargetHeight() {
        val contentH = 600f - 156f - 16f
        assertTrue(
            "bloc trop haut : ${target.stackHeight} pour $contentH utiles",
            target.stackHeight <= contentH + 0.5f,
        )
    }

    @Test fun keepsAUsableDial() {
        assertTrue("molette trop petite : ${target.dial}", target.dial >= DialGrids.MIN_DIAL)
        assertTrue("molette trop grande : ${target.dial}", target.dial <= DialGrids.MAX_DIAL)
    }

    @Test fun wideCanvasGetsTheFullSize() {
        // L'ancien canevas large (1333 × 600 en unités) garde des molettes de 360.
        val wide = DialGrids.solve(1333f, 600f)
        assertEquals(DialGrids.MAX_DIAL, wide.dial, 1f)
    }

    @Test fun shrinkingTheScreenShrinksTheDialsButNeverBelowTheFloor() {
        val small = DialGrids.solve(800f, 480f)
        assertTrue(small.dial <= target.dial)
        assertEquals(DialGrids.MIN_DIAL, DialGrids.solve(600f, 400f).dial, 0.5f)
    }

    @Test fun proportionsStayLinkedToTheDial() {
        assertEquals(target.dial * DialGrids.BAND_RATIO, target.bandDy, 0.01f)
        assertEquals(target.dial * DialGrids.CONTROL_RATIO, target.control, 0.01f)
        assertEquals(target.dial * DialGrids.BADGE_RATIO, target.badge, 0.01f)
    }
}
