package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.Prefs
import app.toque.TimeSync
import app.toque.core.i18n.I18n
import app.toque.core.i18n.tr
import app.toque.core.machine.Snapshot
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.T

/**
 * Réglages : une grille de six tuiles, pas une page fourre-tout.
 *
 * Chaque tuile porte son icône, son nom et une ligne d'état — on sait où l'on met les pieds sans
 * ouvrir. L'appui mène à la page du sujet ; le retour ramène ici.
 */
class SettingsScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Réglages")

    private val tiles = LinkedHashMap<SettingsPage, Pair<FrameLayout, TextView>>()
    private var selected = 0

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(22), Ui.u(14), Ui.u(22), Ui.u(18))

        val pages = SettingsPage.values()
        for (rowIndex in 0 until 2) {
            val row = Ui.horizontal(c, Gravity.TOP)
            root.addView(row, Ui.lp(Ui.MATCH, 0, 1f))
            for (colIndex in 0 until 3) {
                val index = rowIndex * 3 + colIndex
                if (index >= pages.size) break
                val page = pages[index]
                val tile = tile(page)
                tiles[page] = tile
                row.addView(tile.first, LinearLayout.LayoutParams(0, Ui.MATCH, 1f).apply {
                    if (colIndex < 2) rightMargin = Ui.u(16)
                })
            }
            if (rowIndex == 0) root.addView(Ui.spacer(c, Ui.u(16)))
        }
        refresh()
        return root
    }

    private fun tile(page: SettingsPage): Pair<FrameLayout, TextView> {
        val box = FrameLayout(c)
        box.isClickable = true
        box.setOnClickListener { a.push(SettingsPageScreen(a, page)) }
        box.setOnFocusChangeListener { _, focused -> if (focused) { selected = page.ordinal; refresh() } }

        val column = Ui.vertical(c, Gravity.CENTER)
        column.addView(Icon(c, page.icon, Ui.ACCENT), Ui.lp(Ui.u(44), Ui.u(44)))
        column.addView(Ui.text(c, page.title, 24f, Ui.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }, Ui.lp(t = 10))
        val state = Ui.text(c, "", 20f, Ui.TEXT3).apply { gravity = Gravity.CENTER }
        column.addView(state, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = Ui.u(4) })
        box.addView(column, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
            marginStart = Ui.u(14); marginEnd = Ui.u(14)
        })
        return box to state
    }

    private fun refresh() {
        for ((page, pair) in tiles) {
            val on = page.ordinal == selected
            pair.first.background = Ui.round(
                T.CARD_WHITE, T.CORNER_SHARP,
                strokeColor = if (on) Ui.ACCENT else T.STROKE, strokeWidth = if (on) 2.4f else 1.2f,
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
    }

    private fun version(): String =
        try { a.packageManager.getPackageInfo(a.packageName, 0).versionName } catch (_: Exception) { "?" }

    override fun onSnapshot(s: Snapshot) = refresh()

    override fun onKnob(delta: Int): Boolean {
        selected = (selected + delta).coerceIn(0, SettingsPage.values().size - 1)
        refresh()
        return true
    }

    override fun onKnobPress(): Boolean {
        a.push(SettingsPageScreen(a, SettingsPage.values()[selected]))
        return true
    }
}
