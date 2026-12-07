package app.toquechef.core

import app.toquechef.core.sound.KitchenSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La signature sonore de fin de recette : ce qu'elle joue, et comment elle insiste. */
class KitchenSongTest {

    @Test fun theMelodyRisesThenSettles() {
        val notes = KitchenSong.melody.filter { it.hz > 0 }
        assertEquals(6, notes.size)
        // Les trois premières montent : c'est ce qui rend le motif reconnaissable.
        assertTrue(notes[1].hz > notes[0].hz)
        assertTrue(notes[2].hz > notes[1].hz)
        // La dernière se pose sur la tonique, tenue plus longtemps que les autres.
        assertEquals(1046.5, notes.last().hz, 0.1)
        assertTrue(notes.last().ms >= 2 * notes[0].ms)
        assertEquals(1170, KitchenSong.durationMs)
    }

    @Test fun itRepeatsSoonThenSpacesOutAndStops() {
        val delays = (1..KitchenSong.MAX_PLAYS).map { KitchenSong.repeatDelayMs(it) }
        assertEquals(4, delays.count { it != null })
        assertNull(delays.last())
        val real = delays.filterNotNull()
        assertEquals(15_000L, real.first())
        for (i in 1 until real.size) assertTrue("la relance doit s'espacer : $real", real[i] > real[i - 1])
        // Cinq diffusions en un peu plus de huit minutes : au-delà, c'est du harcèlement.
        assertTrue(real.sum() < 10 * 60_000L)
    }

    @Test fun thePcmHoldsTheWholeMelodyWithoutClipping() {
        val pcm = KitchenSong.samples()
        assertEquals(KitchenSong.durationMs * KitchenSong.SAMPLE_RATE / 1000, pcm.size)
        val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("amplitude $peak", peak in 8_000..32_767)
        // Un carillon muet ne servirait à rien : la seconde moitié doit sonner aussi.
        val half = pcm.size / 2
        assertTrue(pcm.copyOfRange(half, pcm.size).any { it.toInt() != 0 })
    }

    @Test fun theSilenceBetweenTheTwoPhrasesIsReallySilent() {
        // Entre la première phrase et la seconde, la respiration ne doit pas claquer : chaque
        // note se relâche sur ses 10 dernières millisecondes, la pause est vraiment muette.
        val before = KitchenSong.melody.take(3).sumOf { it.ms }
        val pauseMs = KitchenSong.melody[3].ms
        fun at(ms: Int) = ms * KitchenSong.SAMPLE_RATE / 1000
        val pause = KitchenSong.samples().copyOfRange(at(before + 5), at(before + pauseMs - 5))
        assertTrue(pause.isNotEmpty())
        assertTrue("valeur maximale ${pause.maxOf { kotlin.math.abs(it.toInt()) }}", pause.all { kotlin.math.abs(it.toInt()) < 500 })
    }
}
