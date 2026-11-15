package app.toque.ui.design

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Petit clic de la molette mécanique.
 *
 * Le son du robot d'origine n'est pas dans le dépôt et n'est pas libre : on le remplace par un clic
 * synthétisé — une sinusoïde brève qui s'éteint en 25 ms.
 *
 * La piste est en mode flux, pas en mode statique : rejouer ne demande qu'une copie de 2 Ko suivie
 * de `play()`. Le mode statique obligeait à un `reloadStaticData()` qui réécrit le tampon et
 * retardait le son — or il doit partir à l'appui, pas après.
 */
object Click {

    private const val RATE = 44_100
    private const val FREQUENCY = 1_700.0
    private const val MILLIS = 25

    private var track: AudioTrack? = null
    private var pcm: ShortArray? = null
    private var ready = false

    fun prepare(context: Context) {
        if (ready) return
        ready = true
        try {
            val frames = RATE * MILLIS / 1_000
            val samples = ShortArray(frames)
            for (i in 0 until frames) {
                val t = i.toDouble() / RATE
                val envelope = Math.exp(-t * 130.0)
                samples[i] = (Math.sin(2.0 * Math.PI * FREQUENCY * t) * envelope * 0.28 * Short.MAX_VALUE)
                    .toInt().toShort()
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
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(samples.size * 2 * 2)
                .build()
            created.play()
            track = created
            pcm = samples
        } catch (_: Exception) {
            track = null
            pcm = null
        }
    }

    /** Rejoue le clic. Ne fait rien si le son n'a pas pu être préparé. */
    fun play() {
        val t = track ?: return
        val buffer = pcm ?: return
        try {
            // Une copie de 2 Ko, puis la piste repart : rien de bloquant pour l'interface.
            t.write(buffer, 0, buffer.size)
        } catch (_: Exception) {
            // Un son manqué ne doit jamais interrompre une manipulation.
        }
    }
}
