package app.toquechef.core

import app.toquechef.core.ui.KnobPhaseDecoder
import app.toquechef.core.ui.KnobTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnobPhaseDecoderTest {
    private val decoder = KnobPhaseDecoder()
    private var now = 0L
    private val window = 150L

    private fun window(vararg phases: Int, betweenMs: Long = 0L): KnobTurn? {
        now += betweenMs
        for (phase in phases) {
            decoder.feed(phase, now)
            now += 10L
        }
        val flushAt = now + window
        val turn = decoder.flush(flushAt, window)
        now = flushAt
        return turn
    }

    @Test fun pairF6F7IsRight() {
        assertEquals(KnobTurn(1, 1), window(1, -1, betweenMs = 0L))
    }

    @Test fun pairF7F6IsLeft() {
        assertEquals(KnobTurn(-1, 1), window(-1, 1, betweenMs = 0L))
    }

    @Test fun twoPairsInOneWindowAccelerate() {
        // deux crans dans la même fenêtre : 1 + 2
        assertEquals(KnobTurn(1, 3, 2), window(1, -1, 1, -1, betweenMs = 0L))
    }

    @Test fun singlePhaseAfterPauseIsOneNotch() {
        assertNull(window(1, betweenMs = 0L))
        assertEquals(KnobTurn(1, 1), window(1, betweenMs = 1_100L))
    }

    @Test
    fun lonePhaseIsFinalizedAfterThePairGap() {
        decoder.feed(1, 0L)
        assertNull(decoder.flush(100L))
        assertTrue(decoder.hasPending())
        assertEquals(KnobTurn(1, 1), decoder.flush(250L))
        assertFalse(decoder.hasPending())
    }

    @Test fun pairAcrossWindows() {
        assertNull(window(1, betweenMs = 0L))
        assertEquals(KnobTurn(1, 1), window(-1, betweenMs = 100L))
    }

    @Test fun repeatedPhaseIsABounce() {
        assertNull(window(1, 1, betweenMs = 0L))
        assertEquals(KnobTurn(1, 1), window(1, betweenMs = 1_100L))
    }

    @Test
    fun seriesFollowsTheNewStaircase() {
        val expected = intArrayOf(
            1, 2, 3, 5, 8,
            15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 90,
        )
        for (step in expected) {
            assertEquals(KnobTurn(1, step), window(1, -1, betweenMs = 100L))
        }
    }

    @Test
    fun lateWindowIsCappedAtNinety() {
        repeat(21) { window(1, -1, betweenMs = 100L) }
        assertEquals(KnobTurn(1, 90, 2), window(1, -1, 1, -1, betweenMs = 100L))
    }

    @Test fun pauseResetsTheSeries() {
        assertEquals(KnobTurn(1, 1), window(1, -1, betweenMs = 0L))
        assertEquals(KnobTurn(1, 5, 2), window(1, -1, 1, -1, betweenMs = 100L))
        assertEquals(KnobTurn(1, 1), window(1, -1, betweenMs = 1_100L))
    }

    @Test fun directionChangeResetsTheSeries() {
        assertEquals(KnobTurn(1, 3, 2), window(1, -1, 1, -1, betweenMs = 0L))
        assertEquals(KnobTurn(-1, 1), window(-1, 1, betweenMs = 100L))
        assertEquals(-1, decoder.currentDirection())
    }

    @Test fun resetClearsEverything() {
        assertEquals(KnobTurn(1, 1), window(1, -1, betweenMs = 0L))
        decoder.reset()
        assertEquals(0, decoder.currentDirection())
        assertFalse(decoder.hasPending())
        assertEquals(KnobTurn(1, 1), window(1, -1, betweenMs = 0L))
    }

    @Test fun noWindowNoTurn() {
        assertNull(decoder.flush(now + 400L))
    }
}
