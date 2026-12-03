package app.toquechef.ui

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import app.toquechef.ui.design.T
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Veille de l'écran : la tablette du robot reste allumée des heures, sur la même image.
 *
 * Sans appui ni rotation de molette depuis le délai choisi dans les Réglages, l'écran baisse la
 * lumière au minimum et affiche l'heure sur fond sombre. Un appui, une touche ou un cran de molette
 * rallume tout : rien n'est perdu, aucun écran ne change, aucun programme n'est touché.
 *
 * On ne touche **pas** à la base moteur : une veille profonde (relais au repos) demanderait une
 * trame de sommeil et un réveil éprouvés sur la machine, ce qui n'est pas le cas ici.
 */
class Standby(private val a: MainActivity, private val host: FrameLayout) {
    private val main = Handler(Looper.getMainLooper())
    private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("EEEE d MMMM", Locale.getDefault())

    private val cover: FrameLayout = FrameLayout(a).apply {
        setBackgroundColor(T.BAR_SOLID)
        visibility = View.GONE
        isClickable = true
        setOnClickListener { wake() }
    }
    private val clock = Ui.text(a, "", 140f, T.BAR_TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
    private val date = Ui.text(a, "", 26f, T.BAR_MUTED, Ui.MEDIUM).apply { gravity = Gravity.CENTER }

    private var asleep = false
    private var running = false

    init {
        val column = Ui.vertical(a, Gravity.CENTER)
        column.addView(clock, Ui.lp(Ui.WRAP, Ui.WRAP))
        column.addView(date, Ui.lp(Ui.WRAP, Ui.WRAP, t = 8))
        cover.addView(column, Ui.flp(Ui.MATCH, Ui.WRAP, Gravity.CENTER))
        host.addView(cover, Ui.flp(Ui.MATCH, Ui.MATCH))
        Knobs.notTarget(cover)
    }

    /** L'activité est à l'écran : on recommence à compter. */
    fun start() {
        running = true
        kick()
    }

    fun stop() {
        running = false
        wake()
    }

    /** Un geste : on repart de zéro. */
    fun touch() {
        if (asleep) {
            wake()
            return
        }
        kick()
    }

    /** Annule le décompte et réarme (après un changement de réglage, un écran, etc.). */
    fun kick() {
        main.removeCallbacks(sleep)
        if (!running) return
        val minutes = a.prefs.standbyMinutes
        if (minutes <= 0) return
        main.postDelayed(sleep, minutes * 60_000L)
    }

    fun wake() {
        main.removeCallbacks(sleep)
        if (!asleep) {
            kick()
            return
        }
        asleep = false
        cover.visibility = View.GONE
        setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        kick()
    }

    val isAsleep: Boolean get() = asleep

    private val sleep = Runnable {
        // Jamais pendant qu'un programme tourne : la barre donne le temps restant, on ne l'éteint
        // pas sous les yeux de quelqu'un qui surveille sa cuisson.
        val s = a.snapshot
        if (s.jobActive || s.turboActive || s.hasFault) {
            kick()
            return@Runnable
        }
        if (a.prefs.standbyMinutes <= 0) return@Runnable
        asleep = true
        val now = Date()
        clock.text = clockFormat.format(now)
        date.text = dateFormat.format(now)
        cover.visibility = View.VISIBLE
        setBrightness(0.02f)
        tick()
    }

    /** L'heure reste juste même si la veille dure un moment. */
    private fun tick() {
        if (!asleep) return
        val now = Date()
        clock.text = clockFormat.format(now)
        date.text = dateFormat.format(now)
        main.postDelayed({ tick() }, 20_000L)
    }

    private fun setBrightness(value: Float) {
        val w = a.window ?: return
        val lp = w.attributes
        lp.screenBrightness = value
        w.attributes = lp
    }
}
