package app.toque.ui.screens
import app.toque.ui.Knobs
import app.toque.ui.KnobAdjustable

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.EventType
import app.toque.core.machine.JobKind
import app.toque.core.machine.JobState
import app.toque.core.machine.Prolong

import app.toque.core.machine.MachineEvent
import app.toque.core.machine.Snapshot
import app.toque.core.machine.StirMode
import app.toque.core.recipes.Recipe
import app.toque.core.protocol.Mcc
import app.toque.core.recipes.StepProgram
import app.toque.core.recipes.Step
import app.toque.ui.ChromeStyle
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.CookingCard
import app.toque.ui.design.DesignAssets
import app.toque.ui.design.NeonArrow
import app.toque.ui.design.T

/** Gestes d'avant-machine, puis le programme machine. */
private data class Segment(val prep: List<Step>, val machine: Step)

/** Coupe la recette en segments ; renvoie aussi les consignes qui suivent la dernière machine. */
private fun splitSegments(steps: List<Step>): Pair<List<Segment>, List<Step>> {
    val segments = ArrayList<Segment>()
    var pending = ArrayList<Step>()
    for (s in steps) {
        if (s.machine != null) {
            segments += Segment(pending, s)
            pending = ArrayList()
        } else {
            pending += s
        }
    }
    return segments to pending
}

/**
 * Exécution d'un programme automatique.
 *
 * Les gestes à faire avant la machine sont **une liste de cases à cocher**, réunies sur un seul
 * écran : on ne fait pas défiler quatre écrans pour piquer des œufs et verser de l'eau. Tant que
 * tout n'est pas coché, « Démarrer » reste inerte ; une fois lancé, la machine cuisine, et à la
 * fin l'écran annonce la cuisson terminée puis donne le dernier geste à faire.
 */
class ProgrammeRunScreen(
    a: MainActivity,
    private val prog: Programme,
    private val recipe: Recipe,
) : Screen(a) {

    override val hideMachineBar: Boolean get() = false
    override val title = prog.title

    private enum class Phase { PREP, READY, RUNNING, DONE }

    private var phase = Phase.PREP
    /**
     * Le guide découpe la recette en segments : des gestes à faire, puis un programme machine.
     * Un sauté avec oignon/ail en a deux ; les autres programmes un seul.
     */
    private val parsed = splitSegments(recipe.steps)
    private val segments: List<Segment> = parsed.first
    private val finalText: String = parsed.second.lastOrNull()?.text ?: ""
    private var segmentIndex = 0
    private val prep: List<Step> get() = segments.getOrNull(segmentIndex)?.prep ?: emptyList()
    private val machine: Step? get() = segments.getOrNull(segmentIndex)?.machine
    /** Un écran par geste : on ne montre que l'étape en cours. */
    private var prepIndex = 0
    /** Durée de base du programme et écart réglé sur l'écran « Prêt ». */
    private var baseSeconds = 0
    private var adjustSeconds = 0
    private var addedSeconds = 0
    /** Cible d'eau recalculée d'après le riz réellement pesé. */
    private var waterTargetG = 0
    /** Arrêt demandé par l'utilisateur : l'écran le dit, au lieu de laisser « en cours ». */
    private var stopped = false
    /** Minutes ajoutées au programme terminé, avant de le relancer. */
    private var extraSeconds = 0
    /** Dernier instantané : la durée totale vient de la machine, pas d'un compteur d'écran. */
    private var lastSnapshot: Snapshot? = null
    private var shownTotalSec = -1
    /** Le conseil de repos ne se dit qu'une fois par travail. */
    private var advisedRest = false
    /** Durée nominale du programme : repartir après un arrêt repart de là. */
    private val nominalSeconds: Int get() = machine?.machine?.seconds ?: baseSeconds

    private lateinit var action: View
    private lateinit var cardTitle: TextView
    private lateinit var personnaliser: View
    private lateinit var prolongCaption: TextView
    private lateinit var description: TextView
    private lateinit var cardChips: LinearLayout
    private lateinit var prevButton: LinearLayout
    private lateinit var primaryButton: LinearLayout
    private lateinit var primaryLabel: TextView
    private lateinit var actions: LinearLayout
    private lateinit var stepText: TextView
    private lateinit var weighValue: TextView
    private lateinit var weighUnit: TextView
    private lateinit var weighTarget: TextView
    private lateinit var weighHint: TextView
    private lateinit var weighBox: LinearLayout
    private lateinit var weighIcon: Icon
    private var weighDial: app.toque.ui.WeighDial? = null
    private lateinit var timeRow: LinearLayout
    private lateinit var timeText: TextView
    private lateinit var prolongRow: LinearLayout
    private var bgView: View? = null

    override val chrome: ChromeStyle get() = ChromeStyle.Context(prog.runTitle, subtitle())

    private fun subtitle(): String = when (phase) {
        Phase.PREP -> tr("Préparation %d/%d", prepIndex + 1, prep.size.coerceAtLeast(1))
        Phase.READY -> tr("Prêt")
        Phase.RUNNING -> tr("Programme en cours")
        Phase.DONE -> if (stopped) tr("Cuisson arrêtée") else tr("Cuisson terminée")
    }

    /** Photo plein écran derrière le chrome et la carte. */
    override fun background(): View? {
        val v = bgView ?: run {
            if (prog.backgroundPhoto.isEmpty()) {
                View(c).apply { setBackgroundColor(T.BAR_SOLID) }
            } else {
                FrameLayout(c).apply {
                    addView(ImageView(c).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setBackgroundColor(T.BAR_DARK)
                        DesignAssets.bitmap(c, prog.backgroundPhoto)?.let { setImageBitmap(it) }
                    }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    // La photo du bol est le décor du pétrissage : une flèche tombe dans
                    // l'ouverture. Les autres programmes gardent leur photo sans flèche.
                    if (prog.key == "knead") {
                        // Même silhouette que l'illustration fournie, mais entièrement
                        // verte : aucun liseré blanc.
                        val arrow = NeonArrow(c)
                        addView(arrow, FrameLayout.LayoutParams(Ui.u(100), Ui.u(150), Gravity.TOP or Gravity.START).apply {
                            leftMargin = Ui.u(690)
                            topMargin = Ui.u(90)
                        })
                        ObjectAnimator.ofFloat(arrow, "translationY", 0f, Ui.u(10).toFloat()).apply {
                            duration = 620
                            repeatMode = ValueAnimator.REVERSE
                            repeatCount = ValueAnimator.INFINITE
                            interpolator = DecelerateInterpolator()
                            start()
                        }
                    }
                }
            }
        }.also { bgView = it }
        return v
    }

    override fun build(): View {
        val root = FrameLayout(c)

        // Une seule carte blanche à gauche, sur la photo : le contenu change avec la phase.
        val card = CookingCard(c)

        // Titre en haut, réglage discret à sa droite : l'icône parle mieux qu'un gros mot.
        val header = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        cardTitle = Ui.text(c, "", 30f, Ui.TEXT, Ui.BOLD)
        val gear = FrameLayout(c)
        gear.contentDescription = tr("Personnaliser")
        gear.addView(Icon(c, Icon.Kind.SETTINGS, Ui.TEXT2), FrameLayout.LayoutParams(Ui.u(26), Ui.u(26), Gravity.CENTER))
        gear.background = Ui.pressable(Ui.round(T.CLEAR, 999f), 999f)
        gear.isClickable = true
        gear.setOnClickListener { customize() }
        personnaliser = gear
        header.addView(cardTitle, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        header.addView(gear, Ui.lp(Ui.u(44), Ui.u(44)))
        card.addView(header)

        description = Ui.text(c, "", 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.2f) }
        card.addView(description, Ui.lp(t = 10))

        stepText = Ui.text(c, "", 24f, Ui.TEXT).apply { setLineSpacing(0f, 1.15f) }
        card.addView(stepText, Ui.lp(t = 10))

        weighBox = Ui.vertical(c, Gravity.CENTER)
        weighIcon = Icon(c, Icon.Kind.SCALE, Ui.ACCENT)
        weighBox.addView(weighIcon, LinearLayout.LayoutParams(Ui.u(60), Ui.u(60)))
        val valueRow = Ui.horizontal(c, Gravity.CENTER or Gravity.BOTTOM)
        weighValue = Ui.text(c, "—", 42f, Ui.TEXT, Ui.LIGHT)
        weighUnit = Ui.text(c, "g", 20f, Ui.TEXT2, Ui.THIN)
        valueRow.addView(weighValue)
        valueRow.addView(weighUnit, Ui.lp(Ui.WRAP, Ui.WRAP, l = 6, b = 5))
        weighBox.addView(valueRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 2))
        // L'objectif et l'écart sont deux lignes distinctes : jamais un texte coupé au milieu.
        weighTarget = Ui.text(c, "", 20f, Ui.TEXT2, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
        weighBox.addView(weighTarget, Ui.lp(Ui.MATCH, Ui.WRAP, t = 2))
        weighHint = Ui.text(c, "", 20f, Ui.ACCENT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
        weighBox.addView(weighHint, Ui.lp(Ui.MATCH, Ui.WRAP, t = 1))
        card.addView(weighBox, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))

        timeRow = Ui.horizontal(c, Gravity.CENTER)
        timeRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 64) { bumpTime(-1) }, Ui.lp(Ui.u(64), Ui.WRAP))
        timeText = Ui.text(c, "", 40f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        timeRow.addView(timeText, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        timeRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 64) { bumpTime(1) }, Ui.lp(Ui.u(64), Ui.WRAP))
        // Réglage continu : rotation = valeur, appui = entrée/sortie d'édition. Les boutons +/−
        // restent tactiles.
        Knobs.adjustable(timeRow, object : KnobAdjustable {
            override fun knobAdjust(delta: Int): Boolean {
                bumpTime(delta)
                return true
            }
        }, "run.time")
        Knobs.rounded(timeRow, 16f)
        card.addView(timeRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))

        cardChips = Ui.horizontal(c)
        card.addView(cardChips, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))

        prolongCaption = Ui.text(c, tr("Prolonger de"), 20f, Ui.TEXT3, Ui.MEDIUM)
        card.addView(prolongCaption, Ui.lp(t = 12))
        prolongRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        card.addView(prolongRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 6))

        actions = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        prevButton = Ui.button(c, tr("Précédent"), Ui.Style.GHOST, null, height = 56, textSize = 20f) { goBack() }
        primaryButton = Ui.button(c, tr("Continuer"), Ui.Style.PRIMARY, null, height = 64, textSize = 20f) { onAction() }
        primaryLabel = primaryButton.getChildAt(0) as TextView
        actions.addView(prevButton, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        actions.addView(primaryButton, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        card.addView(actions, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))

        root.addView(card, FrameLayout.LayoutParams(Ui.u(390), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL).apply {
            leftMargin = Ui.u(32)
        })

        // Même médaillon de pesée que la recette : bol + flèche + Tare, hors carte.
        val dial = app.toque.ui.WeighDial(c).apply {
            setTool("accessories/mixing_bowl_256.webp")
            onTare = { a.machine.tare() }
            visibility = View.GONE
        }
        weighDial = dial
        // Le bol est dans le fond : le médaillon ne garde que la Tare, et la flèche
        // d'ingrédient (grande) vit dans le décor.
        if (prog.key == "knead") dial.tareOnly()
        root.addView(dial, FrameLayout.LayoutParams(Ui.u(335), Ui.u(335), Gravity.END or Gravity.CENTER_VERTICAL).apply {
            rightMargin = Ui.u(104)
        })
        action = primaryButton

        if (segments.isEmpty()) phase = Phase.DONE else if (prep.isEmpty()) phase = Phase.READY
        refresh()
        return root
    }

    /** « Personnaliser » : on ne modifie pas un programme en cours sans l'arrêter. */
    private fun customize() {
        if (a.snapshot.jobActive) {
            a.confirm(
                tr("Personnaliser"),
                tr("Arrêter le programme pour le modifier ?"),
                tr("Arrêter et modifier"),
                danger = true,
            ) {
                a.machine.stop()
                a.back()
            }
        } else {
            a.back()
        }
    }

    private fun next() {
        if (prepIndex < prep.size - 1) {
            prepIndex++
            refresh()
            return
        }
        baseSeconds = machine?.machine?.seconds ?: 0
        phase = Phase.READY
        refresh()
    }

    /** Fin d'un programme machine : on enchaîne sur le segment suivant, ou on termine. */
    private fun advanceAfterMachine() {
        if (segmentIndex + 1 < segments.size) {
            segmentIndex++
            prepIndex = 0
            adjustSeconds = 0
            baseSeconds = segments[segmentIndex].machine.machine?.seconds ?: 0
            phase = if (prep.isEmpty()) Phase.READY else Phase.PREP
        } else {
            phase = Phase.DONE
        }
        refresh()
    }

    /** Réglage du temps, borné par le programme. */
    private fun bumpTime(direction: Int) {
        val step = if (baseSeconds <= 120) 10 else 30
        val min = minOf(step, baseSeconds.coerceAtLeast(step))
        adjustSeconds = (adjustSeconds + direction * step).coerceIn(-(baseSeconds - min).coerceAtLeast(0), 30 * 60)
        refresh()
    }

    /** Retour : un cran en arrière dans le guide, ou fermeture si on est au premier geste. */
    private fun goBack() {
        when (phase) {
            Phase.READY -> { if (prep.isEmpty()) a.back() else { phase = Phase.PREP; refresh() } }
            Phase.PREP -> {
                if (prepIndex > 0) { prepIndex--; refresh() } else a.back()
            }
            else -> Unit
        }
    }

    private fun start(extraSeconds: Int) {
        advisedRest = false
        val m = machine?.machine ?: return
        val total = (baseSeconds + adjustSeconds + extraSeconds).coerceAtLeast(5)
        val job = m.withSeconds(total).toJob(jobLabel()) ?: return
        if (extraSeconds > 0) addedSeconds += extraSeconds
        a.startJob(job, done = {})
        phase = Phase.RUNNING
        refresh()
    }

    /** Relance uniquement la durée ajoutée, sans reprendre le programme entier. */
    private fun startOnly(seconds: Int) {
        val m = machine?.machine ?: return
        val job = m.withSeconds(seconds).toJob(jobLabel()) ?: return
        baseSeconds = seconds
        shownTotalSec = seconds
        timeText.text = Ui.duration(seconds)
        phase = Phase.RUNNING
        a.startJob(job, done = {})
        refresh()
    }

    /** Chaque programme porte son nom d'exécution : « Rissoler » se nomme « Rissolage » en cours. */
    private fun jobLabel(): String = prog.runTitle

    private fun onAction() {
        when (phase) {
            Phase.PREP -> next()
            Phase.READY -> start(0)
            Phase.RUNNING -> Unit
            Phase.DONE -> {
                if (extraSeconds > 0) {
                    val s = extraSeconds
                    extraSeconds = 0
                    startOnly(s)
                } else {
                    a.back()
                }
            }
        }
    }

    private fun refresh() {
        // Tout est masqué, chaque phase rallume ce qui lui appartient : la carte reste stable.
        personnaliser.visibility = View.GONE
        description.visibility = View.GONE
        cardChips.visibility = View.GONE
        prolongRow.visibility = View.GONE
        prolongCaption.visibility = View.GONE
        actions.visibility = View.GONE
        prevButton.visibility = View.GONE
        stepText.visibility = View.GONE
        weighBox.visibility = View.GONE
        weighDial?.visibility = View.GONE
        timeRow.visibility = View.GONE

        when (phase) {
            Phase.PREP -> {
                val step = prep.getOrNull(prepIndex)
                cardTitle.text = tr("Préparation %d/%d", prepIndex + 1, prep.size)
                stepText.visibility = View.VISIBLE
                stepText.text = step?.text ?: ""
                val w = step?.weigh
                weighBox.visibility = if (w == null) View.GONE else View.VISIBLE
                weighDial?.visibility = if (w == null) View.GONE else View.VISIBLE
                if (w == null) {
                    weighValue.text = "—"
                    weighUnit.text = "g"
                    weighTarget.text = ""
                    weighHint.text = ""
                } else {
                    showGoal(w, w.grams)
                    weighValue.text = "0"
                    weighHint.text = ""
                }
                actions.visibility = View.VISIBLE
                prevButton.visibility = if (prepIndex > 0) View.VISIBLE else View.GONE
                primaryLabel.text = tr("Continuer")
            }
            Phase.READY -> {
                cardTitle.text = tr("Prêt")
                timeRow.visibility = View.VISIBLE
                timeText.text = Ui.duration((baseSeconds + adjustSeconds).coerceAtLeast(5))
                actions.visibility = View.VISIBLE
                prevButton.visibility = if (prep.isNotEmpty()) View.VISIBLE else View.GONE
                primaryLabel.text = tr("Démarrer")
            }
            Phase.RUNNING -> {
                cardTitle.text = prog.runTitle.uppercase()
                personnaliser.visibility = View.VISIBLE
                description.visibility = View.VISIBLE
                description.text = prog.runDescription
                cardChips.visibility = View.VISIBLE
                buildRunChips()
                prolongCaption.visibility = View.VISIBLE
                buildRunPills()
            }
            Phase.DONE -> {
                cardTitle.text = if (stopped) tr("Cuisson arrêtée") else tr("Cuisson terminée")
                stepText.visibility = View.VISIBLE
                stepText.text = if (stopped) {
                    tr("Vous avez arrêté avant la fin. Si le plat n'est pas cuit, ajoutez des minutes puis relancez.")
                } else {
                    finalText
                }
                buildDonePills()
                actions.visibility = View.VISIBLE
                primaryLabel.text = if (extraSeconds > 0) tr("Relancer %s", Ui.duration(extraSeconds)) else tr("Terminer")
            }
        }
        a.refreshChrome()
        // Les commandes visibles changent avec la phase : on rebinde sans casser le focus.
        actions.post { if (a.current === this@ProgrammeRunScreen) a.knobTargetsChanged() }
    }

    /** Pastilles du programme en cours : température et façon de brasser. */
    private fun buildRunChips() {
        cardChips.removeAllViews()
        val m = machine?.machine ?: return
        // La température réellement demandée par le travail (l'étape peut ne pas la porter).
        val level = lastSnapshot?.jobTempLevel ?: 0
        val shownLevel = if (level > 0) level else m.temperatureLevel
        if (level > 0 || m.tempC > 0) {
            cardChips.addView(
                Ui.chip(c, "${Mcc.celsiusForLevel(shownLevel)} °C", Icon.Kind.THERMO, T.TEMP_INK, T.TEMP_WASH, size = 20f),
                Ui.lp(Ui.WRAP, Ui.WRAP, r = 8),
            )
        }
        if (m.program == StepProgram.TOAST) {
            val label = when (m.stir) {
                StirMode.PULSES -> tr("Impulsion")
                StirMode.SLOW -> tr("Brassage lent")
                StirMode.OFF -> null
            }
            if (label != null) {
                cardChips.addView(
                    Ui.chip(c, label, Icon.Kind.BLADE, T.COOL, T.COOL_WASH, size = 20f),
                    Ui.lp(Ui.WRAP, Ui.WRAP, r = 8),
                )
            }
        }
    }

    /** Prolongation : « Prolonger de » puis trois pastilles rondes à deux lignes. */
    private fun buildRunPills() {
        prolongRow.removeAllViews()
        val kind = machine?.machine?.program?.kind
        val totalSec = ((lastSnapshot?.totalMs ?: 0L) / 1000L).toInt()
        val extras = if (kind != null && totalSec > 0) Prolong.available(kind, totalSec, 0) else emptyList()
        prolongCaption.visibility = if (extras.isEmpty()) View.GONE else View.VISIBLE
        prolongRow.visibility = if (extras.isEmpty()) View.GONE else View.VISIBLE
        for ((index, extra) in extras.withIndex()) {
            val minutes = extra % 60 == 0
            val number = if (minutes) "+" + (extra / 60) else "+$extra"
            val unit = if (minutes) tr("min") else tr("s")
            val pill = FrameLayout(c)
            pill.background = Ui.pressable(Ui.round(T.WASH_BRAND, 999f), 999f)
            pill.isClickable = true
            val lines = Ui.vertical(c, Gravity.CENTER)
            lines.addView(Ui.text(c, number, 22f, T.BRAND, Ui.BOLD).apply { gravity = Gravity.CENTER })
            lines.addView(Ui.text(c, unit, 20f, T.BRAND, Ui.MEDIUM).apply { gravity = Gravity.CENTER })
            pill.addView(lines, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            pill.setOnClickListener { adjustProlong(extra) }
            prolongRow.addView(
                pill,
                LinearLayout.LayoutParams(Ui.u(78), Ui.u(78)).apply { if (index != extras.size - 1) rightMargin = Ui.u(12) },
            )
        }
    }

    /** Ajout de minutes après coup, dans la carte de fin. */
    private fun buildDonePills() {
        prolongRow.removeAllViews()
        prolongCaption.visibility = View.GONE
        val kind = machine?.machine?.program?.kind
        val cap = kind?.let { Prolong.ruleFor(it).maxTotalSeconds } ?: (14 * 60)
        val minus = Ui.button(c, tr("−1 min"), Ui.Style.SECONDARY, null, height = 56, textSize = 20f) {
            extraSeconds = (extraSeconds - 60).coerceAtLeast(0)
            refresh()
        }
        val plus = Ui.button(c, tr("+1 min"), Ui.Style.SECONDARY, null, height = 56, textSize = 20f) {
            extraSeconds = (extraSeconds + 60).coerceAtMost(cap)
            refresh()
        }
        Ui.setButtonEnabled(minus, extraSeconds > 0)
        Ui.setButtonEnabled(plus, extraSeconds < cap)
        prolongRow.addView(minus, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { rightMargin = Ui.u(8) })
        prolongRow.addView(plus, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { rightMargin = Ui.u(8) })
        prolongRow.addView(
            Ui.text(c, tr("Ajout : %d min", extraSeconds / 60), 20f, Ui.TEXT2, Ui.MEDIUM),
            LinearLayout.LayoutParams(0, Ui.WRAP, 1.2f),
        )
        prolongRow.visibility = View.VISIBLE
    }

    private fun adjustProlong(extra: Int) {
        val totalSec = ((lastSnapshot?.totalMs ?: 0L) / 1000L).toInt()
        val kind = machine?.machine?.program?.kind
        a.machine.adjust(totalMs = (totalSec + extra) * 1000L) { v ->
            if (!v.ok) {
                a.toast(v.message)
            } else if (!advisedRest && kind == JobKind.KNEAD) {
                val cap = Prolong.ruleFor(kind).maxTotalSeconds
                if (totalSec + extra >= cap * 3 / 4) {
                    advisedRest = true
                    a.toast(tr("Le moteur a beaucoup tourné. Un instant de repos lui fera du bien."))
                }
            }
            refresh()
        }
    }


    private fun showCl(w: app.toque.core.recipes.Weigh): Boolean =
        w.liquid != null || w.unit == app.toque.core.recipes.MeasureUnit.CENTILITRE

    private fun volumeOf(w: app.toque.core.recipes.Weigh, grams: Int): Int =
        app.toque.core.machine.PortionGuide.volumeCl(
            w.liquid ?: app.toque.core.machine.Liquid.WATER,
            grams,
        )

    private fun showGoal(w: app.toque.core.recipes.Weigh, grams: Int) {
        val volume = showCl(w)
        weighUnit.text = if (volume) "cl" else "g"
        if (!volume) {
            weighTarget.text = tr("Objectif %d g", grams)
            return
        }
        val target = volumeOf(w, grams)
        val approx = w.liquid != null && w.liquid != app.toque.core.machine.Liquid.WATER
        weighTarget.text = (if (approx) "≈ " else "") + tr("Objectif %d cl · %d g", target, grams)
    }

    override fun onSnapshot(s: Snapshot) {
        lastSnapshot = s
        if (phase == Phase.PREP) {
            val step = prep.getOrNull(prepIndex)
            val w = step?.weigh ?: return
            // La farine se déduit de l'eau déjà pesée ; l'eau du riz se déduit du riz pesé.
            val previousWeigh = prep.take(prepIndex).lastOrNull { it.weigh != null }?.weigh
            val baseline = prep.take(prepIndex).sumOf { st ->
                val pw = st.weigh
                if (pw != null && pw.measuredG > 0) pw.measuredG else pw?.grams ?: 0
            }
            val net = (s.weightG - baseline).coerceAtLeast(0)
            if (previousWeigh != null && w.derive != app.toque.core.recipes.Derive.NONE) {
                val prevTarget = previousWeigh.grams.coerceAtLeast(1)
                val prevNet = previousWeigh.measuredG.coerceAtLeast(1)
                waterTargetG = (w.grams.toDouble() * prevNet / prevTarget).toInt()
            } else if (w.derive == app.toque.core.recipes.Derive.NONE) {
                waterTargetG = w.grams
            }
            // Rien n'a encore été pesé : la cible reste celle annoncée dans la consigne.
            if (waterTargetG <= 0) waterTargetG = w.grams
            val target = waterTargetG
            val volume = showCl(w)
            val shown = if (volume) volumeOf(w, net) else net
            val shownTarget = if (volume) volumeOf(w, target) else target
            val unit = if (volume) "cl" else "g"
            val tolerance = if (volume) 2 else Math.max(5, shownTarget / 20)
            val diff = shown - shownTarget
            val done = Math.abs(diff) <= tolerance
            weighValue.text = shown.toString()
            weighUnit.text = unit
            showGoal(w, target)
            weighHint.text = when {
                done -> tr("C'est bon")
                diff < 0 -> tr("Encore %d %s", -diff, unit)
                else -> tr("Retirer %d %s", diff, unit)
            }
            weighHint.setTextColor(
                when {
                    done -> Ui.ACCENT
                    diff > 0 -> Ui.DANGER
                    else -> Ui.TEXT2
                },
            )
            w.measuredG = net
            return
        }
        if (phase == Phase.RUNNING) {
            when (s.state) {
                JobState.RUNNING, JobState.STARTING -> {
                    // Les pastilles ne se reconstruisent que si la durée totale a changé.
                    val totalSec = (s.totalMs / 1000L).toInt()
                    if (totalSec != shownTotalSec) {
                        shownTotalSec = totalSec
                        refresh()
                    }
                }
                JobState.FINISHED -> { stopped = false; advanceAfterMachine() }
                JobState.ABORTED -> { phase = Phase.DONE; stopped = true; refresh() }
                else -> Unit
            }
        }
    }

    override fun onEvent(e: MachineEvent) {
        if (e.type == EventType.JOB_FINISHED && phase == Phase.RUNNING) {
            stopped = false
            advanceAfterMachine()
        }
    }

}
