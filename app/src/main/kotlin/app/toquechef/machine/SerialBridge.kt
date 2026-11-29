package app.toquechef.machine

import android.content.Context
import app.toquechef.core.machine.RootShell

/**
 * Contrôle du pont série root installé dans `/data/adb/service.d/`.
 *
 * Il doit être arrêté avant de rendre le moteur à l'appli d'origine (sinon les pompes
 * root gardent `/dev/ttyMT0`) et redémarré au retour dans ToqueChef.
 *
 * Le pont n'a plus de superviseur permanent : un script root qui ne se terminait pas
 * pouvait retarder le démarrage/ADB après un reboot. Le démarrage direct est détaché.
 */
object SerialBridge {
    private const val SCRIPT = "/data/adb/service.d/97-toquechef-serial.sh"

    @Suppress("UNUSED_PARAMETER")
    fun stop(c: Context): Boolean = command("stop", absentOk = true)

    @Suppress("UNUSED_PARAMETER")
    fun start(c: Context): Boolean = command("start", absentOk = false)

    fun status(): String = RootShell.run(
        "if [ -f $SCRIPT ]; then sh $SCRIPT status; else echo absent; fi",
        5_000,
    ).out.trim()

    private fun command(action: String, absentOk: Boolean): Boolean {
        val fallback = if (absentOk) 0 else 1
        val launch = if (action == "start") {
            "/data/adb/magisk/busybox setsid sh $SCRIPT start"
        } else {
            "sh $SCRIPT $action"
        }
        return RootShell.run(
            "if [ -f $SCRIPT ]; then $launch; else exit $fallback; fi",
            20_000,
        ).ok
    }
}
