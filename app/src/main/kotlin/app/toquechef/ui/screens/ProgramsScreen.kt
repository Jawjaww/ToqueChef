package app.toquechef.ui.screens
import app.toquechef.ui.Knobs

import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import app.toquechef.core.i18n.tr
import app.toquechef.ui.Icon
import app.toquechef.ui.MainActivity
import app.toquechef.ui.Screen
import app.toquechef.ui.Ui
import app.toquechef.ui.design.DesignAssets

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
        // Les programmes masqués dans les Réglages ne s'affichent pas ici ; s'ils le sont tous,
        // la rangée le dit et renvoie aux Réglages au lieu de rester vide.
        val visible = Programme.values().filter { it.key !in a.prefs.hiddenPrograms }
        for ((i, prog) in visible.withIndex()) {
            val card = card(prog)
            cards += card
            strip.addView(
                card,
                LinearLayout.LayoutParams(cardWidth, Ui.MATCH).apply {
                    if (i < visible.size - 1) rightMargin = Ui.u(16)
                },
            )
        }
        if (visible.isEmpty()) {
            strip.addView(
                Ui.text(c, tr("Tous les programmes sont masqués.\nRéglages › Machine pour en réafficher."), 22f, Ui.TEXT2)
                    .apply { setLineSpacing(0f, 1.2f) },
                Ui.lp(Ui.u(600), Ui.WRAP, l = 8, t = 40),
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

    private fun card(prog: Programme): LinearLayout {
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
        Knobs.rounded(card, 26f)
        card.setOnClickListener { a.push(ProgrammeScreen(a, prog)) }
        return card
    }

    private fun refresh() {
        // Le focus est dessiné par le ring unique de MainActivity ; la carte ne porte plus son
        // propre liseré.
        for (card in cards) {
            card.background = Ui.round(
                app.toquechef.ui.design.T.CARD_WHITE, 26f,
                strokeColor = Ui.STROKE, strokeWidth = 1.2f,
            )
        }
    }


}
