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
import app.toque.ui.design.T

/** Ce que l'utilisateur a déjà choisi, transporté d'écran en écran. */
data class Choice(
    val eggSize: EggSize = EggSize.MEDIUM,
    val eggDone: EggDoneness = EggDoneness.SOFT,
    val variety: RiceVariety = RiceVariety.JASMINE,
    val grams: Int = 300,
)

/**
 * Un programme se personnalise **une question par écran**, jamais dans un écran fourre-tout.
 *
 * Chaque étape montre une seule décision, en grands carrés — calibre, cuisson, variété — puis un
 * écran de récapitulatif porte la durée calculée et le départ. La marche à suivre est posée sur la
 * photo, à droite, dans des encarts blancs : le panneau de gauche ne sert qu'à choisir.
 */
class ProgrammeScreen(
    a: MainActivity,
    private val prog: Programme,
    private val step: Int = 0,
    private val choice: Choice = Choice(),
) : Screen(a) {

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

    private var grams = choice.grams
    private var durationLabel: TextView? = null
    private var gramsLabel: TextView? = null
    private var action: View? = null

    /** Nombre d'écrans de questions, hors récapitulatif. */
    private val questionSteps = when (prog) {
        Programme.EGGS, Programme.RICE -> 2
        else -> 0
    }
    private val isSummary = step >= questionSteps

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)
        root.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(18))

        val panel = Ui.vertical(c)
        panel.setPadding(Ui.u(24), Ui.u(22), Ui.u(24), Ui.u(22))
        panel.background = Ui.round(T.CARD_WHITE, 26f, Ui.STROKE, 1.2f)
        panel.addView(Ui.text(c, prog.title.uppercase(), 20f, Ui.TEXT3, Ui.MEDIUM).apply { gravity = Gravity.CENTER },
            Ui.lp(Ui.MATCH, Ui.WRAP))
        panel.addView(Ui.spacer(c, Ui.u(18)))
        when (prog) {
            Programme.EGGS -> eggStep(panel)
            Programme.RICE -> riceStep(panel)
            else -> simpleStep(panel)
        }
        root.addView(panel, LinearLayout.LayoutParams(0, Ui.MATCH, 0.44f).apply { rightMargin = Ui.u(18) })

        root.addView(photoPanel(), LinearLayout.LayoutParams(0, Ui.MATCH, 0.56f))
        refresh()
        return root
    }

    // ------------------------------------------------------------------ questions

    private fun simpleStep(panel: LinearLayout) {
        panel.addView(sectionLabel(tr("Durée")))
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 76) { bump(-1) }, Ui.lp(Ui.u(80), Ui.WRAP))
        durationLabel = Ui.text(c, "", 56f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        row.addView(durationLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 76) { bump(1) }, Ui.lp(Ui.u(80), Ui.WRAP))
        panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))
    }

    private fun eggStep(panel: LinearLayout) {
        when (step) {
            0 -> {
                panel.addView(sectionLabel(tr("Calibre des œufs")))
                val row = Ui.horizontal(c)
                panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 12))
                for (s in EggSize.values()) {
                    row.addView(square(s.label, Icon.Kind.EGG, s.ordinal + 1) {
                        a.push(ProgrammeScreen(a, prog, 1, choice.copy(eggSize = s)))
                    }, squareLp(s != EggSize.LARGE))
                }
            }
            1 -> {
                panel.addView(sectionLabel(tr("Cuisson voulue")))
                val row = Ui.horizontal(c)
                panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 12))
                for (d in EggDoneness.values()) {
                    row.addView(square(d.label, Icon.Kind.EGG, 2) {
                        a.push(ProgrammeScreen(a, prog, 2, choice.copy(eggDone = d)))
                    }, squareLp(d != EggDoneness.HARD))
                }
            }
            else -> {
                panel.addView(sectionLabel(tr("Récapitulatif")))
                panel.addView(recapLine(tr("Calibre"), choice.eggSize.label))
                panel.addView(recapLine(tr("Cuisson"), choice.eggDone.label))
                panel.addView(sectionLabel(tr("Temps de cuisson")), Ui.lp(t = 18))
                panel.addView(Ui.text(c, Ui.duration(EggPilot.plan(choice.eggSize, choice.eggDone).seconds), 52f, Ui.TEXT, Ui.LIGHT))
            }
        }
    }

    private fun riceStep(panel: LinearLayout) {
        when (step) {
            0 -> {
                panel.addView(sectionLabel(tr("Variété de riz")))
                var row: LinearLayout? = null
                for ((i, v) in RiceVariety.values().withIndex()) {
                    if (i % 2 == 0) {
                        row = Ui.horizontal(c)
                        panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 12))
                    }
                    row?.addView(square(v.label, Icon.Kind.POT, 2) {
                        a.push(ProgrammeScreen(a, prog, 1, choice.copy(variety = v)))
                    }, squareLp(i % 2 == 0))
                }
            }
            1 -> {
                panel.addView(sectionLabel(tr("Quantité")))
                val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
                row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 76) {
                    grams = (grams - RicePilot.STEP_GRAMS).coerceAtLeast(RicePilot.MIN_GRAMS); refresh()
                }, Ui.lp(Ui.u(80), Ui.WRAP))
                gramsLabel = Ui.text(c, "", 52f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
                row.addView(gramsLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
                row.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 76) {
                    grams = (grams + RicePilot.STEP_GRAMS).coerceAtMost(RicePilot.MAX_GRAMS); refresh()
                }, Ui.lp(Ui.u(80), Ui.WRAP))
                panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 12))
                action = Ui.button(c, tr("Continuer"), Ui.Style.PRIMARY, Icon.Kind.CHEVRON, height = 84, textSize = 24f) {
                    a.push(ProgrammeScreen(a, prog, 2, choice.copy(grams = grams)))
                }
                panel.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP, t = 20))
            }
            else -> {
                panel.addView(sectionLabel(tr("Récapitulatif")))
                panel.addView(recapLine(tr("Variété"), choice.variety.label))
                panel.addView(recapLine(tr("Riz pesé"), "$grams g"))
                val plan = RicePilot.plan(choice.variety, grams)
                panel.addView(recapLine(tr("Eau"), "${plan.waterGrams} g"))
                panel.addView(Ui.text(c, Ui.duration(plan.cookSeconds), 46f, Ui.TEXT, Ui.LIGHT), Ui.lp(t = 12))
            }
        }
    }

    // ------------------------------------------------------------------ photo + consignes

    private fun photoPanel(): FrameLayout {
        val frame = FrameLayout(c)
        val image = ImageView(c)
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        image.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        image.background = Ui.round(T.CARD_WHITE, 26f, Ui.STROKE, 1.2f)
        frame.addView(image, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        // La marche à suivre vit sur la photo, en encarts blancs — plus dans le panneau.
        val tips = Ui.vertical(c)
        for (tip in prog.steps.take(2)) tips.addView(tipCard(tip), Ui.lp(Ui.MATCH, Ui.WRAP, b = 10))
        frame.addView(tips, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply {
            marginStart = Ui.u(16); marginEnd = Ui.u(16); topMargin = Ui.u(16)
        })

        val cta = ctaButton()
        if (cta != null) {
            frame.addView(cta, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM).apply {
                marginStart = Ui.u(16); marginEnd = Ui.u(16); bottomMargin = Ui.u(16)
            })
        }
        return frame
    }

    private fun tipCard(text: String): LinearLayout {
        val card = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        card.setPadding(Ui.u(16), Ui.u(12), Ui.u(16), Ui.u(12))
        card.background = Ui.round(T.TIP_CARD, 18f)
        card.addView(Icon(c, Icon.Kind.INFO, Ui.ACCENT), Ui.lp(Ui.u(26), Ui.u(26), r = 12))
        card.addView(Ui.text(c, text, 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.05f) },
            LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { leftMargin = Ui.u(12) })
        return card
    }

    /** Le bouton d'action, posé sur la photo comme dans la référence. */
    private fun ctaButton(): View? = when {
        prog == Programme.RICE && isSummary ->
            Ui.button(c, tr("Démarrage"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 88, textSize = 26f) {
                a.push(CookScreen(a, RicePilot.recipe(choice.variety, grams), 0, prog.photo))
            }
        prog == Programme.EGGS && isSummary ->
            Ui.button(c, tr("Démarrage"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 88, textSize = 26f) {
                a.push(CookScreen(a, EggPilot.recipe(choice.eggSize, choice.eggDone), 0, prog.photo))
            }
        prog == Programme.EGGS || prog == Programme.RICE -> null
        else -> Ui.button(c, tr("Démarrage"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 88, textSize = 26f) {
            a.startJob(job())
        }.also { action = it }
    }

    private fun job() = when (prog) {
        Programme.KNEAD -> Programs.knead(seconds * 1000L)
        Programme.STEAM -> Programs.steam(seconds * 1000L)
        Programme.SAUTE -> Programs.toast(seconds * 1000L)
        Programme.EGGS -> Programs.rest(EggPilot.plan(choice.eggSize, choice.eggDone).seconds * 1000L)
        Programme.RICE -> Programs.rest(RicePilot.REST_SECONDS * 1000L)
    }

    // ------------------------------------------------------------------ outils

    private fun sectionLabel(text: String) = Ui.text(c, text.uppercase(), 19f, Ui.TEXT3, Ui.MEDIUM)

    private fun recapLine(label: String, value: String): LinearLayout {
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Ui.text(c, label, 22f, Ui.TEXT3), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Ui.text(c, value, 26f, Ui.TEXT, Ui.MEDIUM))
        row.setPadding(0, Ui.u(10), 0, 0)
        return row
    }

    private fun squareLp(gap: Boolean) = LinearLayout.LayoutParams(0, Ui.u(140), 1f).apply {
        if (gap) rightMargin = Ui.u(12)
    }

    /** Le carré de choix : pictogramme puis libellé, comme la capture. */
    private fun square(label: String, icon: Icon.Kind, weight: Int, onPick: () -> Unit): FrameLayout {
        val box = FrameLayout(c)
        box.background = Ui.round(Ui.SURFACE, 20f, Ui.STROKE, 1.6f)
        val column = Ui.vertical(c, Gravity.CENTER)
        column.addView(Icon(c, icon, Ui.ACCENT), Ui.lp(Ui.u(weight * 16 + 24), Ui.u(weight * 16 + 24)))
        // Largeur imposée par la tuile : sans elle, le libellé débordait et se faisait couper.
        column.addView(
            Ui.text(c, label, 20f, Ui.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER; maxLines = 2 },
            LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = Ui.u(10) },
        )
        box.addView(column, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
            marginStart = Ui.u(8); marginEnd = Ui.u(8)
        })
        box.isClickable = true
        box.setOnClickListener { onPick() }
        return box
    }

    private fun refresh() {
        durationLabel?.text = Ui.duration(seconds)
        gramsLabel?.text = "$grams g"
    }

    override fun onSnapshot(s: Snapshot) {
        action?.let { Ui.setButtonEnabled(it, !s.busy) }
    }

    override fun onKnob(delta: Int): Boolean {
        when {
            prog == Programme.RICE && step == 1 -> {
                grams = (grams + delta * RicePilot.STEP_GRAMS).coerceIn(RicePilot.MIN_GRAMS, RicePilot.MAX_GRAMS)
                refresh()
            }
            prog != Programme.RICE && prog != Programme.EGGS -> bump(delta)
        }
        return true
    }

    override fun onKnobPress(): Boolean {
        if (a.snapshot.busy) return true
        if (isSummary) {
            action?.performClick()
            return true
        }
        return false
    }

    private fun bump(dir: Int) {
        seconds = (seconds + dir * stepSeconds).coerceIn(minSeconds, maxSeconds)
        refresh()
    }
}
