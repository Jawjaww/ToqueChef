package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import app.toque.core.i18n.tr
import app.toque.core.machine.Snapshot
import app.toque.ui.HoldButton
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.DesignAssets

/**
 * Barre des programmes automatiques : quatre cartes photo qui défilent horizontalement.
 *
 * On ne démarre **pas** ici. Une carte choisit un programme, l'écran de détail s'ouvre ensuite :
 * c'est lui qui porte les réglages, la durée et le départ, et pour le riz le pipeline guidé.
 */
class ProgramsScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Programmes")

    private var selected = 0
    private val cards = ArrayList<LinearLayout>()
    private lateinit var scroller: HorizontalScrollView

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(24), Ui.u(10), Ui.u(20), Ui.u(20))

        val strip = Ui.horizontal(c)
        val cardWidth = Ui.u(330)
        for ((i, prog) in Programme.values().withIndex()) {
            val card = card(prog, i)
            cards += card
            strip.addView(
                card,
                LinearLayout.LayoutParams(cardWidth, Ui.MATCH).apply {
                    if (i < Programme.values().size - 1) rightMargin = Ui.u(16)
                },
            )
        }
        scroller = HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(strip, android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.MATCH))
        }
        root.addView(scroller, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))

        val bottom = Ui.horizontal(c)
        bottom.addView(
            Ui.text(c, tr("Turbo : impulsions à vitesse maximale, sans chauffe, 3 s maximum par appui."), 17f, Ui.TEXT2),
            LinearLayout.LayoutParams(0, Ui.WRAP, 1f),
        )
        turbo = HoldButton(c, tr("Maintenir pour Turbo"), onDown = {
            a.machine.turboDown(app.toque.core.machine.Accessory.BLADE) { v -> if (!v.ok) a.refusal(v) }
        }, onUp = { a.machine.turboUp() })
        bottom.addView(turbo, Ui.lp(Ui.WRAP, Ui.u(64)))
        root.addView(bottom, Ui.lp(t = 16))
        refresh()
        return root
    }

    private lateinit var turbo: HoldButton

    private fun card(prog: Programme, index: Int): LinearLayout {
        val card = Ui.vertical(c)
        card.setPadding(Ui.u(12), Ui.u(12), Ui.u(12), Ui.u(14))
        Ui.focusable(card, 26f, normal = Ui.SURFACE, pressed = Ui.SURFACE3, selected = Ui.BRAND)

        val photo = ImageView(c)
        photo.scaleType = ImageView.ScaleType.CENTER_CROP
        photo.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        card.addView(photo, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))

        val titleRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        titleRow.addView(Icon(c, prog.icon, Ui.ACCENT), Ui.lp(Ui.u(26), Ui.u(26), r = 10))
        titleRow.addView(Ui.text(c, prog.title, 22f, Ui.TEXT, Ui.MEDIUM), Ui.lp(t = 0))
        card.addView(titleRow, Ui.lp(t = 12))
        card.addView(Ui.ellipsize(Ui.text(c, prog.description, 15f, Ui.TEXT2), 3), Ui.lp(t = 6))

        card.isClickable = true
        card.setOnClickListener { a.push(ProgrammeScreen(a, prog)) }
        card.setOnFocusChangeListener { _, focused -> if (focused) { selected = index; refresh() } }
        return card
    }

    private fun refresh() {
        for ((i, card) in cards.withIndex()) {
            card.isSelected = i == selected
            Ui.focusable(card, 26f, normal = Ui.SURFACE, pressed = Ui.SURFACE3, selected = Ui.BRAND)
        }
    }

    override fun onShow() = refresh()

    override fun onSnapshot(s: Snapshot) {
        turbo.isEnabled = !s.busy || s.turboActive
        turbo.alpha = if (turbo.isEnabled) 1f else 0.35f
    }

    override fun onKnob(delta: Int): Boolean {
        selected = (selected + delta).coerceIn(0, Programme.values().size - 1)
        refresh()
        // La carte choisie vient à l'écran : sans ça, la molette sélectionnait une carte invisible.
        cards.getOrNull(selected)?.let { target ->
            scroller.smoothScrollTo(target.left - Ui.u(24), 0)
        }
        return true
    }

    override fun onKnobPress(): Boolean {
        val prog = Programme.values().getOrNull(selected) ?: return false
        a.push(ProgrammeScreen(a, prog))
        return true
    }
}
