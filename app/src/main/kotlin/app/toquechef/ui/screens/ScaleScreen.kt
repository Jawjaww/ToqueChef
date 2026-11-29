package app.toquechef.ui.screens

import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.Prefs
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.Snapshot
import app.toquechef.ui.Icon
import app.toquechef.ui.MainActivity
import app.toquechef.ui.Screen
import app.toquechef.ui.Ui

/** Balance intégrée : grand affichage, tare au doigt ou par appui sur le bouton rotatif. */
class ScaleScreen(a: MainActivity) : Screen(a) {

    override val title = tr("Balance")
    private lateinit var value: TextView
    private lateinit var state: LinearLayout
    private var simulated = 0

    override fun build(): View {
        val frame = android.widget.FrameLayout(c)
        val left = Ui.vertical(c, Gravity.CENTER)
        left.setPadding(Ui.u(24), Ui.u(10), Ui.u(24), Ui.u(24))
        val row = Ui.horizontal(c, Gravity.BOTTOM)
        // Emplacement fixe : un seul chiffre reste centré, et 2–4 chiffres ne décalent
        // plus l'unité ni le médaillon.
        value = Ui.text(c, "—", 180f, Ui.TEXT, Ui.THIN)
        row.addView(value)
        row.addView(Ui.text(c, "g", 56f, Ui.TEXT2, Ui.THIN), Ui.lp(Ui.WRAP, Ui.WRAP, l = 10, b = 28))
        left.addView(row, Ui.lp(Ui.WRAP, Ui.WRAP))
        state = Ui.chip(c, "", Icon.Kind.SCALE, Ui.TEXT2)
        left.addView(state, Ui.lp(Ui.WRAP, Ui.WRAP, t = 6))
        val buttons = Ui.horizontal(c, Gravity.CENTER)
        if (a.prefs.mode == Prefs.Mode.DEMO) {
            for (g in intArrayOf(100, 250)) {
                buttons.addView(Ui.button(c, "+$g g", Ui.Style.GHOST, height = 64) {
                    simulated += g
                    a.machine.simulate(weight = simulated)
                }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
            }
            buttons.addView(Ui.button(c, tr("Vider"), Ui.Style.GHOST, height = 64) {
                simulated = 0
                a.machine.simulate(weight = 0)
            })
        }
        left.addView(buttons, Ui.lp(Ui.WRAP, Ui.WRAP, t = 28))

        // Colonne de largeur fixe : le bloc chiffre + unité est centré, qu'il y ait
        // un seul chiffre ou quatre.
        frame.addView(left, android.widget.FrameLayout.LayoutParams(
            Ui.u(440),
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.START or Gravity.CENTER_VERTICAL,
        ).apply { leftMargin = Ui.u(90) })

        // Même médaillon que la recette et les programmes : bol + flèche + Tare, à droite.
        val dial = app.toquechef.ui.WeighDial(c).apply {
            setTool("accessories/mixing_bowl_256.webp")
            onTare = { a.machine.tare() }
        }
        dial.balanceMode()
        val dialView = dial
        frame.addView(dialView, android.widget.FrameLayout.LayoutParams(Ui.u(380), Ui.u(380), Gravity.END or Gravity.CENTER_VERTICAL).apply {
            rightMargin = Ui.u(94)
        })
        // Le centre du bol (cercle + flèche + Tare) vient sur le centre réel du chiffre.
        dialView.post {
            val numberCentre = (left.top + row.top).toFloat() + row.height / 2f
            val dialCentre = (dialView.top + dialView.height / 2f)
            dialView.translationY = numberCentre - dialCentre + Ui.u(26)
        }
        return frame
    }

    override fun onSnapshot(s: Snapshot) {
        if (!s.hasSample) {
            value.text = "—"
            Ui.chipText(state).text = tr("Base non connectée")
            return
        }
        val number = s.weightG.toString()
        value.text = number
        // La taille s'adapte pour que 4 chiffres tiennent sans déborder de l'emplacement.
        val size = when (number.length) {
            1, 2 -> 190f
            3 -> 160f
            else -> 135f
        }
        value.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.uf(size))
        val (txt, col) = when {
            s.scaleState == "overload" -> tr("Surcharge") to Ui.DANGER
            s.scaleStable -> tr("Stable") to Ui.OK
            else -> tr("Mesure…") to Ui.TEXT2
        }
        Ui.chipText(state).text = txt
        Ui.chipText(state).setTextColor(col)
        (state.getChildAt(0) as Icon).color = col
    }

}
