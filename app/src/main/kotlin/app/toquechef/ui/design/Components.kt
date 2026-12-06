package app.toquechef.ui.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.core.i18n.tr
import app.toquechef.ui.Icon
import app.toquechef.ui.Knobs
import app.toquechef.ui.Ui
import kotlin.math.exp
import kotlin.math.sqrt

/** Fabrique les états focus, sélection et appui sans dépendre du focus blanc par défaut d'Android. */
object Focusable {
    fun states(
        view: View,
        radius: Float,
        normal: Int = T.SURFACE,
        pressed: Int = T.SURFACE3,
        selected: Int? = null,
        focusStroke: Int = T.BRAND,
        hairline: Float = T.Line.HAIR,
    ) {
        val drawable = StateListDrawable()
        if (selected != null) {
            // La sélection est un aplat ; son contour propre ferait un second curseur
            // lorsque l'overlay de focus est posé sur le même élément.
            drawable.addState(
                intArrayOf(android.R.attr.state_selected),
                Ui.round(selected, radius),
            )
        }
        drawable.addState(intArrayOf(android.R.attr.state_pressed), Ui.round(pressed, radius, T.STROKE, hairline))
        drawable.addState(intArrayOf(), Ui.round(normal, radius, T.STROKE, hairline))
        view.background = drawable
        view.isFocusable = true
        Knobs.rounded(view, radius)
    }

    /** Dégradé à trois états : repos, appui, focus. Aucune animation, aucun flou. */
    fun gradientButton(view: View, radius: Float, top: Int, bottom: Int, pressedTop: Int, pressedBottom: Int) {
        fun layer(from: Int, to: Int, stroke: Int?): GradientDrawable =
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(from, to)).apply {
                cornerRadius = Ui.uf(radius)
                if (stroke != null) setStroke(Ui.u(T.Line.FOCUS), stroke)
            }
        val drawable = StateListDrawable()
        drawable.addState(intArrayOf(android.R.attr.state_pressed), layer(pressedTop, pressedBottom, null))
        drawable.addState(intArrayOf(), layer(top, bottom, null))
        view.background = drawable
        view.isFocusable = true
        Knobs.rounded(view, radius)
    }
}

/**
 * Pénombre calculée au pixel, une fois par taille, puis mise en cache.
 *
 * Elle est décrite **en coordonnées polaires autour du disque** : l'alpha ne dépend que de la
 * distance au bord du cercle, et un masque vertical l'éteint au-dessus. Aucune fenêtre
 * rectangulaire n'intervient, donc la pénombre épouse le contour et ne dessine jamais un carré ;
 * elle s'annule d'elle-même avant la limite du bitmap.
 */
object ShadowLayer {
    private val cache = HashMap<Long, Bitmap>()

    /** Ombre de contact : rien au-dessus de la ligne médiane, un liseré sous la forme. */
    fun contact(diameterPx: Int, spreadPx: Int, maxAlpha: Int): Bitmap =
        build(diameterPx, spreadPx, maxAlpha, 0L, topFade = 0.02f, bottomFull = 0.30f)

    /**
     * Ombre portée : présente sur tout le pourtour, pour un élément posé **sur** un autre.
     * C'est elle qui dessine sur le cadran le contour des boutons − / + qui le chevauchent.
     */
    fun drop(diameterPx: Int, spreadPx: Int, maxAlpha: Int): Bitmap =
        build(diameterPx, spreadPx, maxAlpha, 1L, topFade = 0.98f, bottomFull = 1f)

    private fun build(
        diameterPx: Int,
        spreadPx: Int,
        maxAlpha: Int,
        tag: Long,
        topFade: Float,
        bottomFull: Float,
    ): Bitmap {
        require(diameterPx > 0)
        // La clé doit distinguer TOUS les paramètres : sinon une ombre `contact` servait pour
        // un appel `drop` de même diamètre, et le rendu devenait faux de façon intermittente.
        val key = (diameterPx.toLong() shl 32) or
            (spreadPx.toLong() shl 16) or
            (maxAlpha.toLong() shl 8) or
            (topFade.toLong() shl 4) or
            (bottomFull.toLong() shl 3) or
            tag
        cache[key]?.let { return it }
        val side = diameterPx + 2 * spreadPx
        val pixels = IntArray(side * side)
        val r = diameterPx / 2f
        val c = side / 2f
        // Courte : la pénombre s'éteint à ~0,8 fois le débord, donc bien avant le bord du bitmap.
        val falloff = (spreadPx * 0.40f).coerceAtLeast(0.8f)
        val lowEdge = -r * topFade
        val fullEdge = r * bottomFull
        for (y in 0 until side) {
            val dy = y - c
            val vertical = ((dy - lowEdge) / (fullEdge - lowEdge)).coerceIn(0f, 1f)
            if (vertical <= 0f) continue
            for (x in 0 until side) {
                val dx = x - c
                val d = sqrt(dx * dx + dy * dy)
                val out = ((d - r) / falloff).coerceAtLeast(0f)
                val radial = exp(-(out * out))
                if (radial < 0.02f) continue
                val a = (maxAlpha * radial * vertical).toInt()
                if (a > 0) pixels[y * side + x] = a.coerceIn(0, 255) shl 24
            }
        }
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
        cache[key] = bitmap
        return bitmap
    }
}

/**
 * Fond de bouton : pénombre + disque, dessinés dans les limites de la vue.
 *
 * Android rogne le dessin d'une vue à ses propres limites : une ombre dessinée hors du view est
 * coupée net sur un carré. La vue réserve donc le débord, et ce Drawable dessine l'ombre, la face
 * et l'anneau de focus à partir de son état.
 */
/** Éclaircit (delta > 0) ou assombrit (delta < 0) une couleur, composante par composante. */
private fun shade(color: Int, delta: Int): Int = Color.rgb(
    (Color.red(color) + delta).coerceIn(0, 255),
    (Color.green(color) + delta).coerceIn(0, 255),
    (Color.blue(color) + delta).coerceIn(0, 255),
)

class DiscBackground(
    private val spread: Int,
    private val alpha: Int,
    private val cast: Boolean = false,
    face: Int = T.BUTTON_FACE,
    private val selectedFace: Int = T.BLOOM,
    private val plain: Boolean = false,
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var state = intArrayOf()

    override fun isStateful(): Boolean = true

    override fun onStateChange(newState: IntArray): Boolean {
        state = newState
        invalidateSelf()
        return true
    }

    /** Teinte de la face : ivoire clair, pour se détacher aussi du blanc des cadrans. */
    var face: Int = face
        @Suppress("UNUSED_PARAMETER") set

    override fun draw(canvas: Canvas) {
        val side = bounds.width()
        if (side <= 0) return
        val spreadPx = Ui.u(spread)
        // Afficheur : la pastille occupe toute la vue. Commande : on garde une marge pour que le
        // liseré ne touche jamais le bord de la vue.
        val disc = if (plain) (side - 2 * spreadPx).coerceAtLeast(1)
        else (side * 0.86f).toInt().coerceAtLeast(1)
        val radius = disc / 2f
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val pressed = state.contains(android.R.attr.state_pressed)
        val selected = state.contains(android.R.attr.state_selected)

        val base = when {
            selected -> selectedFace
            pressed -> T.SURFACE2
            else -> face
        }
        if (plain) {
            // Afficheur : aplat franc, sans relief — il ne doit pas se confondre avec les commandes.
            fill.shader = null
            fill.color = base
            canvas.drawCircle(cx, cy, radius, fill)
            ring.shader = null
            ring.color = T.STROKE
            ring.strokeWidth = Ui.uf(T.Line.HAIR)
            canvas.drawCircle(cx, cy, radius - ring.strokeWidth / 2f, ring)
            return
        }

        // Motif mécanique simple : une face au dégradé doux, éclairée par le haut, et un liseré
        // fin qui la pose sur le fond.
        fill.style = Paint.Style.FILL
        fill.shader = LinearGradient(
            cx, cy - radius, cx, cy + radius,
            intArrayOf(shade(base, 10), base, shade(base, -14)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius, fill)
        fill.shader = null

        ring.shader = null
        ring.style = Paint.Style.STROKE
        ring.strokeWidth = Ui.uf(1.2f)
        ring.color = shade(base, -38)
        canvas.drawCircle(cx, cy, radius - ring.strokeWidth / 2f, ring)
    }

    override fun setAlpha(alpha: Int) { fill.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { fill.colorFilter = colorFilter; invalidateSelf() }
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getOutline(outline: Outline) {
        outline.setOval(bounds)
    }
}

/** Disque de bouton : la vue réserve le débord nécessaire à la pénombre. */
class SoftCircle(
    context: Context,
    spread: Int = 5,
    alpha: Int = 46,
    cast: Boolean = false,
    face: Int = T.BUTTON_FACE,
    flat: Boolean = false,
    selectedFace: Int = T.BLOOM,
    /** Afficheur et non commande : ni ombre portée, ni chanfrein — juste une pastille nette. */
    plain: Boolean = false,
) : FrameLayout(context) {
    init {
        isClickable = !plain
        isFocusable = !plain
        // Style plat de la référence : pas de disque blanc, seulement l'icône sur la surface.
        background = if (flat) Ui.pressable(Ui.round(0, T.Radius.CARD_SM), T.Radius.CARD_SM)
        else DiscBackground(spread, alpha, cast, face, selectedFace, plain)
    }
}

/** Surface claire réutilisable, sans élévation ni ombre dynamique. */
class SurfaceCard(context: Context, radius: Float = T.Radius.CARD) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        background = Ui.round(T.SURFACE, radius, T.STROKE, T.Line.HAIR)
        setPadding(Ui.u(T.Space.S20), Ui.u(T.Space.S16), Ui.u(T.Space.S20), Ui.u(T.Space.S16))
    }
}

/** Bouton circulaire icône + libellé discret. Un libellé vide produit un bouton compact. */
class RoundButton(
    context: Context,
    iconKind: Icon.Kind,
    label: String = "",
    size: Int = 67,
    private val castShadow: Boolean = false,
    private val shadowAlpha: Int? = null,
    private val flat: Boolean = false,
    private val action: () -> Unit = {},
) : LinearLayout(context) {
    private val spread = if (size < 64) 8 else 13

    /** Taille réellement occupée : le disque plus la place de sa pénombre. */
    val outerSize: Int = size + 2 * spread
    private val circle = SoftCircle(
        context,
        spread = spread,
        alpha = shadowAlpha ?: 32,
        cast = castShadow,
        // Face accordée à celle des molettes : les commandes appartiennent à la même famille.
        face = T.DIAL_FACE,
        flat = flat,
    )
    private val icon = Icon(context, iconKind, T.ACCENT)
    private val caption: TextView? = if (label.isNotEmpty()) Ui.text(context, label, T.Type.SMALL, T.TEXT, Ui.MEDIUM) else null

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        // Icône proportionnelle au disque : sur la tablette du robot, une icône de 30 unités
        // dans un disque de 100 était ridiculement petite.
        val iconSize = (size * 0.52f).toInt()
        circle.addView(icon, Ui.flp(Ui.u(iconSize), Ui.u(iconSize), Gravity.CENTER))
        circle.contentDescription = label
        circle.setOnClickListener {
            if (isEnabled) {
                circle.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                action()
            }
        }
        addView(circle, LinearLayout.LayoutParams(Ui.u(outerSize), Ui.u(outerSize)))
        Knobs.ringScale(circle, 0.86f)
        caption?.let { addView(it, Ui.lp(Ui.WRAP, Ui.WRAP, t = 1)) }
        isFocusable = false
        isClickable = false
        contentDescription = label
    }

    fun select(selected: Boolean) {
        circle.isSelected = selected
        icon.color = if (selected) T.ON_BLOOM else T.ACCENT
        invalidate()
        caption?.setTextColor(if (selected) T.BRAND else T.TEXT2)
    }

    fun setButtonEnabled(enabled: Boolean) {
        isEnabled = enabled
        circle.isEnabled = enabled
        alpha = if (enabled) 1f else T.DISABLED_ALPHA
    }

    fun focusView(): View = circle
}

/**
 * Bascule unique : le libellé et l'icône décrivent **l'état courant**, un appui passe à l'autre.
 * Remplace la paire de boutons qui affichait les deux choix à la fois.
 */
class ToggleRoundButton(
    context: Context,
    size: Int = 67,
    private val flat: Boolean = false,
    private val action: () -> Unit = {},
) : LinearLayout(context) {
    private val spread = 13
    private val circle = SoftCircle(context, spread = spread, alpha = 52, flat = flat, face = T.DIAL_FACE, selectedFace = T.BLOOM)
    private val icon = Icon(context, Icon.Kind.SYNC, T.ACCENT)
    private val caption = Ui.text(context, "", T.Type.SMALL, T.TEXT, Ui.MEDIUM)
    private var on = false
    private var onKind = Icon.Kind.SYNC
    private var offKind = Icon.Kind.REVERSE
    private var flipOn = false
    private var flipOff = false
    private var onLabel = ""
    private var offLabel = ""

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val iconSize = (size * 0.52f).toInt()
        circle.addView(icon, Ui.flp(Ui.u(iconSize), Ui.u(iconSize), Gravity.CENTER))
        circle.setOnClickListener {
            if (isEnabled) {
                circle.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                on = !on
                action()
                apply()
            }
        }
        addView(circle, LinearLayout.LayoutParams(Ui.u(size + 2 * spread), Ui.u(size + 2 * spread)))
        Knobs.ringScale(circle, 0.86f)
        addView(caption, Ui.lp(Ui.WRAP, Ui.WRAP, t = 1))
        isFocusable = false
        isClickable = false
    }

    /** Libellés et icônes des deux états ; `on` désigne l'état alternatif. */
    fun configure(
        onLabel: String,
        onKind: Icon.Kind,
        offLabel: String,
        offKind: Icon.Kind,
        flipOn: Boolean = false,
        flipOff: Boolean = false,
    ) {
        this.onLabel = onLabel
        this.onKind = onKind
        this.offLabel = offLabel
        this.offKind = offKind
        this.flipOn = flipOn
        this.flipOff = flipOff
        apply()
    }

    /** Aligne l'affichage sur l'état réel du modèle (sans déclencher l'action). */
    fun set(active: Boolean) {
        if (on == active) return
        on = active
        apply()
    }

    fun setButtonEnabled(enabled: Boolean) {
        isEnabled = enabled
        circle.isEnabled = enabled
        alpha = if (enabled) 1f else T.DISABLED_ALPHA
    }

    fun focusView(): View = circle

    private fun apply() {
        icon.set(if (on) onKind else offKind)
        icon.flipX = if (on) flipOn else flipOff
        caption.text = if (on) onLabel else offLabel
        circle.isSelected = on
        icon.color = if (on) T.ON_BLOOM else T.ACCENT
        caption.setTextColor(if (on) T.BRAND else T.TEXT2)
        circle.contentDescription = caption.text
    }
}

/** Bouton rotatif réglable au doigt : graduations externes, repère tournant, valeur fixe. */
class Dial(
    context: Context,
    private val topIcon: Icon.Kind,
    bottomIcon: Icon.Kind? = null,
    private val size: Int = SIZE,
) : FrameLayout(context) {
    private val face = DialFace(context)
    private val icon = Icon(context, topIcon, T.ACCENT)

    var onSelect: () -> Unit = {}
    var onMinus: () -> Unit = {}
    var onPlus: () -> Unit = {}
    var repeatEnabled: Boolean = true

    init {
        addView(face, LayoutParams(Ui.u(size), Ui.u(size), Gravity.CENTER))
        // Un seul pictogramme, posé dans la ZONE BASSE de la face et au-dessous des deux textes ;
        // il ne tourne pas avec le repère. 0,42 R de côté (au lieu de 0,33) : les nouveaux dessins
        // « grabcut » sont plus fins et illisibles en tout petit. Le topMargin de FrameLayout
        // décale le centre de sa valeur entière : 0,58 R garde l'icône juste au-dessus de l'orbite
        // du repère (0,78 R) malgré sa taille accrue.
        val iconSize = (size * DISC_RATIO * 0.42f).toInt()
        addView(
            icon,
            LayoutParams(Ui.u(iconSize), Ui.u(iconSize), Gravity.CENTER).apply {
                topMargin = Ui.u((size * DISC_RATIO * 0.58f).toInt())
            },
        )
        face.onRotateStep = { direction -> if (direction > 0) onPlus() else onMinus() }
        face.onSelectPressed = { onSelect() }
        face.onLifted = { up -> liftIcon(up) }
        face.isFocusable = true
        face.isClickable = true
        face.setOnClickListener { onSelect() }
        face.setOnFocusChangeListener { _, _ -> onSelect() }
    }

    fun set(value: String, unit: String = "", legend: String = "", progress: Float = 0f, marker: Float? = null) {
        face.update(value, unit, legend, progress, marker)
        // Le bouton personnalisé reste lisible par TalkBack, et sa valeur est vérifiable.
        face.contentDescription = listOf(value, unit, legend).filter { it.isNotBlank() }.joinToString(" ")
    }

    /**
     * Change le pictogramme du cadran sans recréer la vue : [Icon.set] ne redessine que si la
     * valeur diffère, et les vecteurs sont mémorisés dans [Icon]. Aucun coût par trame de la base.
     */
    fun setIcon(kind: Icon.Kind, slash: Boolean = false) {
        icon.set(kind)
        icon.slash = slash
    }

    /**
     * Molette active : son pictogramme passe à l'orange. Inactive : il reste gris. C'est le seul
     * repère qui dit au doigt ou à la molette mécanique sur quel cadran on agit — la couleur doit
     * donc suivre la sélection, pas rester décorative.
     */
    fun select(selected: Boolean) {
        face.isSelected = selected
        face.ticksSelected = selected
        icon.color = if (selected) T.ACCENT else T.DIAL_LEGEND
        face.invalidate()
    }

    /** Couronne soulevée tant que la molette mécanique est tenue sur ce cadran. */
    fun lift(up: Boolean) {
        if (face.ticksLifted == up) return
        face.ticksLifted = up
        liftIcon(up)
        face.invalidate()
    }

    /**
     * Le pictogramme grossit pendant la manipulation. Sans ça, seul le contour des crans bougeait
     * et l'appui restait peu lisible : l'élément que l'œil suit vraiment, c'est l'icône.
     */
    private fun liftIcon(up: Boolean) {
        val target = if (up) ICON_LIFT else 1f
        icon.animate().cancel()
        icon.animate()
            .scaleX(target)
            .scaleY(target)
            .setDuration(if (up) 90L else 150L)
            .start()
    }

    fun focusControl(): View = face

    private class DialFace(context: Context) : View(context) {
        private var value = "0"
        private var unit = ""
        private var legend = ""
        private var progress = 0f
        private var marker: Float? = null
        private var staticLayer: Bitmap? = null
        var ticksLifted = false
        var ticksSelected = false
        var onSelectPressed: (() -> Unit)? = null
        var onLifted: ((Boolean) -> Unit)? = null
        private var lastAngle = Float.NaN
        private var accumulated = 0f
        private var pointerPos = 0f
        private var pointerTarget = 0f
        private var animating = false

        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val tickShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.LEFT }
        private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.LEFT }
        private val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val ringBounds = RectF()
        // Instances réutilisées : l'animation et le décompte n'allouent aucune police par image.
        private val mediumTypeface = T.typeface(T.TypefaceRole.MEDIUM)
        private val regularTypeface = T.typeface(T.TypefaceRole.REGULAR)

        /** Cadrans sans bille : la durée n'a pas de repère de valeur sur le modèle. */
        var showMarker = true

        var onRotateStep: ((Int) -> Unit)? = null

        private val animTick = object : Runnable {
            override fun run() {
                val delta = pointerTarget - pointerPos
                if (delta > -0.001f && delta < 0.001f) {
                    pointerPos = pointerTarget
                    animating = false
                    invalidate()
                } else {
                    pointerPos += delta * 0.28f
                    invalidate()
                    postOnAnimation(this)
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastAngle = angleOf(event)
                    accumulated = 0f
                    isPressed = true
                    // Appui : le cadran devient actif TOUT DE SUITE (icône orange) et la note sonne.
                    // Attendre ACTION_UP faisait passer la couleur au relâchement, ce qui donnait
                    // l'impression que le doigt n'était pas reconnu.
                    onSelectPressed?.invoke()
                    Click.play(context)
                    ticksLifted = true
                    onLifted?.invoke(true)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val angle = angleOf(event)
                    if (!lastAngle.isNaN()) {
                        var delta = angle - lastAngle
                        if (delta > 180f) delta -= 360f
                        if (delta < -180f) delta += 360f
                        accumulated += delta
                        var stepped = false
                        while (accumulated >= STEP_DEGREES) {
                            accumulated -= STEP_DEGREES
                            onRotateStep?.invoke(1)
                            stepped = true
                        }
                        while (accumulated <= -STEP_DEGREES) {
                            accumulated += STEP_DEGREES
                            onRotateStep?.invoke(-1)
                            stepped = true
                        }
                        if (stepped) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    lastAngle = angle
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    isPressed = false
                    lastAngle = Float.NaN
                    // Relâchement : la couronne reprend sa taille. C'est le seul effet ici — ni
                    // couleur ni son, la sélection et la note ont eu lieu à l'appui.
                    ticksLifted = false
                    onLifted?.invoke(false)
                    invalidate()
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isPressed = false
                    lastAngle = Float.NaN
                    ticksLifted = false
                    onLifted?.invoke(false)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun angleOf(event: MotionEvent): Float = Math.toDegrees(
            Math.atan2(
                (event.y - height / 2f).toDouble(),
                (event.x - width / 2f).toDouble(),
            ),
        ).toFloat()

        fun update(value: String, unit: String, legend: String, progress: Float, marker: Float?) {
            if (this.value == value && this.unit == unit && this.legend == legend &&
                this.progress == progress && this.marker == marker) return
            this.value = value
            this.unit = unit
            this.legend = legend
            this.progress = progress.coerceIn(0f, 1f)
            this.marker = marker?.coerceIn(0f, 1f)
            // La bille représente la VALEUR réglée : elle tourne avec le doigt, même quand la
            // mesure réelle (marker) reste encore à zéro au démarrage du moteur.
            pointerTarget = this.progress
            if (!animating && pointerPos != pointerTarget) {
                animating = true
                postOnAnimation(animTick)
            }
            invalidate()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            staticLayer?.recycle()
            staticLayer = null
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = minOf(width, height).toFloat()
            if (size <= 0f) return
            val cx = width / 2f
            val cy = height / 2f
            val r = size * DISC_RATIO

            // Décor fixe : plat, rainure, arêtes et ombre de pose. Cuit une seule fois.
            canvas.drawBitmap(staticLayer ?: buildLayer(cx, cy, r).also { staticLayer = it }, 0f, 0f, null)

            // Couronne de crans : le tracé est fixe, seule la couleur de la partie parcourue change.
            Knob.drawTicks(canvas, cx, cy, r, START_ANGLE, SWEEP_ANGLE, TICK_COUNT, progress, ticksLifted, ticksSelected)
            // Ombre portée du bouton : par-dessus les graduations de gauche, qu'elle assombrit.
            // Bornée par le disque inscrit dans la vue, sinon le clip carré la tranche net.
            Knob.drawShadow(canvas, cx, cy, r, size / 2f)
            // La bille tourne avec la valeur : elle suit le doigt pendant le geste. Elle ne
            // s'affiche que si le cadran porte une valeur réglable (pas sur la durée fixe).
            if (showMarker) Knob.drawMarker(canvas, cx, cy, r, START_ANGLE + SWEEP_ANGLE * pointerPos)

            drawReadout(canvas, cx, cy, r)
        }


        /**
         * Matière, double contour, graduations et leurs ombres sont composées une seule fois
         * dans ce bitmap, recyclé uniquement quand la taille change. Rien n'est recalculé
         * pendant l'animation : seuls la bague de progression et le repère sont redessinés.
         */
        private fun buildLayer(cx: Float, cy: Float, r: Float): Bitmap =
            Knob.render(cx, cy, r, width, height)

        /** Hiérarchie fixe : icône au sommet, valeur au centre, légende dessous. */
        private fun drawReadout(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            // Valeur en gris : le noir franc tranchait trop avec le reste de la molette.
            valuePaint.color = T.DIAL_TEXT
            valuePaint.typeface = mediumTypeface
            unitPaint.color = T.DIAL_LEGEND
            unitPaint.typeface = regularTypeface
            // La limite porte sur l'ENSEMBLE « valeur + unité » : borner la seule valeur laissait
            // « 37 °C » déborder sous le repère. Le plancher de police doit rester bas, sinon la
            // boucle s'arrête avant que le texte ne tienne (« 23:00 » mesurait 1,37 r à 0,30 r).
            val maxTotal = r * 1.00f
            var valueSize = r * 0.48f
            var unitSize = r * 0.17f
            var valueWidth: Float
            var unitWidth: Float
            var gap = 0f
            while (true) {
                valuePaint.textSize = Ui.uf(valueSize)
                unitPaint.textSize = Ui.uf(unitSize)
                valueWidth = valuePaint.measureText(value)
                unitWidth = unitPaint.measureText(unit)
                gap = if (unit.isEmpty()) 0f else Ui.uf(4f)
                if (valueWidth + gap + unitWidth <= maxTotal || valueSize <= r * 0.20f) break
                valueSize -= 1f
                unitSize = valueSize * 0.35f
            }
            // Centrage sur l'ENCRE des chiffres : les chiffres n'ont pas de descendante, donc
            // centrer la boîte de la police les fait remonter. Et comme ce calcul suit la taille
            // de police, un nombre rétréci pour tenir dans la largeur reste au même niveau que
            // celui d'un autre cadran.
            val capHeight = valuePaint.textSize * 0.72f
            // Centre de l'encre placé à −0,06 r : un peu au-dessus du milieu de la face, ce qui
            // laisse la place à la légende et au pictogramme en dessous.
            val baseline = cy - r * 0.06f + capHeight / 2f
            var start = cx - (valueWidth + gap + unitWidth) / 2f
            canvas.drawText(value, start, baseline, valuePaint)
            if (unit.isNotEmpty()) canvas.drawText(unit, start + valueWidth + gap, baseline, unitPaint)

            if (legend.isEmpty()) return
            legendPaint.color = T.DIAL_TEXT
            legendPaint.typeface = regularTypeface
            legendPaint.textSize = Ui.uf(r * 0.13f)
            // Légende compacte, juste sous la valeur : collée au chiffre et dégagée du
            // pictogramme (agrandi récemment), qui commence bien plus bas.
            val line = fit(legend, r * 1.16f, legendPaint)
            canvas.drawText(line, cx, cy + r * 0.31f, legendPaint)
        }

        private fun fit(text: String, maxWidth: Float, paint: Paint): String {
            if (paint.measureText(text) <= maxWidth) return text
            var shortened = text
            while (shortened.length > 1 && paint.measureText(shortened + "…") > maxWidth) {
                shortened = shortened.dropLast(1)
            }
            return shortened + "…"
        }

        private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

        private companion object {
            /** Nombre de crans de la couronne, comme sur le modèle du robot. */
            const val TICK_COUNT = 30
            // Ancienne matière du bouton, conservée pour les constantes partagées.
            const val BAND_WIDTH = 7.0f
            const val GAP_WIDTH = 2.6f
            const val TICK_START = 5.0f
            const val TICK_END = 22.0f

            const val BAND_TOP = 0xFFFAF5EC.toInt()
            const val BAND_MID = 0xFFEDE3D2.toInt()
            const val BAND_BOTTOM = 0xFFC9B79B.toInt()
            const val EDGE_DARK = 0xFF6E5B40.toInt()
            const val GROOVE = 0xFFB5A180.toInt()
            const val GROOVE_DEEP = 0xFF96825F.toInt()
            const val FACE_EDGE_TOP = 0xFFF2E8D6.toInt()
            const val FACE_TOP = 0xFFFFFFFF.toInt()
            const val FACE_BOTTOM = 0xFFE8DDC8.toInt()
            const val FACE_EDGE_BOTTOM = 0xFFD6C6A8.toInt()
            const val CUP_DARK = 0xFF4A3722.toInt()
            const val CUP_LIGHT = 0xFFFFFFFF.toInt()
            const val SHADE = 0xFF5B4A33.toInt()
            const val GLOW = 0xFFFFFFFF.toInt()
            const val RING_INNER_COLOR = 0xFFB3A183.toInt()
            const val TICK_COLOR = 0xFF7D6E57.toInt()

            const val START_ANGLE = 135f
            const val SWEEP_ANGLE = 270f
            const val STEP_DEGREES = 3f
        }
    }

    companion object {
        /** Diamètre utile : 80 % de la vue, la couronne ne rogne plus le bouton. */
        const val DISC_RATIO = 0.40f
        /** Grossissement du pictogramme quand la molette est tenue. */
        const val ICON_LIFT = 1.16f
        /** Taille de repli du cadran, en unités de la grille 1024×600. */
        const val SIZE = 258
    }
}

/**
 * Bouton de lancement : une **pastille ronde** pleine, vert accent et triangle blanc. La forme
 * suffit à nommer l'action ; le libellé (« Démarrer » ou « Reprendre ») reste dans la description
 * d'accessibilité, et la pastille ne prend plus la largeur d'un mot sous les molettes.
 */
class PlayButton(context: Context, private val action: () -> Unit) : LinearLayout(context) {
    private val icon = Icon(context, Icon.Kind.PLAY, T.ON_BLOOM)
    private var label = tr("Démarrer")

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        // Carré : le fond arrondi au demi-côté devient un disque exact.
        minimumWidth = Ui.u(DIAMETER)
        minimumHeight = Ui.u(DIAMETER)
        addView(icon, LayoutParams(Ui.u(40), Ui.u(40)))
        background = Pills.accentCircle()
        isClickable = true
        isFocusable = true
        contentDescription = label
        setOnClickListener {
            if (isEnabled) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                action()
            }
        }
    }

    fun setEnabledState(enabled: Boolean) {
        isEnabled = enabled
        alpha = if (enabled) 1f else T.DISABLED_ALPHA
    }

    fun setLabel(text: String) {
        label = text
        contentDescription = text
    }

    private companion object {
        /** Diamètre de la pastille, en unités : plus grande que les commandes rondes (67). */
        const val DIAMETER = 112f
    }
}

class PrimaryButton(
    context: Context,
    label: String,
    private val action: () -> Unit,
) : LinearLayout(context) {
    private val icon = Icon(context, Icon.Kind.PLAY, T.ON_ACCENT)
    private val title = Ui.text(context, label, T.Type.H3, T.ON_ACCENT, Ui.MEDIUM)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(Ui.u(T.Space.S24), 0, Ui.u(T.Space.S24), 0)
        minimumHeight = Ui.u(86)
        addView(icon, Ui.lp(Ui.u(30), Ui.u(30), r = 12))
        addView(title)
        Focusable.gradientButton(
            this, T.Radius.PILL, T.CTA_TOP, T.CTA_BOTTOM, T.CTA_TOP_PRESSED, T.CTA_BOTTOM_PRESSED,
        )
        isClickable = true
        setOnClickListener { if (isEnabled) action() }
    }

    fun setLabel(label: String) { title.text = label }

    fun setEnabledState(enabled: Boolean) {
        isEnabled = enabled
        alpha = if (enabled) 1f else T.DISABLED_ALPHA
    }
}

/** Turbo : icône et libellé circulaires, avec sémantique d'appui maintenu préservée. */
class HoldRoundButton(
    context: Context,
    label: String,
    private val onDown: () -> Unit,
    private val onUp: () -> Unit,
    private val flat: Boolean = false,
    size: Int = 67,
) : LinearLayout(context) {
    private val spread = 13
    private val circle = SoftCircle(context, spread = spread, alpha = 52, flat = flat, face = T.DIAL_FACE)
    private val icon = Icon(context, Icon.Kind.BOLT, T.ACCENT)
    private val caption = Ui.text(context, label, T.Type.SMALL, T.TEXT, Ui.MEDIUM)
    private var held = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val iconSize = (size * 0.52f).toInt()
        circle.addView(icon, Ui.flp(Ui.u(iconSize), Ui.u(iconSize), Gravity.CENTER))
        circle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!held && isEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        held = true
                        // On laisse le fond du disque tel quel : DiscBackground gère déjà l'état
                        // « pressé ». Remplacer le fond ici le laissait rouge à jamais.
                        view.isPressed = true
                        onDown()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (held) {
                        held = false
                        view.isPressed = false
                        onUp()
                    }
                }
            }
            true
        }
        circle.setOnClickListener { /* Turbo est volontairement une action maintenue. */ }
        addView(circle, LinearLayout.LayoutParams(Ui.u(size + 2 * spread), Ui.u(size + 2 * spread)))
        Knobs.ringScale(circle, 0.86f)
        addView(caption, Ui.lp(Ui.WRAP, Ui.WRAP, t = 1))
        isFocusable = false
    }

    /** Remise au repos décidée par le pipeline (fin des 3 s), sans relâchement du doigt. */
    fun setPressedVisual(pressed: Boolean) {
        held = pressed
        circle.isPressed = pressed
    }

    fun setButtonEnabled(enabled: Boolean) {
        circle.isEnabled = enabled
        alpha = if (enabled) 1f else T.DISABLED_ALPHA
        if (!enabled && held) {
            held = false
            onUp()
        }
    }
}

/** Balance actuelle, indépendante des commandes de cuisson. */
class WeightBadge(context: Context) : LinearLayout(context) {
    private val icon = Icon(context, Icon.Kind.SCALE, T.TEXT2)
    private val value = Ui.text(context, "—", T.Type.H1, T.TEXT, Ui.MEDIUM)
    private val unit = Ui.text(context, "g", T.Type.SMALL, T.TEXT2, Ui.REGULAR)
    private val status = Ui.text(context, tr("Base non connectée"), T.Type.CAPTION, T.TEXT2)
    private val underline = View(context)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        background = Ui.round(T.SURFACE, T.Radius.CARD, T.STROKE, T.Line.HAIR)
        setPadding(Ui.u(12), Ui.u(12), Ui.u(12), Ui.u(12))
        addView(icon, Ui.lp(Ui.u(30), Ui.u(30)))
        val row = Ui.horizontal(context, Gravity.CENTER)
        row.addView(value)
        row.addView(unit, Ui.lp(Ui.WRAP, Ui.WRAP, l = 4, b = 6))
        addView(row, Ui.lp(Ui.WRAP, Ui.WRAP, t = 2))
        underline.setBackgroundColor(T.ACCENT)
        addView(underline, Ui.lp(Ui.u(72), Ui.u(3), t = 4))
        addView(status, Ui.lp(Ui.WRAP, Ui.WRAP, t = 4))
    }

    fun set(weightG: Int, online: Boolean) {
        value.text = if (online) "$weightG" else "—"
        unit.text = if (online) "g" else ""
        status.text = if (online) tr("Balance") else tr("Base non connectée")
        // La phrase d'origine est réutilisée comme description lue par les lecteurs d'écran.
        contentDescription = if (online) tr("Balance : %d g", weightG) else tr("Base non connectée")
        value.setTextColor(if (online) T.TEXT else T.TEXT2)
        icon.color = if (online) T.BRAND else T.TEXT2
        underline.visibility = if (online) View.VISIBLE else View.INVISIBLE
    }
}

/** Mini-cadran d'information : un disque de 90 pour une valeur mesurée (poids, température). */
class MiniCircle(
    context: Context,
    iconKind: Icon.Kind,
    private val showBar: Boolean = false,
    private val size: Int = 100,
    /** Présent : la pastille devient une commande (chanfrein + état pressé) qui ouvre cet écran. */
    onClick: (() -> Unit)? = null,
) : FrameLayout(context) {
    // Sans action, c'est un afficheur : même famille de gris que les molettes, mais sans
    // chanfrein ni état pressé — sinon il s'annoncerait comme cliquables à tort.
    private val face = if (onClick == null) {
        SoftCircle(context, spread = 5, alpha = 30, face = T.DIAL_FACE, plain = true)
    } else {
        // Design bouton, accordé à RoundButton : même face que les molettes, même pénombre.
        SoftCircle(context, spread = 8, alpha = 32, face = T.DIAL_FACE)
    }
    private val icon = Icon(context, iconKind, T.ACCENT)
    private val value = Ui.text(context, "—", T.Type.MICRO, T.DIAL_TEXT, Ui.MEDIUM)
    private val bar = View(context).apply { setBackgroundColor(T.ACCENT) }

    init {
        // Contenu resserré : le disque doit respirer autour de l'icône et du chiffre.
        val iconSize = (size * 0.30f).toInt()
        val barWidth = (size * 0.42f).toInt()
        val column = Ui.vertical(context, Gravity.CENTER_HORIZONTAL)
        column.addView(icon, Ui.lp(Ui.u(iconSize), Ui.u(iconSize)))
        // Une seule ligne : sans largeur bornée, « 22 °C » se repliait hors du disque.
        value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(size * 0.21f))
        value.isSingleLine = true
        value.gravity = Gravity.CENTER
        column.addView(value, Ui.lp(Ui.u((size * 0.94f).toInt()), Ui.WRAP, t = 1))
        if (showBar) column.addView(bar, Ui.lp(Ui.u(barWidth), Ui.u(3), t = 2))
        face.addView(column, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER))
        addView(face, FrameLayout.LayoutParams(Ui.u(size), Ui.u(size)))
        if (onClick != null) {
            // Commande : clic, haptique et léger retrait à l'appui, comme les autres boutons ronds.
            isClickable = true
            isFocusable = false
            Knobs.ringScale(face, 0.86f)
            face.setOnClickListener {
                if (isEnabled) {
                    face.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onClick()
                }
            }
        } else {
            // Aucune interaction : ni clic, ni focus, donc aucun retour d'appui.
            isClickable = false
            isFocusable = false
            face.isClickable = false
            face.isFocusable = false
        }
    }

    fun set(text: String, active: Boolean, tone: Int? = null) {
        value.text = text
        // Une mesure fraîche peut porter une couleur d'alerte ; une mesure périmée retombe au gris.
        val colour = if (!active) T.DIAL_LEGEND else (tone ?: T.DIAL_TEXT)
        value.setTextColor(colour)
        icon.color = if (active) (tone ?: T.ACCENT) else T.DIAL_LEGEND
        icon.alpha = if (active) 1f else 0.55f
        if (showBar) bar.visibility = if (active) View.VISIBLE else View.INVISIBLE
    }
}

/** Raccourci du bandeau bas : icône et libellé, action simple ou maintenue. */
class StripAction(
    context: Context,
    iconKind: Icon.Kind,
    label: String,
    private val onClick: (() -> Unit)? = null,
    private val onDown: (() -> Unit)? = null,
    private val onUp: (() -> Unit)? = null,
) : LinearLayout(context) {
    private val icon = Icon(context, iconKind, T.BRAND)
    private val caption = Ui.text(context, label, T.Type.CAPTION, T.TEXT, Ui.MEDIUM)
    private var held = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(Ui.u(8), Ui.u(6), Ui.u(8), Ui.u(6))
        addView(icon, Ui.lp(Ui.u(30), Ui.u(30)))
        addView(caption, Ui.lp(Ui.WRAP, Ui.WRAP, t = 4))
        isClickable = true
        isFocusable = true
        background = Ui.pressable(Ui.round(0, T.Radius.CARD_SM), T.Radius.CARD_SM)
        if (onDown != null || onUp != null) {
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (!held) {
                            held = true
                            view.isPressed = true
                            onDown?.invoke()
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (held) {
                            held = false
                            view.isPressed = false
                            onUp?.invoke()
                        }
                    }
                }
                true
            }
        } else {
            setOnClickListener { onClick?.invoke() }
        }
    }
}

/** Filet de séparation discret, sans ombre. */
class SectionDivider(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = T.STROKE
        paint.strokeWidth = Ui.uf(T.Line.HAIR)
        canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, paint)
    }
}

/** Puce réutilisable pour les écrans dont la mise en page est conservée. */
object Chip {
    fun create(context: Context, label: String, icon: Icon.Kind? = null): LinearLayout =
        Ui.chip(context, label, icon, T.TEXT2, T.SURFACE2, T.Type.SMALL)
}

/**
 * Ombre portée de la pastille Turbo : la même projection que les molettes du mode manuel
 * ([Knob.drawShadow]), disque flouté décalé sous le bouton, sans halo circulaire.
 */
class TurboShadow(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val side = minOf(width, height).toFloat()
        if (side <= 0f) return
        val r = side / 2f - Ui.u(18)
        // Lumière venant du haut-droit : ombre uniquement SOUS la pastille, en ellipse aplatie.
        paint.shader = RadialGradient(
            0f,
            0f,
            r,
            intArrayOf(T.SHADOW, T.SHADOW, T.CLEAR),
            floatArrayOf(0f, 0.15f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.save()
        canvas.translate(width / 2f - r * 0.05f, height / 2f + r * 0.72f)
        canvas.scale(1.05f, 0.36f)
        canvas.drawCircle(0f, 0f, r, paint)
        canvas.restore()
        paint.shader = null
    }
}
