package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.EggDoneness
import app.toque.core.machine.EggPilot
import app.toque.core.machine.EggSize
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
 * Configuration d'un programme : marche à suivre à gauche, photo entière à droite.
 *
 * Le panneau ne répète plus la phrase de la carte : il liste les étapes que l'utilisateur doit
 * suivre, puis les choix propres au programme — durée, variété de riz, calibre et cuisson des œufs.
 */
class ProgrammeScreen(a: MainActivity, private val prog: Programme) : Screen(a) {
    override val title = prog.title

    private var seconds = when (prog) {
        Programme.KNEAD -> 45
        Programme.STEAM -> 1200
        Programme.SAUTE -> 420
        else -> 0
    }
    private val minSeconds = when (prog) {
        Programme.KNEAD -> 30
        Programme.STEAM -> 300
        Programme.SAUTE -> 180
        else -> 0
    }
    private val maxSeconds = when (prog) {
        Programme.KNEAD -> 120
        Programme.STEAM -> 3600
        Programme.SAUTE -> 840
        else -> 0
    }
    private val stepSeconds = when (prog) {
        Programme.KNEAD -> 5
        Programme.STEAM -> 60
        Programme.SAUTE -> 30
        else -> 0
    }

    private var variety = RiceVariety.JASMINE
    private var grams = 300
    private var eggSize = EggSize.MEDIUM
    private var eggDone = EggDoneness.SOFT

    private lateinit var durationLabel: TextView
    private lateinit var gramsLabel: TextView
    private lateinit var eggTimeLabel: TextView
    private lateinit var action: View

    private val tileRows = ArrayList<Pair<FrameLayout, TextView>>()
    private val riceTiles = ArrayList<Pair<FrameLayout, TextView>>()
    private val sizeTiles = ArrayList<Pair<FrameLayout, TextView>>()
    private val doneTiles = ArrayList<Pair<FrameLayout, TextView>>()

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)
        root.setPadding(Ui.u(20), Ui.u(10), Ui.u(20), Ui.u(20))

        val panel = Ui.vertical(c)
        panel.setPadding(Ui.u(22), Ui.u(18), Ui.u(22), Ui.u(18))
        panel.background = Ui.round(app.toque.ui.design.T.CARD_WHITE, 26f, Ui.STROKE, 1.2f)

        val head = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        head.addView(Icon(c, prog.icon, Ui.ACCENT), Ui.lp(Ui.u(32), Ui.u(32), r = 14))
        head.addView(Ui.text(c, prog.title, 36f, Ui.TEXT, Ui.MEDIUM))
        panel.addView(head)
        panel.addView(stepsBlock(), Ui.lp(t = 10))

        when (prog) {
            Programme.RICE -> buildRice(panel)
            Programme.EGGS -> buildEggs(panel)
            else -> buildSimple(panel)
        }

        root.addView(panel, LinearLayout.LayoutParams(0, Ui.MATCH, 0.44f).apply { rightMargin = Ui.u(20) })

        val image = ImageView(c)
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        image.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        image.background = Ui.round(app.toque.ui.design.T.CARD_WHITE, 26f, Ui.STROKE, 1.2f)
        root.addView(image, LinearLayout.LayoutParams(0, Ui.MATCH, 0.56f))

        refresh()
        return root
    }

    /** La marche à suivre, numérotée : c'est elle qui remplace la phrase répétée de la carte. */
    private fun stepsBlock(): LinearLayout {
        val block = Ui.vertical(c)
        for ((i, step) in prog.steps.withIndex()) {
            val row = Ui.horizontal(c, Gravity.TOP)
            val number = Ui.text(c, "${i + 1}", 16f, Ui.ACCENT, Ui.MEDIUM)
            row.addView(number, Ui.lp(Ui.u(26), Ui.WRAP))
            row.addView(Ui.text(c, step, 15f, Ui.TEXT2).apply { setLineSpacing(0f, 1.0f) },
                LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
            block.addView(row, Ui.lp(t = 4))
        }
        return block
    }

    // ------------------------------------------------------------------ programmes simples

    private fun buildSimple(panel: LinearLayout) {
        panel.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        panel.addView(sectionLabel(tr("Durée")))
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 72) { bump(-1) }, Ui.lp(Ui.u(78), Ui.WRAP))
        durationLabel = Ui.text(c, "", 54f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        row.addView(durationLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 72) { bump(1) }, Ui.lp(Ui.u(78), Ui.WRAP))
        panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))

        action = Ui.button(c, tr("Démarrer"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 88, textSize = 26f) {
            a.startJob(job())
        }
        panel.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP, t = 18))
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
        Programme.EGGS -> Programs.rest(EggPilot.plan(eggSize, eggDone).seconds * 1000L)
    }

    // ------------------------------------------------------------------ riz

    private fun buildRice(panel: LinearLayout) {
        panel.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        panel.addView(sectionLabel(tr("Variété de riz")), Ui.lp(t = 14))
        val line = Ui.horizontal(c)
        panel.addView(line, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))
        for ((i, v) in RiceVariety.values().withIndex()) {
            if (i == 2) panel.addView(Ui.horizontal(c)) // ligne suivante, ajoutée ci-dessous
            val tile = tile(v.label, 68)
            tile.first.setOnClickListener { variety = v; refresh() }
            riceTiles += tile
            if (i % 2 == 0) (panel.getChildAt(panel.childCount - 1) as LinearLayout).addView(
                tile.first, LinearLayout.LayoutParams(0, Ui.u(68), 1f).apply { rightMargin = Ui.u(12) },
            ) else (panel.getChildAt(panel.childCount - 1) as LinearLayout).addView(
                tile.first, LinearLayout.LayoutParams(0, Ui.u(68), 1f),
            )
        }

        panel.addView(sectionLabel(tr("Quantité")), Ui.lp(t = 14))
        val gramsRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 64) {
            grams = (grams - RicePilot.STEP_GRAMS).coerceAtLeast(RicePilot.MIN_GRAMS); refresh()
        }, Ui.lp(Ui.u(70), Ui.WRAP))
        gramsLabel = Ui.text(c, "", 44f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        gramsRow.addView(gramsLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 64) {
            grams = (grams + RicePilot.STEP_GRAMS).coerceAtMost(RicePilot.MAX_GRAMS); refresh()
        }, Ui.lp(Ui.u(70), Ui.WRAP))
        panel.addView(gramsRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 6))

        action = Ui.button(c, tr("Lancer le guide"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 76, textSize = 21f) {
            a.push(CookScreen(a, RicePilot.recipe(variety, grams), 0))
        }
        panel.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))
    }

    // ------------------------------------------------------------------ œufs

    private fun buildEggs(panel: LinearLayout) {
        panel.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        panel.addView(sectionLabel(tr("Calibre des œufs")), Ui.lp(t = 14))
        val sizeLine = Ui.horizontal(c)
        panel.addView(sizeLine, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))
        for (s in EggSize.values()) {
            val tile = tile(s.label, 64)
            tile.first.setOnClickListener { eggSize = s; refresh() }
            sizeTiles += tile
            sizeLine.addView(tile.first, LinearLayout.LayoutParams(0, Ui.u(64), 1f).apply {
                if (s != EggSize.LARGE) rightMargin = Ui.u(10)
            })
        }

        panel.addView(sectionLabel(tr("Cuisson voulue")), Ui.lp(t = 14))
        val doneLine = Ui.horizontal(c)
        panel.addView(doneLine, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))
        for (d in EggDoneness.values()) {
            val tile = tile(d.label, 64)
            tile.first.setOnClickListener { eggDone = d; refresh() }
            doneTiles += tile
            doneLine.addView(tile.first, LinearLayout.LayoutParams(0, Ui.u(64), 1f).apply {
                if (d != EggDoneness.HARD) rightMargin = Ui.u(10)
            })
        }

        // Le temps est calculé, pas saisi : on l'affiche comme la référence affiche « min / sec ».
        panel.addView(sectionLabel(tr("Temps de cuisson")), Ui.lp(t = 14))
        eggTimeLabel = Ui.text(c, "", 40f, Ui.TEXT, Ui.LIGHT)
        panel.addView(eggTimeLabel, Ui.lp(t = 2))

        action = Ui.button(c, tr("Lancer le guide"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 76, textSize = 21f) {
            a.push(CookScreen(a, EggPilot.recipe(eggSize, eggDone), 0))
        }
        panel.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP, t = 16))
    }

    // ------------------------------------------------------------------ outils

    private fun sectionLabel(text: String) =
        Ui.text(c, text.uppercase(), 16f, Ui.TEXT3, Ui.MEDIUM)

    private fun tile(label: String, heightUnits: Int): Pair<FrameLayout, TextView> {
        val box = FrameLayout(c)
        val text = Ui.text(c, label, 20f, Ui.TEXT, Ui.MEDIUM)
        text.gravity = Gravity.CENTER
        box.addView(text, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER))
        box.isClickable = true
        return box to text
    }

    private fun paint(tiles: List<Pair<FrameLayout, TextView>>, selected: Int) {
        for ((i, tile) in tiles.withIndex()) {
            val on = i == selected
            tile.first.background = Ui.round(
                if (on) Ui.ACCENT else Ui.SURFACE, 18f,
                strokeColor = if (on) Ui.ACCENT else Ui.STROKE, strokeWidth = 1.6f,
            )
            tile.second.setTextColor(if (on) Ui.SURFACE else Ui.TEXT)
        }
    }

    private fun refresh() {
        when (prog) {
            Programme.RICE -> {
                gramsLabel.text = "$grams g"
                paint(riceTiles, variety.ordinal)
            }
            Programme.EGGS -> {
                paint(sizeTiles, eggSize.ordinal)
                paint(doneTiles, eggDone.ordinal)
                eggTimeLabel.text = Ui.duration(EggPilot.plan(eggSize, eggDone).seconds)
            }
            else -> durationLabel.text = Ui.duration(seconds)
        }
    }

    override fun onSnapshot(s: Snapshot) {
        if (::action.isInitialized) Ui.setButtonEnabled(action, !s.busy)
    }

    override fun onKnob(delta: Int): Boolean {
        when (prog) {
            Programme.RICE -> {
                grams = (grams + delta * RicePilot.STEP_GRAMS).coerceIn(RicePilot.MIN_GRAMS, RicePilot.MAX_GRAMS)
                refresh()
            }
            Programme.EGGS -> {
                eggDone = EggDoneness.values()[(eggDone.ordinal + delta).coerceIn(0, EggDoneness.values().size - 1)]
                refresh()
            }
            else -> bump(delta)
        }
        return true
    }

    override fun onKnobPress(): Boolean {
        if (a.snapshot.busy) return true
        when (prog) {
            Programme.RICE -> a.push(CookScreen(a, RicePilot.recipe(variety, grams), 0))
            Programme.EGGS -> a.push(CookScreen(a, EggPilot.recipe(eggSize, eggDone), 0))
            else -> a.startJob(job())
        }
        return true
    }
}
