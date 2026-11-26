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
 * Une flèche longue, fine, avec un halo néon très doux : assez technologique pour accompagner
 * le bol inox, sans le côté « gamer » d'un néon saturé. Le halo respire lentement ; la flèche
 * elle-même est animée verticalement par l'écran.
 */
class NeonArrow(c: Context) : View(c) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f

    init {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500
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
        val top = Ui.uf(8f) + phase * Ui.uf(4f)
        val bottom = h - Ui.uf(10f)
        val headH = Ui.uf(42f)
        val headW = Ui.uf(34f)
        val shaft = Ui.uf(8f)

        path.reset()
        path.moveTo(cx - shaft / 2f, top)
        path.lineTo(cx + shaft / 2f, top)
        path.lineTo(cx + shaft / 2f, bottom - headH)
        path.lineTo(cx + headW / 2f, bottom - headH)
        path.lineTo(cx, bottom)
        path.lineTo(cx - headW / 2f, bottom - headH)
        path.lineTo(cx - shaft / 2f, bottom - headH)
        path.close()

        // Halo extérieur très doux, puis liseré plus dense : le néon reste une lumière,
        // pas un contour épais.
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = T.ACCENT_HI
        paint.alpha = (22 + 12 * phase).toInt()
        paint.strokeWidth = Ui.uf(17f)
        canvas.drawPath(path, paint)
        paint.alpha = (45 + 20 * phase).toInt()
        paint.strokeWidth = Ui.uf(8f)
        canvas.drawPath(path, paint)
        paint.color = T.ACCENT
        paint.alpha = (150 + 45 * phase).toInt()
        paint.strokeWidth = Ui.uf(2.4f)
        canvas.drawPath(path, paint)

        // Face lumineuse : le vert monte vers le haut, le blanc reste au centre.
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = LinearGradient(
            cx, top, cx, bottom,
            intArrayOf(T.ACCENT_HI, T.ACCENT_HI, T.ACCENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        // Cœur clair, fin : c'est lui qui donne l'impression de flux.
        paint.style = Paint.Style.STROKE
        paint.color = T.ON_BLOOM
        paint.alpha = 210
        paint.strokeWidth = Ui.uf(1.5f)
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, top + Ui.uf(6f), cx, bottom - headH - Ui.uf(3f), paint)

        // Éclat diffus autour de la pointe.
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, bottom - headH / 2f, Ui.uf(28f),
            intArrayOf(T.ACCENT_HI, T.ACCENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        paint.alpha = (28 + 14 * phase).toInt()
        canvas.drawCircle(cx, bottom - headH / 2f, Ui.uf(28f), paint)
        paint.shader = null
    }
}
