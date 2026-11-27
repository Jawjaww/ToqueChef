package app.toque.ui.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import app.toque.ui.Ui

/**
 * Flèche d'ingrédient du programme Pétrir.
 *
 * Forme volontairement simple : hampe droite, tête triangulaire nette, un seul aplat
 * vert. Pas de halo, pas d'ombre, pas de dégradé : le décor du bol reste lisible et
 * le dessin ne coûte rien à chaque image.
 */
class NeonArrow(c: Context) : View(c) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val top = Ui.uf(6f)
        val tip = h - Ui.uf(4f)
        val headTop = h * 0.60f
        val headW = Ui.uf(72f)
        val shaftW = Ui.uf(32f)

        path.reset()
        path.moveTo(cx - shaftW / 2f, top)
        path.lineTo(cx + shaftW / 2f, top)
        path.lineTo(cx + shaftW / 2f, headTop)
        path.lineTo(cx + headW / 2f, headTop)
        path.lineTo(cx, tip)
        path.lineTo(cx - headW / 2f, headTop)
        path.lineTo(cx - shaftW / 2f, headTop)
        path.close()

        paint.style = Paint.Style.FILL
        paint.color = T.ACCENT
        canvas.drawPath(path, paint)
    }
}
