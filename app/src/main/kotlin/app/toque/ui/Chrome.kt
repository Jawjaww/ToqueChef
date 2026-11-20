package app.toque.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.toque.Prefs
import app.toque.core.i18n.tr
import app.toque.core.machine.JobState
import app.toque.core.machine.LinkState
import app.toque.core.machine.MachineEvent
import app.toque.core.machine.Snapshot
import app.toque.core.protocol.Mcc
import app.toque.ui.design.T

/** Écran de l'appli (vue construite une fois, réutilisée). */
abstract class Screen(val a: MainActivity) {
    abstract val title: String
    val view: View by lazy { build() }
    val c: Context get() = a

    protected abstract fun build(): View
    open fun onShow() {}
    open fun onHide() {}
    open fun onSnapshot(s: Snapshot) {}
    open fun onEvent(e: MachineEvent) {}
    open fun onKnob(delta: Int): Boolean = false
    open fun onKnobPress(): Boolean = false
    /** Le bouton de la molette est relâché : les écrans annulent l'état « maintenu ». */
    open fun onKnobRelease(): Boolean = false
    open fun canLeave(): Boolean = true
}

/** Barre supérieure : retour, titre, état de la base, heure. */
class TopBar(private val a: MainActivity) : LinearLayout(a) {
    /** Même chevron que les pastilles de page, tourné vers la gauche. */
    private val back = Ui.chevron(a, Ui.ACCENT, flip = true)
    // Plafond de largeur : un titre long ne doit pas pousser la marque et l'horloge hors écran.
    // Le libellé dit où l'on RETOURNE, pas où l'on est : « ← Réglages » se lit comme une
    // destination. Tout le bloc — flèche et mot — est cliquable.
    private val parentLabel = Ui.text(a, "", 22f, Ui.TEXT2, Ui.MEDIUM).apply {
        maxWidth = Ui.u(Ui.widthUnits * 0.42f)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isSelected = true
    }
    private val lid = Ui.chip(a, tr("Couvercle ouvert"), Icon.Kind.LID, Ui.WARN, Ui.WARN_WASH)
    private val temp = Ui.chip(a, "", Icon.Kind.THERMO, Ui.TEXT2, Ui.SURFACE)
    private val link = Ui.chip(a, "", Icon.Kind.LINK, Ui.TEXT2, Ui.SURFACE)
    private val brand = Ui.horizontal(a, Gravity.CENTER)
    // Pas de fond ni de contour : l'heure se lit seule dans la barre.
    private val clock = Ui.text(a, "", 22f, Ui.TEXT, Ui.LIGHT)
    private val home = barIcon(app.toque.R.drawable.ic_home)
    private lateinit var backRow: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            clock.text = MainActivity.now()
            handler.postDelayed(this, 10_000)
        }
    }
    private companion object {
        /** Taille des deux icônes de barre : petites et nettes. */
        const val ICON = 36
    }

    private var adminTaps = 0
    private var adminFirst = 0L

    init {
        orientation = HORIZONTAL
        setGravity(Gravity.CENTER_VERTICAL)
        setPadding(Ui.u(12), 0, Ui.u(12), 0)
        // Transparent : le dégradé de fond de l'activité passe dessous, sans bande ivoire.
        setBackgroundColor(android.graphics.Color.TRANSPARENT)

        back.setOnClickListener { a.back() }

        // Flèche et nom de la destination forment un seul bouton : on ne devine pas où la flèche
        // mène, on le lit, et le mot est cliquable comme elle.
        val left = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
        backRow = left
        left.setPadding(Ui.u(4), 0, Ui.u(14), 0)
        left.addView(back, LayoutParams(Ui.u(ICON - 6), Ui.u(ICON - 6)))
        left.addView(parentLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = Ui.u(8) })
        // Aucun cadre : la flèche et son mot sont cliquables, sans pastille ni contour.
        left.isClickable = true
        left.setOnClickListener { a.back() }
        addView(left, LayoutParams(0, Ui.MATCH, 1f))

        // Marque centrée, encadrée de deux filets fins.
        brand.addView(Icon(a, Icon.Kind.CHEF_HAT, Ui.ACCENT), LayoutParams(Ui.u(30), Ui.u(30)).apply { rightMargin = Ui.u(10) })
        brand.addView(Ui.text(a, "Toque", 24f, Ui.TEXT, Ui.MEDIUM))
        val brandRow = Ui.horizontal(a, Gravity.CENTER)
        brandRow.addView(brand)
        addView(brandRow, LayoutParams(Ui.WRAP, Ui.MATCH))

        val right = Ui.horizontal(a, Gravity.END or Gravity.CENTER_VERTICAL)
        right.addView(lid, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        right.addView(temp, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        right.addView(link, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        right.addView(separator(), LayoutParams(Ui.u(1), Ui.u(26)).apply { rightMargin = Ui.u(12) })
        right.addView(clock, Ui.lp(Ui.WRAP, Ui.WRAP, r = 6))

        home.setOnClickListener { a.home() }
        right.addView(home, LayoutParams(Ui.u(ICON), Ui.u(ICON)))
        addView(right, LayoutParams(0, Ui.MATCH, 1f))

        lid.visibility = View.GONE
        temp.visibility = View.GONE
        // Accès caché aux réglages Android : 5 appuis rapides sur l'heure.
        clock.setOnClickListener {
            val now = System.currentTimeMillis()
            if (now - adminFirst > 3_000) { adminFirst = now; adminTaps = 0 }
            if (++adminTaps >= 5) {
                adminTaps = 0
                a.openAndroidSettings()
            }
        }
    }

    private fun separator(): View = View(a).apply { setBackgroundColor(Ui.STROKE) }

    /**
     * Icône de barre : un vector drawable du framework, teinté à l'exécution.
     *
     * Le tracé vient de Material Symbols et il est rastérisé par Android à la taille exacte de
     * la vue — plus de grille de 24 unités remise à l'échelle, donc plus de flou.
     */
    private fun barIcon(res: Int): ImageView = ImageView(a).apply {
        setImageResource(res)
        scaleType = ImageView.ScaleType.FIT_CENTER
        @Suppress("DEPRECATION")
        setColorFilter(Ui.ACCENT, android.graphics.PorterDuff.Mode.SRC_IN)
        contentDescription = null
    }

    fun startClock() {
        handler.removeCallbacks(tick)
        tick.run()
    }

    fun stopClock() = handler.removeCallbacks(tick)

    /**
     * @param t       titre de l'écran courant (conservé pour la mémoire et l'accessibilité locale)
     * @param parent  nom de l'écran où l'on revient ; vide sur l'accueil
     */
    fun setTitle(t: String, parent: String?) {
        val canGoBack = !parent.isNullOrEmpty()
        parentLabel.text = parent ?: ""
        backRow.visibility = if (canGoBack) View.VISIBLE else View.INVISIBLE
        backRow.contentDescription = parent?.let { tr("Retour à %s", it) } ?: t
        back.visibility = if (canGoBack) View.VISIBLE else View.INVISIBLE
        home.visibility = if (canGoBack) View.VISIBLE else View.GONE
    }

    fun update(s: Snapshot) {
        lid.visibility = if (s.hasSample && s.lidOpen) View.VISIBLE else View.GONE
        // La température mesurée n'est plus affichée ici : elle vit sur la molette et la barre machine.
        temp.visibility = View.GONE
        val demo = a.prefs.mode == Prefs.Mode.DEMO
        val (label, color) = when {
            s.hasFault -> tr("Alerte") to Ui.DANGER
            s.link == LinkState.READY -> (if (demo) tr("Démo") else tr("Prête")) to (if (demo) Ui.COOL else Ui.OK)
            s.link == LinkState.ARMING -> tr("Connexion…") to Ui.WARN
            s.link == LinkState.LOST -> tr("Liaison perdue") to Ui.DANGER
            else -> tr("Base absente") to Ui.TEXT3
        }
        Ui.chipText(link).text = label
        Ui.chipText(link).setTextColor(color)
        (link.getChildAt(0) as Icon).color = color
    }
}

/** Fine barre de progression arrondie. */
class ProgressLine(c: Context) : View(c) {
    var progress = 0f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidate()
        }
    var color = Ui.ACCENT
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        paint.color = Ui.SURFACE3
        r.set(0f, 0f, width.toFloat(), h)
        canvas.drawRoundRect(r, h / 2, h / 2, paint)
        paint.color = color
        r.set(0f, 0f, maxOf(h, width * progress), h)
        if (progress > 0f) canvas.drawRoundRect(r, h / 2, h / 2, paint)
    }
}

/**
 * Barre machine persistante : visible dès qu'un programme tourne, est en pause, vient de
 * finir, ou qu'une alerte est active — sur tous les écrans.
 */
class MachineBar(private val a: MainActivity) : FrameLayout(a) {
    private val jobRow = Ui.horizontal(a)
    private val faultRow = Ui.horizontal(a)
    private val label = Ui.text(a, "", 20f, Ui.TEXT, Ui.MEDIUM).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isSelected = true
    }
    private val state = Ui.ellipsize(Ui.text(a, "", 20f, Ui.TEXT2))
    private val time = Ui.text(a, "", 40f, Ui.TEXT, Ui.LIGHT)
    /** Le total du programme, à côté du temps écoulé : « 03:20 / 08:00 ». */
    private val total = Ui.text(a, "", 22f, Ui.TEXT2, Ui.MEDIUM)
    private val progress = ProgressLine(a)
    private val chips = Ui.horizontal(a)
    private val speedChip = Ui.chip(a, "", Icon.Kind.SPEED, Ui.TEXT)
    private val tempChip = Ui.chip(a, "", Icon.Kind.THERMO, Ui.TEXT)
    // Même pictogramme que la page, retourné : le sens inverse se lit partout de la même façon.
    private val dirChip = Ui.chip(a, tr("Inverse"), Icon.Kind.SYNC, Ui.COOL, flip = true)
    private val pauseBtn: LinearLayout
    private val stopBtn: LinearLayout
    private val okBtn: LinearLayout
    private val faultText = Ui.text(a, "", 20f, Ui.DANGER, Ui.MEDIUM)
    private var last: Snapshot? = null

    init {
        setBackgroundColor(Ui.SURFACE)
        // Programme
        jobRow.setPadding(Ui.u(22), Ui.u(10), Ui.u(18), Ui.u(10))
        // Le nom de la recette prend toute la largeur utile et défile s'il le faut ; les
        // pastilles vitesse/température passent en dessous, à côté de l'état.
        val left = Ui.vertical(a)
        left.addView(label, Ui.lp(Ui.MATCH, Ui.WRAP))
        val infoRow = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
        infoRow.addView(state, Ui.lp(Ui.WRAP, Ui.WRAP))
        chips.addView(speedChip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        chips.addView(tempChip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        chips.addView(dirChip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        infoRow.addView(chips, Ui.lp(Ui.WRAP, Ui.WRAP, l = 14))
        left.addView(infoRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 4))
        jobRow.addView(left, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        // Le compteur est tout à droite, juste avant Pause.
        val mid = Ui.vertical(a, Gravity.END)
        val timeRow = Ui.horizontal(a, Gravity.END)
        timeRow.addView(time, Ui.lp(Ui.WRAP, Ui.WRAP))
        timeRow.addView(total, Ui.lp(Ui.WRAP, Ui.WRAP, l = 8))
        mid.addView(timeRow, Ui.lp(Ui.WRAP, Ui.WRAP))
        mid.addView(progress, Ui.lp(Ui.u(230), Ui.u(6), t = 6))
        jobRow.addView(mid, LinearLayout.LayoutParams(Ui.u(240), Ui.WRAP).apply { rightMargin = Ui.u(12) })
        pauseBtn = Ui.button(a, "", Ui.Style.SECONDARY, Icon.Kind.PAUSE, height = 64) { onPause() }
        stopBtn = Ui.button(a, "", Ui.Style.DANGER, Icon.Kind.STOP, height = 64) {
            a.machine.stop()
        }
        okBtn = Ui.button(a, "OK", Ui.Style.SECONDARY, Icon.Kind.CHECK, height = 64) { a.machine.clearFinished() }
        jobRow.addView(pauseBtn, Ui.lp(Ui.u(84), Ui.WRAP, l = 6))
        jobRow.addView(stopBtn, Ui.lp(Ui.u(84), Ui.WRAP, l = 10))
        jobRow.addView(okBtn, Ui.lp(Ui.WRAP, Ui.WRAP, l = 10))
        addView(jobRow, Ui.flp(Ui.MATCH, Ui.WRAP))
        // Toute la zone d'information ramène au travail en cours, même depuis l'accueil.
        jobRow.isClickable = true
        jobRow.setOnClickListener { a.returnToJob() }
        // Alerte
        faultRow.setPadding(Ui.u(22), Ui.u(14), Ui.u(18), Ui.u(14))
        faultRow.setBackgroundColor(Ui.DANGER_WASH)
        faultRow.addView(Icon(a, Icon.Kind.WARNING, Ui.DANGER), LinearLayout.LayoutParams(Ui.u(34), Ui.u(34)).apply { rightMargin = Ui.u(14) })
        faultRow.addView(faultText, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        faultRow.addView(Ui.button(a, tr("Acquitter"), Ui.Style.SECONDARY, Icon.Kind.CHECK, height = 60) {
            a.machine.acknowledge { v -> a.refusal(v) }
        })
        addView(faultRow, Ui.flp(Ui.MATCH, Ui.WRAP))
        visibility = View.GONE
    }

    private fun onPause() {
        val s = last ?: return
        if (s.state == JobState.PAUSED) {
            a.machine.resume(s.hotBlendConfirmed) { v ->
                if (!v.ok && v.has(app.toque.core.machine.SafetyPolicy.HOT_BLEND)) {
                    a.confirm(tr("Contenu chaud"), tr("Le bol est à %d °C. Reprendre le mixage ?", s.actualTempC), tr("Reprendre"), icon = Icon.Kind.THERMO) {
                        a.machine.resume(true) { a.refusal(it) }
                    }
                } else a.refusal(v)
            }
        } else a.machine.pause { a.refusal(it) }
    }

    fun update(s: Snapshot) {
        last = s
        val st = s.state
        val showJob = s.jobActive || s.turboActive
        visibility = if (showJob || s.hasFault) View.VISIBLE else View.GONE
        faultRow.visibility = if (s.hasFault) View.VISIBLE else View.GONE
        jobRow.visibility = if (!s.hasFault && showJob) View.VISIBLE else View.GONE
        if (s.hasFault) {
            faultText.text = s.faultMessage
            return
        }
        if (!showJob) return
        if (s.turboActive) {
            label.text = "Turbo"
            state.text = tr("Relâchez pour arrêter")
            time.text = "●"
            total.visibility = View.GONE
            progress.progress = 0f
            setButtons(running = false, ended = false, turbo = true)
            return
        }
        total.visibility = View.VISIBLE
        label.text = s.jobLabel
        state.text = when (st) {
            JobState.STARTING -> if (s.elapsedMs == 0L) tr("Démarrage…") else tr("Reprise…")
            JobState.RUNNING -> if (s.waitingStop) tr("Changement de sens…") else if (s.phaseCount > 1) tr("En cours · phase %d/%d", s.phaseIndex + 1, s.phaseCount) else tr("En cours")
            JobState.STOPPING -> tr("Arrêt du moteur…")
            JobState.PAUSED -> when (s.pauseReason) {
                "LID" -> tr("Pause : couvercle ouvert")
                "SAFETY" -> tr("Interrompu par sécurité")
                else -> tr("En pause")
            }
            JobState.FINISHED -> tr("Terminé")
            JobState.ABORTED -> s.endReason
            null -> ""
        }
        state.setTextColor(when (st) {
            JobState.PAUSED -> Ui.WARN
            JobState.FINISHED -> Ui.OK
            JobState.ABORTED -> Ui.DANGER
            else -> Ui.TEXT2
        })
        // Le barreau affiche le temps parcouru sur le total : « 03:20 / 08:00 ».
        time.text = Ui.clock(s.elapsedMs)
        total.text = " / " + Ui.clock(s.totalMs)
        progress.progress = if (s.totalMs > 0) s.elapsedMs.toFloat() / s.totalMs else 0f
        progress.color = if (s.jobTempLevel > 0) Ui.ACCENT else Ui.COOL
        // Impulsion : la pastille de vitesse devient une lame, le temps du brassage.
        val pulsing = s.jobKind == "TOAST" && s.phaseCount > 1 && st == JobState.RUNNING &&
            !s.waitingStop && s.jobSpeed > 0
        (speedChip.getChildAt(0) as Icon).set(if (pulsing) Icon.Kind.BLADE else Icon.Kind.SPEED)
        Ui.chipText(speedChip).text = when {
            pulsing -> tr("Impulsion")
            s.jobKind == "STEAM" -> tr("Vapeur")
            else -> tr("Vitesse %d", s.jobSpeed)
        }
        tempChip.visibility = if (s.jobTempLevel > 0) View.VISIBLE else View.GONE
        Ui.chipText(tempChip).text = "${Mcc.celsiusForLevel(s.jobTempLevel)} °C"
        dirChip.visibility = if (s.jobReverse && s.jobKind == "MANUAL") View.VISIBLE else View.GONE
        val ended = st == JobState.FINISHED || st == JobState.ABORTED
        setButtons(running = st != JobState.PAUSED, ended = ended, turbo = false)
    }

    private fun setButtons(running: Boolean, ended: Boolean, turbo: Boolean) {
        pauseBtn.visibility = if (ended || turbo) View.GONE else View.VISIBLE
        stopBtn.visibility = if (ended) View.GONE else View.VISIBLE
        okBtn.visibility = if (ended) View.VISIBLE else View.GONE
        (pauseBtn.getChildAt(0) as Icon).set(if (running) Icon.Kind.PAUSE else Icon.Kind.PLAY)
        chips.visibility = if (turbo) View.GONE else View.VISIBLE
    }

}
