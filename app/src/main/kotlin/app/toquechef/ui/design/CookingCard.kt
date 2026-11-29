package app.toquechef.ui.design

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import app.toquechef.ui.Ui

/**
 * Carte blanche du pattern de cuisson, posée sur la photo ou le fond sombre.
 *
 * Elle ne connaît pas son contenu : les écrans y mettent ce qu'ils veulent (préparation,
 * réglage, programme en cours, fin). Le chrome sombre, lui, est porté par [app.toquechef.ui.TopBar]
 * et [app.toquechef.ui.MachineBar] ; cette carte est la seule pièce claire de l'écran.
 */
class CookingCard(c: Context) : LinearLayout(c) {
    /** Corps défilant de la carte, s'il y en a un : il est plafonné pour ne jamais déborder. */
    var contentScroll: Ui.MaxHeightFrameLayout? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.TOP
        background = Ui.round(T.CARD_WHITE, 16f)
        // Aucune ombre autour de la carte : le fond blanc et son rayon suffisent.
        setPadding(Ui.u(20), Ui.u(18), Ui.u(20), Ui.u(18))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val scroll = contentScroll ?: return
        val lp = layoutParams as? ViewGroup.MarginLayoutParams
        val bottom = lp?.bottomMargin ?: 0
        val cap = MeasureSpec.getSize(heightMeasureSpec) - bottom
        if (cap <= 0 || measuredHeight <= cap) return
        val fixed = measuredHeight - scroll.measuredHeight
        scroll.maxHeight = (cap - fixed).coerceAtLeast(Ui.u(80))
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST))
    }
}
