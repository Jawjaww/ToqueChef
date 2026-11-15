package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import app.toque.core.i18n.tr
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
        val cardWidth = Ui.u(352)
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

        refresh()
        return root
    }

    private fun card(prog: Programme, index: Int): LinearLayout {
        val card = Ui.vertical(c)
        card.setPadding(Ui.u(10), Ui.u(10), Ui.u(10), Ui.u(16))
        // Les coins de la carte sont arrondis : sans ça, la photo carrée débordait en angle droit.
        card.clipToOutline = true

        // Photo carrée : les images fournies le sont, elle se montrent donc entières, sans recadrage.
        val photo = ImageView(c)
        photo.scaleType = ImageView.ScaleType.FIT_CENTER
        photo.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        card.addView(photo, LinearLayout.LayoutParams(Ui.MATCH, Ui.u(310)))

        val titleRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        titleRow.addView(Icon(c, prog.icon, Ui.ACCENT), Ui.lp(Ui.u(24), Ui.u(24), r = 10))
        titleRow.addView(Ui.text(c, prog.title, 22f, Ui.TEXT, Ui.MEDIUM))
        card.addView(titleRow, Ui.lp(t = 16))
        card.addView(Ui.ellipsize(Ui.text(c, prog.description, 15f, Ui.TEXT2), 2), Ui.lp(t = 6))
        // Le texte suit la photo, le vide reste en bas : une description collée au bas de la carte
        // flottait loin de son titre.
        card.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))

        // Pied de carte : il dit ce qui se passe au toucher et remplit le bas, qui restait vide.
        val footer = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        footer.addView(Ui.text(c, tr("Configurer"), 16f, Ui.ACCENT, Ui.MEDIUM))
        footer.addView(Icon(c, Icon.Kind.CHEVRON, Ui.ACCENT), Ui.lp(Ui.u(18), Ui.u(18), l = 8))
        card.addView(footer)

        card.isClickable = true
        card.setOnClickListener { a.push(ProgrammeScreen(a, prog)) }
        card.setOnFocusChangeListener { _, focused -> if (focused) { selected = index; refresh() } }
        return card
    }

    private fun refresh() {
        // La carte choisie se marque d'un liseré, pas d'un aplat : un fond de couleur passait
        // sous la photo et rendait le titre illisible.
        for ((i, card) in cards.withIndex()) {
            val on = i == selected
            card.background = Ui.round(
                Ui.SURFACE, 26f,
                strokeColor = if (on) Ui.ACCENT else Ui.STROKE,
                strokeWidth = if (on) 2.6f else 1.2f,
            )
            card.isSelected = on
        }
    }

    override fun onShow() = refresh()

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
