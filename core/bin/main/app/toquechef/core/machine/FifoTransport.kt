package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/**
 * Liaison série via deux FIFO alimentés par le pont root installé au démarrage
 * (`97-toquechef-serial.sh`). L'application ouvre ses propres fichiers : elle n'a pas besoin
 * de `su` pour le moteur, donc pas de prompt Magisk ni d'attente au démarrage.
 */
class FifoTransport(
    private val appToSerial: File,
    private val serialToApp: File,
) : Transport {
    override val name: String get() = tr("Base moteur (pont série)")

    private var input: FileInputStream? = null
    private var output: FileOutputStream? = null

    override fun open() {
        // Ne jamais créer un fichiers ordinaire à la place d'un FIFO disparu : cela
        // masquerait un pont arrêté et l'application écrirait dans le vide.
        if (!appToSerial.exists() || !serialToApp.exists()) {
            throw IOException(tr("pont série absent"))
        }
        val out = FileOutputStream(appToSerial)
        val inp = FileInputStream(serialToApp)
        output = out
        input = inp
    }

    override fun write(frame: ByteArray) {
        val o = output ?: throw IOException(tr("pont série fermé"))
        o.write(frame)
        o.flush()
    }

    override fun read(buffer: ByteArray): Int {
        val i = input ?: return -1
        return i.read(buffer)
    }

    override fun close() {
        try {
            output?.close()
        } catch (_: IOException) {
        }
        try {
            input?.close()
        } catch (_: IOException) {
        }
        output = null
        input = null
    }
}
