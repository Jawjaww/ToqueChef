package app.toquechef.core

import app.toquechef.core.ui.TemperatureLock
import app.toquechef.core.ui.TemperatureTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemperatureLockTest {
    private val lock = TemperatureLock()

    @Test fun slowPhaseIsCommittedAfterQuietTime() {
        assertNull(lock.feed(1, 0L))
        assertNull(lock.flush(249L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(250L))
    }

    @Test fun partnerIsSwallowedByTheCommit() {
        assertNull(lock.feed(1, 0L))
        assertNull(lock.feed(-1, 80L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(330L))
    }

    @Test fun oppositePhasesWithinASessionAreIgnored() {
        assertNull(lock.feed(1, 0L))
        assertNull(lock.feed(-1, 70L))
        assertEquals(TemperatureTurn(1, 3), lock.feed(-1, 140L))
        assertNull(lock.feed(1, 210L))
        assertEquals(TemperatureTurn(1, 3), lock.feed(1, 350L))
    }

    @Test fun idleGapStartsANewSession() {
        assertNull(lock.feed(1, 0L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(250L))
        // 550 ms après le cran : nouvelle session, le sens bas peut repartir.
        assertNull(lock.feed(-1, 550L))
        assertNull(lock.feed(1, 600L))
        assertEquals(TemperatureTurn(-1, 3), lock.feed(1, 650L))
    }

    @Test fun oppositePhaseDuringAShortPauseDoesNotReverse() {
        assertNull(lock.feed(1, 0L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(250L))
        // Pause de 300 ms : toujours la même session, pas de pas (cadence).
        assertNull(lock.feed(-1, 300L))
        // Le geste reprend vers le haut.
        assertEquals(TemperatureTurn(1, 3), lock.feed(1, 500L))
        // Un F7 isolé ne peut pas inverser : le palier reste vers le haut.
        assertEquals(TemperatureTurn(1, 3), lock.feed(-1, 800L))
        // Micro-arrêt franc : la phase suivante peut repartir vers le bas.
        assertNull(lock.feed(-1, 1300L))
        assertNull(lock.feed(1, 1350L))
        assertEquals(TemperatureTurn(-1, 3), lock.feed(1, 1400L))
    }

    @Test fun resetStartsANewSession() {
        assertNull(lock.feed(1, 0L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(250L))
        lock.reset()
        assertNull(lock.feed(-1, 1000L))
        assertNull(lock.feed(1, 1050L))
        assertEquals(TemperatureTurn(-1, 3), lock.feed(1, 1100L))
    }

    @Test fun fastStartRespectsThe180msCadence() {
        assertNull(lock.feed(-1, 0L))
        assertNull(lock.feed(1, 70L))
        assertEquals(TemperatureTurn(-1, 3), lock.feed(1, 140L))
        assertNull(lock.feed(1, 210L))
        assertEquals(TemperatureTurn(-1, 3), lock.feed(1, 350L))
    }

    @Test fun quietCandidateCanReverse() {
        assertNull(lock.feed(1, 0L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(250L))
        assertNull(lock.feed(-1, 800L))
        assertEquals(TemperatureTurn(-1, 1), lock.flush(1050L))
        assertNull(lock.feed(1, 1750L))
        assertEquals(TemperatureTurn(1, 1), lock.flush(2000L))
    }

    @Test fun fastStartUsesTheFirstCandidate() {
        assertNull(lock.feed(-1, 0L))
        assertNull(lock.feed(1, 70L))
        assertEquals(TemperatureTurn(-1, 3), lock.feed(1, 140L))
    }
}
