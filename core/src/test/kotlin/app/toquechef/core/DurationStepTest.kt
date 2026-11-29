package app.toquechef.core

import app.toquechef.core.ui.DurationStep
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationStepTest {
    private val max = 99 * 60

    @Test fun fineStepIsOneMinute() {
        assertEquals(61 * 60, DurationStep.next(60 * 60, 1, max, 1))
        assertEquals(65 * 60, DurationStep.next(64 * 60, 1, max, 1))
    }

    @Test fun acceleratedStepIsTwelveMinutes() {
        assertEquals(77 * 60, DurationStep.next(65 * 60, 1, max, 12))
        assertEquals(87 * 60, DurationStep.next(75 * 60, 1, max, 12))
    }

    @Test fun clampsToTheRange() {
        assertEquals(60, DurationStep.next(60, -1, max, 1))
        assertEquals(99 * 60, DurationStep.next(99 * 60, 1, max, 10))
    }

    @Test fun reverseAndHighSpeedCap() {
        assertEquals(74 * 60, DurationStep.next(75 * 60, -1, max, 1))
        assertEquals(15 * 60, DurationStep.next(15 * 60, 1, 15 * 60, 10))
    }
}
