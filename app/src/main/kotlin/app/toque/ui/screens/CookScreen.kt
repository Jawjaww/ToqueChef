package app.toque.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.Accessory
import app.toque.core.machine.EventType
import app.toque.core.machine.JobKind
import app.toque.core.machine.JobSpec
import app.toque.core.machine.JobState
import app.toque.core.machine.LinkState
import app.toque.core.machine.MachineEvent
import app.toque.core.machine.SafetyPolicy
import app.toque.core.machine.Snapshot
import app.toque.core.protocol.Mcc
import app.toque.core.recipes.Recipe
import app.toque.core.recipes.Step
import app.toque.core.recipes.StepMachine
import app.toque.core.recipes.StepProgram
import app.toque.ui.HoldButton
import app.toque.ui.Icon
import app.toque.ui.ImageLoader
import app.toque.ui.MainActivity
import app.toque.ui.ProgressLine
import app.toque.ui.ChromeStyle
import app.toque.ui.HeaderAction
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.T

/**
 * Guide de cuisson : une étape à la fois, une seule action principale, des checkpoints.
 *
 * La progression est enregistrée (faites, passées, étape courante, réglages ajustés) ; le
 * sommaire se consulte sans changer d'étape ; un programme en cours verrouille la navigation.
 * Aucune règle machine n'est modifiée : seuls les appels existants (`startJob`, `tare`, etc.)
 * sont utilisés.
 */
class CookScreen(
    a: MainActivity,
    private val recipe: Recipe,
    startStep: Int,
) : Screen(a) {
    override val title = recipe.title
    /** La recette est le contexte de la barre haute, travail en cours ou non. */
    override val chrome: ChromeStyle
        get() = ChromeStyle.Context(
            recipe.title,
            tr("Recette en cours"),
            HeaderAction(tr("Sommaire"), Icon.Kind.BOOK) { showSummary() },
        )

    override val destination: String get() = tr("Recettes")
    private var index = startStep.coerceIn(0, maxOf(0, recipe.steps.size - 1))
    private val reviewed = HashSet<Int>()
    private val done: MutableSet<Int>
    private val skipped: MutableSet<Int>
    private val adjustments: MutableMap<Int, StepMachine>

    private var launchedStep = -1
    /** Étapes couvertes par le programme lancé (plusieurs quand elles sont enchaînées). */
    private var launchedCount = 1
    /** Dernière phase de la série vue à l'écran (on ne suit que les changements de phase). */
    private var seenPhase = -1
    /** « Mixer quand même » à chaud déjà accepté pendant cette recette : pas de nouvelle question. */
    private var hotBlendOk = false
    /** Message fixe de l'étape (vérification, refus). */
    private var panelInfo = ""
    /** Étape machine qui vient de finir : elle affiche « Programme terminé ». */
    private var finishedStep = -1
    /** Étape machine arrêtée : elle propose « Relancer » et n'est pas cochée. */
    private var stoppedStep = -1
    private var reconciled = false
    private var rendering = false
    private var renderedIndex = -1
    private var lastStateKey = ""

    private companion object {
        /** Hauteur de l'action principale et des pastilles du pied. */
        const val PRIMARY_HEIGHT = 48
        /** Action de lancement : deux lignes, le réglage sous le libellé. */
        const val LAUNCH_HEIGHT = 72
        const val CARD_WIDTH = 440
        const val CARD_HEIGHT = 420
    }

    private lateinit var stepTitle: TextView
    private lateinit var personnaliser: View
    private var bgView: View? = null
    private lateinit var text: TextView
    private lateinit var weighBox: LinearLayout
    private lateinit var weighLabel: TextView
    private lateinit var weighValue: TextView
    private lateinit var weighBar: ProgressLine
    private lateinit var panel: LinearLayout
    private lateinit var panelState: TextView
    private lateinit var prevPill: FrameLayout
    private lateinit var actionBox: LinearLayout
    private var actionStatusText: TextView? = null
    private var turboBtn: HoldButton? = null

    init {
        GuidedProgress.start(a.prefs, recipe.id, index)
        done = GuidedProgress.done(a.prefs)
        skipped = GuidedProgress.skipped(a.prefs)
        adjustments = GuidedProgress.adjustments(a.prefs)
        val running = GuidedProgress.running(a.prefs)
        if (running >= 0) {
            launchedStep = running
            launchedCount = maxOf(1, a.snapshot.phaseCount)
        }
    }

    override fun build(): View {
        val root = FrameLayout(c)

        // Photo plein écran de la recette, derrière la carte et le chrome.
        val card = app.toque.ui.design.CookingCard(c)
        val header = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        stepTitle = Ui.text(c, "", 30f, Ui.TEXT, Ui.BOLD)
        personnaliser = personnaliserRow()
        header.addView(stepTitle, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        header.addView(personnaliser, Ui.lp(Ui.WRAP, Ui.WRAP))
        card.addView(header)

        val content = Ui.vertical(c)
        text = Ui.text(c, "", 22f, Ui.TEXT).apply { setLineSpacing(0f, 1.16f) }
        content.addView(text, Ui.lp(t = 8))

        // Pesée : le libellé du pas du robot est déjà la consigne ; on n'ajoute que le poids cible.
        weighBox = Ui.vertical(c)
        weighBox.background = Ui.round(Ui.SURFACE2, 22f)
        weighBox.setPadding(Ui.u(18), Ui.u(12), Ui.u(14), Ui.u(12))
        val wRow = Ui.horizontal(c)
        wRow.addView(Icon(c, Icon.Kind.SCALE, Ui.COOL), LinearLayout.LayoutParams(Ui.u(28), Ui.u(28)).apply { rightMargin = Ui.u(12) })
        weighLabel = Ui.text(c, "", 20f, Ui.TEXT, Ui.MEDIUM)
        wRow.addView(weighLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        weighValue = Ui.text(c, "", 32f, Ui.TEXT, Ui.LIGHT)
        wRow.addView(weighValue, Ui.lp(Ui.WRAP, Ui.WRAP, r = 14))
        wRow.addView(Ui.button(c, tr("Tare"), Ui.Style.SECONDARY, height = 52, textSize = 20f) { a.machine.tare() })
        weighBox.addView(wRow)
        weighBar = ProgressLine(c).apply { color = Ui.COOL }
        weighBox.addView(weighBar, Ui.lp(Ui.MATCH, Ui.u(8), t = 10))
        content.addView(weighBox, Ui.lp(t = 12))

        panel = Ui.vertical(c)
        panel.background = Ui.round(Ui.SURFACE2, 22f, Ui.STROKE, 1f)
        panel.setPadding(Ui.u(14), Ui.u(12), Ui.u(14), Ui.u(12))
        content.addView(panel, Ui.lp(t = 12))

        card.addView(Ui.scrollBar(c, content), LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))

        val bottom = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        prevPill = Ui.chevronPill(c, 56, flip = true, description = tr("Étape précédente"), enabled = false) { previous() }
        bottom.addView(prevPill, LinearLayout.LayoutParams(Ui.u(56), Ui.u(56)))
        actionBox = Ui.vertical(c, Gravity.CENTER_VERTICAL)
        bottom.addView(actionBox, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply { leftMargin = Ui.u(10) })
        card.addView(bottom, Ui.lp(t = 10))

        root.addView(card, FrameLayout.LayoutParams(Ui.u(CARD_WIDTH), Ui.u(CARD_HEIGHT), Gravity.START or Gravity.CENTER_VERTICAL).apply {
            leftMargin = Ui.u(24)
        })
        reconcile(a.snapshot)
        render()
        return root
    }

    /** « Personnaliser » discret de l'étape, à droite du titre. */
    private fun personnaliserRow(): View {
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.background = Ui.pressable(Ui.round(T.CLEAR, 999f, T.STROKE, 1f), 999f)
        row.setPadding(Ui.u(12), Ui.u(6), Ui.u(12), Ui.u(6))
        row.addView(Icon(c, Icon.Kind.SETTINGS, Ui.TEXT2), LinearLayout.LayoutParams(Ui.u(24), Ui.u(24)).apply { rightMargin = Ui.u(6) })
        row.addView(Ui.text(c, tr("Personnaliser"), 20f, Ui.TEXT2, Ui.MEDIUM))
        row.setOnClickListener { editStep() }
        row.visibility = View.GONE
        return row
    }

    /** Photo de la recette plein écran, derrière le chrome et la carte. */
    override fun background(): View? {
        val v = bgView ?: FrameLayout(c).apply {
            background = Ui.gradient(Ui.placeholderColors(recipe.title), 0f)
            addView(Ui.text(c, Ui.initials(recipe.title), 64f, Ui.TEXT3, Ui.THIN), FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            val photo = ImageView(c)
            photo.scaleType = ImageView.ScaleType.CENTER_CROP
            addView(photo, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            ImageLoader.load(photo, a.app.recipes.imageFile(recipe.image), Ui.u(560))
        }.also { bgView = it }
        return v
    }

    // ------------------------------------------------------------------ navigation

    /** Un programme réellement en cours ; un programme terminé ou arrêté n'est plus actif. */
    private fun activeJob(): Boolean {
        val s = a.snapshot
        return s.turboActive || (s.jobActive && s.state != JobState.FINISHED && s.state != JobState.ABORTED)
    }

    private fun canAdvance(): Boolean = (index in done || index in skipped) && !activeJob()

    private fun previous() {
        if (activeJob()) {
            a.toast(tr("Navigation verrouillée pendant le programme"), Ui.WARN)
            return
        }
        if (index > 0) go(index - 1)
    }

    private fun forward() {
        if (activeJob()) {
            a.toast(tr("Navigation verrouillée pendant le programme"), Ui.WARN)
            return
        }
        if (!(index in done || index in skipped)) {
            a.toast(tr("Terminez l'étape pour continuer"), Ui.TEXT2)
            return
        }
        if (index >= recipe.steps.size - 1) finishRecipe() else go(index + 1)
    }

    private fun go(i: Int) {
        if (i < 0 || i >= recipe.steps.size) return
        index = i
        a.prefs.guidedRecipe = recipe.id
        a.prefs.guidedStep = index
        render()
    }

    private fun completeCurrent() {
        markDone(index)
        stoppedStep = -1
        render()
    }

    private fun markDone(i: Int) {
        GuidedProgress.complete(a.prefs, i)
        done += i
        skipped.remove(i)
    }

    private fun skipCurrent() {
        GuidedProgress.skip(a.prefs, index)
        skipped += index
        done.remove(index)
        render()
    }

    private fun redoCurrent() {
        GuidedProgress.redo(a.prefs, index)
        done.remove(index)
        skipped.remove(index)
        finishedStep = -1
        stoppedStep = -1
        render()
    }

    // ------------------------------------------------------------------ rendu

    private fun render() {
        if (rendering) return
        rendering = true
        try {
            val n = recipe.steps.size
            if (n == 0) {
                stepTitle.text = tr("Recette")
                personnaliser.visibility = View.GONE
                text.text = tr("Cette recette ne contient pas d'étapes.")
                weighBox.visibility = View.GONE
                prevPill.visibility = View.INVISIBLE
                panel.removeAllViews()
                panel.visibility = View.GONE
                actionBox.removeAllViews()
                return
            }
            val step = recipe.steps[index]
            val machine = machineAt(index)
            stepTitle.text = stepHeadline(step, machine)
            updatePersonnaliser()
            text.text = step.text.ifBlank { machine?.summary ?: "" }
            val w = step.weigh
            weighBox.visibility = if (w != null) View.VISIBLE else View.GONE
            if (w != null) weighLabel.text = tr("Pesez %d g", w.grams)
            buildPanel()
            buildAction()
            updateNavigation()
            renderedIndex = index
            lastStateKey = stateKey(a.snapshot)
            onSnapshot(a.snapshot)
        } finally {
            rendering = false
        }
    }

    /** Le réglage de l'étape n'est proposé que hors travail et avant qu'elle soit faite. */
    private fun updatePersonnaliser() {
        val editable = machineAt(index)?.program == StepProgram.MANUAL && index !in done && !activeJob()
        personnaliser.visibility = if (editable) View.VISIBLE else View.GONE
    }

    /** Titre court de la carte : le premier mot de la consigne, en capitales. */
    private fun stepHeadline(step: Step, machine: StepMachine?): String {
        val source = step.text.ifBlank { machine?.summary ?: "" }.trim()
        val first = source.split(Regex("\\s+")).firstOrNull().orEmpty().trim('.', ',', ':', '!', '?', '…')
        val clean = first.replace(Regex("[^\\p{L}\\p{N}-]"), "")
        return if (clean.isEmpty()) tr("ÉTAPE %d", index + 1) else clean.uppercase()
    }

    private fun machineAt(i: Int): StepMachine? = adjustments[i] ?: recipe.steps.getOrNull(i)?.machine

    // ------------------------------------------------------------------ réglages machine (à gauche)

    private fun buildPanel() {
        panel.removeAllViews()
        val step = recipe.steps[index]
        val m = machineAt(index)
        if (m == null) {
            panelInfo = ""
            panel.visibility = View.GONE
            return
        }
        panel.visibility = View.VISIBLE
        val head = Ui.horizontal(c)
        val badge = FrameLayout(c)
        badge.background = Ui.round(Ui.ACCENT_DIM, 24f)
        val kindIcon = when (m.program) {
            StepProgram.KNEAD -> Icon.Kind.KNEAD
            StepProgram.STEAM -> Icon.Kind.STEAM
            StepProgram.TOAST -> Icon.Kind.FLAME
            StepProgram.TURBO -> Icon.Kind.BOLT
            StepProgram.REST -> Icon.Kind.CLOCK
            StepProgram.MANUAL -> Icon.Kind.POT
        }
        badge.addView(Icon(c, kindIcon, Ui.ACCENT), Ui.flp(Ui.u(22), Ui.u(22), Gravity.CENTER))
        head.addView(badge, LinearLayout.LayoutParams(Ui.u(36), Ui.u(36)).apply { rightMargin = Ui.u(10) })
        head.addView(Ui.text(c, when (m.program) {
            StepProgram.MANUAL -> tr("Réglage machine")
            StepProgram.KNEAD -> JobKind.KNEAD.label
            StepProgram.STEAM -> JobKind.STEAM.label
            StepProgram.TOAST -> JobKind.TOAST.label
            StepProgram.TURBO -> JobKind.TURBO.label
            StepProgram.REST -> tr("Repos")
        }, 20f, Ui.TEXT, Ui.MEDIUM))
        if (adjustments.containsKey(index)) {
            head.addView(
                Icon(c, Icon.Kind.CHECK, Ui.ACCENT).apply { contentDescription = tr("Ajusté") },
                Ui.lp(Ui.u(24), Ui.u(24), l = 8),
            )
        }
        panel.addView(head)

        val settings = Ui.horizontal(c)
        if (m.program == StepProgram.TURBO) {
            val label = tr("Impulsions") + if (m.pulses > 0) " × ${m.pulses}" else " " + tr("au besoin")
            settings.addView(Ui.chip(c, label, Icon.Kind.BOLT, size = 20f))
        } else {
            settings.addView(Ui.chip(c, tr("Durée") + " " + Ui.duration(m.seconds), Icon.Kind.CLOCK, size = 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
            if (m.program == StepProgram.MANUAL && m.tempC > 0) {
                settings.addView(
                    Ui.chip(c, "${Mcc.celsiusForLevel(m.temperatureLevel)} °C", Icon.Kind.THERMO, Ui.tempColor(m.tempC), size = 20f),
                    Ui.lp(Ui.WRAP, Ui.WRAP, r = 8),
                )
            }
        }
        panel.addView(settings, Ui.lp(t = 6))
        // Une vitesse + un sens tiennent sur une ligne ; le fouet a la sienne pour que les
        // libellés ne soient jamais coupés par la largeur de la carte.
        if (m.program == StepProgram.MANUAL) {
            val extras = Ui.horizontal(c)
            extras.addView(Ui.chip(c, tr("Vitesse") + " " + m.speed, Icon.Kind.SPEED, size = 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
            if (m.reverse) {
                extras.addView(Ui.chip(c, tr("Sens") + " " + tr("Inverse"), Icon.Kind.REVERSE, Ui.COOL, size = 20f))
            }
            panel.addView(extras, Ui.lp(t = 6))
            if (m.accessory == Accessory.WHISK) {
                val accessory = Ui.horizontal(c)
                accessory.addView(Ui.chip(c, tr("Accessoire") + " " + Accessory.WHISK.label, Icon.Kind.WHISK, Ui.WARN, size = 20f))
                panel.addView(accessory, Ui.lp(t = 6))
            }
        }

        val chained = if (a.prefs.chainSteps) chainLength(index) else 0
        if (chained > 0) {
            val next = (index + 1..index + chained).mapNotNull { machineAt(it)?.summary }
            val list = next.take(4).joinToString("\n") { "• $it" } +
                if (next.size > 4) "\n" + tr("… et %d autres", next.size - 4) else ""
            panel.addView(
                Ui.text(c, tr("Puis, enchaînés automatiquement :") + "\n" + list, 20f, Ui.TEXT2)
                    .apply { setLineSpacing(0f, 1.1f) },
                Ui.lp(t = 10),
            )
        }

        val violations = m.violations()
        panelInfo = if (violations.isNotEmpty()) {
            tr("Réglage refusé par la sécurité : %s. Utilisez la cuisson manuelle.", violations.first().message)
        } else ""
        panelState = Ui.text(c, panelInfo, 20f, Ui.WARN).apply { setLineSpacing(0f, 1.1f) }
        panel.addView(panelState, Ui.lp(t = 8))
    }

    // ------------------------------------------------------------------ zone d'action (sur la photo)

    private fun buildAction() {
        actionBox.removeAllViews()
        actionStatusText = null
        turboBtn = null
        val n = recipe.steps.size
        if (index !in 0 until n) return
        val step = recipe.steps[index]
        val m = machineAt(index)
        val s = a.snapshot
        val active = s.turboActive || (s.jobActive && s.state != JobState.FINISHED && s.state != JobState.ABORTED)
        val mine = launchedStep >= 0 && index >= launchedStep && index < launchedStep + launchedCount
        val isDone = index in done
        val isSkipped = index in skipped
        val isStopped = stoppedStep == index
        val needsReview = step.needsReview && index !in reviewed && !adjustments.containsKey(index)
        val violations = m?.violations().orEmpty()
        val blocked = violations.isNotEmpty() || (needsReview && violations.isEmpty())

        if (s.hasFault) {
            statusRow(tr("Alerte machine"), Ui.DANGER, Icon.Kind.WARNING)
            return
        }
        if (active) {
            if (mine) {
                val paused = s.state == JobState.PAUSED
                statusRow(runningLabel(s), if (paused) Ui.WARN else Ui.SURFACE, if (paused) Icon.Kind.PAUSE else Icon.Kind.PLAY)
            } else {
                statusRow(tr("Un programme est en cours"), Ui.WARN, Icon.Kind.WARNING)
            }
            return
        }
        // Plus de bouton suivant séparé : quand l'étape est faite ou passée, c'est le bouton
        // suivant lui-même qui prend la place de l'action, avec son chevron à droite.
        if (isDone || isSkipped) {
            nextAction()
            return
        }
        if (isStopped) statusRow(tr("Arrêté"), Ui.WARN, Icon.Kind.WARNING)

        if (m == null) {
            primary(tr("Étape faite"), Icon.Kind.CHECK, true) { completeCurrent() }
            return
        }
        if (needsReview && violations.isEmpty()) {
            primary(tr("J'ai vérifié ce réglage"), Icon.Kind.CHECK, true, textSize = 20f) {
                reviewed += index
                render()
            }
            return
        }
        if (m.program == StepProgram.TURBO) {
            val t = HoldButton(c, tr("Maintenir pour Turbo"), onDown = {
                a.machine.turboDown(m.accessory) { v -> if (!v.ok) a.refusal(v) }
            }, onUp = { a.machine.turboUp() })
            turboBtn = t
            actionBox.addView(t, Ui.lp(Ui.MATCH, Ui.u(PRIMARY_HEIGHT), b = 8))
            // Turbo est un geste ponctuel : la coche reste nécessaire, c'est la seule exception.
            secondary(tr("Étape faite"), Icon.Kind.CHECK) { completeCurrent() }
            return
        }
        if (violations.isNotEmpty()) statusRow(tr("Réglage refusé par la sécurité"), Ui.WARN, Icon.Kind.WARNING)
        primary(
            if (isStopped) tr("Relancer") else tr("Démarrer la cuisson"),
            Icon.Kind.PLAY,
            !blocked,
            subtitle = launchSubtitle(m),
        ) { launch() }
    }

    /** Bouton de progression quand aucune action de cuisson n'est disponible. */
    private fun nextAction() {
        if (!canAdvance()) return
        val label = if (index >= recipe.steps.size - 1) tr("Terminer") else tr("Étape suivante")
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.isBaselineAligned = false
        row.setPadding(Ui.u(22), 0, Ui.u(16), 0)
        row.minimumHeight = Ui.u(PRIMARY_HEIGHT)
        Ui.focusable(row, 999f, normal = Ui.ACCENT, pressed = Ui.OK)
        row.addView(Ui.text(c, label, 20f, Ui.SURFACE, Ui.MEDIUM), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Icon(c, Icon.Kind.CHEVRON, Ui.SURFACE), LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)))
        row.contentDescription = label
        row.setOnClickListener { forward() }
        actionBox.addView(row, LinearLayout.LayoutParams(Ui.MATCH, Ui.u(PRIMARY_HEIGHT)))
    }

    private fun statusRow(text: String, color: Int, icon: Icon.Kind): TextView {
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.isBaselineAligned = false
        row.background = Ui.round(T.LABEL_SCRIM, 18f)
        row.setPadding(Ui.u(14), 0, Ui.u(14), 0)
        row.minimumHeight = Ui.u(PRIMARY_HEIGHT)
        row.addView(Icon(c, icon, color), LinearLayout.LayoutParams(Ui.u(24), Ui.u(24)).apply { rightMargin = Ui.u(10) })
        val label = Ui.text(c, text, 20f, color, Ui.MEDIUM)
        row.addView(label, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        actionBox.addView(row, Ui.lp(Ui.MATCH, Ui.u(PRIMARY_HEIGHT)))
        actionStatusText = label
        return label
    }

    private fun primary(label: String, icon: Icon.Kind, enabled: Boolean, textSize: Float = 22f,
                        subtitle: String? = null, onClick: () -> Unit): View {
        if (subtitle != null) {
            // Action de lancement : deux lignes, le réglage (durée · température · vitesse) dessous.
            val b = Ui.horizontal(c, Gravity.CENTER)
            b.background = Ui.pressable(Ui.round(T.ACCENT, 999f), 999f)
            b.setPadding(Ui.u(18), 0, Ui.u(18), 0)
            b.minimumHeight = Ui.u(LAUNCH_HEIGHT)
            b.addView(Icon(c, icon, T.SURFACE), LinearLayout.LayoutParams(Ui.u(28), Ui.u(28)).apply { rightMargin = Ui.u(12) })
            val col = Ui.vertical(c, Gravity.CENTER_VERTICAL)
            col.addView(Ui.text(c, label, 22f, T.SURFACE, Ui.MEDIUM))
            col.addView(Ui.text(c, subtitle, 20f, T.SURFACE, Ui.REGULAR))
            b.addView(col, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
            Ui.focusable(b, 999f, normal = T.ACCENT, pressed = T.OK)
            b.setOnClickListener { onClick() }
            b.layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.u(LAUNCH_HEIGHT))
            Ui.setButtonEnabled(b, enabled)
            actionBox.addView(b)
            return b
        }
        val b = Ui.button(c, label, Ui.Style.PRIMARY, icon, height = PRIMARY_HEIGHT, textSize = textSize) { onClick() }
        // Pastille franchement arrondie, identique au bouton suivant : le fond mécanique de la
        // pastille principale laissait des angles droits selon le rendu de l'appareil.
        Ui.focusable(b, 999f, normal = Ui.ACCENT, pressed = Ui.OK)
        b.setPadding(Ui.u(22), 0, Ui.u(22), 0)
        b.minimumHeight = Ui.u(PRIMARY_HEIGHT)
        b.layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.u(PRIMARY_HEIGHT))
        Ui.setButtonEnabled(b, enabled)
        actionBox.addView(b)
        return b
    }

    /** Réglages du lancement, sous le libellé du bouton : « 14 min · 120 °C · Vitesse 1 ». */
    private fun launchSubtitle(m: StepMachine): String? {
        val parts = ArrayList<String>()
        if (m.seconds > 0) parts += Ui.duration(m.seconds)
        if (m.tempC > 0) parts += "${Mcc.celsiusForLevel(m.temperatureLevel)} °C"
        if (m.speed > 0) parts += tr("Vitesse %d", m.speed)
        return parts.joinToString(" · ").ifEmpty { null }
    }

    private fun secondary(label: String, icon: Icon.Kind, onClick: () -> Unit) {
        actionBox.addView(
            Ui.button(c, label, Ui.Style.SECONDARY, icon, height = 52, textSize = 20f) { onClick() },
            LinearLayout.LayoutParams(Ui.MATCH, Ui.u(52)),
        )
    }

    private fun runningLabel(s: Snapshot): String = when (s.state) {
        JobState.STARTING -> tr("Démarrage…")
        JobState.RUNNING -> tr("En cours · reste %s", Ui.clock(s.remainingMs))
        JobState.STOPPING -> tr("Arrêt du moteur…")
        JobState.PAUSED -> tr("En pause")
        JobState.FINISHED -> tr("Terminé")
        JobState.ABORTED -> tr("Arrêté")
        null -> tr("En cours")
    }

    private fun updateNavigation() {
        val n = recipe.steps.size
        if (n == 0) {
            prevPill.visibility = View.INVISIBLE
            return
        }
        val active = activeJob()
        prevPill.visibility = if (index > 0) View.VISIBLE else View.INVISIBLE
        paintPill(prevPill, index > 0 && !active, Icon.Kind.CHEVRON)
    }

    private fun paintPill(pill: FrameLayout, enabled: Boolean, glyph: Icon.Kind) {
        pill.background = Ui.round(if (enabled) Ui.ACCENT else Ui.SURFACE3, 999f)
        pill.alpha = if (enabled) 1f else T.DISABLED_ALPHA
        val mark = pill.getChildAt(0) as? Icon ?: return
        mark.set(glyph)
        mark.color = if (enabled) Ui.SURFACE else Ui.TEXT3
    }

    // ------------------------------------------------------------------ actions de progression

    private fun confirmSkip() {
        a.confirm(
            tr("Passer cette étape ?"),
            tr("Elle restera non faite. Vous pourrez la refaire plus tard."),
            tr("Passer"),
        ) {
            skipCurrent()
        }
    }

    private fun confirmRedo() {
        a.confirm(
            tr("Refaire cette étape ?"),
            tr("Elle sera de nouveau à faire."),
            tr("Refaire"),
        ) {
            redoCurrent()
        }
    }

    private fun finishRecipe() {
        val missing = (0 until recipe.steps.size).count { it !in done }
        if (missing == 0) {
            completeRecipe()
            return
        }
        a.confirm(
            tr("Terminer la recette ?"),
            tr("Il reste %d étape(s) non faite(s). Terminer quand même ?", missing),
            tr("Terminer"),
            danger = true,
        ) {
            completeRecipe()
        }
    }

    private fun completeRecipe() {
        GuidedProgress.reset(a.prefs)
        a.chime(1)
        a.toast(tr("Bon appétit !"), Ui.SURFACE, Ui.OK)
        a.back()
    }

    private fun editStep() {
        if (activeJob() || index in done) return
        val m = machineAt(index) ?: return
        if (m.program != StepProgram.MANUAL) return
        val original = recipe.steps[index].machine ?: return
        if (!a.snapshot.jobActive && !a.snapshot.turboActive) a.machine.clearFinished()
        val edited = index
        a.push(ManualScreen(a, preset = m, onApply = { adjusted ->
            if (adjusted == original) {
                GuidedProgress.clearAdjustment(a.prefs, edited)
                adjustments.remove(edited)
            } else {
                GuidedProgress.setAdjustment(a.prefs, edited, adjusted)
                adjustments[edited] = adjusted
            }
            reviewed += edited
            render()
        }, original = original))
    }

    override fun onShow() {
        render()
    }

    override fun canLeave(): Boolean {
        if (activeJob()) {
            a.toast(tr("Arrêtez le programme pour quitter"), Ui.WARN)
            return false
        }
        return true
    }

    // ------------------------------------------------------------------ programme machine

    private fun launch() {
        if (activeJob()) return
        val first = index
        val m = machineAt(first) ?: return
        val step = recipe.steps[first]
        if (m.violations().isNotEmpty()) {
            a.toast(m.violations().first().message, Ui.WARN)
            return
        }
        if (step.needsReview && first !in reviewed && !adjustments.containsKey(first)) {
            a.toast(tr("Vérifiez d'abord le réglage"), Ui.WARN)
            return
        }
        if (!activeJob() && a.snapshot.jobActive) a.machine.clearFinished()
        val series = series(first)
        val job = series ?: m.toJob(recipe.title, hotBlendOk) ?: return
        val count = series?.phases?.size ?: 1
        a.prefs.guidedRecipe = recipe.id
        a.prefs.guidedStep = first
        a.startJob(job, onHotConfirmed = { hotBlendOk = true }) { v ->
            if (v.ok) {
                launchedStep = first
                launchedCount = count
                seenPhase = 0
                stoppedStep = -1
                finishedStep = -1
                GuidedProgress.setRunning(a.prefs, first)
                render()
            } else {
                GuidedProgress.clearRunning(a.prefs)
            }
        }
    }

    /**
     * Réglages enchaînés à partir de [first], réunis en un seul programme (une phase par étape) :
     * la machine passe directement au réglage suivant, sans arrêt ni nouvel appui. Uniquement
     * des réglages manuels avec le même accessoire ; sinon les étapes s'enchaînent une à une.
     */
    private fun series(first: Int): JobSpec? {
        if (!a.prefs.chainSteps) return null
        val n = chainLength(first)
        if (n == 0) return null
        val machines = (first..first + n).map { machineAt(it) ?: return null }
        if (machines.any { it.program != StepProgram.MANUAL || it.accessory != machines[0].accessory }) return null
        val phases = machines.map { it.toJob("", hotBlendOk)?.phases?.singleOrNull() ?: return null }
        val spec = JobSpec(
            kind = JobKind.MANUAL,
            label = recipe.title,
            phases = phases,
            totalMs = phases.sumOf { it.durationMs },
            cyclic = false,
            accessory = machines[0].accessory,
            hotBlendConfirmed = hotBlendOk,
        )
        return spec.takeIf { SafetyPolicy.checkJob(it, null).isEmpty() }
    }

    /** L'étape [i] continue directement la précédente : un réglage machine seul. */
    private fun continues(i: Int): Boolean {
        val s = recipe.steps.getOrNull(i) ?: return false
        val m = machineAt(i) ?: return false
        val prev = machineAt(i - 1) ?: return false
        return m.program != StepProgram.TURBO && prev.program != StepProgram.TURBO && s.weigh == null &&
            (s.text.isBlank() || s.text == m.summary) && m.violations().isEmpty()
    }

    /** Nombre d'étapes qui s'enchaîneront après l'étape [i]. */
    private fun chainLength(i: Int): Int {
        var n = 0
        while (continues(i + n + 1)) n++
        return n
    }

    override fun onEvent(e: MachineEvent) {
        when (e.type) {
            EventType.JOB_FINISHED -> {
                if (launchedStep >= 0) {
                    val first = launchedStep
                    val last = first + launchedCount - 1
                    for (k in first..last) markDone(k)
                    launchedStep = -1
                    launchedCount = 1
                    seenPhase = -1
                    GuidedProgress.clearRunning(a.prefs)
                    finishedStep = last
                    stoppedStep = -1
                    if (index != last) {
                        index = last
                        a.prefs.guidedStep = index
                    }
                    a.machine.clearFinished()
                    render()
                }
            }
            EventType.JOB_ABORTED -> {
                if (launchedStep >= 0) {
                    stoppedStep = index.coerceIn(launchedStep, launchedStep + launchedCount - 1)
                    launchedStep = -1
                    launchedCount = 1
                    seenPhase = -1
                    GuidedProgress.clearRunning(a.prefs)
                    finishedStep = -1
                    render()
                }
            }
            else -> Unit
        }
    }

    override fun onSnapshot(s: Snapshot) {
        a.refreshChrome()
        reconcile(s)
        if (!rendering && index != renderedIndex) {
            render()
            return
        }

        val n = recipe.steps.size
        if (index !in 0 until n) return
        val mine = launchedStep >= 0 && index >= launchedStep && index < launchedStep + launchedCount
        if (mine && launchedCount > 1 && s.phaseIndex != seenPhase &&
            s.state != JobState.FINISHED && s.state != JobState.ABORTED
        ) {
            seenPhase = s.phaseIndex
            val current = launchedStep + s.phaseIndex.coerceIn(0, launchedCount - 1)
            for (k in launchedStep until current) if (k !in done) markDone(k)
            reviewed += current
            if (current != index) {
                index = current
                a.prefs.guidedStep = current
                a.prefs.guidedRecipe = recipe.id
                render()
                return
            }
        }

        val w = recipe.steps[index].weigh
        if (w != null) {
            weighValue.text = if (s.hasSample) "${s.weightG} g" else "—"
            weighBar.progress = if (w.grams > 0) s.weightG.toFloat() / w.grams else 0f
            weighBar.color = if (s.weightG > w.grams * 1.05f) Ui.WARN else Ui.COOL
        }
        turboBtn?.let { t ->
            t.isEnabled = !s.busy || s.turboActive
            t.alpha = if (t.isEnabled) 1f else 0.35f
        }
        if (s.jobActive && mine) {
            actionStatusText?.text = runningLabel(s)
        }

        val key = stateKey(s)
        if (key != lastStateKey) {
            lastStateKey = key
            if (!rendering) {
                updatePersonnaliser()
                buildPanel()
                buildAction()
                updateNavigation()
                if (s.jobActive && mine) actionStatusText?.text = runningLabel(s)
            }
        }
    }

    private fun stateKey(s: Snapshot): String {
        val m = machineAt(index)
        return listOf(
            s.hasFault,
            s.jobActive,
            s.turboActive,
            s.state?.name ?: "",
            launchedStep,
            launchedCount,
            finishedStep,
            stoppedStep,
            index,
            index in done,
            index in skipped,
            index in reviewed,
            m?.valid ?: true,
            recipe.steps.getOrNull(index)?.needsReview ?: false,
            adjustments.containsKey(index),
        ).joinToString("|")
    }

    /** Au retour dans l'écran, recale l'état persisté sur l'état réel de la machine. */
    private fun reconcile(s: Snapshot) {
        if (reconciled) return
        val running = GuidedProgress.running(a.prefs)
        if (running < 0) {
            reconciled = true
            return
        }
        if (s.jobActive) {
            reconciled = true
            launchedStep = running
            launchedCount = maxOf(1, s.phaseCount)
            seenPhase = s.phaseIndex
            val current = (running + s.phaseIndex).coerceIn(0, recipe.steps.size - 1)
            for (k in running until current) if (k !in done) markDone(k)
            if (current != index) {
                index = current
                a.prefs.guidedStep = current
                a.prefs.guidedRecipe = recipe.id
            }
            return
        }
        when (s.state) {
            JobState.FINISHED -> {
                reconciled = true
                val count = maxOf(1, s.phaseCount)
                for (k in running until running + count) markDone(k)
                finishedStep = (running + count - 1).coerceIn(0, recipe.steps.size - 1)
                index = finishedStep
                a.prefs.guidedStep = index
                GuidedProgress.clearRunning(a.prefs)
            }
            JobState.ABORTED -> {
                reconciled = true
                stoppedStep = index
                GuidedProgress.clearRunning(a.prefs)
            }
            else -> if (s.link == LinkState.READY) {
                reconciled = true
                GuidedProgress.clearRunning(a.prefs)
            }
        }
    }

    override fun onKnob(delta: Int): Boolean {
        if (activeJob()) {
            a.toast(tr("Navigation verrouillée pendant le programme"), Ui.WARN)
            return true
        }
        if (delta < 0) previous() else forward()
        return true
    }

    override fun onKnobPress(): Boolean {
        if (activeJob()) {
            a.toast(tr("Navigation verrouillée pendant le programme"), Ui.WARN)
            return true
        }
        if (index in done || index in skipped) {
            forward()
            return true
        }
        val m = machineAt(index)
        if (m == null) {
            completeCurrent()
            return true
        }
        if (m.program == StepProgram.TURBO) return true
        val step = recipe.steps[index]
        val blocked = m.violations().isNotEmpty() || (step.needsReview && index !in reviewed && !adjustments.containsKey(index))
        if (blocked) a.toast(tr("Vérifiez d'abord le réglage"), Ui.WARN) else launch()
        return true
    }

    // ------------------------------------------------------------------ sommaire

    private fun showSummary() {
        val n = recipe.steps.size
        val card = Ui.card(c, 28f, Ui.SURFACE)
        card.background = Ui.round(Ui.SURFACE, 28f, Ui.STROKE, 1f)
        card.setPadding(Ui.u(28), Ui.u(22), Ui.u(28), Ui.u(20))

        val head = Ui.horizontal(c)
        head.addView(Ui.text(c, tr("Sommaire · %d/%d", done.size, n), 26f, Ui.TEXT, Ui.MEDIUM), Ui.lp(0, Ui.WRAP, 1f))
        head.addView(closeControl(), LinearLayout.LayoutParams(Ui.u(44), Ui.u(44)))
        card.addView(head)

        if (activeJob()) {
            card.addView(
                Ui.text(c, tr("Navigation verrouillée pendant le programme"), 20f, Ui.WARN, Ui.MEDIUM)
                    .apply { setLineSpacing(0f, 1.15f) },
                Ui.lp(t = 10),
            )
        }

        val list = Ui.vertical(c)
        for (i in 0 until n) {
            list.addView(summaryRow(i), Ui.lp(t = 12))
            if (i < n - 1) list.addView(Ui.divider(c), Ui.lp(t = 12))
        }
        card.addView(Ui.scrollBar(c, list), LinearLayout.LayoutParams(Ui.MATCH, 0, 1f).apply { topMargin = Ui.u(12) })
        if (!activeJob()) {
            val actions = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
            if (index !in done && index !in skipped) {
                actions.addView(
                    Ui.button(c, tr("Passer cette étape"), Ui.Style.SECONDARY, Icon.Kind.CHEVRON, height = 48, textSize = 20f) {
                        a.closeOverlay()
                        confirmSkip()
                    },
                    Ui.lp(Ui.WRAP, Ui.WRAP, r = 8),
                )
            } else {
                actions.addView(
                    Ui.button(c, tr("Refaire"), Ui.Style.SECONDARY, Icon.Kind.REVERSE, height = 48, textSize = 20f) {
                        a.closeOverlay()
                        confirmRedo()
                    },
                    Ui.lp(Ui.WRAP, Ui.WRAP, r = 8),
                )
            }
            actions.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(0, 1, 1f))
            actions.addView(
                Ui.button(c, tr("Annuler la recette"), Ui.Style.GHOST, Icon.Kind.CLOSE, height = 48, textSize = 20f) {
                    a.closeOverlay()
                    confirmCancelRecipe(a) { a.back() }
                },
            )
            card.addView(actions, Ui.lp(Ui.MATCH, Ui.WRAP, t = 12))
        }
        a.showOverlay(card, width = 840, height = 500)
    }

    private fun closeControl(): View {
        val box = FrameLayout(c)
        Ui.focusable(box, 999f, normal = Ui.SURFACE2, pressed = Ui.SURFACE3)
        box.addView(Icon(c, Icon.Kind.CLOSE, Ui.TEXT2), Ui.flp(Ui.u(22), Ui.u(22), Gravity.CENTER))
        box.contentDescription = tr("Fermer")
        box.setOnClickListener { a.closeOverlay() }
        return box
    }

    private fun summaryRow(i: Int): View {
        val step = recipe.steps[i]
        val machine = machineAt(i)
        val row = Ui.horizontal(c, Gravity.TOP)
        if (i == index) {
            row.background = Ui.round(Ui.SURFACE2, 16f)
            row.setPadding(Ui.u(12), Ui.u(10), Ui.u(12), Ui.u(10))
        }
        val running = activeJob() && i == index
        val state = when {
            running -> tr("En cours")
            i in done -> tr("Fait")
            i in skipped -> tr("Passée")
            i == index -> tr("Étape courante")
            else -> ""
        }
        val stateColor = when {
            running -> Ui.COOL
            i in done -> Ui.OK
            i in skipped -> Ui.WARN
            i == index -> Ui.TEXT
            else -> Ui.TEXT3
        }
        val badge = Ui.text(c, (i + 1).toString(), 20f, stateColor, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
        badge.background = Ui.round(if (i in done) Ui.ACCENT_DIM else Ui.SURFACE2, 18f)
        row.addView(badge, LinearLayout.LayoutParams(Ui.u(36), Ui.u(36)).apply { rightMargin = Ui.u(14) })
        val col = Ui.vertical(c)
        val body = step.text.ifBlank { machine?.summary ?: "" }
        col.addView(Ui.text(c, body, 21f, if (i in done) Ui.TEXT2 else Ui.TEXT).apply { setLineSpacing(0f, 1.15f) })
        val chips = Ui.horizontal(c)
        if (state.isNotEmpty()) {
            val icon = when {
                running -> Icon.Kind.CLOCK
                i in done -> Icon.Kind.CHECK
                i in skipped -> Icon.Kind.WARNING
                else -> Icon.Kind.PLAY
            }
            chips.addView(Ui.chip(c, state, icon, stateColor, size = 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        }
        step.weigh?.let { chips.addView(Ui.chip(c, tr("Peser %d g", it.grams), Icon.Kind.SCALE, Ui.TEXT2, size = 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8)) }
        machine?.let {
            chips.addView(Ui.chip(c, it.summary, if (it.valid) Icon.Kind.POT else Icon.Kind.WARNING,
                if (it.valid) Ui.BRAND else Ui.WARN, if (it.valid) Ui.WASH_BRAND else Ui.WARN_WASH, 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        }
        if (adjustments.containsKey(i)) chips.addView(Ui.chip(c, tr("Ajusté"), Icon.Kind.WRENCH, Ui.ACCENT, Ui.WASH_BRAND, 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        if (chips.childCount > 0) col.addView(chips, Ui.lp(t = 8))
        row.addView(col, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        return row
    }
}
