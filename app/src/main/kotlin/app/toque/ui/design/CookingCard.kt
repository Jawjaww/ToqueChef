package app.toque.ui.design

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import app.toque.ui.Ui

/**
 * Carte blanche du pattern de cuisson, posée sur la photo ou le fond sombre.
 *
 * Elle ne connaît pas son contenu : les écrans y mettent ce qu'ils veulent (préparation,
 * réglage, programme en cours, fin). Le chrome sombre, lui, est porté par [app.toque.ui.TopBar]
 * et [app.toque.ui.MachineBar] ; cette carte est la seule pièce claire de l'écran.
 */
class CookingCard(c: Context) : LinearLayout(c) {
    init {
        orientation = VERTICAL
        gravity = Gravity.TOP
        background = Ui.round(T.CARD_WHITE, 16f)
        elevation = Ui.uf(6f)
        setPadding(Ui.u(20), Ui.u(18), Ui.u(20), Ui.u(18))
    }
}
