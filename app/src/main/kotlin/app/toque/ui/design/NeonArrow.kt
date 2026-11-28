package app.toque.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import app.toque.ui.Ui

/**
 * Flèche d'ingrédient du programme Pétrir.
 *
 * Un dégradé vert profond, un filet néon vert clair qui détache les bords de la face,
 * et un halo qui suit le contour de la flèche — jamais un cercle. Le dessin est
 * statique : seul un léger flottement est animé par l'écran, sans repeinture par image.
 */
class NeonArrow(c: Context) : View(c) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var faceShader: LinearGradient? = null
    private var shaderHeight = -1f

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val top = Ui.uf(7f)
        val tip = h - Ui.uf(5f)
        val headTop = h * 0.60f
        val headW = Ui.uf(76f)
        val shaftW = Ui.uf(32f)

        path.reset()
        // Hampe à sommet arrondi, tête droite : propre, sans gondole.
        path.moveTo(cx - shaftW / 2f, top + shaftW / 2f)
        path.cubicTo(
            cx - shaftW / 2f, top,
            cx + shaftW / 2f, top,
            cx + shaftW / 2f, top + shaftW / 2f,
        )
        path.lineTo(cx + shaftW / 2f, headTop)
        path.lineTo(cx + headW / 2f, headTop)
        path.lineTo(cx, tip)
        path.lineTo(cx - headW / 2f, headTop)
        path.lineTo(cx - shaftW / 2f, headTop)
        path.close()

        // Halo de contour, pas un disque : trois traits doux suivent la flèche.
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = T.ACCENT_HI
        paint.alpha = 20
        paint.strokeWidth = Ui.uf(14f)
        canvas.drawPath(path, paint)
        paint.alpha = 42
        paint.strokeWidth = Ui.uf(7f)
        canvas.drawPath(path, paint)

        // Face : dégradé vert clair vers vert profond.
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        if (faceShader == null || shaderHeight != h) {
            faceShader = LinearGradient(
                cx, top, cx, tip,
                intArrayOf(T.ACCENT_HI, T.ACCENT, T.BLOOM_DEEP),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            shaderHeight = h
        }
        paint.shader = faceShader
        canvas.drawPath(path, paint)
        paint.shader = null

        // Filet néon : les bords se détachent de l'intérieur.
        paint.style = Paint.Style.STROKE
        paint.color = T.ACCENT_HI
        paint.alpha = 215
        paint.strokeWidth = Ui.uf(1.8f)
        canvas.drawPath(path, paint)
    }
}
