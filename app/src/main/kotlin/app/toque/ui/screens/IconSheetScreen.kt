package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.toque.core.i18n.tr
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui

/**
 * Planche de toutes les icônes, avec leur nom de fichier.
 *
 * Elle sert de référence pour redessiner le jeu : chaque case porte le nom attendu du fichier
 * (`ic_<nom>`), dans l'ordre de la grille. Voir `docs/ICONS.md` pour les dimensions.
 */
class IconSheetScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Planche d'icônes")

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(14), Ui.u(8), Ui.u(14), Ui.u(10))

        val kinds = Icon.Kind.values()
        val columns = 8
        val rows = (kinds.size + columns - 1) / columns
        for (r in 0 until rows) {
            val row = Ui.horizontal(c, Gravity.TOP)
            root.addView(row, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
            for (col in 0 until columns) {
                val index = r * columns + col
                val cell = FrameLayout(c)
                if (index < kinds.size) {
                    val kind = kinds[index]
                    val column = Ui.vertical(c, Gravity.CENTER)
                    column.addView(Icon(c, kind, Ui.ACCENT), Ui.lp(Ui.u(44), Ui.u(44)))
                    column.addView(
                        Ui.text(c, kind.name.lowercase(), 15f, Ui.TEXT3).apply { gravity = Gravity.CENTER },
                        Ui.lp(t = 4),
                    )
                    cell.addView(column, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER))
                }
                row.addView(cell, LinearLayout.LayoutParams(0, Ui.MATCH, 1f).apply {
                    if (col < columns - 1) rightMargin = Ui.u(6)
                })
            }
            if (r < rows - 1) root.addView(Ui.spacer(c, Ui.u(6)))
        }
        return root
    }
}
