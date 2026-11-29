package app.toquechef.keyboard

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import app.toquechef.Logbook
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.RootShell

/**
 * Les claviers du robot : celui d'Android, toujours là, et ceux que son propriétaire a installés en plus.
 * ToqueChef n'en installe aucun : il liste ceux qui sont là, en fait choisir un et ouvre leurs réglages.
 *
 * Choisir un clavier passe par root : Android 6 ne laisse pas une appli changer le clavier du système.
 * [use] est bloquant : à appeler hors du fil de l'interface.
 */
class Keyboards(private val context: Context) {
    class Failure(message: String) : Exception(message)

    /** Un clavier installé. [settings] : son écran de réglages, s'il en a un qu'on peut ouvrir. */
    class Entry(val id: String, val packageName: String, val name: String,
                val system: Boolean, val current: Boolean, val settings: Intent?)

    private val pm get() = context.packageManager
    private val log by lazy { Logbook(context) }

    /** Le clavier choisi dans Android (son identifiant « paquet/service »), vide si on ne sait pas. */
    fun currentId(): String =
        try { Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty() } catch (_: Exception) { "" }

    /** Les claviers installés, ceux du robot d'abord. */
    fun list(): List<Entry> {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val current = currentId()
        return imm.inputMethodList.orEmpty().map { info ->
            val flags = try { pm.getApplicationInfo(info.packageName, 0).flags } catch (_: Exception) { 0 }
            val opens = info.settingsActivity?.takeIf { it.isNotBlank() }?.let { Intent(Intent.ACTION_MAIN).setClassName(info.packageName, it) }
                ?.takeIf { pm.resolveActivity(it, 0)?.activityInfo?.exported == true }
                ?: pm.getLaunchIntentForPackage(info.packageName)
            Entry(info.id, info.packageName, info.loadLabel(pm).toString(),
                flags and ApplicationInfo.FLAG_SYSTEM != 0, info.id == current, opens)
        }.sortedBy { !it.system }
    }

    /** Fait de [id] le clavier du robot. */
    fun use(id: String) {
        if (!ID.matches(id)) throw Failure(tr("Ce clavier ne peut pas être choisi d'ici."))
        if (shell("id -u", 8_000).out.trim() != "0") throw Failure(tr("Cette action demande l'accès root (Magisk)."))
        val r = shell("ime enable '$id'; ime set '$id'", 20_000)
        // Android l'écrit dans ses réglages dès qu'il a changé de clavier : c'est là qu'on vérifie.
        val end = System.currentTimeMillis() + 3_000
        while (currentId() != id && System.currentTimeMillis() < end) Thread.sleep(150)
        if (currentId() != id) {
            log.write("clavier", "choix de $id refusé : ${last(r)}")
            throw Failure(tr("Le clavier n'a pas pu être changé : %s", last(r)))
        }
        log.write("clavier", "clavier du robot : $id")
    }

    private fun last(r: RootShell.Result): String =
        (r.out + "\n" + r.err).lines().lastOrNull { it.isNotBlank() }?.trim() ?: "code ${r.code}"

    companion object {
        /** Un identifiant de clavier (« paquet/service ») : rien d'autre ne part dans une commande root. */
        private val ID = Regex("[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+")

        /** Les commandes root (les essais, sans root, la remplacent). */
        @Volatile var shell: (String, Long) -> RootShell.Result = { command, timeoutMs -> RootShell.run(command, timeoutMs) }
    }
}
