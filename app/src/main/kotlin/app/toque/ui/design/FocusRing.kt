package app.toque.ui.design

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import app.toque.ui.Ui

/**
 * Langage de focus unique de l'application.
 *
 * Le ring est dessiné par un overlay au-dessus de tout l'écran : il ne dépend pas du fond de la
 * vue, ne déplace rien et ne peut pas être rogné par un conteneur. Un seul contour BRAND suit
 * la forme de l'élément ; un halo clair d'arrivée s'élargit puis s'efface, ce qui rend le focus
 * lisible sur un fond vert ou photographique sans ajouter une seconde bordure dure. L'édition
 * ajoute une pastille statique.
 */
object FocusRing {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val shapePath = Path()
    private val shape = RectF()

    /** Rayon à utiliser pour le contour : cercle, arrondi fourni par la vue, sinon repli sobre. */
    fun radiusOf(view: View, bounds: RectF): Float {
        app.toque.ui.Knobs.radiusOf(view)?.let { return it }
        if (view.width > 0 && kotlin.math.abs(view.width - view.height) <= Ui.u(2)) {
            return minOf(bounds.width(), bounds.height()) / 2f
        }
        return Ui.uf(8f)
    }

    private fun drawRound(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float, paint: Paint) {
        if (right <= left || bottom <= top) return
        val r = minOf(radius, minOf(right - left, bottom - top) / 2f)
        shape.set(left, top, right, bottom)
        shapePath.reset()
        shapePath.addRoundRect(shape, r, r, Path.Direction.CW)
        canvas.drawPath(shapePath, paint)
    }

    /**
     * Même trait que [drawRound], mais en ellipse : le contour épouse un bouton large et court
     * au lieu d'un rectangle arrondi qui déborde de la pastille.
     */
    private fun drawShape(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float,
                          radius: Float, elliptical: Boolean, ellipse: Float, paint: Paint) {
        if (!elliptical) {
            drawRound(canvas, left, top, right, bottom, radius, paint)
            return
        }
        if (right <= left || bottom <= top) return
        // L'ellipse garde le rapport hauteur/largeur de la pastille (celle-ci est plus
        // large que l'ouverture du contour, qui reste sinon un rond autour du texte).
        val boxW = right - left
        val boxH = bottom - top
        val ratio = if (ellipse > 0f) ellipse else minOf(1f, boxH / boxW)
        val w = boxW
        val h = w * ratio
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        shape.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        shapePath.reset()
        shapePath.addOval(shape, Path.Direction.CW)
        canvas.drawPath(shapePath, paint)
    }

    fun draw(canvas: Canvas, bounds: RectF, radius: Float, editing: Boolean, pulse: Float,
             elliptical: Boolean = false, ellipse: Float = 0f) {
        val p = pulse.coerceIn(0f, 1f)
        val fade = 1f - p
        // Halos permanents, très doux : le vert se voit sur les fonds clairs, le clair se voit
        // sur un bouton ou un fond vert. Aucune arête dure, aucune seconde bordure.
        ring.color = T.BRAND
        ring.alpha = 42
        ring.strokeWidth = Ui.uf(7f)
        drawShape(canvas, bounds.left - Ui.uf(5f), bounds.top - Ui.uf(5f),
            bounds.right + Ui.uf(5f), bounds.bottom + Ui.uf(5f), radius + Ui.uf(5f), elliptical, ellipse, ring)
        ring.color = T.SURFACE
        ring.alpha = 50
        ring.strokeWidth = Ui.uf(4f)
        drawShape(canvas, bounds.left - Ui.uf(3f), bounds.top - Ui.uf(3f),
            bounds.right + Ui.uf(3f), bounds.bottom + Ui.uf(3f), radius + Ui.uf(3f), elliptical, ellipse, ring)
        ring.alpha = 255
        // Halo d'arrivée : un souffle clair qui s'élargit et s'efface, jamais une seconde
        // bordure dure. Il se voit sur un fond vert, sombre ou photographique.
        if (fade > 0.01f) {
            ring.color = T.SURFACE
            ring.alpha = (140f * fade).toInt()
            ring.strokeWidth = Ui.uf(3f + 8f * p)
            val grow = Ui.uf(3f + 8f * p)
            drawShape(canvas, bounds.left - grow, bounds.top - grow,
                bounds.right + grow, bounds.bottom + grow, radius + grow, elliptical, ellipse, ring)
        }
        // Un seul contour, à l'extérieur de l'élément : sa forme suit la vue, et il ne crée
        // pas de double bordure blanche sur les cartes. Son épaisseur pulse légèrement à
        // l'arrivée du focus, puis se stabilise.
        ring.color = T.BRAND
        ring.alpha = 255
        ring.strokeWidth = Ui.uf(2.5f + 3f * fade)
        val outset = Ui.uf(2f)
        drawShape(canvas, bounds.left - outset, bounds.top - outset,
            bounds.right + outset, bounds.bottom + outset, radius + outset, elliptical, ellipse, ring)
        ring.alpha = 255
        if (!editing) return
        // Pastille d'édition, visible sur le contour et son halo. Aucune animation.
        val w = Ui.uf(46f)
        val h = Ui.uf(24f)
        var right = bounds.right
        var top = bounds.top - h - Ui.uf(4f)
        if (top < 0f) top = bounds.top + Ui.uf(4f)
        var left = right - w
        if (left < 0f) {
            left = Ui.uf(2f)
            right = left + w
        }
        val b = RectF(left, top, right, top + h)
        badge.color = T.BRAND
        drawRound(canvas, b.left, b.top, b.right, b.bottom, h / 2f, badge)
        ring.color = T.SURFACE
        ring.strokeWidth = Ui.uf(1.5f)
        drawRound(canvas, b.left, b.top, b.right, b.bottom, h / 2f, ring)
        glyph.color = T.SURFACE
        glyph.strokeWidth = Ui.uf(2f)
        path.reset()
        val cy = b.centerY()
        val leftX = b.left + Ui.uf(12f)
        val rightX = b.right - Ui.uf(12f)
        path.moveTo(leftX, cy - Ui.uf(6f))
        path.lineTo(leftX - Ui.uf(5f), cy)
        path.lineTo(leftX, cy + Ui.uf(6f))
        path.moveTo(rightX, cy - Ui.uf(6f))
        path.lineTo(rightX + Ui.uf(5f), cy)
        path.lineTo(rightX, cy + Ui.uf(6f))
        canvas.drawPath(path, glyph)
    }
}
