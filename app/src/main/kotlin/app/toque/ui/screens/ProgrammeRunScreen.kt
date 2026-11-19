package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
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
import app.toque.core.recipes.StepProgram
import app.toque.core.recipes.Step
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.DesignAssets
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
    private lateinit var backButton: View
    private lateinit var nextPill: View
    private lateinit var startButton: LinearLayout
    private lateinit var actionLabel: TextView
    private lateinit var stepText: TextView
    private lateinit var weighText: TextView
    private lateinit var weighBox: LinearLayout
    private lateinit var weighIcon: Icon
    private lateinit var timeRow: LinearLayout
    private lateinit var timeText: TextView
    private lateinit var prolongRow: LinearLayout
    private lateinit var status: TextView
    private lateinit var heading: TextView
    /** Le compteur unique de l'écran : en haut, pas en bas. */
    private lateinit var remainingText: TextView
    /** « Impulsion dans 6 s » puis « Impulsion en cours » : sobre, jamais de mécanique. */
    private lateinit var impulseText: TextView

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)

        val left = Ui.vertical(c)
        left.setPadding(Ui.u(26), Ui.u(16), Ui.u(22), Ui.u(20))

        heading = Ui.text(c, tr("Préparation"), 22f, Ui.TEXT2, Ui.MEDIUM)
        left.addView(heading)
        // Le compteur de l'écran vit en haut : « Reste 03:59 ». Il remplace le doublon qui
        // traînait en bas de la page.
        remainingText = Ui.text(c, "", 44f, Ui.TEXT, Ui.LIGHT)
        remainingText.visibility = View.GONE
        left.addView(remainingText, Ui.lp(t = 18))
        // Même place réservée dans tous les états : le libellé apparaît et disparaît sans faire
        // sauter le reste de l'écran. Rien de technique.
        impulseText = Ui.text(c, "", 20f, Ui.ACCENT, Ui.MEDIUM)
        left.addView(impulseText, Ui.lp(Ui.MATCH, Ui.u(26), t = 6))

        stepText = Ui.text(c, "", 26f, Ui.TEXT).apply {
            setLineSpacing(0f, 1.15f)
            gravity = Gravity.CENTER
        }
        left.addView(stepText, Ui.lp(t = 12))

        // Le geste est au centre de l'espace libre, avec le pictogramme de la balance.
        weighBox = Ui.vertical(c, Gravity.CENTER)
        weighIcon = Icon(c, Icon.Kind.SCALE, Ui.ACCENT)
        weighBox.addView(weighIcon, LinearLayout.LayoutParams(Ui.u(96), Ui.u(96)))
        weighText = Ui.text(c, "", 56f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        weighBox.addView(weighText, Ui.lp(t = 8))
        // Deux ressorts : le geste tombe au milieu de l'espace libre.
        left.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        left.addView(weighBox, Ui.lp(Ui.MATCH, Ui.WRAP))

        // Le temps n'existe qu'ici, juste avant de démarrer, et il se règle.
        timeRow = Ui.horizontal(c, Gravity.CENTER)
        timeRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 76) { bumpTime(-1) }, Ui.lp(Ui.u(76), Ui.WRAP))
        timeText = Ui.text(c, "", 56f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        timeRow.addView(timeText, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        timeRow.addView(Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 76) { bumpTime(1) }, Ui.lp(Ui.u(76), Ui.WRAP))
        left.addView(timeRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 18))

        prolongRow = Ui.horizontal(c, Gravity.CENTER)
        left.addView(prolongRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 10))

        left.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))

        status = Ui.text(c, "", 22f, Ui.TEXT2).apply { setLineSpacing(0f, 1.15f) }
        left.addView(status, Ui.lp(t = 18))
        left.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))

        // Navigation : deux pastilles chevron, sans mot. Le mot est réservé à l'action qui compte.
        val bottom = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        backButton = Ui.chevronPill(c, 76, flip = true, description = tr("Retour")) { goBack() }
        bottom.addView(backButton, LinearLayout.LayoutParams(Ui.u(76), Ui.u(76)))
        left.addView(bottom, Ui.lp(Ui.MATCH, Ui.WRAP))

        // Photo à droite, un peu moins de la moitié : le guide garde la place.
        val photoFrame = FrameLayout(c)
        val photo = ImageView(c)
        photo.scaleType = ImageView.ScaleType.FIT_CENTER
        DesignAssets.bitmap(c, prog.pipelinePhoto)?.let { photo.setImageBitmap(it) }
        photoFrame.addView(photo, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        // Suivant : pastille ronde posée sur la photo, comme dans l'écran de configuration.
        nextPill = Ui.chevronPill(c, 76, flip = false, description = tr("Suivant")) { onAction() }
        action = nextPill
        photoFrame.addView(nextPill, FrameLayout.LayoutParams(Ui.u(76), Ui.u(76), Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = Ui.u(20); bottomMargin = Ui.u(20)
        })

        // L'action qui compte est une grosse capsule posée sur la photo, à la même place.
        startButton = Ui.button(c, tr("Démarrer"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 76, textSize = 26f) { onAction() }
        startButton.background = Ui.round(T.ACCENT, 999f)
        actionLabel = startButton.getChildAt(1) as TextView
        actionLabel.maxLines = 1
        actionLabel.ellipsize = android.text.TextUtils.TruncateAt.END
        photoFrame.addView(startButton, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = Ui.u(20); bottomMargin = Ui.u(20)
        })

        root.addView(left, LinearLayout.LayoutParams(0, Ui.MATCH, 0.52f))
        root.addView(photoFrame, LinearLayout.LayoutParams(0, Ui.MATCH, 0.48f))

        // Une recette sans geste avant la machine s'ouvre directement sur « Prêt ».
        if (segments.isEmpty()) phase = Phase.DONE else if (prep.isEmpty()) phase = Phase.READY
        refresh()
        return root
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

    /** Le programme « Sauter » se nomme « Mijotage » sur la barre machine, sans toucher au titre. */
    private fun jobLabel(): String = if (prog == Programme.SAUTE) tr("Mijotage") else prog.title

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
        impulseText.text = ""
        remainingText.visibility = View.GONE
        status.visibility = View.VISIBLE
        when (phase) {
            Phase.PREP -> {
                val step = prep.getOrNull(prepIndex)
                val total = prep.size
                heading.text = tr("Préparation %d/%d", prepIndex + 1, total)
                stepText.text = step?.text ?: ""
                val w = step?.weigh
                weighBox.visibility = if (w == null) View.GONE else View.VISIBLE
                weighText.text = if (w == null) "" else tr("0 / %d g", w.grams)
                timeRow.visibility = View.GONE
                prolongRow.visibility = View.GONE
                backButton.visibility = View.VISIBLE
                nextPill.visibility = View.VISIBLE
                startButton.visibility = View.GONE
                action = nextPill
                Ui.setButtonEnabled(nextPill, true)
                status.text = ""
            }
            Phase.READY -> {
                heading.text = tr("Prêt")
                stepText.text = ""
                weighBox.visibility = View.GONE
                timeRow.visibility = View.VISIBLE
                timeText.text = Ui.duration((baseSeconds + adjustSeconds).coerceAtLeast(5))
                backButton.visibility = View.VISIBLE
                nextPill.visibility = View.GONE
                startButton.visibility = View.VISIBLE
                actionLabel.text = tr("Démarrer")
                action = startButton
                Ui.setButtonEnabled(startButton, true)
                status.text = ""
            }
            Phase.RUNNING -> {
                heading.text = tr("Mijotage")
                stepText.text = ""
                remainingText.visibility = View.VISIBLE
                showRemaining(lastSnapshot)
                showImpulse(lastSnapshot)
                status.visibility = View.GONE
                val totalSec = ((lastSnapshot?.totalMs ?: 0L) / 1000L).toInt()
                if (totalSec > 0) timeText.text = Ui.duration(totalSec)
                // Pendant le travail, les pastilles allongent le programme en cours, à partir de
                // la durée que la machine annonce — jamais d'un compteur tenu par l'écran.
                prolongRow.removeAllViews()
                val kind = machine?.machine?.program?.kind
                val extras = if (kind != null && totalSec > 0) Prolong.available(kind, totalSec, 0) else emptyList()
                prolongRow.visibility = if (extras.isEmpty()) View.GONE else View.VISIBLE
                for (extra in extras) {
                    val chip = Ui.button(c, "+" + Ui.duration(extra), Ui.Style.SECONDARY, null, height = 108, textSize = 20f) {
                        a.machine.adjust(totalMs = (totalSec + extra) * 1000L) { v ->
                            if (!v.ok) {
                                // La règle machine dit elle-même pourquoi elle refuse (durée
                                // maximale du programme, mélange chaud…) : on relaie son message
                                // au lieu d'un avertissement générique qui parle de 2 minutes.
                                a.toast(v.message)
                            } else if (!advisedRest && kind == JobKind.KNEAD) {
                                // Conseil, pas une règle, et seulement pour le pétrissage : c'est
                                // le seul travail de cet écran qui chauffe vraiment le moteur. Une
                                // cuisson lente à vitesse 1 peut tourner longtemps sans risque.
                                val cap = Prolong.ruleFor(kind!!).maxTotalSeconds
                                if (totalSec + extra >= cap * 3 / 4) {
                                    advisedRest = true
                                    a.toast(tr("Le moteur a beaucoup tourné. Un instant de repos lui fera du bien."))
                                }
                            }
                            refresh()
                        }
                    }
                    chip.setPadding(0, 0, 0, 0)
                    prolongRow.addView(
                        chip,
                        LinearLayout.LayoutParams(Ui.u(108), Ui.u(108)).apply {
                            if (extra != extras.last()) rightMargin = Ui.u(16)
                        },
                    )
                }
                // La durée ne se règle plus une fois le programme parti : le −/+ de la ligne
                // de temps ne pilotait que le départ. Seules les pastilles d'extension restent.
                timeRow.visibility = View.GONE
                // Rien d'autre : pas de message fugitif, la barre du bas porte déjà Pause et Stop.
                backButton.visibility = View.GONE
                nextPill.visibility = View.GONE
                startButton.visibility = View.GONE
                return
            }
            Phase.DONE -> {
                heading.text = if (stopped) tr("Cuisson arrêtée") else tr("Cuisson terminée")
                // Message utile : ce qui s'est passé, ce qu'il faut faire, et comment.
                stepText.text = if (stopped) {
                    tr("Vous avez arrêté avant la fin. Si le plat n'est pas cuit, ajoutez des minutes puis relancez.")
                } else {
                    finalText
                }
                status.text = ""
                timeRow.visibility = View.GONE
                weighBox.visibility = View.GONE
                backButton.visibility = View.GONE
                nextPill.visibility = View.GONE
                startButton.visibility = View.VISIBLE
                actionLabel.text = if (extraSeconds > 0) tr("Relancer %s", Ui.duration(extraSeconds)) else tr("Terminer")
                action = startButton
                Ui.setButtonEnabled(startButton, true)

                // Un cran de une minute, répétable : quatre appuis ajoutent quatre minutes.
                prolongRow.removeAllViews()
                val kind = machine?.machine?.program?.kind
                val cap = kind?.let { Prolong.ruleFor(it).maxTotalSeconds } ?: (14 * 60)
                val minus = Ui.button(c, tr("−1 min"), Ui.Style.SECONDARY, null, height = 64, textSize = 20f) {
                    extraSeconds = (extraSeconds - 60).coerceAtLeast(0)
                    refresh()
                }
                val plus = Ui.button(c, tr("+1 min"), Ui.Style.SECONDARY, null, height = 64, textSize = 20f) {
                    extraSeconds = (extraSeconds + 60).coerceAtMost(cap)
                    refresh()
                }
                Ui.setButtonEnabled(minus, extraSeconds > 0)
                Ui.setButtonEnabled(plus, extraSeconds < cap)
                prolongRow.addView(minus, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { rightMargin = Ui.u(10) })
                prolongRow.addView(plus, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { rightMargin = Ui.u(10) })
                prolongRow.addView(
                    Ui.text(c, tr("Ajout : %d min", extraSeconds / 60), 22f, Ui.TEXT2, Ui.MEDIUM),
                    LinearLayout.LayoutParams(0, Ui.WRAP, 1.2f),
                )
                prolongRow.visibility = View.VISIBLE
            }
        }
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
            val target = if (w.unit == app.toque.core.recipes.MeasureUnit.CENTILITRE) waterTargetG else w.grams
            val shown = if (w.unit == app.toque.core.recipes.MeasureUnit.CENTILITRE) net / 10 else net
            val shownTarget = if (w.unit == app.toque.core.recipes.MeasureUnit.CENTILITRE) target / 10 else target
            val unit = if (w.unit == app.toque.core.recipes.MeasureUnit.CENTILITRE) "cl" else "g"
            val done = Math.abs(shown - shownTarget) <= Math.max(5, shownTarget / 20)
            weighText.text = when {
                done -> tr("%d %s · c'est bon", shown, unit)
                shown < shownTarget -> tr("%d / %d %s", shown, shownTarget, unit)
                else -> tr("%d %s · retirer %d %s", shown, unit, shown - shownTarget, unit)
            }
            weighText.setTextColor(if (done) Ui.ACCENT else Ui.TEXT2)
            w.measuredG = net
            return
        }
        if (phase == Phase.RUNNING) {
            showImpulse(s)
            showRemaining(s)
            when (s.state) {
                JobState.RUNNING, JobState.STARTING -> {
                    status.visibility = View.GONE
                    // Le compteur et les pastilles ne se redessinent que si la durée a changé.
                    val totalSec = (s.totalMs / 1000L).toInt()
                    if (totalSec != shownTotalSec) {
                        shownTotalSec = totalSec
                        refresh()
                    }
                }
                JobState.PAUSED -> { status.visibility = View.VISIBLE; status.text = tr("En pause") }
                JobState.STOPPING -> { status.visibility = View.VISIBLE; status.text = tr("Arrêt du moteur…") }
                // Le travail s'est arrêté : plus de « en cours » une fois le moteur à l'arrêt.
                JobState.FINISHED -> { stopped = false; advanceAfterMachine() }
                JobState.ABORTED -> { phase = Phase.DONE; stopped = true; refresh() }
                else -> Unit
            }
        }
    }

    private fun showRemaining(s: Snapshot?) {
        remainingText.text = tr("Reste %s", Ui.clock(s?.remainingMs ?: 0))
    }

    /**
     * « Impulsion dans 6 s » pendant les six dernières secondes du repos, puis « Impulsion en
     * cours » pendant le brassage. Rien le reste du temps : pas de mécanique, pas de 5 s / 30 s.
     */
    private fun showImpulse(s: Snapshot?) {
        val m = machine?.machine
        if (m?.program != StepProgram.TOAST || m.stir != StirMode.PULSES) {
            impulseText.text = ""
            return
        }
        val rest = s?.phaseRemainingMs ?: 0
        impulseText.text = when {
            (s?.jobSpeed ?: 0) > 0 -> tr("Brassage doux")
            rest in 1L..6_000L -> tr("Impulsion dans %d s", ((rest + 999) / 1000).toInt())
            else -> ""
        }
    }

    override fun onEvent(e: MachineEvent) {
        if (e.type == EventType.JOB_FINISHED && phase == Phase.RUNNING) {
            stopped = false
            advanceAfterMachine()
        }
    }

    override fun onKnobPress(): Boolean {
        if (phase == Phase.RUNNING) return true
        action.performClick()
        return true
    }
}
