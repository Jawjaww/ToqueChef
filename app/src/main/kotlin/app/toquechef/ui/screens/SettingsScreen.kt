package app.toquechef.ui.screens
import app.toquechef.ui.Knobs

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.Prefs
import app.toquechef.TimeSync
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.Snapshot
import app.toquechef.ui.Icon
import app.toquechef.ui.MainActivity
import app.toquechef.ui.Screen
import app.toquechef.ui.Ui
import app.toquechef.ui.design.T

/**
 * Réglages : une grille de six tuiles, pas une page fourre-tout.
 *
 * Chaque tuile porte son icône, son nom et une ligne d'état — on sait où l'on met les pieds sans
 * ouvrir. L'appui mène à la page du sujet ; le retour ramène ici.
 */
class SettingsScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Réglages")

    private val tiles = LinkedHashMap<SettingsPage, Pair<FrameLayout, TextView>>()

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(22), Ui.u(14), Ui.u(22), Ui.u(18))

        // Rangées complètes : 2 + 2 + 3. Les deux premières partagent la largeur, la dernière se
        // partage en trois — aucune tuile étirée pour combler un trou, et de l'air entre les rangs.
        val pages = SettingsPage.values()
        val contentW = Ui.widthUnits - 44f
        val half = ((contentW - GAP) / 2f).toInt()
        val third = ((contentW - 2 * GAP) / 3f).toInt()
        val layout = listOf(
            listOf(0, 1) to half,
            listOf(2, 3) to half,
            listOf(4, 5, 6) to third,
        )
        for ((index, spec) in layout.withIndex()) {
            val (indices, width) = spec
            val row = Ui.horizontal(c, Gravity.TOP)
            root.addView(row, LinearLayout.LayoutParams(Ui.MATCH, Ui.u(TILE_H)).apply {
                if (index > 0) topMargin = Ui.u(GAP)
            })
            for ((slot, pageIndex) in indices.withIndex()) {
                val page = pages[pageIndex]
                val tile = tile(page)
                tiles[page] = tile
                row.addView(tile.first, LinearLayout.LayoutParams(Ui.u(width), Ui.MATCH).apply {
                    if (slot < indices.size - 1) rightMargin = Ui.u(GAP)
                })
            }
        }
        refresh()
        return root
    }

    private companion object {
        /** Hauteur d'une tuile : compacte, deux lignes de contenu. */
        const val TILE_H = 142
        /** Écart horizontal et vertical entre deux tuiles. */
        const val GAP = 18
    }

    private fun tile(page: SettingsPage): Pair<FrameLayout, TextView> {
        val box = FrameLayout(c)
        box.isClickable = true
        Knobs.rounded(box, T.CORNER_SHARP)
        box.setOnClickListener { a.push(SettingsPageScreen(a, page)) }

        val column = Ui.vertical(c, Gravity.CENTER)
        // Icône au-dessus du titre : trois lignes de contenu, plus élégant, et la hauteur des
        // trois rangées suffit à les loger.
        column.addView(Icon(c, page.icon, Ui.ACCENT), Ui.lp(Ui.u(40), Ui.u(40)))
        column.addView(Ui.text(c, page.title, 22f, Ui.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }, Ui.lp(t = 8))
        val state = Ui.text(c, "", 20f, Ui.TEXT3).apply { gravity = Gravity.CENTER }
        column.addView(state, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = Ui.u(2) })
        // Colonne pleine largeur : en WRAP, les titres étaient mesurés sur la seule largeur de
        // l'icône et se faisaient couper à deux lettres.
        box.addView(column, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
            marginStart = Ui.u(12); marginEnd = Ui.u(12)
        })
        return box to state
    }

    private fun refresh() {
        for ((page, pair) in tiles) {
            // Le focus est le ring unique ; la tuile garde son contour au repos.
            pair.first.background = Ui.round(
                T.CARD_WHITE, T.CORNER_SHARP,
                strokeColor = T.STROKE, strokeWidth = 1.2f,
            )
            pair.second.text = stateOf(page)
        }
    }

    /** L'état se lit sur la tuile : pas besoin d'entrer pour savoir. */
    private fun stateOf(page: SettingsPage): String = when (page) {
        SettingsPage.MACHINE -> when (a.prefs.mode) {
            Prefs.Mode.DEMO -> tr("Démo")
            Prefs.Mode.TWIN -> tr("Jumeau (PC)")
            Prefs.Mode.HARDWARE -> tr("Machine réelle")
        }
        SettingsPage.SAFETY -> {
            val s = a.snapshot
            if (!s.hasSample) tr("Base non connectée")
            else if (s.bowlDetected) tr("Bol détecté") else tr("Bol absent")
        }
        SettingsPage.LANGUAGE -> {
            val code = a.prefs.language
            I18n.languages.firstOrNull { it.code == code }?.name ?: tr("Automatique")
        }
        SettingsPage.CLOCK -> TimeSync.clock()
        SettingsPage.RECIPES -> tr("%d recettes", a.app.recipes.count)
        SettingsPage.TOOLS -> tr("Version %s", version())
        SettingsPage.UPDATES -> tr("Vérifier")
    }

    private fun version(): String =
        try { a.packageManager.getPackageInfo(a.packageName, 0).versionName } catch (_: Exception) { "?" }

    override fun onSnapshot(s: Snapshot) = refresh()


}
