package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.Programs
import app.toque.core.machine.RicePilot
import app.toque.core.machine.RiceVariety
import app.toque.core.machine.Snapshot
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.DesignAssets

/**
 * Détail d'un programme : c'est ici, et seulement ici, qu'on règle et qu'on démarre.
 *
 * Pétrir, Vapeur et Sauter gardent un réglage de durée et un bouton de départ. Le Riz passe par un
 * pipeline guidé : on choisit la variété et la quantité, l'eau est calculée, puis l'écran de
 * cuisson déroule pesée, mouillage, cuisson, repos et consigne finale.
 */
class ProgrammeScreen(a: MainActivity, private val prog: Programme) : Screen(a) {
    override val title = prog.title

    private var seconds = when (prog) {
        Programme.KNEAD -> 45
        Programme.STEAM -> 1200
        Programme.SAUTE -> 420
        Programme.RICE -> 0
    }
    private val minSeconds = when (prog) {
        Programme.KNEAD -> 30
        Programme.STEAM -> 300
        Programme.SAUTE -> 180
        Programme.RICE -> 0
    }
    private val maxSeconds = when (prog) {
        Programme.KNEAD -> 120
        Programme.STEAM -> 3600
        Programme.SAUTE -> 840
        Programme.RICE -> 0
    }
    private val stepSeconds = when (prog) {
        Programme.KNEAD -> 5
        Programme.STEAM -> 60
        Programme.SAUTE -> 30
        Programme.RICE -> 0
    }

    private var variety = RiceVariety.JASMINE
    private var grams = 300

    private lateinit var durationLabel: TextView
    private lateinit var waterLabel: TextView
    private lateinit var ratioLabel: TextView
    private val varietyChips = ArrayList<TextView>()
    private lateinit var action: View
    private lateinit var gramsLabel: TextView

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(24), Ui.u(10), Ui.u(24), Ui.u(20))

        val head = Ui.horizontal(c, Gravity.TOP)
        val photo = ImageView(c)
        photo.scaleType = ImageView.ScaleType.CENTER_CROP
        photo.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        head.addView(photo, LinearLayout.LayoutParams(Ui.u(220), Ui.u(160)).apply { topMargin = Ui.u(4) })
        val texts = Ui.vertical(c)
        texts.setPadding(Ui.u(20), 0, 0, 0)
        val titleRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        titleRow.addView(Icon(c, prog.icon, Ui.ACCENT), Ui.lp(Ui.u(30), Ui.u(30), r = 12))
        titleRow.addView(Ui.text(c, prog.title, 32f, Ui.TEXT, Ui.MEDIUM))
        texts.addView(titleRow)
        texts.addView(Ui.text(c, prog.description, 18f, Ui.TEXT2), Ui.lp(t = 8))
        head.addView(texts, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        root.addView(head)

        root.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))

        if (prog == Programme.RICE) buildRice(root) else buildSimple(root)
        return root
    }

    // ------------------------------------------------------------------ programmes simples

    private fun buildSimple(root: LinearLayout) {
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 64) { bump(-1) }, Ui.lp(Ui.u(72), Ui.WRAP))
        durationLabel = Ui.text(c, "", 46f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        row.addView(durationLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 64) { bump(1) }, Ui.lp(Ui.u(72), Ui.WRAP))
        root.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, b = 14))

        action = Ui.button(c, tr("Démarrer"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 72) {
            a.startJob(job())
        }
        root.addView(action, Ui.lp(Ui.WRAP, Ui.WRAP))
        refresh()
    }

    private fun bump(dir: Int) {
        seconds = (seconds + dir * stepSeconds).coerceIn(minSeconds, maxSeconds)
        refresh()
    }

    private fun job() = when (prog) {
        Programme.KNEAD -> Programs.knead(seconds * 1000L)
        Programme.STEAM -> Programs.steam(seconds * 1000L)
        Programme.SAUTE -> Programs.toast(seconds * 1000L)
        Programme.RICE -> Programs.rest(RicePilot.REST_SECONDS * 1000L)
    }

    // ------------------------------------------------------------------ pipeline du riz

    private fun buildRice(root: LinearLayout) {
        root.addView(Ui.text(c, tr("Variété de riz"), 17f, Ui.TEXT2), Ui.lp(b = 6))
        val chips = Ui.horizontal(c)
        for (v in RiceVariety.values()) {
            val chip = Ui.toggleChip(c, v.label, v == variety) {
                variety = v
                refresh()
            }
            varietyChips += chip
            chips.addView(chip, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        }
        root.addView(chips)

        root.addView(Ui.text(c, tr("Riz pesé"), 17f, Ui.TEXT2), Ui.lp(t = 14, b = 6))
        val gramsRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 60) {
            grams = (grams - RicePilot.STEP_GRAMS).coerceAtLeast(RicePilot.MIN_GRAMS); refresh()
        }, Ui.lp(Ui.u(68), Ui.WRAP))
        gramsLabel = Ui.text(c, "", 40f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        gramsRow.addView(gramsLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 60) {
            grams = (grams + RicePilot.STEP_GRAMS).coerceAtMost(RicePilot.MAX_GRAMS); refresh()
        }, Ui.lp(Ui.u(68), Ui.WRAP))
        root.addView(gramsRow, Ui.lp(b = 10))

        waterLabel = Ui.text(c, "", 26f, Ui.TEXT, Ui.MEDIUM)
        root.addView(waterLabel, Ui.lp(t = 6))
        ratioLabel = Ui.text(c, "", 16f, Ui.TEXT2)
        root.addView(ratioLabel, Ui.lp(t = 2))

        root.addView(
            Ui.text(c, tr("Cuisson 100 °C, vitesse 1, puis repos 10 min couvercle fermé. Ne mixez pas."), 16f, Ui.TEXT2),
            Ui.lp(t = 12, b = 14),
        )

        action = Ui.button(c, tr("Lancer le guide"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 72) {
            a.push(CookScreen(a, RicePilot.recipe(variety, grams), 0))
        }
        root.addView(action, Ui.lp(Ui.WRAP, Ui.WRAP))
        refresh()
    }

    // ------------------------------------------------------------------ état

    private fun refresh() {
        if (prog == Programme.RICE) {
            val plan = RicePilot.plan(variety, grams)
            gramsLabel.text = "$grams g"
            waterLabel.text = tr("Eau : %d g", plan.waterGrams)
            ratioLabel.text = tr(
                "soit %.2f fois le poids du riz · cuisson %d min · repos 10 min",
                plan.waterGrams.toFloat() / grams, plan.cookSeconds / 60,
            )
            for ((i, chip) in varietyChips.withIndex()) {
                val on = RiceVariety.values()[i] == variety
                chip.isSelected = on
                chip.setTextColor(if (on) Ui.SURFACE else Ui.TEXT)
                app.toque.ui.design.Focusable.states(
                    chip, 40f, normal = if (on) Ui.BRAND else Ui.SURFACE2, pressed = Ui.SURFACE3, selected = Ui.BRAND,
                )
            }
            return
        }
        durationLabel.text = Ui.duration(seconds)
    }

    override fun onSnapshot(s: Snapshot) {
        if (::action.isInitialized) Ui.setButtonEnabled(action, !s.busy)
    }

    override fun onKnob(delta: Int): Boolean {
        if (prog == Programme.RICE) {
            grams = (grams + delta * RicePilot.STEP_GRAMS).coerceIn(RicePilot.MIN_GRAMS, RicePilot.MAX_GRAMS)
            refresh()
        } else {
            bump(delta)
        }
        return true
    }

    override fun onKnobPress(): Boolean {
        if (a.snapshot.busy) return true
        if (prog == Programme.RICE) a.push(CookScreen(a, RicePilot.recipe(variety, grams), 0))
        else a.startJob(job())
        return true
    }
}
