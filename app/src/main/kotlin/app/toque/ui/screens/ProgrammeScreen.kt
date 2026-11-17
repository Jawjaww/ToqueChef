package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.DoughType
import app.toque.core.machine.EggDoneness
import app.toque.core.machine.EggPilot
import app.toque.core.machine.EggSize
import app.toque.core.machine.DoughGuide
import app.toque.core.machine.DoughKind
import app.toque.core.machine.Ferment
import app.toque.core.machine.KneadPilot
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
    private var variety = choice.variety
    private var eggSize = choice.eggSize
    private var eggDone = choice.eggDone
    private var doughKind = DoughKind.PIZZA
    private var ferment = Ferment.SHORT
    private var freshYeast = true
    private var waterG = 300
    private var durationLabel: TextView? = null
    private var gramsLabel: TextView? = null
    private var eggTimeLabel: TextView? = null
    private var action: View? = null
    private val sizeTiles = ArrayList<FrameLayout>()
    private val doneTiles = ArrayList<FrameLayout>()
    private val riceTiles = ArrayList<FrameLayout>()
    private val doughTiles = ArrayList<FrameLayout>()
    private var doughLabel: TextView? = null

    // Toutes les questions d'un programme tiennent sur un seul écran : le découpage en étapes
    // séparées obligeait à toucher trois fois pour un œuf.
    private val isSummary = true

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)
        // Aucune marge à droite, en haut ni en bas : la photo prend tout l'espace qui reste.
        root.setPadding(Ui.u(24), 0, 0, 0)

        // Les choix ne sont plus enfermés dans une carte : ils vivent sur la page.
        val panel = Ui.vertical(c)
        panel.setPadding(0, Ui.u(16), Ui.u(20), Ui.u(16))
        panel.addView(Ui.text(c, prog.title.uppercase(), 20f, Ui.TEXT3, Ui.MEDIUM).apply { gravity = Gravity.CENTER },
            Ui.lp(Ui.MATCH, Ui.WRAP))
        panel.addView(Ui.spacer(c, Ui.u(18)))
        when (prog) {
            Programme.EGGS -> eggStep(panel)
            Programme.RICE -> riceStep(panel)
            Programme.KNEAD -> kneadStep(panel)
            else -> simpleStep(panel)
        }
        root.addView(panel, LinearLayout.LayoutParams(0, Ui.MATCH, 0.44f))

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

    /** Pétrir d'abord : quelle pâte ? Le type fixe la durée et la vitesse. */
    private fun kneadStep(panel: LinearLayout) {
        panel.addView(sectionLabel(tr("Type de pâte")), Ui.lp(t = 8))
        val row = Ui.horizontal(c)
        panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 12))
        for (k in DoughKind.values()) {
            val tile = square(k.label, Icon.Kind.KNEAD, 2) { doughKind = k; refresh() }
            doughTiles += tile
            row.addView(tile, squareLp(k != DoughKind.LIQUID))
        }
        // Fermentation : c'est elle qui fixe la levure, pas une pesée.
        panel.addView(sectionLabel(tr("Fermentation")), Ui.lp(t = 16))
        val fermRow = Ui.horizontal(c)
        panel.addView(fermRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))
        for (f in Ferment.values()) {
            val chip = Ui.button(c, f.label, Ui.Style.SECONDARY, null, height = 56) { ferment = f; refresh() }
            fermRow.addView(chip, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { rightMargin = Ui.u(8) })
        }
        panel.addView(sectionLabel(tr("Pétrissage")), Ui.lp(t = 20))
        doughLabel = Ui.text(c, "", 46f, Ui.TEXT, Ui.LIGHT)
        panel.addView(doughLabel, Ui.lp(t = 2))
    }

    private fun eggStep(panel: LinearLayout) {
        panel.addView(sectionLabel(tr("Calibre des œufs")), Ui.lp(t = 8))
        val sizeRow = Ui.horizontal(c)
        panel.addView(sizeRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))
        for (s in EggSize.values()) {
            val tile = square(s.label, Icon.Kind.EGG, s.ordinal + 1) { eggSize = s; refresh() }
            sizeTiles += tile
            sizeRow.addView(tile, squareLp(s != EggSize.LARGE))
        }
        panel.addView(sectionLabel(tr("Cuisson voulue")), Ui.lp(t = 18))
        val doneRow = Ui.horizontal(c)
        panel.addView(doneRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))
        for (d in EggDoneness.values()) {
            // Une icône par cuisson : coque ouverte, jaune coulant, jaune ferme.
            val (icon, span) = when (d) {
                EggDoneness.SOFT -> Icon.Kind.EGG_COQUE to 1
                EggDoneness.MEDIUM -> Icon.Kind.EGG_MOLLET to 2
                else -> Icon.Kind.EGG to 2
            }
            val tile = square(d.label, icon, span) { eggDone = d; refresh() }
            doneTiles += tile
            doneRow.addView(tile, squareLp(d != EggDoneness.HARD))
        }
        panel.addView(sectionLabel(tr("Temps de cuisson")), Ui.lp(t = 18))
        eggTimeLabel = Ui.text(c, "", 46f, Ui.TEXT, Ui.LIGHT)
        panel.addView(eggTimeLabel, Ui.lp(t = 2))
    }

    private fun riceStep(panel: LinearLayout) {
        panel.addView(sectionLabel(tr("Variété de riz")), Ui.lp(t = 8))
        var row: LinearLayout? = null
        for ((i, v) in RiceVariety.values().withIndex()) {
            if (i % 2 == 0) {
                row = Ui.horizontal(c)
                panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))
            }
            val tile = square(v.label, Icon.Kind.POT, 2) { variety = v; refresh() }
            riceTiles += tile
            row?.addView(tile, squareLp(i % 2 == 0))
        }
        panel.addView(sectionLabel(tr("Quantité")), Ui.lp(t = 18))
        val gramsRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 76) {
            grams = (grams - RicePilot.STEP_GRAMS).coerceAtLeast(RicePilot.MIN_GRAMS); refresh()
        }, Ui.lp(Ui.u(80), Ui.WRAP))
        gramsLabel = Ui.text(c, "", 46f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        gramsRow.addView(gramsLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        gramsRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 76) {
            grams = (grams + RicePilot.STEP_GRAMS).coerceAtMost(RicePilot.MAX_GRAMS); refresh()
        }, Ui.lp(Ui.u(80), Ui.WRAP))
        panel.addView(gramsRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))
    }

    // ------------------------------------------------------------------ photo + consignes

    private fun photoPanel(): FrameLayout {
        val frame = FrameLayout(c)
        val image = ImageView(c)
        // La photo remplit toute la zone : elle ne flotte plus au milieu avec des bandes blanches.
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        image.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        frame.addView(image, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        // La marche à suivre vit sur la photo, en encarts blancs — plus dans le panneau.
        val tips = Ui.vertical(c)
        for (tip in prog.steps.take(2)) tips.addView(tipCard(tip), Ui.lp(Ui.MATCH, Ui.WRAP, b = 10))
        frame.addView(tips, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply {
            marginStart = Ui.u(16); marginEnd = Ui.u(16); topMargin = Ui.u(16)
        })

        val cta = ctaButton()
        if (cta != null) {
            frame.addView(cta, FrameLayout.LayoutParams(Ui.u(72), Ui.u(72), Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = Ui.u(20); bottomMargin = Ui.u(20)
            })
        }
        return frame
    }

    private fun tipCard(text: String): LinearLayout {
        val card = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        card.setPadding(Ui.u(16), Ui.u(12), Ui.u(16), Ui.u(12))
        card.background = Ui.round(T.TIP_CARD, T.CORNER_SHARP)
        card.addView(Icon(c, Icon.Kind.INFO, Ui.ACCENT), Ui.lp(Ui.u(26), Ui.u(26), r = 12))
        card.addView(Ui.text(c, text, 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.05f) },
            LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { leftMargin = Ui.u(12) })
        return card
    }

    /** Le bouton d'action, posé sur la photo comme dans la référence. */
    private fun ctaButton(): View? {
        val onClick: (() -> Unit) = when (prog) {
            Programme.RICE -> ({ a.push(ProgrammeRunScreen(a, prog, RicePilot.recipe(choice.variety, grams))) })
            Programme.EGGS -> ({ a.push(ProgrammeRunScreen(a, prog, EggPilot.recipe(choice.eggSize, choice.eggDone))) })
            Programme.KNEAD -> ({ a.push(ProgrammeRunScreen(a, prog, KneadPilot.guided(doughKind, waterG, ferment, freshYeast))) })
            else -> ({ a.push(ProgrammeRunScreen(a, prog, simpleRecipe())) })
        }
        // Une flèche dans un rond, posée sur le coin bas-droit de la photo : la page n'a plus de
        // barre d'action pleine largeur, le geste se lit comme « on avance ».
        val ring = FrameLayout(c)
        ring.background = Ui.round(Ui.ACCENT, 999f)
        val glyph = Icon(c, Icon.Kind.CHEVRON, Ui.SURFACE)
        ring.addView(glyph, FrameLayout.LayoutParams(Ui.u(30), Ui.u(30), Gravity.CENTER))
        ring.isClickable = true
        ring.contentDescription = tr("Continuer")
        ring.setOnClickListener { onClick() }
        action = ring
        return ring
    }

    /**
     * Le programme simple devient une recette : les deux premières consignes à cocher, la machine
     * au milieu, la dernière consigne en message de fin.
     */
    private fun simpleRecipe(): app.toque.core.recipes.Recipe {
        val program = when (prog) {
            Programme.KNEAD -> app.toque.core.recipes.StepProgram.KNEAD
            Programme.STEAM -> app.toque.core.recipes.StepProgram.STEAM
            else -> app.toque.core.recipes.StepProgram.TOAST
        }
        val steps = ArrayList<app.toque.core.recipes.Step>()
        for (tip in prog.steps.take(2)) steps += app.toque.core.recipes.Step(text = tip)
        steps += app.toque.core.recipes.Step(
            text = tr("Cuisson lancée."),
            machine = app.toque.core.recipes.StepMachine(program = program, seconds = seconds),
        )
        prog.steps.lastOrNull()?.let { steps += app.toque.core.recipes.Step(text = it) }
        return app.toque.core.recipes.Recipe(
            id = "prog-" + prog.key,
            title = prog.title,
            totalMinutes = (seconds / 60).coerceAtLeast(1),
            difficulty = 1,
            source = app.toque.core.recipes.RecipeSource.USER,
            steps = steps,
        )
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
        box.background = Ui.round(Ui.SURFACE, T.CORNER_SHARP, Ui.STROKE, 1.6f)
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
        paint(sizeTiles, eggSize.ordinal)
        paint(doneTiles, eggDone.ordinal)
        paint(riceTiles, variety.ordinal)
        paint(doughTiles, doughKind.ordinal)
        val plan = DoughGuide.plan(doughKind, waterG, ferment, freshYeast)
        doughLabel?.text = tr("%d s · %d g de farine", plan.seconds, plan.flourG)
        eggTimeLabel?.text = Ui.duration(EggPilot.plan(eggSize, eggDone).seconds)
    }

    /** La tuile choisie se remplit de vert, texte en blanc. */
    private fun paint(tiles: List<FrameLayout>, selected: Int) {
        for ((i, box) in tiles.withIndex()) {
            val on = i == selected
            box.background = Ui.round(
                if (on) Ui.ACCENT else Ui.SURFACE, T.CORNER_SHARP,
                strokeColor = if (on) Ui.ACCENT else Ui.STROKE, strokeWidth = 1.6f,
            )
            val column = box.getChildAt(0) as android.view.ViewGroup
            (column.getChildAt(0) as? Icon)?.color = if (on) Ui.SURFACE else Ui.ACCENT
            (column.getChildAt(1) as? TextView)?.setTextColor(if (on) Ui.SURFACE else Ui.TEXT)
        }
    }

    override fun onSnapshot(s: Snapshot) {
        action?.let { Ui.setButtonEnabled(it, !s.busy) }
    }

    override fun onKnob(delta: Int): Boolean {
        when (prog) {
            Programme.RICE -> {
                grams = (grams + delta * RicePilot.STEP_GRAMS).coerceIn(RicePilot.MIN_GRAMS, RicePilot.MAX_GRAMS)
                refresh()
            }
            Programme.EGGS -> {
                eggDone = EggDoneness.values()[(eggDone.ordinal + delta).coerceIn(0, 2)]
                refresh()
            }
            Programme.KNEAD -> {
                val kinds = DoughKind.values()
                doughKind = kinds[(doughKind.ordinal + delta).coerceIn(0, kinds.size - 1)]
                refresh()
            }
            else -> bump(delta)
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
