package app.toquechef.core.sound

/**
 * La signature sonore de ToqueChef : trois notes qui montent, une qui tient.
 *
 * Écrite ici, pas reprise d'un air existant : un arpège de do majeur (sol-do-mi) puis la
 * quinte au-dessus qui retombe sur le do. C'est une cloche de cuisine, pas une sonnerie de
 * téléphone — court, chaud, et reconnaissable dès la deuxième fois.
 *
 * La [melody] ne dépend ni d'un fichier audio ni d'un lecteur : [samples] la fabrique en PCM,
 * ce qui laisse la main sur le timbre et évite 60 Ko d'assets pour un carillon.
 */
object KitchenSong {

    /** Une note de la mélodie ; 0 Hz = un silence. */
    data class Note(val hz: Double, val ms: Int)

    val melody: List<Note> = listOf(
        Note(784.0, 130),    // sol 5
        Note(1046.5, 130),   // do 6
        Note(1318.5, 140),   // mi 6
        Note(0.0, 70),       // respiration
        Note(1568.0, 150),   // sol 6
        Note(1318.5, 130),   // mi 6
        Note(1046.5, 420),   // do 6, tenu
    )

    val durationMs: Int = melody.sumOf { it.ms }

    /** Nombre de fois où la mélodie est jouée au maximum avant de laisser tomber. */
    const val MAX_PLAYS = 5

    /**
     * Délai avant de rejouer, après la énième diffusion (`play` à partir de 1), ou null quand on
     * s'arrête.
     *
     * La cuisine est bruyante et l'utilisateur est rarement devant l'écran : la première reprise
     * arrive vite (15 s, on est peut-être juste à côté), puis on s'espace franchement (45 s, 2 min,
     * 5 min) pour ne pas devenir une alarme. Cinq diffusions en un peu plus de huit minutes :
     * au-delà, la sonnerie ne sert plus, elle gêne.
     */
    fun repeatDelayMs(play: Int): Long? = when (play) {
        1 -> 15_000L
        2 -> 45_000L
        3 -> 120_000L
        4 -> 300_000L
        else -> null
    }

    /** Fréquence d'échantillonnage du carillon. 22 050 Hz suffit pour des notes tenues. */
    const val SAMPLE_RATE = 22_050

    /**
     * La mélodie en PCM 16 bits mono, prête pour un `AudioTrack`.
     *
     * Chaque note a une attaque courte (6 ms) — sans elle, un claquement — et une décroissance
     * exponentielle qui donne le timbre d'une cloche ; deux harmoniques discrètes l'épaississent.
     */
    fun samples(sampleRate: Int = SAMPLE_RATE, gain: Double = 0.45): ShortArray {
        val total = melody.sumOf { it.ms } * sampleRate / 1000
        val out = ShortArray(total)
        var pos = 0
        for (note in melody) {
            val n = note.ms * sampleRate / 1000
            if (note.hz <= 0.0) {
                pos += n
                continue
            }
            val attack = (sampleRate * 6 / 1000).coerceAtLeast(1)
            // La décroissance exponentielle ne tombe jamais tout à fait à zéro : sans ce
            // relâchement, chaque note se couperait net et claquerait dans le haut-parleur.
            val release = (sampleRate * 10 / 1000).coerceAtLeast(1)
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val attackGain = if (i < attack) i.toDouble() / attack else 1.0
                val releaseGain = if (i > n - release) (n - i).toDouble() / release else 1.0
                val envelope = kotlin.math.exp(-3.2 * i / n) * attackGain * releaseGain
                val w = 2 * Math.PI * note.hz * t
                val wave = Math.sin(w) + 0.18 * Math.sin(2 * w) + 0.06 * Math.sin(3 * w)
                val v = (wave * envelope * gain * 32767.0).toInt()
                if (pos < total) out[pos++] = v.coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    /** Durée en millisecondes de [samples] à cette fréquence, pour libérer le lecteur au bon moment. */
    fun samplesDurationMs(samples: Int, sampleRate: Int = SAMPLE_RATE): Long =
        samples * 1000L / sampleRate
}
