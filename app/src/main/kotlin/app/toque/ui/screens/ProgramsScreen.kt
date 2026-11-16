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
 * Choix du programme : une barre horizontale de cartes, comme l'accueil.
 *
 * Le défilement horizontal est le geste de la maison ; on ne le remplace pas par une liste. Chaque
 * carte montre le **bol** du programme — le haut de la photo, fait de blanc et d'accessoire, est
 * retiré pour que la vignette parle de la cuisson et non du matériel.
 *
 * Toucher une carte ouvre sa configuration : il n'y a pas de départ ici, et pas de bouton.
 */
class ProgramsScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Programmes")

    private var selected = 0
    private val cards = ArrayList<LinearLayout>()
    private lateinit var scroller: HorizontalScrollView

    override fun build(): View {
        val root = Ui.vertical(c)
        // Idem a l'accueil : la bande coupe au bord de l'ecran, pas sur une marge.
        root.setPadding(0, Ui.u(12), 0, Ui.u(20))

        val strip = Ui.horizontal(c)
        strip.setPadding(Ui.u(24), 0, Ui.u(20), 0)
        // Deux cartes et demie visibles, quelle que soit la largeur : la carte ne dépasse jamais.
        val cardWidth = Ui.u(minOf(352f, (Ui.widthUnits - 2 * 24f) / 2.6f))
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
        card.setPadding(0, 0, 0, Ui.u(16))
        // Le rognage suit le contour arrondi de la carte : les coins de la photo sont arrondis.
        card.clipToOutline = true

        // Bords francs : la photo remplit toute la largeur et toute la hauteur qui lui est donnée.
        val photo = ImageView(c)
        photo.scaleType = ImageView.ScaleType.CENTER_CROP
        photo.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        // Hauteur souple : quand la barre machine apparaît, la photo se réduit et le titre
        // reste visible, au lieu d'être coupé avec une bande blanche.
        card.addView(photo, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        photo.minimumHeight = Ui.u(240)

        val titleRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        titleRow.setPadding(Ui.u(14), 0, Ui.u(14), 0)
        titleRow.addView(Icon(c, prog.icon, Ui.ACCENT), Ui.lp(Ui.u(24), Ui.u(24), r = 10))
        titleRow.addView(Ui.text(c, prog.title, 30f, Ui.TEXT, Ui.MEDIUM))
        card.addView(titleRow, Ui.lp(t = 16))
        card.addView(
            Ui.ellipsize(Ui.text(c, prog.description, 21f, Ui.TEXT2), 4),
            Ui.lp(t = 8).apply { leftMargin = Ui.u(14); rightMargin = Ui.u(14) },
        )
        // Pas de ressort : la photo occupe tout l'espace qui reste au-dessus du texte.

        card.isClickable = true
        card.setOnClickListener { a.push(ProgrammeScreen(a, prog)) }
        card.setOnFocusChangeListener { _, focused -> if (focused) { selected = index; refresh() } }
        return card
    }

    private fun refresh() {
        // La carte choisie se marque d'un liseré, pas d'un aplat.
        for ((i, card) in cards.withIndex()) {
            val on = i == selected
            // Le contour est peint en avant-plan : sinon la photo, qui touche les bords, le
            // recouvre sur toute sa hauteur.
            card.background = Ui.round(
                app.toque.ui.design.T.CARD_WHITE, 26f,
                strokeColor = Ui.STROKE, strokeWidth = 1.2f,
            )
            card.foreground = if (on) {
                Ui.round(app.toque.ui.design.T.CLEAR, 26f, strokeColor = Ui.ACCENT, strokeWidth = 3.2f)
            } else null
            card.isSelected = on
        }
    }

    override fun onKnob(delta: Int): Boolean {
        selected = (selected + delta).coerceIn(0, Programme.values().size - 1)
        refresh()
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
