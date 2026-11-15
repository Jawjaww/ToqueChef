package app.toque.ui.design

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Petit clic de la molette mécanique.
 *
 * Le son du robot d'origine n'est pas dans le dépôt et n'est pas libre : on le remplace par un clic
 * synthétisé — une sinusoïde brève qui s'éteint en 25 ms. Ultra simple, sans fichier, sans licence.
 *
 * La piste est statique et remplie une seule fois : rejouer ne coûte qu'un `stop/reload/play`.
 * Un échec (pas de haut-parleur, matériel occupé) est silencieux plutôt que fatal.
 */
object Click {

    private const val RATE = 44_100
    private const val FREQUENCY = 1_700.0
    private const val MILLIS = 25

    private var track: AudioTrack? = null
    private var ready = false

    fun prepare(context: Context) {
        if (ready) return
        ready = true
        try {
            val frames = RATE * MILLIS / 1_000
            val pcm = ShortArray(frames)
            for (i in 0 until frames) {
                val t = i.toDouble() / RATE
                // Enveloppe : attaque immédiate puis décroissance exponentielle, comme un clic.
                val envelope = Math.exp(-t * 130.0)
                pcm[i] = (Math.sin(2.0 * Math.PI * FREQUENCY * t) * envelope * 0.28 * Short.MAX_VALUE).toInt().toShort()
            }
            val created = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            created.write(pcm, 0, pcm.size)
            track = created
        } catch (_: Exception) {
            track = null
        }
    }

    /** Rejoue le clic. Ne fait rien si le son n'a pas pu être préparé. */
    fun play() {
        val t = track ?: return
        try {
            t.stop()
            t.reloadStaticData()
            t.play()
        } catch (_: Exception) {
            // Un son manqué ne doit jamais interrompre une manipulation.
        }
    }
}
