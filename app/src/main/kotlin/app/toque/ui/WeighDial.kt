package app.toque.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.toque.core.i18n.tr
import app.toque.ui.design.T

/**
 * Médaillon de pesée : cercle blanc à anneau vert, posé à droite de la carte d'étape.
 *
 * La pesée sort de la carte pour lui laisser de la place ; le libellé, la valeur live et la
 * tare restent à portée de main, sans barre linéaire.
 */
class WeighDial(c: Context) : FrameLayout(c) {
    var onTare: (() -> Unit)? = null

    private val label = Ui.text(c, "", 20f, T.TEXT2, Ui.MEDIUM).apply {
        letterSpacing = 0.04f
        gravity = Gravity.CENTER
    }
    private val value = Ui.text(c, "—", 64f, T.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
    private val tare = Ui.button(c, tr("Tare"), Ui.Style.PRIMARY, Icon.Kind.SCALE, height = 52, textSize = 20f) {
        onTare?.invoke()
    }.apply {
        background = Ui.round(T.ACCENT, 999f)
        elevation = Ui.uf(8f)
    }

    init {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(T.SURFACE)
            setStroke(Ui.u(4), T.ACCENT)
        }
        elevation = Ui.uf(6f)
        val content = Ui.vertical(c, Gravity.CENTER)
        content.addView(label, Ui.lp(Ui.MATCH, Ui.WRAP))
        content.addView(value, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))
        content.addView(tare, Ui.lp(Ui.MATCH, Ui.u(52), t = 24))
        addView(content, LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
            leftMargin = Ui.u(40)
            rightMargin = Ui.u(40)
        })
    }

    fun update(grams: Int, target: Int, hasSample: Boolean) {
        label.text = tr("PESER %d G", target)
        value.text = if (hasSample) "$grams g" else "—"
    }
}
