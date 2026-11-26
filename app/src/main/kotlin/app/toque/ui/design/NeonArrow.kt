package app.toque.ui.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.DecelerateInterpolator
import app.toque.ui.Ui

/**
 * Flèche d'ingrédient du programme Pétrir.
 *
 * Forme reprise de l'illustration fournie : hampe épaisse à sommet rond, grande tête
 * galbée. Aucun liseré blanc : la flèche est verte, avec un halo néon très doux.
 */
class NeonArrow(c: Context) : View(c) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f

    init {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1600
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val top = Ui.uf(6f) + phase * Ui.uf(2f)
        val tip = h - Ui.uf(4f)
        val headTop = h * 0.60f
        val headW = Ui.uf(76f)
        val shaftW = Ui.uf(32f)
        val shaftTop = top + shaftW / 2f

        path.reset()
        // Hampe à sommet en demi-cercle.
        path.moveTo(cx - shaftW / 2f, shaftTop)
        path.cubicTo(
            cx - shaftW / 2f, top,
            cx + shaftW / 2f, top,
            cx + shaftW / 2f, shaftTop,
        )
        path.lineTo(cx + shaftW / 2f, headTop)
        path.lineTo(cx + headW / 2f, headTop)
        // Tête galbée, épaules et pointe arrondies.
        path.cubicTo(
            cx + headW / 2f, headTop + Ui.uf(18f),
            cx + Ui.uf(20f), tip - Ui.uf(18f),
            cx, tip,
        )
        path.cubicTo(
            cx - Ui.uf(20f), tip - Ui.uf(18f),
            cx - headW / 2f, headTop + Ui.uf(18f),
            cx - headW / 2f, headTop,
        )
        path.lineTo(cx - shaftW / 2f, headTop)
        path.close()

        // Halo extérieur, puis corps vert. Pas de trait blanc.
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = T.ACCENT_HI
        paint.alpha = (22 + 10 * phase).toInt()
        paint.strokeWidth = Ui.uf(16f)
        canvas.drawPath(path, paint)
        paint.alpha = (42 + 18 * phase).toInt()
        paint.strokeWidth = Ui.uf(7f)
        canvas.drawPath(path, paint)
        paint.color = T.ACCENT
        paint.alpha = (145 + 40 * phase).toInt()
        paint.strokeWidth = Ui.uf(2f)
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = LinearGradient(
            cx, top, cx, tip,
            intArrayOf(T.ACCENT_HI, T.ACCENT_HI, T.ACCENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        // Éclat diffus autour de la tête, sans cœur blanc.
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, headTop + Ui.uf(12f), Ui.uf(38f),
            intArrayOf(T.ACCENT_HI, T.ACCENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        paint.alpha = (26 + 12 * phase).toInt()
        canvas.drawCircle(cx, headTop + Ui.uf(12f), Ui.uf(38f), paint)
        paint.shader = null
    }
}
