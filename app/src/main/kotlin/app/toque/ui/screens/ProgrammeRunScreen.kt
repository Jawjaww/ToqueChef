package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.EventType
import app.toque.core.machine.JobState

import app.toque.core.machine.MachineEvent
import app.toque.core.machine.Snapshot
import app.toque.core.recipes.Recipe
import app.toque.core.recipes.Step
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.DesignAssets
import app.toque.ui.design.T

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

    private enum class Phase { PREP, RUNNING, DONE }

    private var phase = Phase.PREP
    /** Les gestes d'avant-cuisson sont à cocher ; ceux d'après-cuisson sont le message final. */
    private val machineIndex: Int = recipe.steps.indexOfFirst { it.machine != null }
    private val prep: List<Step> =
        if (machineIndex > 0) recipe.steps.take(machineIndex).filter { it.machine == null } else emptyList()
    private val machine: Step? = recipe.steps.getOrNull(machineIndex)
    private val finalText: String =
        recipe.steps.drop(if (machineIndex >= 0) machineIndex + 1 else 0)
            .lastOrNull { it.machine == null }?.text ?: ""
    private val checked = BooleanArray(prep.size)

    private lateinit var action: View
    private lateinit var actionLabel: TextView
    private lateinit var boxes: List<FrameLayout>

    /** Étapes pesées : vue, cible en grammes, et poids déjà dans le bol avant cette étape. */
    private data class WeighRow(val view: TextView, val target: Int, val baseline: Int)
    private val weighRows = ArrayList<WeighRow>()
    private lateinit var status: TextView
    private lateinit var heading: TextView

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)

        val left = Ui.vertical(c)
        left.setPadding(Ui.u(26), Ui.u(16), Ui.u(22), Ui.u(20))

        heading = Ui.text(c, tr("Préparation"), 20f, Ui.TEXT3, Ui.MEDIUM)
        left.addView(heading)

        val list = Ui.vertical(c)
        val built = ArrayList<FrameLayout>()
        for ((i, step) in prep.withIndex()) {
            val row = Ui.horizontal(c, Gravity.TOP)
            val box = FrameLayout(c)
            box.addView(Icon(c, Icon.Kind.CHECK, Ui.SURFACE), FrameLayout.LayoutParams(Ui.u(20), Ui.u(20), Gravity.CENTER))
            box.isClickable = true
            box.setOnClickListener { toggle(i) }
            row.addView(box, LinearLayout.LayoutParams(Ui.u(34), Ui.u(34)).apply { topMargin = Ui.u(2) })
            row.addView(
                Ui.text(c, step.text, 22f, Ui.TEXT).apply { setLineSpacing(0f, 1.12f) },
                LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { leftMargin = Ui.u(14) },
            )
            built += box
            list.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))
            // Les seules étapes pesées montrent un chiffre : eau et farine.
            val w = step.weigh
            if (w != null) {
                val baseline = weighRows.sumOf { it.target }
                val value = Ui.text(c, "0 / ${w.grams} g", 26f, Ui.TEXT3, Ui.MEDIUM)
                list.addView(value, Ui.lp(Ui.MATCH, Ui.WRAP, t = 2, l = 48))
                weighRows += WeighRow(value, w.grams, baseline)
            }
        }
        boxes = built
        left.addView(list, Ui.lp(t = 4))

        status = Ui.text(c, "", 22f, Ui.TEXT2).apply { setLineSpacing(0f, 1.15f) }
        left.addView(status, Ui.lp(t = 18))
        left.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))

        val btn = Ui.button(c, tr("Démarrer"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 92, textSize = 28f) { onAction() }
        action = btn
        actionLabel = btn.getChildAt(1) as TextView
        left.addView(action, Ui.lp(Ui.MATCH, Ui.WRAP))

        // La photo occupe la moitié droite, à même la page, sans marge ni carte.
        val photo = ImageView(c)
        photo.scaleType = ImageView.ScaleType.FIT_CENTER
        DesignAssets.bitmap(c, prog.pipelinePhoto)?.let { photo.setImageBitmap(it) }

        root.addView(left, LinearLayout.LayoutParams(0, Ui.MATCH, 0.48f))
        root.addView(photo, LinearLayout.LayoutParams(0, Ui.MATCH, 0.52f))

        refresh()
        return root
    }

    private fun toggle(i: Int) {
        checked[i] = !checked[i]
        refresh()
    }

    private fun allChecked() = checked.all { it }

    private fun onAction() {
        when (phase) {
            Phase.PREP -> {
                if (!allChecked()) return
                val m = machine ?: return
                val job = m.machine!!.toJob(prog.title) ?: return
                a.startJob(job, done = {})
                phase = Phase.RUNNING
                refresh()
            }
            Phase.RUNNING -> Unit
            Phase.DONE -> a.back()
        }
    }

    private fun refresh() {
        for ((i, box) in boxes.withIndex()) {
            val on = checked[i]
            box.background = Ui.round(if (on) Ui.ACCENT else Ui.SURFACE, 10f, if (on) Ui.ACCENT else Ui.STROKE, 1.8f)
        }
        when (phase) {
            Phase.PREP -> {
                heading.text = tr("Préparation")
                status.text = if (machine == null) "" else tr("Cochez chaque geste fait, puis démarrez.")
                action.visibility = android.view.View.VISIBLE
                actionLabel.text = tr("Démarrer")
                Ui.setButtonEnabled(action, allChecked())
            }
            Phase.RUNNING -> {
                heading.text = tr("Cuisson en cours")
                status.text = tr("Pause et arrêt se font depuis la barre du bas.")
                // La barre machine porte déjà Pause et Stop : pas de seconde commande ici.
                action.visibility = android.view.View.GONE
                return
            }
            Phase.DONE -> {
                heading.text = tr("Cuisson terminée")
                status.text = finalText
                action.visibility = android.view.View.VISIBLE
                actionLabel.text = tr("Terminer")
                Ui.setButtonEnabled(action, true)
            }
        }
    }

    override fun onSnapshot(s: Snapshot) {
        if (phase == Phase.PREP) {
            for (row in weighRows) {
                val net = (s.weightG - row.baseline).coerceAtLeast(0)
                val done = Math.abs(net - row.target) <= Math.max(5, row.target / 20)
                val rest = row.target - net
                row.view.text = when {
                    done -> tr("%d g · c'est bon", net)
                    rest > 0 -> tr("%d / %d g", net, row.target)
                    else -> tr("%d g · retire %d g", net, -rest)
                }
                row.view.setTextColor(if (done) Ui.ACCENT else Ui.TEXT3)
            }
            return
        }
        if (phase == Phase.RUNNING) {
            status.text = when (s.state) {
                JobState.RUNNING, JobState.STARTING -> tr("En cours… reste %s", Ui.clock(s.remainingMs))
                JobState.STOPPING -> tr("Arrêt du moteur…")
                else -> tr("Cuisson en cours")
            }
        }
    }

    override fun onEvent(e: MachineEvent) {
        if (e.type == EventType.JOB_FINISHED && phase == Phase.RUNNING) {
            phase = Phase.DONE
            refresh()
        }
    }

    override fun onKnobPress(): Boolean {
        if (phase == Phase.RUNNING) return true
        action.performClick()
        return true
    }
}
