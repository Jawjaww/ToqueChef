package app.toquechef.core

import app.toquechef.core.ui.DurationKnob
import app.toquechef.core.ui.DurationTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationKnobTest {
    private val knob = DurationKnob()

    @Test fun tiersFollowTheCrankCount() {
        // 1er : 1, 2e : 4, 3e-4e : 8, 5e+ : 12.
        assertEquals(DurationTurn(1, 1), knob.accept(listOf(1), 0L))
        assertEquals(DurationTurn(1, 4), knob.accept(listOf(1), 500L))
        assertEquals(DurationTurn(1, 8), knob.accept(listOf(1), 1_000L))
        assertEquals(DurationTurn(1, 8), knob.accept(listOf(1), 1_500L))
        assertEquals(DurationTurn(1, 12), knob.accept(listOf(1), 2_000L))
        assertEquals(DurationTurn(1, 12), knob.accept(listOf(1), 2_500L))
    }

    @Test fun severalCranksCountEachOne() {
        // Deux crans d'un coup : compteur 2, palier 4 min, donc 8 minutes.
        assertEquals(DurationTurn(1, 8), knob.accept(listOf(1, 1), 0L))
        assertEquals(DurationTurn(1, 8), knob.accept(listOf(1), 500L))
    }

    @Test fun oppositeCranksAreIgnored() {
        assertEquals(DurationTurn(1, 1), knob.accept(listOf(1, -1, -1), 0L))
        assertNull(knob.accept(listOf(-1, -1), 500L))
    }

    @Test fun quietPauseOf650ReArms() {
        assertEquals(DurationTurn(1, 1), knob.accept(listOf(1), 0L))
        assertNull(knob.accept(listOf(-1), 500L))
        // 700 ms après la dernière phase : calme suffisant, le F7 prend la main.
        assertEquals(DurationTurn(-1, 1), knob.accept(listOf(-1), 1_200L))
    }

    @Test fun sprintNeedsTwelveCranksAndAVeryFastPacket() {
        // Huit crans au départ : palier 12, pas de sprint.
        assertEquals(DurationTurn(1, 96), knob.accept(listOf(1, 1, 1, 1, 1, 1, 1, 1), 0L))
        // Huit crans de plus, le compteur est à 16 : sprint.
        assertEquals(DurationTurn(1, 99), knob.accept(listOf(1, 1, 1, 1, 1, 1, 1, 1), 100L))
    }

    @Test fun twoVeryClosePacketsDoNotSprintBeforeTwelveCranks() {
        assertEquals(DurationTurn(1, 1), knob.accept(listOf(1), 0L))
        assertEquals(DurationTurn(1, 4), knob.accept(listOf(1), 50L))
    }

    @Test fun resetForgetsEverything() {
        assertEquals(DurationTurn(1, 1), knob.accept(listOf(1), 0L))
        knob.reset()
        assertEquals(DurationTurn(-1, 1), knob.accept(listOf(-1), 100L))
    }
}
