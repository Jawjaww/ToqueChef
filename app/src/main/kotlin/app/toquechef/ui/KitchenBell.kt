package app.toquechef.ui

import android.content.Context
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import app.toquechef.core.sound.KitchenSong

/**
 * Le carillon de fin de cuisson — fin d'étape guidée ou plat terminé — et sa relance.
 *
 * Un `AudioTrack` en mode statique, rempli une fois par diffusion : pas de fichier, pas de
 * service, pas de fuite — il est libéré dès la dernière note. La relance suit
 * [KitchenSong.repeatDelayMs] : la première revient vite, les suivantes s'espacent, et la
 * cinquième est la dernière.
 *
 * Rien ne sonne si le son est coupé dans les Réglages, et **le moindre appui arrête tout** :
 * quand l'utilisateur est revenu devant le robot, insister serait grossier.
 */
class KitchenBell(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var playing = false
    private var play = 0
    private var track: AudioTrack? = null

    /** Vrai tant qu'une diffusion (ou la série) est en cours : l'écran peut l'afficher. */
    val isPlaying: Boolean get() = playing

    /** Joue la mélodie, puis la relance selon la stratégie de [KitchenSong]. */
    fun recipeDone() {
        stop()
        playing = true
        play = 1
        emit()
    }

    /** Coupe tout, y compris les relances. À appeler sur un appui, un nouveau programme, un départ. */
    fun stop() {
        main.removeCallbacksAndMessages(null)
        playing = false
        play = 0
        release()
    }

    private fun emit() {
        if (!playing) return
        val pcm = KitchenSong.samples()
        val durationMs = KitchenSong.samplesDurationMs(pcm.size)
        try {
            @Suppress("DEPRECATION")
            val t = AudioTrack(
                AudioManager.STREAM_NOTIFICATION,
                KitchenSong.SAMPLE_RATE,
                android.media.AudioFormat.CHANNEL_OUT_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT,
                pcm.size * 2,
                AudioTrack.MODE_STATIC,
            )
            release()
            track = t
            t.write(pcm, 0, pcm.size)
            t.play()
            main.postDelayed({ release() }, durationMs + 120)
        } catch (_: RuntimeException) {
            // Un haut-parleur absent ne doit pas faire tomber l'écran de cuisson.
        }
        val delay = KitchenSong.repeatDelayMs(play) ?: run { playing = false; return }
        play++
        main.postDelayed({ emit() }, delay)
    }

    private fun release() {
        val t = track ?: return
        track = null
        try {
            if (t.playState != AudioTrack.PLAYSTATE_STOPPED) t.stop()
        } catch (_: IllegalStateException) {
        }
        t.release()
    }
}
