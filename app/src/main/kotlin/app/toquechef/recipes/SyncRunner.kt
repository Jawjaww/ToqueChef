package app.toquechef.recipes

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.toquechef.Logbook
import app.toquechef.Prefs
import app.toquechef.core.i18n.tr
import java.util.concurrent.CopyOnWriteArraySet

/**
 * La synchronisation des recettes, suivie depuis n'importe quel écran.
 *
 * Elle vivait dans l'écran de réglages : on quittait la page, la progression disparaissait alors
 * que le téléchargement continuait — et rien ne permettait de l'arrêter. Elle vit maintenant dans
 * le processus : [message] survit à la navigation, [cancel] arrête proprement entre deux recettes,
 * et les abonnés sont prévenus à chaque changement.
 */
class SyncRunner(private val context: Context, private val prefs: Prefs, private val repo: RecipeRepo, private val log: Logbook) {
    enum class Kind { ONLINE, IMPORT }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    @Volatile private var stop = false

    @Volatile var running: Kind? = null
        private set

    /** Dernière ligne connue : elle reste affichée après un retour sur la page. */
    @Volatile var message: String = ""
        private set

    /** Dernier résultat complet (message final, succès ou non), à présenter une fois. */
    @Volatile var lastResult: LidlSync.Report? = null
        private set

    fun listen(l: () -> Unit): () -> Unit {
        listeners += l
        return { listeners -= l }
    }

    /** Demande l'arrêt ; la synchro s'interrompt entre deux recettes et garde ce qu'elle a reçu. */
    fun cancel() {
        if (running == null) return
        stop = true
        say(tr("Arrêt demandé…"))
    }

    fun start(kind: Kind): Boolean {
        if (running != null) return false
        running = kind
        stop = false
        lastResult = null
        say(if (kind == Kind.ONLINE) tr("Synchronisation en cours… (quelques minutes)") else tr("Import en cours…"))
        Thread {
            val report = try {
                if (kind == Kind.ONLINE) {
                    OnlineSync(context, prefs, repo, log).sync({ msg -> say(msg) }, { stop })
                } else {
                    LidlSync(context, prefs, repo, log).importNow({ msg -> say(msg) }, { stop })
                }
            } catch (e: Throwable) {
                // Filet du filet : même un plantage de la synchro ne doit pas fermer l'appli.
                log.crash("synchro", e)
                LidlSync.Report(false, tr("Synchronisation impossible : %s", e.message ?: e.toString()))
            }
            main.post {
                running = null
                stop = false
                message = report.message
                lastResult = report
                notifyListeners()
            }
        }.start()
        return true
    }

    private val lock = Any()
    private var posted = false

    /**
     * Le message vient du fil de synchro : les abonnés, eux, touchent des vues. On ne prévient
     * qu'une fois par rafale — la synchro annonce chaque recette, soit des milliers de fois.
     */
    private fun say(msg: String) {
        message = msg
        synchronized(lock) {
            if (posted) return
            posted = true
        }
        main.post {
            synchronized(lock) { posted = false }
            notifyListeners()
        }
    }

    private fun notifyListeners() {
        listeners.forEach { it() }
    }
}
