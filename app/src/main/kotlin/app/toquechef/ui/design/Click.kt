package app.toquechef.ui.design

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Note très courte de la molette : jouée à **l'appui**, jamais au relâchement.
 *
 * Le son du robot d'origine n'est pas dans le dépôt et n'est pas libre : on le remplace par une
 * note synthétisée — 1 000 Hz, 30 ms, attaque de 2 ms pour éviter le « pop » et décroissance
 * exponentielle. Assez courte pour ne pas gêner une rotation continue.
 *
 * Deux détails qui coincaient :
 *  - la piste est préparée **à la première lecture** (aucun `onShow` à câbler) ;
 *  - elle passe par `USAGE_MEDIA`, donc `STREAM_MUSIC`. `USAGE_ASSISTANCE_SONIFICATION` route vers
 *    `STREAM_SYSTEM`, qui est coupé par défaut sur l'émulateur : le son existait mais restait muet.
 *
 * Mode flux, pas statique : rejouer ne coûte qu'une copie de 2 Ko, là où le mode statique imposait
 * un `reloadStaticData()` qui retardait le son.
 */
object Click {

    private const val RATE = 44_100
    private const val FREQUENCY = 1_000.0
    private const val MILLIS = 30
    private const val ATTACK_MS = 2.0
    private const val AMPLITUDE = 0.22

    private var track: AudioTrack? = null
    private var pcm: ShortArray? = null
    private var ready = false

    /** Joue la note. Prépare la piste au premier appel. */
    fun play(context: Context) {
        if (!ready) prepare(context)
        val t = track ?: return
        val buffer = pcm ?: return
        try {
            t.write(buffer, 0, buffer.size)
        } catch (_: Exception) {
            // Un son manqué ne doit jamais interrompre une manipulation.
        }
    }

    private fun prepare(context: Context) {
        ready = true
        try {
            val frames = RATE * MILLIS / 1_000
            val attack = (RATE * ATTACK_MS / 1_000).toInt().coerceAtLeast(1)
            val samples = ShortArray(frames)
            for (i in 0 until frames) {
                val t = i.toDouble() / RATE
                // Attaque linéaire sur 2 ms, puis extinction exponentielle : une note, pas un clic sec.
                val rise = if (i < attack) i.toDouble() / attack else 1.0
                val decay = Math.exp(-t * 90.0)
                samples[i] = (Math.sin(2.0 * Math.PI * FREQUENCY * t) * rise * decay * AMPLITUDE * Short.MAX_VALUE)
                    .toInt().toShort()
            }
            val created = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
}
