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
 * Configuration d'un programme : réglages à gauche, photo entière à droite.
 *
 * Les consignes ne prennent pas de place dans le panneau : elles sont posées **sur la photo**, en
 * bas, sur un dégradé sombre. C'est ce qui laisse le panneau respirer et la photo occuper la moitié
 * de l'écran — l'inverse de l'écran précédent, qui empilait du texte dans des colonnes.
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
    private lateinit var overlay: TextView
    private lateinit var gramsLabel: TextView
    private val varietyRows = ArrayList<LinearLayout>()
    private val varietyLabels = ArrayList<TextView>()
    private lateinit var action: View

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)
        root.setPadding(Ui.u(20), Ui.u(10), Ui.u(20), Ui.u(20))

        // ---- panneau de gauche
        val panel = Ui.vertical(c)
        panel.setPadding(Ui.u(22), Ui.u(20), Ui.u(22), Ui.u(20))
        panel.background = Ui.round(app.toque.ui.design.T.CARD_WHITE, 26f, Ui.STROKE, 1.2f)

        val head = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        head.addView(Icon(c, prog.icon, Ui.ACCENT), Ui.lp(Ui.u(30), Ui.u(30), r = 14))
        head.addView(Ui.text(c, prog.title, 46f, Ui.TEXT, Ui.MEDIUM))
        panel.addView(head)
        panel.addView(Ui.text(c, prog.description, 23f, Ui.TEXT2).apply { setLineSpacing(0f, 1.15f) }, Ui.lp(t = 6))

        if (prog == Programme.RICE) buildRice(panel) else buildSimple(panel)

        root.addView(
            panel,
            LinearLayout.LayoutParams(0, Ui.MATCH, 0.44f).apply { rightMargin = Ui.u(20) },
        )

        // ---- photo de droite, entière, avec la consigne posée dessus
        val frame = android.widget.FrameLayout(c)
        val image = ImageView(c)
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        image.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        image.clipToOutline = true
        image.background = Ui.round(app.toque.ui.design.T.CARD_WHITE, 26f)
        frame.addView(image, android.widget.FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        overlay = Ui.text(c, "", 22f, Ui.SURFACE, Ui.MEDIUM)
        overlay.setPadding(Ui.u(20), Ui.u(16), Ui.u(20), Ui.u(18))
        overlay.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(
                app.toque.ui.design.T.SCRIM_START,
                app.toque.ui.design.T.SCRIM_MID,
                app.toque.ui.design.T.SCRIM_END,
            ),
        )
        frame.addView(
            overlay,
            android.widget.FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM).apply {
                marginStart = Ui.u(14); marginEnd = Ui.u(14); bottomMargin = Ui.u(14)
            },
        )
        root.addView(frame, LinearLayout.LayoutParams(0, Ui.MATCH, 0.56f))

        refresh()
        return root
    }

    // ------------------------------------------------------------------ programmes simples

    private fun buildSimple(panel: LinearLayout) {
        panel.addView(Ui.text(c, tr("Durée"), 22f, Ui.TEXT3, Ui.MEDIUM), Ui.lp(t = 22))
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 76) { bump(-1) }, Ui.lp(Ui.u(84), Ui.WRAP))
        durationLabel = Ui.text(c, "", 60f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        row.addView(durationLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 76) { bump(1) }, Ui.lp(Ui.u(84), Ui.WRAP))
        panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 6))

        // Le vide respire entre les réglages et l'action, qui reste ancrée en bas du panneau.
        panel.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        action = Ui.button(c, tr("Démarrer"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 92, textSize = 28f) {
            a.startJob(job())
        }
        panel.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP))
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

    private fun buildRice(panel: LinearLayout) {
        panel.addView(Ui.text(c, tr("Variété de riz"), 22f, Ui.TEXT3, Ui.MEDIUM), Ui.lp(t = 22))
        for (v in RiceVariety.values()) {
            val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
            row.setPadding(Ui.u(14), Ui.u(10), Ui.u(14), Ui.u(10))
            val label = Ui.text(c, v.label, 26f, Ui.TEXT, Ui.MEDIUM)
            row.addView(label)
            row.isClickable = true
            row.setOnClickListener { variety = v; refresh() }
            varietyRows += row
            varietyLabels += label
            panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 6))
        }

        panel.addView(Ui.text(c, tr("Quantité"), 22f, Ui.TEXT3, Ui.MEDIUM), Ui.lp(t = 14))
        val gramsRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 70) {
            grams = (grams - RicePilot.STEP_GRAMS).coerceAtLeast(RicePilot.MIN_GRAMS); refresh()
        }, Ui.lp(Ui.u(62), Ui.WRAP))
        gramsLabel = Ui.text(c, "", 50f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        gramsRow.addView(gramsLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 70) {
            grams = (grams + RicePilot.STEP_GRAMS).coerceAtMost(RicePilot.MAX_GRAMS); refresh()
        }, Ui.lp(Ui.u(62), Ui.WRAP))
        panel.addView(gramsRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 4))

        panel.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        action = Ui.button(c, tr("Lancer le guide"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 92, textSize = 26f) {
            a.push(CookScreen(a, RicePilot.recipe(variety, grams), 0))
        }
        panel.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP))
    }

    // ------------------------------------------------------------------ état

    private fun refresh() {
        if (prog == Programme.RICE) {
            val plan = RicePilot.plan(variety, grams)
            gramsLabel.text = "$grams g"
            for ((i, row) in varietyRows.withIndex()) {
                val on = RiceVariety.values()[i] == variety
                row.background = Ui.round(if (on) Ui.ACCENT else Ui.SURFACE, 16f)
                varietyLabels[i].setTextColor(if (on) Ui.SURFACE else Ui.TEXT)
            }
            // La consigne vit sur la photo : eau calculée, cuisson, repos.
            overlay.text = tr(
                "Eau : %d g · cuisson %d min · repos 10 min. Couvercle fermé, ne mixez pas.",
                plan.waterGrams, plan.cookSeconds / 60,
            )
            return
        }
        durationLabel.text = Ui.duration(seconds)
        overlay.text = when (prog) {
            Programme.KNEAD -> tr("Pas de chauffe en pétrissage. Vitesse 4 maximum.")
            Programme.STEAM -> tr("Au moins 500 g d'eau dans le bol. La lame reste immobile.")
            Programme.SAUTE -> tr("Rissoler se fait en sens inverse, vitesse 1 maximum.")
            Programme.RICE -> ""
        }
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
