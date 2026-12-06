package app.toquechef.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import app.toquechef.ui.design.T

/** Icônes vectorielles dessinées au trait (grille 24×24), sans fichier de ressources. */
class Icon(private val context: Context, var kind: Kind, color: Int) : View(context) {
    enum class Kind {
        BACK, SEARCH, PLAY, PAUSE, STOP, THERMO, SPEED, CLOCK, REVERSE, SCALE, BOOK, STAR, STAR_FILLED,
        SETTINGS, PLUS, MINUS, CHECK, CLOSE, KNEAD, STEAM, FLAME, BOLT, SYNC, LID, WARNING, HOME, WHISK, EGG,
        CHEVRON, LINK, INFO, POT, TIMER, BLADE, MENU, FILTER, CHEF_HAT, WRENCH, EGG_MOLLET, EGG_COQUE, PIZZA, NAPOLI,
    }

    var color: Int = color
        set(v) {
            field = v
            stroke.color = v
            fill.color = v
            invalidate()
        }

    /**
     * Miroir horizontal. Le sens inverse de rotation n'est pas un autre symbole : c'est le même,
     * retourné. Un pictogramme différent obligeait à réapprendre le dessin d'un état à l'autre.
     */
    fun setShadow(radius: Float, dx: Float, dy: Float, color: Int) {
        stroke.setShadowLayer(radius, dx, dy, color)
        fill.setShadowLayer(radius, dx, dy, color)
        invalidate()
    }

    var flipX: Boolean = false
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }

    /**
     * Barre diagonale tracée par-dessus le pictogramme : l'état « arrêt / interdit » sans dessiner
     * un second vecteur. Une seule ligne, tracée dans le [onDraw] existant : rien n'est alloué
     * de plus ni pré-dessiné.
     */
    var slash: Boolean = false
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }
    // Halo du « barré » : tracé une seule fois, réutilisé à chaque redraw.
    private val slashHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        this.color = T.SLASH_HALO
    }
    private val path = Path()
    private val rect = RectF()

    fun set(k: Kind) {
        if (k != kind) {
            kind = k
            invalidate()
        }
    }

    private fun vectorFor(k: Kind): android.graphics.drawable.Drawable? = vectors.getOrPut(k) {
        val id = VECTOR_IDS[k] ?: return@getOrPut null
        @Suppress("DEPRECATION")
        context.resources.getDrawable(id)?.mutate()
    }

    private val vectors = HashMap<Kind, android.graphics.drawable.Drawable?>()

    override fun onDraw(canvas: Canvas) {
        val vector = vectorFor(kind)
        if (vector != null) {
            // Les dessins fournis gardent leurs couleurs (blanc compris) : on ne les teinte pas.
            if (kind !in KEEP_COLOURS) {
                @Suppress("DEPRECATION")
                vector.setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
            }
            vector.setBounds(0, 0, width, height)
            if (flipX) {
                canvas.save()
                canvas.scale(-1f, 1f, width / 2f, height / 2f)
                vector.draw(canvas)
                canvas.restore()
            } else {
                vector.draw(canvas)
            }
            if (slash) drawSlash(canvas)
            return
        }
        val s = minOf(width, height) / 24f
        if (s <= 0f) return
        canvas.save()
        canvas.translate((width - 24 * s) / 2f, (height - 24 * s) / 2f)
        canvas.scale(s, s)
        if (flipX) canvas.scale(-1f, 1f, 12f, 12f)
        // Épaisseur arrondie au pixel entier : un trait de 2,5 px est flou, un trait de 2 px ne
        // l'est pas. C'est ce qui donnait cet aspect « zoomé » sur les petites tailles.
        val px = maxOf(1f, Math.round(2f * s).toFloat())
        stroke.strokeWidth = px / s
        val p = path
        p.reset()
        when (kind) {
            Kind.BACK -> {
                // Même chevron que CHEVRON, mais tourné vers la gauche : une seule flèche dans l'app.
                p.moveTo(15f, 5f); p.lineTo(8f, 12f); p.lineTo(15f, 19f)
                canvas.drawPath(p, stroke)
            }
            Kind.CHEVRON -> { p.moveTo(9f, 5f); p.lineTo(16f, 12f); p.lineTo(9f, 19f); canvas.drawPath(p, stroke) }
            Kind.SEARCH -> { canvas.drawCircle(10.5f, 10.5f, 6.5f, stroke); canvas.drawLine(15.5f, 15.5f, 20.5f, 20.5f, stroke) }
            Kind.PLAY -> { p.moveTo(7f, 4.5f); p.lineTo(19.5f, 12f); p.lineTo(7f, 19.5f); p.close(); canvas.drawPath(p, fill) }
            Kind.PAUSE -> { rect.set(6f, 5f, 10f, 19f); canvas.drawRoundRect(rect, 1f, 1f, fill); rect.set(14f, 5f, 18f, 19f); canvas.drawRoundRect(rect, 1f, 1f, fill) }
            Kind.STOP -> { rect.set(6f, 6f, 18f, 18f); canvas.drawRoundRect(rect, 2f, 2f, fill) }
            Kind.THERMO -> {
                rect.set(9.5f, 2.5f, 14.5f, 15f); canvas.drawRoundRect(rect, 2.5f, 2.5f, stroke)
                canvas.drawCircle(12f, 17.5f, 4f, fill); canvas.drawLine(12f, 8f, 12f, 16f, stroke)
            }
            Kind.SPEED -> {
                rect.set(3f, 5f, 21f, 23f); canvas.drawArc(rect, 160f, 220f, false, stroke)
                canvas.drawLine(12f, 14f, 16.5f, 9f, stroke); canvas.drawCircle(12f, 14f, 1.6f, fill)
            }
            Kind.CLOCK, Kind.TIMER -> {
                canvas.drawCircle(12f, 13f, 8.5f, stroke); canvas.drawLine(12f, 13f, 12f, 8.5f, stroke); canvas.drawLine(12f, 13f, 15f, 15f, stroke)
                if (kind == Kind.TIMER) canvas.drawLine(10f, 2.5f, 14f, 2.5f, stroke)
            }
            Kind.REVERSE -> {
                rect.set(4f, 4f, 20f, 20f); canvas.drawArc(rect, -60f, -260f, false, stroke)
                p.moveTo(17f, 3f); p.lineTo(16.5f, 6.8f); p.lineTo(20.5f, 7f); canvas.drawPath(p, stroke)
            }
            Kind.SCALE -> {
                rect.set(3f, 7f, 21f, 20f); canvas.drawRoundRect(rect, 3f, 3f, stroke)
                rect.set(7f, 10f, 17f, 18f); canvas.drawArc(rect, 200f, 140f, false, stroke)
                canvas.drawLine(12f, 14f, 14f, 11.5f, stroke); canvas.drawLine(8f, 4f, 16f, 4f, stroke)
            }
            Kind.BOOK -> {
                p.moveTo(12f, 6f); p.cubicTo(9f, 4f, 6f, 4f, 3f, 5f); p.lineTo(3f, 19f); p.cubicTo(6f, 18f, 9f, 18f, 12f, 20f)
                p.cubicTo(15f, 18f, 18f, 18f, 21f, 19f); p.lineTo(21f, 5f); p.cubicTo(18f, 4f, 15f, 4f, 12f, 6f); p.close()
                canvas.drawPath(p, stroke); canvas.drawLine(12f, 6f, 12f, 20f, stroke)
            }
            Kind.STAR, Kind.STAR_FILLED -> {
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 9.5f else 4.2f
                    val a = Math.toRadians((-90 + i * 36).toDouble())
                    val x = 12f + (r * Math.cos(a)).toFloat()
                    val y = 12.8f + (r * Math.sin(a)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, if (kind == Kind.STAR_FILLED) fill else stroke)
            }
            Kind.SETTINGS -> {
                canvas.drawCircle(12f, 12f, 3.2f, stroke)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    canvas.drawLine(12f + 6.2f * Math.cos(a).toFloat(), 12f + 6.2f * Math.sin(a).toFloat(),
                        12f + 9.2f * Math.cos(a).toFloat(), 12f + 9.2f * Math.sin(a).toFloat(), stroke)
                }
                canvas.drawCircle(12f, 12f, 6.2f, stroke)
            }
            Kind.PLUS -> { canvas.drawLine(12f, 5f, 12f, 19f, stroke); canvas.drawLine(5f, 12f, 19f, 12f, stroke) }
            Kind.MINUS -> canvas.drawLine(5f, 12f, 19f, 12f, stroke)
            Kind.CHECK -> { p.moveTo(5f, 12.5f); p.lineTo(10f, 17.5f); p.lineTo(19f, 7f); canvas.drawPath(p, stroke) }
            Kind.CLOSE -> { canvas.drawLine(6f, 6f, 18f, 18f, stroke); canvas.drawLine(18f, 6f, 6f, 18f, stroke) }
            Kind.KNEAD -> {
                // Forme de pâte / pain : ovale allongé avec deux marques en surface.
                p.reset()
                p.moveTo(5f, 14f)
                p.cubicTo(5f, 7f, 19f, 7f, 19f, 14f)
                p.cubicTo(19f, 18f, 5f, 18f, 5f, 14f)
                p.close()
                canvas.drawPath(p, stroke)
                canvas.drawLine(9f, 9f, 11f, 11f, stroke)
                canvas.drawLine(15f, 9f, 13f, 11f, stroke)
            }
            Kind.PIZZA, Kind.NAPOLI -> {
                // Part de pizza : le pictogramme lisible même petit. Une pizza vue de dessus
                // surchargée de points se lit comme un dé ; deux ou trois toppings alignés
                // font un visage. D'où des garnitures de formes et de tailles différentes.
                stroke.strokeWidth = 1.8f
                p.reset()
                p.moveTo(3.4f, 7.8f)
                p.cubicTo(5.8f, 4f, 18.2f, 4f, 20.6f, 7.8f)
                p.lineTo(12f, 21.4f)
                p.close()
                canvas.drawPath(p, stroke)
                // Croûte : arc intérieur ; plus large sur la napolitaine.
                p.reset()
                if (kind == Kind.NAPOLI) {
                    p.moveTo(6.4f, 10.4f)
                    p.cubicTo(8.6f, 6.8f, 15.4f, 6.8f, 17.6f, 10.4f)
                } else {
                    p.moveTo(5.8f, 9.6f)
                    p.cubicTo(8.2f, 6.2f, 15.8f, 6.2f, 18.2f, 9.6f)
                }
                canvas.drawPath(p, stroke)
                if (kind == Kind.PIZZA) {
                    canvas.drawCircle(9.8f, 11.9f, 1.5f, fill)
                    canvas.drawCircle(14.4f, 13.0f, 1.35f, fill)
                    // Olive : anneau net, au trait plus fin que la croûte.
                    val w = stroke.strokeWidth
                    stroke.strokeWidth = 1.15f
                    canvas.drawCircle(11.4f, 15.6f, 1.35f, stroke)
                    stroke.strokeWidth = w
                    basilOn(canvas, 13.4f, 17.0f, 35f)
                } else {
                    canvas.drawCircle(10.4f, 12.6f, 1.7f, fill)
                    canvas.drawCircle(14.4f, 14.0f, 1.45f, fill)
                    basilOn(canvas, 12.0f, 17.0f, -15f)
                    basilOn(canvas, 15.6f, 11.6f, 55f)
                }
            }
            Kind.STEAM -> {
                for (x in floatArrayOf(7f, 12f, 17f)) {
                    p.reset(); p.moveTo(x, 20f); p.cubicTo(x - 3f, 16f, x + 3f, 13f, x, 9f); p.cubicTo(x - 2f, 7f, x + 1f, 5f, x, 3.5f)
                    canvas.drawPath(p, stroke)
                }
            }
            Kind.FLAME -> {
                p.moveTo(12f, 2.5f); p.cubicTo(13f, 7f, 19f, 9f, 18.5f, 15f); p.cubicTo(18f, 19.5f, 15f, 21.5f, 12f, 21.5f)
                p.cubicTo(9f, 21.5f, 5.5f, 19.5f, 5.5f, 15f); p.cubicTo(5.5f, 12f, 7.5f, 10f, 8.5f, 9f); p.cubicTo(9f, 11.5f, 10f, 12.5f, 11f, 13f)
                p.cubicTo(11f, 9f, 10f, 6f, 12f, 2.5f); p.close(); canvas.drawPath(p, stroke)
            }
            Kind.BOLT -> { p.moveTo(13.5f, 2.5f); p.lineTo(5f, 13.5f); p.lineTo(11.5f, 13.5f); p.lineTo(10.5f, 21.5f); p.lineTo(19f, 10.5f); p.lineTo(12.5f, 10.5f); p.close(); canvas.drawPath(p, fill) }
            Kind.SYNC -> {
                rect.set(4.5f, 4.5f, 19.5f, 19.5f)
                canvas.drawArc(rect, 200f, 140f, false, stroke); canvas.drawArc(rect, 20f, 140f, false, stroke)
                p.moveTo(18.5f, 3.5f); p.lineTo(19f, 8f); p.lineTo(14.5f, 8f); canvas.drawPath(p, stroke)
                p.reset(); p.moveTo(5.5f, 20.5f); p.lineTo(5f, 16f); p.lineTo(9.5f, 16f); canvas.drawPath(p, stroke)
            }
            Kind.LID -> {
                rect.set(3f, 11f, 21f, 21f); canvas.drawRoundRect(rect, 2f, 2f, stroke)
                p.moveTo(5f, 8f); p.lineTo(19f, 4f); canvas.drawPath(p, stroke); canvas.drawLine(10.5f, 6f, 10f, 4.2f, stroke)
            }
            Kind.WARNING -> {
                p.moveTo(12f, 3f); p.lineTo(22f, 20.5f); p.lineTo(2f, 20.5f); p.close(); canvas.drawPath(p, stroke)
                canvas.drawLine(12f, 9.5f, 12f, 14f, stroke); canvas.drawCircle(12f, 17.3f, 1.2f, fill)
            }
            Kind.HOME -> {
                // Maison fine : toit, murs et porte, dessinés dans une zone plus petite pour que
                // le trait reste léger à la taille de la barre.
                p.moveTo(6.5f, 11.5f); p.lineTo(12f, 6.5f); p.lineTo(17.5f, 11.5f)
                canvas.drawPath(p, stroke)
                p.reset()
                p.moveTo(8f, 11f); p.lineTo(8f, 17.5f); p.lineTo(16f, 17.5f); p.lineTo(16f, 11f)
                canvas.drawPath(p, stroke)
                p.reset()
                p.moveTo(10.8f, 17.5f); p.lineTo(10.8f, 14.6f); p.lineTo(13.2f, 14.6f); p.lineTo(13.2f, 17.5f)
                canvas.drawPath(p, stroke)
            }
            Kind.WHISK -> {
                canvas.drawLine(12f, 21.5f, 12f, 15f, stroke)
                rect.set(7f, 2.5f, 17f, 16f); canvas.drawOval(rect, stroke)
                rect.set(9.5f, 2.5f, 14.5f, 16f); canvas.drawOval(rect, stroke)
            }
            Kind.BLADE -> {
                for (i in 0 until 4) {
                    canvas.save()
                    canvas.rotate(i * 90f, 12f, 12f)
                    p.reset()
                    p.moveTo(12f, 12f)
                    p.quadTo(15.5f, 6.5f, 12f, 2.5f)
                    p.quadTo(8.5f, 6.5f, 12f, 12f)
                    p.close()
                    canvas.drawPath(p, stroke)
                    canvas.restore()
                }
            }
            Kind.WRENCH -> {
                // Outils : clé à tête ouverte et tournevis, croisés. Trait épais, formes simples.
                rect.set(3.4f, 3.4f, 11.4f, 11.4f)
                p.addArc(rect, 45f, 250f)
                canvas.drawPath(p, stroke)
                p.reset()
                p.moveTo(8.6f, 8.6f); p.lineTo(19.6f, 19.6f)
                canvas.drawPath(p, stroke)
                p.reset()
                p.moveTo(19.4f, 4.6f); p.lineTo(5.4f, 18.6f)
                canvas.drawPath(p, stroke)
            }
            Kind.MENU -> {
                canvas.drawLine(4f, 6f, 20f, 6f, stroke)
                canvas.drawLine(4f, 12f, 20f, 12f, stroke)
                canvas.drawLine(4f, 18f, 20f, 18f, stroke)
            }
            // Entonnoir : trois traits qui se resserrent, le pictogramme habituel d'un filtre.
            Kind.FILTER -> {
                canvas.drawLine(4.5f, 6.5f, 19.5f, 6.5f, stroke)
                canvas.drawLine(7f, 12f, 17f, 12f, stroke)
                canvas.drawLine(10f, 17.5f, 14f, 17.5f, stroke)
            }
            Kind.CHEF_HAT -> {
                p.moveTo(5f, 11f); p.cubicTo(2f, 7f, 5f, 3f, 9f, 5f)
                p.cubicTo(10f, 1f, 16f, 1f, 17f, 5f); p.cubicTo(21f, 4f, 23f, 9f, 19f, 12f)
                p.lineTo(19f, 19f); p.lineTo(5f, 19f); p.close()
                canvas.drawPath(p, stroke); canvas.drawLine(5f, 15f, 19f, 15f, stroke)
            }
            Kind.LINK -> { canvas.drawCircle(12f, 12f, 4f, fill); canvas.drawCircle(12f, 12f, 8.5f, stroke) }
            Kind.INFO -> { canvas.drawCircle(12f, 12f, 9f, stroke); canvas.drawLine(12f, 11f, 12f, 16.5f, stroke); canvas.drawCircle(12f, 7.8f, 1.2f, fill) }
            Kind.EGG_COQUE, Kind.EGG_MOLLET, Kind.EGG -> {
                // Ovale simple : le symbole de l'œuf, sans détail.
                p.reset()
                p.addOval(RectF(12f - 5f, 12f - 7f, 12f + 5f, 12f + 7f), Path.Direction.CW)
                canvas.drawPath(p, stroke)
            }
            Kind.POT -> {
                rect.set(4f, 9f, 20f, 20f); canvas.drawRoundRect(rect, 3f, 3f, stroke)
                canvas.drawLine(2f, 11f, 4f, 11f, stroke); canvas.drawLine(20f, 11f, 22f, 11f, stroke)
                canvas.drawLine(7f, 6f, 17f, 6f, stroke); canvas.drawLine(12f, 3.5f, 12f, 6f, stroke)
            }
        }
        canvas.restore()
        if (slash) drawSlash(canvas)
    }

    /**
     * Diagonale traversante, dans les coordonnées de la vue. La lame moderne est orientée « + » :
     * la barre diagonale traverse le vide entre ses pales, sans fusion avec elles. Le halo blanc
     * reste fin — juste de quoi détacher le trait du fond clair sans l'alourdir.
     */
    private fun drawSlash(canvas: Canvas) {
        val s = minOf(width, height) / 24f
        if (s <= 0f) return
        val px = maxOf(1.4f, Math.round(1.5f * s).toFloat())
        val p = path
        p.reset()
        p.moveTo(width * 0.16f, height * 0.84f)
        p.lineTo(width * 0.84f, height * 0.16f)
        slashHalo.strokeWidth = px * 1.6f
        canvas.drawPath(p, slashHalo)
        stroke.strokeWidth = px
        canvas.drawPath(p, stroke)
    }

    /** Feuille de basilic : petite ellipse pleine, orientée. */
    private fun basilOn(canvas: Canvas, cx: Float, cy: Float, angle: Float) {
        canvas.save()
        canvas.rotate(angle, cx, cy)
        rect.set(cx - 1.25f, cy - 0.55f, cx + 1.25f, cy + 0.55f)
        canvas.drawOval(rect, fill)
        canvas.restore()
    }

    private companion object {
        /** Icônes servies par un fichier vectoriel ; les autres restent dessinées au trait. */
        /** Icônes dont le dessin porte ses propres couleurs. */
        val KEEP_COLOURS: Set<Kind> = setOf(Kind.BOOK, Kind.EGG, Kind.EGG_MOLLET, Kind.EGG_COQUE)

        val VECTOR_IDS: Map<Kind, Int> = mapOf(
            Kind.BACK to app.toquechef.R.drawable.ic_back,
            Kind.EGG to app.toquechef.R.drawable.ic_egg,
            Kind.EGG_COQUE to app.toquechef.R.drawable.ic_egg_coque,
            Kind.EGG_MOLLET to app.toquechef.R.drawable.ic_egg_mollet,
            Kind.CHEF_HAT to app.toquechef.R.drawable.ic_chef_hat,
            Kind.BLADE to app.toquechef.R.drawable.ic_blade,
            Kind.WHISK to app.toquechef.R.drawable.ic_whisk,
            Kind.REVERSE to app.toquechef.R.drawable.ic_reverse,
            Kind.SYNC to app.toquechef.R.drawable.ic_sync,
            Kind.WRENCH to app.toquechef.R.drawable.ic_wrench,
            Kind.SETTINGS to app.toquechef.R.drawable.ic_settings,
            Kind.STAR to app.toquechef.R.drawable.ic_star,
            Kind.STAR_FILLED to app.toquechef.R.drawable.ic_star_filled,
            Kind.HOME to app.toquechef.R.drawable.ic_home,
        )
    }
}
