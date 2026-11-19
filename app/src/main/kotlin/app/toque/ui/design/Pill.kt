package app.toque.ui.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import app.toque.ui.Ui

/**
 * Fond de pastille, partagé par le bouton Démarrer de la page et par les boutons de la barre
 * machine (Pause, Stop, OK) : une seule famille.
 *
 * Motif volontairement minimal et mécanique : une face au dégradé doux, éclairée par le haut, et
 * un liseré fin qui la pose sur le fond. Pas d'ombre portée — empilée, elle se lisait comme
 * plusieurs ombres et décollait le bouton ; pas d'effet de verre non plus, qui faisait perdre la
 * lecture d'un bouton. Deux tracés par image.
 */
class PillBackground(
    private val faceTop: Int,
    private val faceBottom: Int,
    private val border: Int,
    private val focusColour: Int = T.BRAND,
    /** Rayon des coins en unités ; négatif = pastille entièrement arrondie. */
    private val corner: Float = -1f,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var pressed = false
    private var focused = false

    override fun isStateful(): Boolean = true

    override fun onStateChange(state: IntArray): Boolean {
        pressed = state.contains(android.R.attr.state_pressed)
        focused = state.contains(android.R.attr.state_focused)
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        val inset = Ui.uf(1f)
        rect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset,
        )
        if (rect.width() <= 0f || rect.height() <= 0f) return
        val radius = if (corner >= 0f) Ui.uf(corner) else rect.height() / 2f

        // Face : lumière en haut, teinte qui s'enfonce doucement. Enfoncée à l'appui.
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (pressed) intArrayOf(faceBottom, faceBottom) else intArrayOf(faceTop, faceBottom),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // Liseré : c'est lui qui pose la pastille sur le fond, sans ombre ni halo.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = Ui.uf(1.2f)
        paint.color = border
        val half = paint.strokeWidth / 2f
        canvas.drawRoundRect(
            rect.left + half, rect.top + half, rect.right - half, rect.bottom - half,
            radius, radius, paint,
        )

        if (focused) {
            // Le liseré est rentré de 3 unités : posé sur le bord, il tombait à moitié hors de la
            // face et disparaissait sur le fond clair — invisible sur une pastille verte.
            paint.strokeWidth = Ui.uf(2.4f)
            paint.color = focusColour
            val gap = Ui.uf(3f)
            canvas.drawRoundRect(
                rect.left + gap, rect.top + gap, rect.right - gap, rect.bottom - gap,
                radius - gap, radius - gap, paint,
            )
        }
    }

    override fun setAlpha(a: Int) {
        paint.alpha = a
        invalidateSelf()
    }

    override fun setColorFilter(cf: ColorFilter?) {
        paint.colorFilter = cf
        invalidateSelf()
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Pastilles prêtes à l'emploi, une par style. Les couleurs restent dans ce paquet. */
object Pills {
    /**
     * Démarrer : même famille que la face des molettes et des commandes — un gris chaud, éclairé
     * par le haut. Le bouton ne se distingue que par son encre orange.
     */
    fun primary(): PillBackground = PillBackground(
        faceTop = 0xFFFFFFFF.toInt(),
        faceBottom = 0xFFFFFFFF.toInt(),
        border = 0xFFDCE4DA.toInt(),
    )

    /** Action principale : fond vert, encre blanche. */
    fun accent(): PillBackground = PillBackground(
        // Le couple validé par le test de contraste : blanc sur ce dégradé tient 3,5:1.
        faceTop = app.toque.core.design.Palette.START_TOP,
        faceBottom = app.toque.core.design.Palette.START_BOTTOM,
        border = app.toque.core.design.Palette.START_BOTTOM,
        corner = T.CORNER_SHARP,
    )

    /** Même action principale, mais en capsule : coins entièrement arrondis. */
    fun accentPill(): PillBackground = PillBackground(
        faceTop = app.toque.core.design.Palette.START_TOP,
        faceBottom = app.toque.core.design.Palette.START_BOTTOM,
        border = app.toque.core.design.Palette.START_BOTTOM,
        corner = -1f,
    )

    /**
     * Action principale ronde : même face verte, mais anneau de focus **clair**. Sur le vert, le
     * liseré vert par défaut disparaîtrait ; le blanc garde le focus lisible au pourtour du disque.
     */
    fun accentCircle(): PillBackground = PillBackground(
        faceTop = app.toque.core.design.Palette.START_TOP,
        faceBottom = app.toque.core.design.Palette.START_BOTTOM,
        border = app.toque.core.design.Palette.START_BOTTOM,
        focusColour = T.SURFACE,
        corner = -1f,
    )

    fun secondary(): PillBackground = PillBackground(
        faceTop = 0xFFFFFFFF.toInt(),
        faceBottom = 0xFFFFFFFF.toInt(),
        border = 0xFFDCE4DA.toInt(),
    )

    fun danger(): PillBackground = PillBackground(
        faceTop = 0xFFC4473C.toInt(),
        faceBottom = 0xFF96302A.toInt(),
        border = 0xFF7E241C.toInt(),
    )

    fun cool(): PillBackground = PillBackground(
        faceTop = 0xFF2E7C9A.toInt(),
        faceBottom = 0xFF1A5070.toInt(),
        border = 0xFF14455C.toInt(),
    )
}
