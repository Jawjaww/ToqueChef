package app.toque.machine

import android.content.Context
import app.toque.core.machine.RootShell
import java.io.File

/**
 * Contrôle du pont série root installé dans `/data/adb/service.d/`.
 *
 * Le superviseur 97-toque-serial.sh tourne en root au démarrage. L'application lui
 * demande `stop` avant de rendre le moteur à l'appli d'origine, et `start` au retour.
 * Le pont doit être arrêté, sinon ses pompes root gardent `/dev/ttyMT0`.
 */
object SerialBridge {
    private const val SCRIPT = "/data/adb/service.d/97-toque-serial.sh"

    fun stop(c: Context): Boolean = request(c, "stop", wantFifo = false)

    fun start(c: Context): Boolean = request(c, "start", wantFifo = true)

    fun status(): String = RootShell.run(
        "if [ -f $SCRIPT ]; then sh $SCRIPT status; else echo absent; fi",
        5_000,
    ).out.trim()

    /**
     * Écrit une demande au superviseur (sans root ni popup) et attend l'effet sur
     * les FIFO. Si aucun superviseur ne répond, repli sur la commande root directe.
     */
    private fun request(c: Context, action: String, wantFifo: Boolean): Boolean {
        val fifo = File(c.filesDir, "serial.in")
        if (fifo.exists() == wantFifo) return true
        val request = File(c.filesDir, "serial.request")
        try {
            request.writeText(action)
        } catch (_: Exception) {
            return fallback(action)
        }
        // Le superviseur force-stop l'appli stock et remet stty avant de recréer les
        // FIFO : laisse-lui quelques secondes, sinon on retombe sur le pont `su`.
        repeat(80) {
            if (fifo.exists() == wantFifo) return true
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                return false
            }
        }
        request.delete()
        return fallback(action)
    }

    private fun fallback(action: String): Boolean {
        val absentOk = action != "start"
        val fallbackCode = if (absentOk) 0 else 1
        // Le démarrage direct doit être détaché, sinon les pompes meurent avec `su`.
        val launch = if (action == "start") {
            "/data/adb/magisk/busybox setsid sh $SCRIPT start"
        } else {
            "sh $SCRIPT $action"
        }
        return RootShell.run(
            "if [ -f $SCRIPT ]; then $launch; else exit $fallbackCode; fi",
            20_000,
        ).ok
    }
}
