package app.toquechef

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.toquechef.core.time.KitchenTimer
import app.toquechef.core.time.KitchenTimerList

/**
 * Les minuteurs de cuisine du processus de l'interface : ils comptent **sans la machine** (repos,
 * marinade, pousse, four), continuent d'un écran à l'autre et sonnent quand ils arrivent à zéro.
 *
 * Horloge : le temps écoulé depuis le démarrage de la tablette, qui ne saute pas quand l'heure se
 * règle par le réseau. Une coupure de courant le remet à zéro : les minuteurs sont alors perdus et
 * l'écran le dit, plutôt que d'inventer un temps restant ([lost]).
 *
 * Ils ne touchent jamais la machine et n'ont pas besoin d'elle pour fonctionner.
 */
class KitchenTimers(private val app: ToqueChefApp) {
    private val store = app.getSharedPreferences("minuteurs", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val list: KitchenTimerList
    private val listeners = ArrayList<() -> Unit>()
    /** Minuteurs déjà annoncés, pour ne sonner qu'une fois par minuteur. */
    private val announced = HashSet<Long>()
    private var ticking = false

    /** Minuteurs perdus dans un redémarrage du robot, à annoncer une fois. */
    val lost: List<KitchenTimer>

    /** Un minuteur vient de se terminer (l'écran peut sortir de veille, la barre l'affiche). */
    var onRing: (() -> Unit)? = null

    init {
        val stored = store.getString(KEY, "").orEmpty()
        val restored = KitchenTimerList.restore(stored, "", now())
        list = restored.list
        lost = restored.lost
        if (lost.isNotEmpty()) save()
        android.util.Log.i("ToqueChef", "minuteurs : ${list.all.size} repris, ${lost.size} perdus, ${list.ringing(now()).size} sonnés")
    }

    fun now(): Long = SystemClock.elapsedRealtime()

    /** En cours, celui qui finit le premier d'abord. */
    val running: List<KitchenTimer> get() = list.running(now())

    /** Terminés et pas encore acquittés (« OK »). */
    val ringing: List<KitchenTimer> get() = list.ringing(now())

    /** Y a-t-il quelque chose à montrer dans la barre ? */
    val active: Boolean get() = running.isNotEmpty() || ringing.isNotEmpty()

    fun of(id: Long): KitchenTimer? = list.all.firstOrNull { it.id == id }

    /** Le minuteur qui porte ce libellé, s'il tourne encore. */
    fun runningWith(label: String): KitchenTimer? = running.firstOrNull { it.label == label }

    /** Rappel à chaque seconde tant qu'un minuteur tourne ; rend la fonction de désabonnement. */
    fun listen(l: () -> Unit): () -> Unit {
        listeners += l
        schedule()
        return { listeners -= l }
    }

    /** Null : trois minuteurs tournent déjà, ou durée hors limites. */
    fun start(label: String, durationMs: Long): KitchenTimer? {
        val t = list.add(label, durationMs, now()) ?: return null
        announced -= t.id
        save()
        notify()
        schedule()
        return t
    }

    /** Ajoute [ms] au minuteur [id] encore en cours (« +5 min »). */
    fun extend(id: Long, ms: Long): Boolean {
        val ok = list.extend(id, ms, now())
        if (ok) save()
        notify()
        return ok
    }

    /** Arrête un minuteur en cours, ou acquitte celui qui a sonné. */
    fun stop(id: Long) {
        if (list.remove(id)) {
            announced -= id
            save()
            notify()
            schedule()
        }
    }

    /** Arrête le minuteur qui porte ce libellé, s'il existe. */
    fun stopWith(label: String) {
        list.all.filter { it.label == label }.forEach { stop(it.id) }
    }

    fun stopAll() {
        list.clear()
        announced.clear()
        save()
        notify()
        schedule()
    }

    private fun notify() = main.post { for (l in ArrayList(listeners)) l() }

    /** Une seconde tant que quelque chose tourne : c'est ce qui fait vivre le décompte affiché. */
    private fun schedule() {
        if (ticking) return
        if (!active) return
        ticking = true
        main.postDelayed(tick, 1_000L)
    }

    private val tick = Runnable {
        ticking = false
        val now = now()
        for (t in list.ringing(now)) {
            if (announced.add(t.id)) {
                save()
                onRing?.invoke()
            }
        }
        notify()
        schedule()
    }

    private fun save() {
        store.edit().putString(KEY, list.encode("", now())).apply()
    }

    private companion object {
        const val KEY = "timers"
    }
}
