package app.toquechef.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.view.Choreographer
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.TouchDelegate
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.toquechef.Prefs
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.JobState
import app.toquechef.core.machine.LinkState
import app.toquechef.core.machine.MachineEvent
import app.toquechef.core.machine.Snapshot
import app.toquechef.core.protocol.Mcc
import app.toquechef.ui.design.T

/**
 * Style du chrome autour d'un écran. La barre du haut est toujours sombre et translucide ;
 * [Brand] garde la marque au centre, [Context] affiche le contexte en cours (recette, programme,
 * mode manuel) avec une action facultative, comme le Sommaire d'une recette.
 */
sealed class ChromeStyle {
    object Brand : ChromeStyle()
    data class Context(val title: String, val subtitle: String, val action: HeaderAction? = null) : ChromeStyle()
}

/** Action facultative de la barre du haut, à droite. */
data class HeaderAction(val label: String, val icon: Icon.Kind, val onClick: () -> Unit)

/** Écran de l'appli (vue construite une fois, réutilisée). */
abstract class Screen(val a: MainActivity) {
    /** Certains gestes (impulsion Turbo) n'ont pas besoin de la barre machine. */
    /**
     * La barre machine n'apparaît que sur les écrans qui pilotent la machine ([true]) ; partout
     * ailleurs elle est masquée, pour ne pas traîner sous une fiche après un programme terminé.
     */
    /**
     * Barre machine : masquée par défaut. Seuls les écrans qui pilotent réellement la machine la
     * demandent (`false`) — sinon une barre « Terminé » restait collée sous les fiches de recette.
     */
    open val hideMachineBar: Boolean get() = true

    abstract val title: String
    val view: View by lazy { build() }
    val c: Context get() = a
    open val chrome: ChromeStyle get() = ChromeStyle.Brand
    /** Libellé de la destination ; null = le titre de l'écran précédent. */
    open val destination: String? get() = null
    /** Vue plein écran posée derrière le chrome (photo de fond de la cuisson). */
    open fun background(): View? = null

    protected abstract fun build(): View
    open fun onShow() {}
    open fun onHide() {}
    open fun onSnapshot(s: Snapshot) {}
    open fun onEvent(e: MachineEvent) {}
    /** Un minuteur de cuisine a changé d'état (démarré, arrêté, sonné) ; appelé aussi chaque seconde. */
    open fun onTimersChanged() {}
    /** La synchronisation des recettes a changé d'état ou de message. */
    open fun onSyncChanged() {}
    open fun canLeave(): Boolean = true
}

/**
 * Libellé à défilement continu, dessiné au Canvas.
 *
 * La marquee d'Android repartait à chaque réaffectation du texte (une fois par seconde) et
 * s'arrêtait avant la fin sur un texte à peine trop large. On tient donc le défilement nous-mêmes :
 * on avance le texte de quelques pixels par image, on s'arrête quand la fin est visible, on
 * marque une pause, puis on repart. Le texte n'est jamais réaffecté par les instantanés.
 */
private class ScrollingLabel(c: Context, size: Float, color: Int, face: Typeface) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = Ui.uf(size)
        this.color = color
        typeface = face
    }
    private var value = ""
    private var offset = 0f
    private var textWidth = 0f
    private var lastFrame = 0L
    private var holdUntil = 0L
    private var attached = false
    private var scheduled = false
    private val speedPxPerMs = Ui.uf(38f) / 1000f
    private val gap = Ui.uf(28f)
    private val frame = Choreographer.FrameCallback { t -> step(t) }

    fun setShadow(radius: Float, dx: Float, dy: Float, color: Int) {
        paint.setShadowLayer(radius, dx, dy, color)
        invalidate()
    }

    fun setInk(color: Int) {
        paint.color = color
        invalidate()
    }

    fun show(t: String) {
        if (value == t) return
        value = t
        textWidth = paint.measureText(t)
        offset = 0f
        holdUntil = 0L
        lastFrame = 0L
        contentDescription = t
        invalidate()
        schedule()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            textWidth.toInt().coerceAtLeast(1)
        } else {
            MeasureSpec.getSize(widthMeasureSpec)
        }
        val fm = paint.fontMetrics
        val h = (fm.descent - fm.ascent).toInt() + Ui.u(6)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        if (value.isEmpty()) return
        val fm = paint.fontMetrics
        val baseline = height / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(value, -offset, baseline, paint)
    }

    private fun maxOffset(): Float = (textWidth - width + gap).coerceAtLeast(0f)

    private fun step(t: Long) {
        scheduled = false
        if (!attached) return
        if (lastFrame == 0L) lastFrame = t
        val dt = ((t - lastFrame) / 1_000_000L).coerceIn(0L, 80L)
        lastFrame = t
        if (value.isEmpty() || maxOffset() <= 0f) {
            schedule()
            return
        }
        if (holdUntil > 0L) {
            if (t < holdUntil) {
                schedule()
                return
            }
            holdUntil = 0L
            offset = 0f
            invalidate()
        }
        if (offset >= maxOffset()) {
            // La fin reste visible une seconde et demie avant de repartir du début.
            holdUntil = t + 1_500_000_000L
        } else {
            offset = (offset + speedPxPerMs * dt).coerceAtMost(maxOffset())
            invalidate()
        }
        schedule()
    }

    private fun schedule() {
        if (!attached || scheduled || value.isEmpty()) return
        scheduled = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        lastFrame = 0L
        schedule()
    }

    override fun onDetachedFromWindow() {
        attached = false
        Choreographer.getInstance().removeFrameCallback(frame)
        scheduled = false
        super.onDetachedFromWindow()
    }
}

/** Barre supérieure : retour, titre, état de la base, heure. */
class TopBar(private val a: MainActivity) : LinearLayout(a) {
    /** Même chevron que les pastilles de page, tourné vers la gauche. */
    private val back = Ui.chevron(a, Ui.ACCENT, flip = true)
    // Le libellé dit où l'on RETOURNE, pas où l'on est. Deux lignes, comme la maquette :
    // la destination, puis « Retour » en plus discret.
    private val parentLabel = Ui.text(a, "", 22f, T.TEXT2, Ui.MEDIUM).apply {
        maxWidth = Ui.u(Ui.widthUnits * 0.42f)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isSelected = true
    }
    private val returnLabel = Ui.text(a, tr("Retour"), 20f, T.TEXT3, Ui.MEDIUM)
    private val lid = Ui.chip(a, tr("Couvercle ouvert"), Icon.Kind.LID, Ui.WARN, Ui.WARN_WASH)
    private val temp = Ui.chip(a, "", Icon.Kind.THERMO, T.TEXT2, T.SURFACE)
    private val link = Ui.chip(a, "", Icon.Kind.LINK, T.TEXT2, T.SURFACE2)
    private val brand = Ui.horizontal(a, Gravity.CENTER)
    private lateinit var brandRow: LinearLayout
    private lateinit var center: LinearLayout
    private lateinit var centerTitle: TextView
    private lateinit var centerSubtitle: TextView
    private val sep = View(a)
    private val homeSep = View(a)
    private val actionRow = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
    private val actionIcon = Icon(a, Icon.Kind.BOOK, T.TEXT2)
    private val actionLabel = Ui.text(a, "", 20f, T.TEXT2, Ui.MEDIUM)
    private var action: HeaderAction? = null
    private var centerWidth = 0
    private val clock = Ui.text(a, "", 22f, T.TEXT, Ui.LIGHT).apply { isSingleLine = true; maxLines = 1 }
    private val home = barIcon(app.toquechef.R.drawable.ic_home)
    private lateinit var backRow: LinearLayout
    private lateinit var backButton: LinearLayout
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
        /** Largeur du contexte central : un titre un peu long y défile au lieu d'être coupé. */
        const val CENTER_WIDTH = 330
        /**
         * Marge tactile ajoutée autour de la maison : le carré vert reste 36, l'aire cliquable
         * devient environ 64 × 68 (le bord droit est rogné par l'écran).
         */
        const val HOME_TOUCH_PAD = 16
    }

    private var adminTaps = 0
    private var adminFirst = 0L

    init {
        orientation = HORIZONTAL
        setGravity(Gravity.CENTER_VERTICAL)
        setPadding(Ui.u(12), 0, Ui.u(20), 0)
        background = null

        back.setOnClickListener { a.back() }
        // La flèche est le pictogramme du bouton-ligne : une seule commande, pas deux arrêts.
        Knobs.notTarget(back)

        // Flèche, destination et « Retour » forment un seul bouton. La ligne extérieure garde
        // la place du centrage, mais seule la zone réellement cliquable est ciblée : un ring
        // large comme tout le tiers gauche de l'écran serait disproportionné.
        val left = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
        backRow = left
        left.setPadding(Ui.u(4), 0, Ui.u(14), 0)
        backButton = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
        backButton.setPadding(Ui.u(4), Ui.u(7), Ui.u(12), Ui.u(7))
        backButton.addView(back, LayoutParams(Ui.u(ICON - 6), Ui.u(ICON - 6)))
        val labels = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
        labels.addView(parentLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        backButton.addView(labels, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = Ui.u(8) })
        backButton.isClickable = true
        backButton.setOnClickListener { a.back() }
        Knobs.rounded(backButton, 18f)
        left.addView(backButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(left, LayoutParams(0, Ui.MATCH, 1f))

        // Marque centrée, encadrée de deux filets fins.
        brand.addView(Icon(a, Icon.Kind.CHEF_HAT, Ui.BLOOM), LayoutParams(Ui.u(30), Ui.u(30)).apply { rightMargin = Ui.u(10) })
        brand.addView(Ui.text(a, "ToqueChef", 24f, T.TEXT, Ui.MEDIUM))
        brandRow = Ui.horizontal(a, Gravity.CENTER)
        brandRow.addView(brand)
        addView(brandRow, LayoutParams(Ui.WRAP, Ui.MATCH))

        // Mode contexte : au centre, le nom de la recette ou du programme.
        // Titre en gras 24 : trop lourd en haut d'un écran de réglage. Un medium 21 reste net
        // sur le fond clair sans écraser la page.
        centerTitle = Ui.text(a, "", 21f, T.TEXT, Ui.MEDIUM).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.1f)
        }
        centerSubtitle = Ui.text(a, "", 20f, T.TEXT2, Ui.MEDIUM)
        center = Ui.vertical(a, Gravity.CENTER)
        center.addView(centerTitle, LayoutParams(Ui.MATCH, LayoutParams.WRAP_CONTENT))
        center.addView(centerSubtitle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.u(2)
            gravity = Gravity.CENTER_HORIZONTAL
        })
        // Le centre a une largeur bornée : la marquee défile dans cette place, sans pousser
        // la destination (gauche) ni le Sommaire, l'heure et la maison (droite) hors de l'écran.
        // Largeur fixe : la zone centrale occupe une place connue, la marquee peut donc mesurer
        // son texte au-delà de cette place sans jamais pousser les blocs voisins.
        centerWidth = Ui.u(CENTER_WIDTH)
        addView(center, LayoutParams(centerWidth, Ui.MATCH))
        center.visibility = View.GONE

        // Action facultative (Sommaire…), en pastille fantôme à contour clair.
        actionRow.background = Ui.round(T.SURFACE, 999f, T.STROKE, 1f)
        Knobs.rounded(actionRow, 999f)
        actionRow.setPadding(Ui.u(10), Ui.u(6), Ui.u(12), Ui.u(6))
        actionRow.addView(actionIcon, LayoutParams(Ui.u(24), Ui.u(24)).apply { rightMargin = Ui.u(8) })
        actionRow.addView(actionLabel)
        actionRow.isClickable = true
        actionRow.setOnClickListener { action?.onClick?.invoke() }
        actionRow.visibility = View.GONE

        val right = Ui.horizontal(a, Gravity.END or Gravity.CENTER_VERTICAL)
        right.addView(actionRow, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        right.addView(lid, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        right.addView(temp, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        right.addView(link, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        sep.setBackgroundColor(T.STROKE)
        right.addView(sep, LayoutParams(Ui.u(1), Ui.u(26)).apply { rightMargin = Ui.u(12) })
        right.addView(clock, Ui.lp(Ui.WRAP, Ui.WRAP, r = 0))
        // L'heure ne touche plus la maison : filet et air avant le bouton d'accueil.
        homeSep.setBackgroundColor(T.STROKE)
        right.addView(homeSep, LayoutParams(Ui.u(1), Ui.u(26)).apply {
            leftMargin = Ui.u(10)
            rightMargin = Ui.u(10)
        })

        home.setOnClickListener { a.home() }
        home.contentDescription = tr("Accueil")
        Knobs.rounded(home, 8f)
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
        // L'horloge est un secret tactile, pas une commande de la molette.
        Knobs.ignore(clock)
    }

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
        setColorFilter(T.ON_BLOOM, android.graphics.PorterDuff.Mode.SRC_IN)
        contentDescription = null
    }

    /**
     * Le carré de la maison reste dessiné à 36 : c'est seulement son aire tactile qui grandit,
     * par un [TouchDelegate] posé sur la barre (le parent commun). Le dessin, le fond vert et
     * l'anneau de la molette ne bougent donc pas d'un pixel.
     */
    private fun updateHomeTouchTarget() {
        if (home.visibility != View.VISIBLE || home.width <= 0 || home.height <= 0) {
            touchDelegate = null
            return
        }
        val rect = Rect(0, 0, home.width, home.height)
        offsetDescendantRectToMyCoords(home, rect)
        val pad = Ui.u(HOME_TOUCH_PAD)
        rect.inset(-pad, -pad)
        touchDelegate = TouchDelegate(rect, home)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        updateHomeTouchTarget()
    }

    fun startClock() {
        handler.removeCallbacks(tick)
        tick.run()
    }

    fun stopClock() = handler.removeCallbacks(tick)

    /**
     * @param t       titre de l'écran courant (conservé pour l'accessibilité locale)
     * @param parent  nom de l'écran où l'on revient ; vide sur l'accueil
     */
    fun setTitle(t: String, parent: String?) {
        val canGoBack = !parent.isNullOrEmpty()
        parentLabel.text = parent ?: ""
        backRow.visibility = if (canGoBack) View.VISIBLE else View.INVISIBLE
        backButton.contentDescription = parent?.let { tr("Retour à %s", it) } ?: t
        back.visibility = if (canGoBack) View.VISIBLE else View.INVISIBLE
        home.visibility = if (canGoBack) View.VISIBLE else View.GONE
        homeSep.visibility = if (canGoBack) View.VISIBLE else View.GONE
        // La visibilité change la géométrie : l'aire tactile doit être recalculée même si la
        // barre est déjà posée (Visibility.VISIBLE ne déclenche pas toujours un layout).
        post { updateHomeTouchTarget() }
    }

    /**
     * Barre sans fond. Sur une photo plein écran ([onPhoto]), un voile dégradé fixe est dessiné
     * derrière la barre (côté MainActivity) et les contrôles passent en blanc ; ailleurs, ils
     * restent en encre sombre sur le fond clair.
     */
    fun setChrome(style: ChromeStyle, onPhoto: Boolean = false) {
        val ink = if (onPhoto) T.BAR_TEXT else T.TEXT
        val muted = if (onPhoto) T.BAR_TEXT else T.TEXT2
        val faint = if (onPhoto) T.BAR_TEXT else T.TEXT3
        val line = if (onPhoto) T.BAR_BORDER else T.STROKE
        background = null
        parentLabel.setTextColor(muted)
        returnLabel.setTextColor(faint)
        back.color = if (onPhoto) T.BAR_TEXT else Ui.ACCENT
        clock.setTextColor(ink)
        sep.setBackgroundColor(line)
        homeSep.setBackgroundColor(line)
        home.setColorFilter(T.ON_BLOOM, android.graphics.PorterDuff.Mode.SRC_IN)
        home.background = Ui.round(T.BLOOM, 8f, T.BLOOM_BORDER, 1f)
        link.background = Ui.round(T.SURFACE2, 40f)
        linkInk(T.TEXT2)
        actionRow.background = if (onPhoto) {
            Ui.round(T.CLEAR, 999f, T.BAR_BORDER, 1f)
        } else {
            Ui.round(T.SURFACE, 999f, T.STROKE, 1f)
        }
        actionLabel.setTextColor(ink)
        actionIcon.color = ink
        centerTitle.setTextColor(ink)
        centerSubtitle.setTextColor(muted)
        // Sur photo, le voile est très léger : une ombre portée garde les textes blancs nets.
        val shadowRadius = if (onPhoto) Ui.u(4).toFloat() else 0f
        val shadowDy = if (onPhoto) Ui.u(2).toFloat() else 0f
        val shadowInk = if (onPhoto) T.SHADOW else 0
        parentLabel.setShadowLayer(shadowRadius, 0f, shadowDy, shadowInk)
        returnLabel.setShadowLayer(shadowRadius, 0f, shadowDy, shadowInk)
        clock.setShadowLayer(shadowRadius, 0f, shadowDy, shadowInk)
        // Le bouton d'action a son propre fond : pas d'ombre sur son libellé.
        actionLabel.setShadowLayer(0f, 0f, 0f, 0)
        centerSubtitle.setShadowLayer(shadowRadius, 0f, shadowDy, shadowInk)
        centerTitle.setShadowLayer(shadowRadius, 0f, shadowDy, shadowInk)
        back.setShadow(shadowRadius, 0f, shadowDy, shadowInk)
        actionIcon.setShadow(0f, 0f, 0f, 0)

        if (style is ChromeStyle.Context) {
            brandRow.visibility = View.GONE
            center.visibility = View.VISIBLE
            centerTitle.text = style.title
            centerSubtitle.text = style.subtitle
            centerSubtitle.visibility = if (style.subtitle.isEmpty()) View.INVISIBLE else View.VISIBLE
            val a = style.action
            action = a
            if (a != null) {
                actionLabel.text = a.label
                actionIcon.set(a.icon)
                actionRow.visibility = View.VISIBLE
            } else {
                actionRow.visibility = View.GONE
            }
        } else {
            brandRow.visibility = View.VISIBLE
            center.visibility = View.GONE
            actionRow.visibility = View.GONE
            action = null
        }
    }

    private fun linkInk(ink: Int) {
        Ui.chipText(link).setTextColor(ink)
        (link.getChildAt(0) as Icon).color = ink
    }

    fun update(s: Snapshot) {
        lid.visibility = if (s.hasSample && s.lidOpen) View.VISIBLE else View.GONE
        temp.visibility = View.GONE
        val demo = a.prefs.mode == Prefs.Mode.DEMO
        val label = when {
            s.hasFault -> tr("Alerte")
            s.link == LinkState.READY -> if (demo) tr("Démo") else tr("Prête")
            s.link == LinkState.ARMING -> tr("Connexion base…")
            s.link == LinkState.LOST -> tr("Base perdue")
            else -> tr("Démarrage base…")
        }
        val warn = s.hasFault || s.link == LinkState.LOST
        Ui.chipText(link).text = label
        linkInk(if (warn) T.WARN else T.TEXT2)
        link.background = Ui.round(if (warn) T.WARN_WASH else T.SURFACE2, 40f)
        link.contentDescription = label
        // En mode démo ou sur un robot prêt, « Démo »/« Prête » n'apporte rien : on libère la
        // place du Sommaire. Les connexions en cours et les alertes restent visibles.
        link.visibility = if (s.link == LinkState.READY && !s.hasFault) View.GONE else View.VISIBLE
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
 * Bannière de connexion à la base, affichée par-dessus le contenu au démarrage.
 * Elle explique l'attente au lieu de laisser une petite pastille « base absente ».
 */
class BaseBanner(c: Context) : LinearLayout(c) {
    private val icon = Icon(c, Icon.Kind.LINK, T.ACCENT)
    private val label = Ui.text(c, "", 20f, T.TEXT, Ui.MEDIUM).apply { isSingleLine = true }
    private val retry = Ui.text(c, tr("Réessayer"), 20f, T.WARN, Ui.BOLD).apply {
        setPadding(Ui.u(12), Ui.u(4), Ui.u(12), Ui.u(4))
        isClickable = true
        isFocusable = true
        visibility = View.GONE
    }
    private var onRetry: (() -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.u(14), Ui.u(7), Ui.u(8), Ui.u(7))
        background = Ui.round(T.SURFACE, 999f, T.STROKE, 1f)
        addView(icon, LayoutParams(Ui.u(22), Ui.u(22)).apply { rightMargin = Ui.u(8) })
        addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(retry, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = Ui.u(4) })
        retry.setOnClickListener { onRetry?.invoke() }
        visibility = View.GONE
    }

    fun update(s: Snapshot, waitedMs: Long, onRetry: () -> Unit) {
        this.onRetry = onRetry
        if (s.ready || s.hasFault) {
            visibility = View.GONE
            return
        }
        val rootIssue = s.linkError.contains("root", ignoreCase = true) ||
            s.linkError.contains("busybox", ignoreCase = true) ||
            s.linkError.contains("accès root", ignoreCase = true)
        val lost = s.link == LinkState.LOST
        val showRetry = rootIssue || lost || waitedMs >= 8_000
        label.text = when {
            lost -> tr("Base perdue — reconnexion…")
            rootIssue -> tr("Base indisponible — vérifier Magisk")
            waitedMs < 8_000 -> tr("Connexion à la base moteur…")
            else -> tr("Base non connectée — vérifier Magisk")
        }
        label.setTextColor(if (rootIssue || lost) T.WARN else T.TEXT)
        icon.color = if (rootIssue || lost) T.WARN else T.ACCENT
        background = Ui.round(if (rootIssue || lost) T.WARN_WASH else T.SURFACE, 999f, if (rootIssue || lost) T.WARN else T.STROKE, 1f)
        retry.visibility = if (showRetry) View.VISIBLE else View.GONE
        visibility = View.VISIBLE
    }
}

/**
 * Barre machine persistante : visible dès qu'un programme tourne, est en pause, vient de
 * finir, ou qu'une alerte est active — sur tous les écrans.
 */
class MachineBar(private val a: MainActivity) : FrameLayout(a) {
    private val jobRow = Ui.horizontal(a)
    private val faultRow = Ui.horizontal(a)
    private val label = ScrollingLabel(a, 22f, T.BAR_TEXT, Ui.BOLD)
    /** Temps parcouru sur le total, au centre de la barre : « 00:04 / 07:00 ». */
    private val elapsed = Ui.text(a, "", 30f, T.BAR_TEXT, Ui.BOLD)
    /** Le total, plus petit : c'est lui qui donne le sens du chiffre de gauche. */
    private val total = Ui.text(a, "", 24f, T.BAR_MUTED, Ui.MEDIUM)
    /** « Fin à 11:20 », ou l'état quand le programme est en pause / terminé. */
    private val end = Ui.text(a, "", 20f, T.BAR_MUTED, Ui.MEDIUM)
    private val timerLabel = ScrollingLabel(a, 22f, T.BAR_TEXT, Ui.BOLD)
    private val timerClock = Ui.text(a, "", 30f, T.BAR_TEXT, Ui.BOLD)
    private val chips = Ui.horizontal(a)
    // Sur la barre sombre, l'impulsion est bleue et la température orange, comme la maquette.
    // Pas de pastille distincte : le texte et l'icône se fondent dans la barre, on gagne la largeur.
    private val speedChip = Ui.chip(a, "", Icon.Kind.SPEED, T.BAR_TEXT, T.CLEAR, size = 20f)
    private val tempChip = Ui.chip(a, "", Icon.Kind.THERMO, T.BAR_TEXT, T.CLEAR, size = 20f)
    // Même pictogramme que la page, retourné : le sens inverse se lit partout de la même façon.
    // Icône seule (sans le mot « Inverse ») pour tenir sur une ligne à côté du compteur.
    private val dirChip = Ui.chip(a, "", Icon.Kind.SYNC, T.BAR_TEXT, T.CLEAR, size = 20f, flip = true)
    /** Minuteur de cuisine qui tourne pendant un programme : un chiffre, à côté de « Fin à ». */
    private val timerChip = Ui.chip(a, "", Icon.Kind.TIMER, T.BAR_TEXT, T.BAR_CHIP_BG, size = 20f)
    private val endFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val pauseBtn: LinearLayout
    private val stopBtn: LinearLayout
    private val okBtn: LinearLayout
    private val faultText = Ui.text(a, "", 20f, Ui.DANGER, Ui.MEDIUM)
    private var last: Snapshot? = null
    /** Rangée affichée quand aucun programme ne tourne mais qu'un minuteur de cuisine est actif. */
    private val timerRow = Ui.horizontal(a, Gravity.CENTER_VERTICAL)
    private val timerBtn: LinearLayout
    /** Minuteur de fermeture automatique de la barre en état terminé. */
    private var endTimer: Runnable? = null

    private companion object {
        /** La barre « Terminé » s'efface seule après ce délai. */
        const val END_DISMISS_MS = 10_000L
    }

    init {
        // Pas de coin arrondi en haut : la marge transparente laissait voir le fond blanc
        // de la racine (arcs blancs) au lieu de la photo de l'écran.
        background = Ui.bar(T.BAR_DARK)
        // Programme : le nom défile, les pastilles passent dessous.
        jobRow.setPadding(Ui.u(22), Ui.u(8), Ui.u(18), Ui.u(8))
        val left = Ui.vertical(a)
        left.addView(label, Ui.lp(Ui.MATCH, Ui.WRAP))
        chips.addView(speedChip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        chips.addView(tempChip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        chips.addView(dirChip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        chips.addView(timerChip, Ui.lp(Ui.WRAP, Ui.WRAP, l = 4))
        timerChip.visibility = View.GONE
        left.addView(chips, Ui.lp(Ui.MATCH, Ui.WRAP, t = 4))
        jobRow.addView(left, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        // Temps écoulé et heure de fin au centre de la barre.
        val mid = Ui.vertical(a, Gravity.CENTER)
        val clockRow = Ui.horizontal(a, Gravity.CENTER)
        clockRow.addView(elapsed, Ui.lp(Ui.WRAP, Ui.WRAP))
        clockRow.addView(total, Ui.lp(Ui.WRAP, Ui.WRAP, l = 8))
        mid.addView(clockRow, Ui.lp(Ui.WRAP, Ui.WRAP))
        mid.addView(end, Ui.lp(Ui.WRAP, Ui.WRAP, t = 2))
        jobRow.addView(mid, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        pauseBtn = Ui.button(a, tr("Pause"), Ui.Style.GHOST, Icon.Kind.PAUSE, height = 64) { onPause() }
        pauseBtn.background = Ui.round(T.CLEAR, 32f, T.BAR_BORDER, 1.5f)
        (pauseBtn.getChildAt(0) as Icon).color = T.BAR_TEXT
        (pauseBtn.getChildAt(1) as TextView).setTextColor(T.BAR_TEXT)
        stopBtn = Ui.button(a, tr("Stop"), Ui.Style.DANGER, Icon.Kind.STOP, height = 64) {
            a.machine.stop()
        }
        okBtn = Ui.button(a, "OK", Ui.Style.SECONDARY, Icon.Kind.CHECK, height = 64) {
            cancelEndDismiss()
            a.machine.clearFinished()
        }
        jobRow.addView(pauseBtn, Ui.lp(Ui.WRAP, Ui.WRAP, l = 6))
        jobRow.addView(stopBtn, Ui.lp(Ui.WRAP, Ui.WRAP, l = 10))
        jobRow.addView(okBtn, Ui.lp(Ui.WRAP, Ui.WRAP, l = 10))
        addView(jobRow, Ui.flp(Ui.MATCH, Ui.WRAP))

        // --- minuteur de cuisine seul : la bande est libre, elle lui appartient.
        timerRow.setPadding(Ui.u(22), Ui.u(8), Ui.u(18), Ui.u(8))
        timerRow.addView(Icon(a, Icon.Kind.TIMER, T.BAR_TEXT), LinearLayout.LayoutParams(Ui.u(28), Ui.u(28)).apply { rightMargin = Ui.u(12) })
        timerRow.addView(timerLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        timerRow.addView(timerClock, Ui.lp(Ui.WRAP, Ui.WRAP, r = 12))
        timerBtn = Ui.button(a, tr("Arrêter"), Ui.Style.GHOST, Icon.Kind.STOP, height = 60) { stopKitchenTimer() }
        timerBtn.background = Ui.round(T.CLEAR, 30f, T.BAR_BORDER, 1.5f)
        (timerBtn.getChildAt(0) as Icon).color = T.BAR_TEXT
        (timerBtn.getChildAt(1) as TextView).setTextColor(T.BAR_TEXT)
        timerRow.addView(timerBtn)
        timerRow.visibility = View.GONE
        addView(timerRow, Ui.flp(Ui.MATCH, Ui.WRAP))
        // Toute la zone d'information reste tactile, mais elle n'est pas une cible de molette :
        // seuls Pause, Stop et OK doivent recevoir le curseur sur la barre machine.
        jobRow.isClickable = true
        Knobs.notTarget(jobRow)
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

    /**
     * La part « minuteur de cuisine » de la barre. Appelée à chaque trame de la base (100 ms) et à
     * chaque seconde par [MainActivity], parce qu'un minuteur compte même quand la machine dort.
     *
     * - programme en cours : une pastille à côté de « Fin à » ;
     * - bande libre : la rangée entière (libellé, décompte, Arrêter / OK).
     */
    fun refreshTimer() {
        val timers = a.app.timers
        val ringing = timers.ringing
        val t = ringing.firstOrNull() ?: timers.running.firstOrNull()
        val fault = faultRow.visibility == View.VISIBLE
        val job = jobRow.visibility == View.VISIBLE
        val free = !job && !fault

        timerChip.visibility = if (t != null && !free) View.VISIBLE else View.GONE
        timerRow.visibility = if (t != null && free) View.VISIBLE else View.GONE

        if (t == null) {
            // C'est ici que la barre se montre pour un programme ou une alerte : la règle a été
            // perdue dans le découpage minuteurs (elle ne s'affichait plus qu'avec un minuteur).
            visibility = if (fault || job) View.VISIBLE else View.GONE
            return
        }
        val clock = if (ringing.isNotEmpty()) tr("Terminé") else Ui.clock(t.remaining(timers.now()))
        if (free) {
            timerLabel.show(t.label)
            timerClock.text = clock
            timerClock.setTextColor(if (ringing.isNotEmpty()) Ui.OK else T.BAR_TEXT)
            setTimerButton(if (ringing.isNotEmpty()) tr("OK") else tr("Arrêter"))
        } else {
            Ui.chipText(timerChip).text = if (ringing.isNotEmpty()) tr("Sonné") else clock
        }
        visibility = View.VISIBLE
    }

    private fun setTimerButton(label: String) {
        (timerBtn.getChildAt(1) as? TextView)?.text = label
        (timerBtn.getChildAt(0) as? Icon)?.set(if (label == tr("OK")) Icon.Kind.CHECK else Icon.Kind.STOP)
    }

    private fun stopKitchenTimer() {
        val timers = a.app.timers
        val t = timers.ringing.firstOrNull() ?: timers.running.firstOrNull() ?: return
        timers.stop(t.id)
    }

    private fun onPause() {
        val s = last ?: return
        if (s.state == JobState.PAUSED) {
            a.machine.resume(s.hotBlendConfirmed) { v ->
                if (!v.ok && v.has(app.toquechef.core.machine.SafetyPolicy.HOT_BLEND)) {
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
        if (s.hasFault) {
            faultText.text = s.faultMessage
            faultRow.visibility = View.VISIBLE
            jobRow.visibility = View.GONE
        } else {
            faultRow.visibility = View.GONE
            jobRow.visibility = if (showJob) View.VISIBLE else View.GONE
        }
        refreshTimer()
        if (s.hasFault) return
        if (!showJob) return
        if (s.turboActive) {
            label.show("Turbo")
            elapsed.text = "●"
            total.visibility = View.GONE
            end.visibility = View.GONE
            setButtons(running = false, ended = false, turbo = true)
            return
        }
        end.visibility = View.VISIBLE
        label.show(s.jobLabel)
        total.visibility = View.GONE
        elapsed.text = Ui.clock(s.elapsedMs)
        if (s.totalMs > 0) {
            total.visibility = View.VISIBLE
            total.text = "/ " + Ui.clock(s.totalMs)
        }
        end.text = when (st) {
            JobState.STOPPING -> tr("Arrêt du moteur…")
            JobState.PAUSED -> when (s.pauseReason) {
                "LID" -> tr("Pause : couvercle ouvert")
                "SAFETY" -> tr("Interrompu par sécurité")
                else -> tr("En pause")
            }
            JobState.FINISHED -> tr("Terminé")
            JobState.ABORTED -> s.endReason
            else -> tr("Fin à %s", endFormat.format(Date(System.currentTimeMillis() + s.remainingMs)))
        }
        end.setTextColor(when (st) {
            JobState.PAUSED -> T.WARN_ON_DARK
            JobState.FINISHED -> Ui.OK
            JobState.ABORTED -> Ui.DANGER
            else -> T.BAR_MUTED
        })
        // Impulsion : la pastille de vitesse devient une lame, le temps du brassage.
        val pulsing = s.jobKind == "TOAST" && s.phaseCount > 1 && st == JobState.RUNNING &&
            !s.waitingStop && s.jobSpeed > 0
        (speedChip.getChildAt(0) as Icon).set(if (pulsing) Icon.Kind.BLADE else Icon.Kind.SPEED)
        Ui.chipText(speedChip).text = when {
            pulsing -> tr("Impulsion")
            s.jobKind == "STEAM" -> tr("Vapeur")
            else -> "×%d".format(s.jobSpeed)
        }
        tempChip.visibility = if (s.jobTempLevel > 0) View.VISIBLE else View.GONE
        Ui.chipText(tempChip).text = "${Mcc.celsiusForLevel(s.jobTempLevel)} °C"
        dirChip.visibility = if (s.jobReverse && s.jobKind == "MANUAL") View.VISIBLE else View.GONE
        val ended = st == JobState.FINISHED || st == JobState.ABORTED
        setButtons(running = st != JobState.PAUSED, ended = ended, turbo = false)
        if (ended) scheduleEndDismiss() else cancelEndDismiss()
    }

    /** Ferme la barre toute seule une fois le programme terminé, sans attendre un appui. */
    private fun scheduleEndDismiss() {
        if (endTimer != null) return
        val runnable = Runnable {
            endTimer = null
            a.machine.clearFinished()
        }
        endTimer = runnable
        postDelayed(runnable, END_DISMISS_MS)
    }

    private fun cancelEndDismiss() {
        endTimer?.let { removeCallbacks(it) }
        endTimer = null
    }

    override fun onDetachedFromWindow() {
        cancelEndDismiss()
        super.onDetachedFromWindow()
    }

    private fun setButtons(running: Boolean, ended: Boolean, turbo: Boolean) {
        pauseBtn.visibility = if (ended || turbo) View.GONE else View.VISIBLE
        stopBtn.visibility = if (ended) View.GONE else View.VISIBLE
        okBtn.visibility = if (ended) View.VISIBLE else View.GONE
        (pauseBtn.getChildAt(0) as Icon).set(if (running) Icon.Kind.PAUSE else Icon.Kind.PLAY)
        chips.visibility = if (turbo) View.GONE else View.VISIBLE
    }

}
