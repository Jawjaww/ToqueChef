package app.toquechef.core

import app.toquechef.core.ui.KnobDirectionFilter
import app.toquechef.core.ui.KnobTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnobDirectionFilterTest {
    private val filter = KnobDirectionFilter()

    private fun run(vararg events: Pair<Int, Long>): List<KnobTurn> =
        events.mapNotNull { (direction, at) -> filter.accept(direction, at) }

    @Test fun slowRotationIsOneStepPerImpulse() {
        val turns = run(
            1 to 1_000L,
            1 to 1_250L,
            1 to 1_500L,
            1 to 1_750L,
        )
        assertEquals(4, turns.size)
        assertTrue(turns.all { it.direction == 1 && it.steps == 1 })
    }

    @Test fun fastRotationGroupsByTwoAndCapsAtFour() {
        val turns = run(
            1 to 1_000L,
            1 to 1_060L,
            1 to 1_120L,
            1 to 1_180L,
            1 to 1_240L,
        )
        assertTrue(turns.all { it.direction == 1 })
        assertTrue(turns.all { it.steps in 1..4 })
        assertTrue(turns.all { it.steps <= 4 })
        assertTrue(turns.any { it.steps in 2..4 })
    }

    @Test fun fastRightBurstNeverMovesLeft() {
        val turns = run(
            1 to 1_000L,
            1 to 1_040L,
            -1 to 1_080L,
            1 to 1_120L,
            1 to 1_160L,
            -1 to 1_200L,
            -1 to 1_240L,
            1 to 1_280L,
            1 to 1_320L,
            1 to 1_360L,
        )
        assertEquals(0, turns.count { it.direction == -1 })
        assertTrue(turns.all { it.direction == 1 })
        assertTrue(turns.all { it.steps in 1..4 })
    }

    @Test fun fastLeftBurstNeverMovesRight() {
        val turns = run(
            -1 to 1_000L,
            -1 to 1_040L,
            1 to 1_080L,
            -1 to 1_120L,
            -1 to 1_160L,
            1 to 1_200L,
            -1 to 1_240L,
            -1 to 1_280L,
        )
        assertEquals(0, turns.count { it.direction == 1 })
        assertTrue(turns.all { it.direction == -1 })
        assertTrue(turns.all { it.steps in 1..4 })
    }

    @Test fun oppositeImpulseDoesNotProlongNorCount() {
        assertEquals(1, filter.accept(1, 1_000L)?.direction)
        assertNull(filter.accept(-1, 1_080L))
        assertNull(filter.accept(-1, 1_120L))
        // 180 ms depuis la dernière impulsion active (1000 ms) : nouveau sens.
        assertEquals(-1, filter.accept(-1, 1_220L)?.direction)
    }

    @Test fun incompleteGroupIsAbandoned() {
        val turns = run(
            1 to 1_000L,
            1 to 1_060L,
        )
        assertEquals(1, turns.size)
        assertEquals(1, turns.first().steps)
    }

    @Test fun neutralInputAndF5AreIgnored() {
        assertNull(filter.accept(0, 1_000L))
        assertNull(filter.accept(0, 1_040L))
    }

    @Test fun resetStartsANewBurst() {
        run(1 to 1_000L, 1 to 1_060L)
        filter.reset()
        assertEquals(-1, filter.accept(-1, 1_100L)?.direction)
    }
}
