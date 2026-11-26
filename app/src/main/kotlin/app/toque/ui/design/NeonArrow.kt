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
        val top = Ui.uf(7f) + phase * Ui.uf(2f)
        val tip = h - Ui.uf(6f)
        val headH = Ui.uf(34f)
        val headBase = tip - headH
        val headW = Ui.uf(66f)
        // Hampe effilée et incurvée : large en haut, plus étroite avant la pointe.
        val shaftTop = Ui.uf(32f)
        val shaftBottom = Ui.uf(14f)
        val leftTop = cx - shaftTop / 2f
        val rightTop = cx + shaftTop / 2f
        val leftBottom = cx - shaftBottom / 2f
        val rightBottom = cx + shaftBottom / 2f
        val leftHead = cx - headW / 2f
        val rightHead = cx + headW / 2f

        path.reset()
        path.moveTo(leftTop, top)
        // Bord supérieur légèrement bombé.
        path.quadTo(cx, top + Ui.uf(2f), rightTop, top)
        // Flanc droit : une courbe douce, pas une parallèle.
        path.cubicTo(
            rightTop + Ui.uf(3f), top + Ui.uf(26f),
            rightBottom + Ui.uf(3f), headBase - Ui.uf(20f),
            rightBottom, headBase,
        )
        path.lineTo(rightHead, headBase)
        // Pointe galbée, plus fine qu'une pointe de triangle sec.
        path.cubicTo(
            rightHead - Ui.uf(8f), headBase + Ui.uf(10f),
            cx + Ui.uf(7f), tip - Ui.uf(9f),
            cx, tip,
        )
        path.cubicTo(
            cx - Ui.uf(7f), tip - Ui.uf(9f),
            leftHead + Ui.uf(8f), headBase + Ui.uf(10f),
            leftHead, headBase,
        )
        path.lineTo(leftBottom, headBase)
        // Flanc gauche, symétrique.
        path.cubicTo(
            leftBottom - Ui.uf(3f), headBase - Ui.uf(20f),
            leftTop - Ui.uf(3f), top + Ui.uf(26f),
            leftTop, top,
        )
        path.close()

        // Halo extérieur très doux, puis liseré plus dense : le néon reste une lumière,
        // pas un contour épais.
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = T.ACCENT_HI
        paint.alpha = (22 + 12 * phase).toInt()
        paint.strokeWidth = Ui.uf(14f)
        canvas.drawPath(path, paint)
        paint.alpha = (45 + 20 * phase).toInt()
        paint.strokeWidth = Ui.uf(6f)
        canvas.drawPath(path, paint)
        paint.color = T.ACCENT
        paint.alpha = (150 + 45 * phase).toInt()
        paint.strokeWidth = Ui.uf(2.4f)
        canvas.drawPath(path, paint)

        // Face lumineuse : le vert monte vers le haut.
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = LinearGradient(
            cx, top, cx, tip,
            intArrayOf(T.ACCENT_HI, T.ACCENT_HI, T.ACCENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(path, paint)
        paint.shader = null

        // Éclat diffus autour de la pointe.
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, tip - headH / 2f, Ui.uf(28f),
            intArrayOf(T.ACCENT_HI, T.ACCENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        paint.alpha = (28 + 14 * phase).toInt()
        canvas.drawCircle(cx, tip - headH / 2f, Ui.uf(28f), paint)
        paint.shader = null
    }
}
