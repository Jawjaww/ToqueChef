package app.toque.ui.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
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
    /** Filet lumineux intérieur, en ARGB ; 0 = pas de néon. */
    private val neon: Int = 0,
    /** Contour en relief : coque extérieure dégradée, face intérieure plus petite. */
    private val bevel: Boolean = false,
    private val shellTop: Int = 0,
    private val shellBottom: Int = 0,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val faceRect = RectF()
    private var pressed = false
    private var faceShader: Shader? = null
    private var neonShader: Shader? = null
    private var shellShader: Shader? = null
    private var highlightShader: Shader? = null

    override fun isStateful(): Boolean = true

    override fun onStateChange(state: IntArray): Boolean {
        pressed = state.contains(android.R.attr.state_pressed)
        faceShader = null
        invalidateSelf()
        return true
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        super.onBoundsChange(bounds)
        faceShader = null
        neonShader = null
        shellShader = null
        highlightShader = null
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

        if (bevel) {
            // Coque : le contour est une vraie pièce, plus claire en haut et plus dense en bas.
            if (shellShader == null) {
                shellShader = LinearGradient(
                    rect.left, rect.top, rect.left, rect.bottom,
                    intArrayOf(shellTop, shellBottom),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            paint.style = Paint.Style.FILL
            paint.alpha = 255
            paint.shader = shellShader
            canvas.drawRoundRect(rect, radius, radius, paint)

            // Face : elle est plus petite que la coque, donc le contour reste visible tout autour.
            val faceInset = Ui.uf(3.2f)
            faceRect.set(
                rect.left + faceInset,
                rect.top + faceInset,
                rect.right - faceInset,
                rect.bottom - faceInset,
            )
            val faceRadius = (radius - faceInset).coerceAtLeast(0f)
            if (faceShader == null) {
                faceShader = LinearGradient(
                    faceRect.left, faceRect.top, faceRect.left, faceRect.bottom,
                    if (pressed) intArrayOf(faceBottom, faceBottom) else intArrayOf(faceTop, faceBottom),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            paint.shader = faceShader
            canvas.drawRoundRect(faceRect, faceRadius, faceRadius, paint)

            // Arête supérieure éclairée : le petit trait qui donne le relief, sans flou.
            if (highlightShader == null) {
                val top = Color.argb(120, Color.red(T.ACCENT_HI), Color.green(T.ACCENT_HI), Color.blue(T.ACCENT_HI))
                highlightShader = LinearGradient(
                    faceRect.left, faceRect.top, faceRect.left, faceRect.bottom,
                    intArrayOf(top, Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            paint.shader = highlightShader
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = Ui.uf(1f)
            canvas.drawRoundRect(faceRect, faceRadius, faceRadius, paint)
            paint.shader = null
            return
        }

        // Face : lumière en haut, teinte qui s'enfonce doucement. Le shader est mis en cache :
        // aucun dégradé n'est recréé à chaque image.
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        if (faceShader == null) {
            faceShader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                if (pressed) intArrayOf(faceBottom, faceBottom) else intArrayOf(faceTop, faceBottom),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        paint.shader = faceShader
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

        // Filet néon à l'intérieur du liseré : plus lumineux en haut, fondu vers le bas.
        // Un seul trait, aucun flou, aucun halo CPU ; le dégradé est mis en cache.
        if (neon != 0) {
            if (neonShader == null) {
                val top = Color.argb(215, Color.red(neon), Color.green(neon), Color.blue(neon))
                val bottom = Color.argb(38, Color.red(neon), Color.green(neon), Color.blue(neon))
                neonShader = LinearGradient(
                    rect.left, rect.top, rect.left, rect.bottom,
                    intArrayOf(top, bottom),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            val neonInset = Ui.uf(2.2f)
            val neonRadius = (radius - neonInset).coerceAtLeast(0f)
            paint.shader = neonShader
            paint.strokeWidth = Ui.uf(1.8f)
            canvas.drawRoundRect(
                rect.left + neonInset,
                rect.top + neonInset,
                rect.right - neonInset,
                rect.bottom - neonInset,
                neonRadius,
                neonRadius,
                paint,
            )
            paint.shader = null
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

    override fun getOutline(outline: Outline) {
        val radius = if (corner >= 0f) Ui.uf(corner) else bounds.height() / 2f
        outline.setRoundRect(bounds, radius)
    }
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

    /** Action principale avec libellé : vert vif profond, encre blanche. */
    fun accent(): PillBackground = PillBackground(
        faceTop = app.toque.core.design.Palette.CTA_TOP_LIGHT,
        faceBottom = app.toque.core.design.Palette.CTA_BOTTOM_DEEP,
        border = app.toque.core.design.Palette.BLOOM_BORDER,
        corner = T.CORNER_SHARP,
        bevel = true,
        shellTop = T.ACCENT_HI,
        shellBottom = app.toque.core.design.Palette.BEVEL_BOTTOM,
    )

    /** Même action principale, mais en capsule : coins entièrement arrondis. */
    fun accentPill(): PillBackground = PillBackground(
        faceTop = app.toque.core.design.Palette.CTA_TOP_LIGHT,
        faceBottom = app.toque.core.design.Palette.CTA_BOTTOM_DEEP,
        border = app.toque.core.design.Palette.BLOOM_BORDER,
        corner = -1f,
        bevel = true,
        shellTop = T.ACCENT_HI,
        shellBottom = app.toque.core.design.Palette.BEVEL_BOTTOM,
    )

    /**
     * Pastille de lecture (icône seule) : vert vif D/H, plus lumineux que les boutons qui
     * portent un texte. Le liseré de focus est l'encre profonde.
     */
    fun accentCircle(): PillBackground = PillBackground(
        faceTop = app.toque.core.design.Palette.START_TOP,
        faceBottom = app.toque.core.design.Palette.START_BOTTOM,
        border = app.toque.core.design.Palette.BLOOM_BORDER,
        focusColour = T.ON_BLOOM,
        corner = -1f,
        bevel = true,
        shellTop = T.ACCENT_HI,
        shellBottom = app.toque.core.design.Palette.BLOOM_DEEP_PRESSED,
    )

    /** Bouton d'accueil de la barre : même famille, coins courts. */
    fun home(): PillBackground = PillBackground(
        faceTop = app.toque.core.design.Palette.START_TOP,
        faceBottom = app.toque.core.design.Palette.START_BOTTOM,
        border = app.toque.core.design.Palette.BLOOM_BORDER,
        corner = 8f,
        bevel = true,
        shellTop = T.ACCENT_HI,
        shellBottom = app.toque.core.design.Palette.BEVEL_BOTTOM,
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
