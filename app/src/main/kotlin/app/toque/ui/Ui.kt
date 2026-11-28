package app.toque.ui

import app.toque.core.design.CanvasFit
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.BlurMaskFilter
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.toque.ui.design.T
import app.toque.ui.design.Focusable
import app.toque.ui.design.Pills

/** Façade de compatibilité Ui : les écrans existants consomment les nouveaux tokens. */
object Ui {
    val BG = T.BG
    val SURFACE = T.SURFACE
    val SURFACE2 = T.SURFACE2
    val SURFACE3 = T.SURFACE3
    val STROKE = T.STROKE
    val STROKE_STRONG = T.STROKE_STRONG
    val TEXT = T.TEXT
    val TEXT2 = T.TEXT2
    val TEXT3 = T.TEXT3
    /** Accent lisible : l'encre verte des icônes et des liens. */
    val ACCENT = T.ACCENT
    val ACCENT_DIM = T.WASH_BRAND
    /** Aplats vert vif : boutons principaux, pastilles sélectionnées, maison. */
    val BLOOM = T.BLOOM
    val BLOOM_PRESSED = T.BLOOM_PRESSED
    val BLOOM_DEEP = T.BLOOM_DEEP
    val BLOOM_DEEP_PRESSED = T.BLOOM_DEEP_PRESSED
    val BLOOM_BORDER = T.BLOOM_BORDER
    /** Encre posée sur un aplat [BLOOM] : jamais de blanc sur ce vert clair. */
    val ON_BLOOM = T.ON_BLOOM
    /** Encre/focus : le vert profond qui reste lisible sur blanc. */
    val BRAND = T.BRAND
    val WASH_BRAND = T.WASH_BRAND
    val COOL = T.COOL
    val OK = T.OK
    val WARN = T.WARN
    val DANGER = T.DANGER
    val WARN_WASH = T.WARN_WASH
    val DANGER_WASH = T.DANGER_WASH
    val DISABLED_BG = T.DISABLED_BG
    val DISABLED_TEXT = T.DISABLED_TEXT
    val SCRIM = T.SCRIM

    val LIGHT: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val THIN: Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    val REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    /** Facteur d'échelle : 1 unité = 1 px sur un écran 1024×600. */
    var scale = 1f

    /** Largeur et hauteur réellement disponibles, exprimées dans la grille de référence. */
    var widthUnits = 1024f
        private set
    var heightUnits = 600f
        private set

    /** Cible du produit : écran du Monsieur Cuisine Connect première version. */
    const val TARGET_W = 1024f
    const val TARGET_H = 600f

    /** Barre supérieure, toujours présente. */
    const val TOP_BAR = 70f

    /** Barre machine, en bas : une borne haute, sa hauteur réelle est en WRAP. */
    const val MACHINE_BAR = 86f

    /** Place verticale qui reste à un écran entre les deux barres. */
    fun contentHeight(): Float = heightUnits - TOP_BAR - MACHINE_BAR

    fun init(widthPx: Int, heightPx: Int) {
        val w = maxOf(widthPx, heightPx)
        val h = minOf(widthPx, heightPx)
        scale = CanvasFit.scaleFor(widthPx, heightPx)
        if (scale > 0f) {
            widthUnits = w / scale
            heightUnits = h / scale
        }
        // Trace de vérité : c'est ce qui est réellement dessiné, pas ce que montre une fenêtre.
        android.util.Log.i("toque", "canvas ${w}x${h} scale $scale")
    }

    fun u(v: Float): Int = Math.round(v * scale)
    fun u(v: Int): Int = Math.round(v * scale)

    /**
     * Flèche de pesée / d'outil, pointe vers le bas : un néon vert dont le halo est **clippé à
     * l'intérieur de la flèche**. Le centre est clair, les bords portent un liseré lumineux ;
     * aucun glow ne déborde de la silhouette.
     */
    fun arrowInto(c: Context): View = object : View(c) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private var arrowPath: Path? = null
        private var w = 0f
        private var h = 0f

        /** Même couleur, avec un alpha explicite : le halo reste dans la palette du projet. */
        private fun tone(color: Int, alpha: Int): Int =
            Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

        override fun onSizeChanged(width: Int, height: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(width, height, oldw, oldh)
            w = width.toFloat()
            h = height.toFloat()
            if (w <= 0f || h <= 0f) {
                arrowPath = null
                return
            }
            val cx = w / 2f
            val path = Path().apply {
                moveTo(cx - w * 0.34f, h * 0.38f)
                lineTo(cx, h * 0.92f)
                lineTo(cx + w * 0.34f, h * 0.38f)
                lineTo(cx + w * 0.16f, h * 0.38f)
                lineTo(cx + w * 0.16f, h * 0.08f)
                lineTo(cx - w * 0.16f, h * 0.08f)
                lineTo(cx - w * 0.16f, h * 0.38f)
                close()
            }
            arrowPath = path
            fill.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(T.BLOOM, T.ACCENT, T.BLOOM_DEEP_PRESSED),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            glow.shader = RadialGradient(
                cx, h * 0.60f, w * 0.74f,
                intArrayOf(
                    tone(T.ACCENT_HI, 110),
                    tone(T.BLOOM, 55),
                    tone(T.ACCENT, 0),
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        override fun onDraw(canvas: Canvas) {
            val path = arrowPath ?: return
            val save = canvas.save()
            // Tout le néon reste strictement à l'intérieur de la flèche.
            canvas.clipPath(path)
            canvas.drawPath(path, fill)
            canvas.drawRect(0f, 0f, w, h, glow)
            // Liseré lumineux intérieur : le stroke est clippé, seule la moitié interne reste.
            rim.strokeWidth = maxOf(2f, w * 0.085f)
            rim.color = tone(T.ACCENT_HI, 180)
            canvas.drawPath(path, rim)
            rim.strokeWidth = maxOf(1f, w * 0.03f)
            rim.color = tone(T.BLOOM, 120)
            canvas.drawPath(path, rim)
            canvas.restoreToCount(save)
        }
    }
    fun uf(v: Float): Float = v * scale

    /**
     * Bande collée au bord de l'écran : seuls les coins tournés vers le centre sont arrondis.
     * Le bord haut/bas de l'écran reste droit.
     */
    fun bar(color: Int, top: Float = 0f, bottom: Float = 0f): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadii = floatArrayOf(uf(top), uf(top), uf(top), uf(top), uf(bottom), uf(bottom), uf(bottom), uf(bottom))
    }

    fun round(color: Int, radius: Float, strokeColor: Int = 0, strokeWidth: Float = 0f): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            setCornerRadius(uf(radius))
            if (strokeWidth > 0) setStroke(u(strokeWidth), strokeColor)
        }

    fun pressable(base: Drawable, radius: Float, ripple: Int = T.RIPPLE): Drawable =
        RippleDrawable(ColorStateList.valueOf(ripple), base, round(SURFACE, radius))

    fun text(c: Context, s: CharSequence = "", size: Float = 18f, color: Int = TEXT, face: Typeface = REGULAR): TextView =
        TextView(c).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_PX, uf(size))
            setTextColor(color)
            typeface = face
            includeFontPadding = false
        }

    fun ellipsize(t: TextView, lines: Int = 1): TextView {
        t.maxLines = lines
        t.ellipsize = TextUtils.TruncateAt.END
        return t
    }

    fun vertical(c: Context, gravity: Int = Gravity.START): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setGravity(gravity)
    }

    fun horizontal(c: Context, gravity: Int = Gravity.CENTER_VERTICAL): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        setGravity(gravity)
    }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f,
           l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(u(l), u(t), u(r), u(b)) }

    fun flp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.MATCH_PARENT,
            gravity: Int = Gravity.NO_GRAVITY): FrameLayout.LayoutParams = FrameLayout.LayoutParams(w, h, gravity)

    const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun pad(v: View, all: Int): View {
        v.setPadding(u(all), u(all), u(all), u(all))
        return v
    }

    fun pad(v: View, h: Int, vert: Int): View {
        v.setPadding(u(h), u(vert), u(h), u(vert))
        return v
    }

    fun scroll(c: Context, child: View): ScrollView = ScrollView(c).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(child)
    }

    /**
     * Défilement **avec repère** : une barre fine à droite montre où l'on est et combien il reste.
     *
     * Sans elle, un contenu plus haut que l'écran ne se signale pas : on croit la page finie. Elle
     * disparaît quand tout tient, pour ne pas ajouter un décor inutile.
     */
    /** Cadre défilant dont la hauteur peut être plafonnée par le conteneur. */
    class MaxHeightFrameLayout(c: Context) : FrameLayout(c) {
        var maxHeight: Int = 0
            set(v) {
                if (field == v) return
                field = v
                requestLayout()
            }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (maxHeight > 0) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST))
            } else {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }
    }

    fun scrollBar(c: Context, child: View): MaxHeightFrameLayout {
        val scroll = scroll(c, child)
        val wrapper = MaxHeightFrameLayout(c)
        wrapper.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        val thumb = View(c)
        thumb.background = round(T.SCROLL_THUMB, 3f)
        val params = FrameLayout.LayoutParams(u(4), u(40), Gravity.END or Gravity.TOP).apply {
            rightMargin = u(4)
        }
        wrapper.addView(thumb, params)
        fun update() {
            val content = scroll.getChildAt(0)?.height ?: 0
            val viewport = scroll.height
            if (content <= viewport) {
                thumb.visibility = View.INVISIBLE
                return
            }
            thumb.visibility = View.VISIBLE
            val ratio = viewport.toFloat() / content.toFloat()
            val h = maxOf(u(40), (viewport * ratio).toInt())
            val maxTop = viewport - h
            val scrollable = content - viewport
            val top = if (scrollable <= 0) 0 else (maxTop * (scroll.scrollY.toFloat() / scrollable)).toInt()
            thumb.layoutParams = FrameLayout.LayoutParams(u(4), h, Gravity.END or Gravity.TOP).apply {
                rightMargin = u(4)
                topMargin = u(6) + top
            }
            thumb.requestLayout()
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> update() }
        scroll.post { update() }
        return wrapper
    }

    fun spacer(c: Context, w: Int = 0, h: Int = 0, weight: Float = 0f): View =
        View(c).apply { layoutParams = LinearLayout.LayoutParams(if (w == 0 && weight > 0) 0 else u(w), u(h), weight) }

    /**
     * Voile fixe du haut : un quad dégradé statique, dessiné une fois et composé par le GPU.
     * Une légère zone pleine (60 % de la hauteur) garantit le contraste des contrôles, puis
     * le fondu rejoint la photo. Aucun flou, aucune couche plein écran.
     */
    /**
     * Corps de la carte d'étape : contenu en haut, action en bas, numéro en filigrane.
     * La hauteur vaut max(minimumHeight, contenu + respiration + action), jamais une somme
     * implicite de FrameLayout (qui superpose et rogne).
     */
    class StepCardBody(c: Context) : FrameLayout(c) {
        var topContent: View? = null
        var bottomAction: View? = null
        var numeral: View? = null
        var gap: Int = 0

        init {
            clipChildren = false
            clipToPadding = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val exactWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
            val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            val content = topContent
            val action = bottomAction
            content?.measure(exactWidth, unbounded)
            action?.measure(exactWidth, unbounded)
            val contentH = content?.measuredHeight ?: 0
            val actionH = action?.measuredHeight ?: 0
            val desired = maxOf(minimumHeight, contentH + gap + actionH)
            setMeasuredDimension(width, desired)
            content?.measure(exactWidth, MeasureSpec.makeMeasureSpec(contentH, MeasureSpec.EXACTLY))
            action?.measure(exactWidth, MeasureSpec.makeMeasureSpec(actionH, MeasureSpec.EXACTLY))
            numeral?.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), unbounded)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l
            val h = b - t
            topContent?.layout(0, 0, w, topContent?.measuredHeight ?: 0)
            val action = bottomAction
            if (action != null) action.layout(0, h - action.measuredHeight, w, h)
            val num = numeral
            if (num != null) {
                val numW = num.measuredWidth
                num.layout(w - numW - u(2), -u(16), w - u(2), -u(16) + num.measuredHeight)
            }
        }
    }

    fun topScrim(c: Context): View = TopScrim(c, fromBottom = false)

    fun bottomScrim(c: Context): View = TopScrim(c, fromBottom = true)

    private class TopScrim(c: Context, private val fromBottom: Boolean) : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            paint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                if (fromBottom) intArrayOf(T.CLEAR, T.SCRIM_TOP) else intArrayOf(T.SCRIM_TOP, T.CLEAR),
                null,
                Shader.TileMode.CLAMP,
            )
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    fun divider(c: Context): View = View(c).apply {
        background = ColorDrawable(STROKE)
        layoutParams = LinearLayout.LayoutParams(MATCH, maxOf(1, u(1)))
    }

    enum class Style { PRIMARY, SECONDARY, DANGER, GHOST, COOL }

    /** Bouton arrondi avec icône facultative. */
    fun button(c: Context, label: String, style: Style = Style.SECONDARY, icon: Icon.Kind? = null,
               height: Int = 64, textSize: Float = 20f, onClick: (View) -> Unit): LinearLayout {
        val (bg, fg) = when (style) {
            // Aplat vert vif : l'encre blanche est volontairement plus claire que le vert.
            Style.PRIMARY -> BLOOM_DEEP to ON_BLOOM
            Style.SECONDARY -> SURFACE3 to TEXT
            Style.DANGER -> DANGER to SURFACE
            Style.GHOST -> Color.TRANSPARENT to TEXT2
            Style.COOL -> COOL to SURFACE
        }
        val row = horizontal(c, Gravity.CENTER)
        // Sans alignement sur les lignes de base, l'icône et le libellé sont réellement centrés
        // verticalement : un libellé ne se retrouve plus collé au bas d'une grande pastille.
        row.isBaselineAligned = false
        row.minimumHeight = u(height)
        row.setPadding(u(22), 0, u(22), 0)
        // Même pastille mécanique que le bouton Démarrer de la page : face galbée, chanfrein et
        // ombre jetée à gauche. Les boutons de la barre machine et ceux de la page se répondent.
        row.background = when (style) {
            Style.GHOST -> run {
                Focusable.states(row, height / 2f, normal = Color.TRANSPARENT, pressed = SURFACE3)
                RippleDrawable(
                    ColorStateList.valueOf(T.RIPPLE), row.background, round(SURFACE, height / 2f),
                )
            }
            Style.PRIMARY -> Pills.accentPill()
            Style.DANGER -> Pills.danger()
            Style.COOL -> Pills.cool()
            Style.SECONDARY -> Pills.secondary()
        }
        if (icon != null) {
            row.addView(Icon(c, icon, fg), LinearLayout.LayoutParams(u(textSize * 1.3f), u(textSize * 1.3f)).apply {
                if (label.isNotEmpty()) rightMargin = u(10)
            })
        }
        if (label.isNotEmpty()) row.addView(text(c, label, textSize, fg, MEDIUM))
        row.isClickable = true
        row.isFocusable = true
        // Le ring doit épouser le fond réel : les styles pleins utilisent le coin court,
        // les capsules et les fantômes sont entièrement arrondis.
        // Tous les boutons sont des pastilles : deux demi-cercles, jamais un rectangle
        // arrondi à côté d'une capsule.
        val ringRadius = height / 2f
        Knobs.rounded(row, ringRadius)
        // Micro-retour à l'appui : deux propriétés GPU, aucun redessin, aucune couche persistante.
        row.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.985f).scaleY(0.985f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
            }
            false
        }
        row.setOnClickListener { onClick(it) }
        return row
    }

    /**
     * Le chevron de navigation, un seul dessin pour toute l'application : barre supérieure et
     * pastilles de page. [flip] le tourne vers la gauche pour « précédent / retour ».
     */
    fun chevron(c: Context, color: Int = ACCENT, flip: Boolean = false): Icon =
        Icon(c, Icon.Kind.CHEVRON, color).apply { flipX = flip }

    /** Pastille ronde d'avancement : chevron blanc sur fond vert. */
    fun chevronPill(
        c: Context,
        size: Int = 72,
        flip: Boolean = false,
        description: String? = null,
        enabled: Boolean = true,
        glyph: Icon.Kind = Icon.Kind.CHEVRON,
        onClick: () -> Unit,
    ): FrameLayout {
        val ring = FrameLayout(c)
        ring.background = if (enabled) {
            round(BLOOM, 999f, BLOOM_BORDER, 1.5f)
        } else {
            round(SURFACE3, 999f)
        }
        ring.alpha = if (enabled) 1f else T.DISABLED_ALPHA
        val mark = Icon(c, glyph, if (enabled) ON_BLOOM else TEXT3).apply { flipX = flip }
        ring.addView(mark, FrameLayout.LayoutParams(u(size * 0.42f), u(size * 0.42f), Gravity.CENTER))
        // Inactive, la pastille reste cliquable : le clic explique ce qui manque au lieu de ne rien faire.
        ring.isClickable = true
        Knobs.rounded(ring, size / 2f)
        description?.let { ring.contentDescription = it }
        ring.setOnClickListener { onClick() }
        return ring
    }

    /** Anneau de focus et ripple pour les vues interactives historiques. */
    fun focusable(
        view: View,
        radius: Float,
        normal: Int = SURFACE,
        pressed: Int = SURFACE3,
        selected: Int? = null,
        focusStroke: Int = BRAND,
    ) {
        Focusable.states(view, radius, normal, pressed, selected, focusStroke)
        view.background = RippleDrawable(ColorStateList.valueOf(T.RIPPLE), view.background, round(SURFACE, radius))
        Knobs.rounded(view, radius)
    }

    fun setButtonEnabled(b: View, enabled: Boolean) {
        b.isEnabled = enabled
        b.alpha = if (enabled) 1f else T.DISABLED_ALPHA
    }

    /** Pastille d'information (icône + texte). */
    fun chip(c: Context, label: String, icon: Icon.Kind? = null, color: Int = TEXT2, bg: Int = SURFACE2, size: Float = 16f, flip: Boolean = false): LinearLayout {
        val row = horizontal(c, Gravity.CENTER_VERTICAL)
        row.setPadding(u(12), u(6), u(14), u(6))
        row.background = round(bg, 40f)
        if (icon != null) {
            val view = Icon(c, icon, color)
            view.flipX = flip
            row.addView(view, LinearLayout.LayoutParams(u(size * 1.2f), u(size * 1.2f)).apply { rightMargin = u(6) })
        }
        row.addView(text(c, label, size, color, MEDIUM))
        return row
    }

    fun chipText(chip: LinearLayout): TextView = chip.getChildAt(chip.childCount - 1) as TextView

    /** Puce sélectionnable (filtres, choix). */
    fun toggleChip(c: Context, label: String, selected: Boolean, onClick: () -> Unit): TextView {
        val t = text(c, label, 17f, if (selected) ON_BLOOM else TEXT, MEDIUM)
        t.setPadding(u(18), u(10), u(18), u(10))
        Focusable.states(t, 40f, normal = if (selected) BLOOM_DEEP else SURFACE2, pressed = SURFACE3, selected = BLOOM_DEEP)
        t.isSelected = selected
        t.isClickable = true
        t.setOnClickListener { onClick() }
        return t
    }

    fun card(c: Context, radius: Float = T.Radius.CARD, color: Int = SURFACE): LinearLayout = vertical(c).apply {
        background = round(color, radius)
        setPadding(u(20), u(18), u(20), u(18))
    }

    fun clock(ms: Long): String {
        val s = (ms + 999) / 1000
        return if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
        else String.format("%02d:%02d", s / 60, s % 60)
    }

    fun duration(seconds: Int): String = when {
        seconds < 60 -> "$seconds s"
        seconds % 60 == 0 -> "${seconds / 60} min"
        else -> "${seconds / 60} min ${seconds % 60} s"
    }

    /** Trois bandes seulement : froid -> bleu, tiède -> ambre, chaud -> rouge. */
    fun tempColor(c: Int): Int = when {
        c >= 90 -> DANGER
        c >= 40 -> WARN
        else -> COOL
    }

    /** Couleur de repli stable pour une vignette de recette sans photo. */
    fun placeholderColors(seed: String): IntArray {
        val palette = T.RECIPE_PLACEHOLDERS
        val i = Math.abs(seed.hashCode()) % palette.size
        val a = palette[i]
        val b = palette[(i + 3) % palette.size]
        return intArrayOf(a, b)
    }

    fun initials(title: String): String {
        val words = title.split(' ', '-', '\'').filter { it.length > 2 }
        return words.take(2).joinToString("") { it.first().uppercaseChar().toString() }.ifEmpty { title.take(1).uppercase() }
    }

    fun gradient(colors: IntArray, radius: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { setCornerRadius(uf(radius)) }

    /**
     * Voile posé sous un texte en surimpression de photo : noir à 70 % en bas, transparent en haut.
     * Le titre et les métadonnées des recettes s'y lisent sur n'importe quelle image.
     */
    fun bottomScrim(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.BOTTOM_TOP,
        intArrayOf(T.SCRIM_START, T.SCRIM_MID, T.SCRIM_END),
    )

}
