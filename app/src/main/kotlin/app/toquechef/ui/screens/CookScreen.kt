package app.toquechef.ui.screens
import app.toquechef.ui.Knobs

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.TextUtils
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.Accessory
import app.toquechef.core.machine.EventType
import app.toquechef.core.machine.JobKind
import app.toquechef.core.machine.JobSpec
import app.toquechef.core.machine.JobState
import app.toquechef.core.machine.LinkState
import app.toquechef.core.machine.MachineEvent
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.machine.Snapshot
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.recipes.PermittedSetting
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.StepDurations
import app.toquechef.core.recipes.StepMachine
import app.toquechef.core.recipes.StepProgram
import app.toquechef.core.robot.RecipeCompat
import app.toquechef.ui.HoldButton
import app.toquechef.ui.Icon
import app.toquechef.ui.ImageLoader
import app.toquechef.ui.MainActivity
import app.toquechef.ui.ProgressLine
import app.toquechef.ui.ChromeStyle
import app.toquechef.ui.HeaderAction
import app.toquechef.ui.Screen
import app.toquechef.ui.TurboPress
import app.toquechef.ui.Ui
import app.toquechef.ui.WeighDial
import app.toquechef.ui.design.AccessoryArt
import app.toquechef.ui.design.DesignAssets
import app.toquechef.ui.design.T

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
            "",
            HeaderAction(tr("Sommaire"), Icon.Kind.BOOK) { showSummary() },
        )

    override val destination: String get() = tr("Recettes")

    override val hideMachineBar: Boolean
        get() = machineAt(index)?.program == StepProgram.TURBO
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
    /** Étape machine qui vient de finir : elle affiche « Programme terminé ». */
    private var finishedStep = -1
    /** Étape machine arrêtée : elle propose « Relancer » et n'est pas cochée. */
    private var stoppedStep = -1
    /** Bouton du minuteur d'une étape à la main : son étiquette se met à jour chaque seconde. */
    private var timerButtonText: TextView? = null
    /** Dernier état de minuteur affiché, pour ne reconstruire les boutons qu'au changement. */
    private var timersKey = ""
    private var reconciled = false
    private var rendering = false
    private var renderedIndex = -1
    private var lastStateKey = ""

    private companion object {
        /** Action principale de la carte. */
        const val PRIMARY_HEIGHT = 64
        const val CARD_WIDTH = 470
    }

    private lateinit var stepNumber: TextView
    private lateinit var adjustedCheck: Icon
    private lateinit var personnaliser: View
    private lateinit var settingsRow: LinearLayout

    private lateinit var text: TextView
    private lateinit var weighLine: TextView
    private lateinit var leftColumn: LinearLayout
    private lateinit var accessoryRow: LinearLayout
    private lateinit var accessoryPhoto: ImageView
    private lateinit var accessoryLabel: TextView
    private lateinit var kneadPhoto: ImageView

    private data class ToolHint(val asset: String, val label: String, val intoBowl: Boolean)
    private var bgView: View? = null
    private var weighDial: WeighDial? = null
    private lateinit var panel: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var prevButton: LinearLayout
    private lateinit var stopButton: TextView
    private lateinit var skipButton: LinearLayout
    private lateinit var actionBox: LinearLayout
    private var turboBtn: HoldButton? = null
    private var turboPress: TurboPress? = null
    private var turboPanel: FrameLayout? = null
    private var turboCounter: TextView? = null
    private var turboStep = -1
    private var stopRequested = false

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

        // Carte de l'étape : numéro en filigrane, titre + Personnaliser, contexte, réglages, action.
        val card = app.toquechef.ui.design.CookingCard(c)
        card.setPadding(Ui.u(28), Ui.u(24), Ui.u(28), Ui.u(28))

        // Corps de la carte : le numéro d'étape est un simple calque derrière les écritures,
        // il ne prend aucune hauteur. Le titre est donc la première ligne de la carte.
        val body = Ui.StepCardBody(c)
        body.gap = Ui.u(20)
        body.minimumHeight = Ui.u(226)
        stepNumber = Ui.text(c, "", 150f, T.STEP_GHOST, Ui.BOLD).apply {
            gravity = Gravity.END or Gravity.TOP
            isSingleLine = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        body.addView(stepNumber)
        body.numeral = stepNumber

        val content = Ui.vertical(c)
        // Le mot d'attaque et la suite vivent dans le MÊME texte : la suite coule après le mot
        // et passe à la ligne naturellement, même quand le mot fait une seule lettre.
        text = Ui.text(c, "", 24f, Ui.TEXT2).apply {
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(-Ui.u(6).toFloat(), 1f)
        }
        content.addView(text)

        // Poids mesuré / cible, sur la carte : le médaillon de droite ne garde que l'outil.
        weighLine = Ui.text(c, "", 24f, Ui.TEXT, Ui.MEDIUM).apply {
            visibility = View.GONE
            gravity = Gravity.CENTER_HORIZONTAL
        }
        content.addView(weighLine, Ui.lp(t = 6))

        // Un seul bloc de réglages : durée · température · vitesse.
        adjustedCheck = Icon(c, Icon.Kind.CHECK, Ui.ACCENT).apply {
            contentDescription = tr("Ajusté")
            visibility = View.GONE
        }
        val gear = FrameLayout(c).apply {
            // Pastille cerclée : l'icône seule se perdait dans la ligne des réglages.
            background = Ui.round(T.SURFACE, 999f, Ui.BLOOM_BORDER, 1.5f)
            isClickable = true
            contentDescription = tr("Personnaliser")
            setOnClickListener { editStep() }
            addView(
                Icon(c, Icon.Kind.SETTINGS, Ui.BLOOM_DEEP),
                FrameLayout.LayoutParams(Ui.u(19), Ui.u(19), Gravity.CENTER),
            )
        }
        personnaliser = gear
        Knobs.id(gear, "cook.customize")
        Knobs.rounded(gear, 999f)
        settingsRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        settingsRow.addView(adjustedCheck, LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)))
        content.addView(settingsRow, Ui.lp(t = 20))
        panel = Ui.vertical(c)
        // Aucun fond : le grand numéro reste visible derrière les réglages.
        panel.setPadding(Ui.u(16), Ui.u(16), Ui.u(16), Ui.u(16))
        content.addView(panel, Ui.lp(t = 6))

        details = Ui.vertical(c)
        content.addView(details, Ui.lp(t = 8))
        body.topContent = content
        body.addView(content)

        actionBox = Ui.vertical(c, Gravity.CENTER_VERTICAL)
        body.bottomAction = actionBox
        body.addView(actionBox)

        card.addView(body, Ui.lp(Ui.MATCH, Ui.WRAP))

        // Pied hors carte, sur la photo.
        val footer = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        prevButton = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        val prevMark = Ui.chevron(c, T.BAR_TEXT, flip = true)
        prevMark.setShadow(Ui.u(3).toFloat(), 0f, Ui.u(1).toFloat(), T.SHADOW)
        prevButton.addView(prevMark, LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)).apply { rightMargin = Ui.u(6) })
        prevButton.addView(Ui.text(c, tr("Étape précédente"), 20f, T.BAR_TEXT, Ui.MEDIUM).apply {
            setShadowLayer(Ui.u(3).toFloat(), 0f, Ui.u(1).toFloat(), T.SHADOW)
        })
        prevButton.isClickable = true
        // Zone tactile élargie : le texte seul était trop étroit pour le doigt. Le padding est
        // invisible (pas de fond) et compense les marges du pied, donc le rendu ne bouge pas.
        prevButton.setPadding(Ui.u(18), Ui.u(16), Ui.u(18), Ui.u(16))
        prevButton.minimumHeight = Ui.u(54)
        Knobs.id(prevButton, "cook.previous")
        Knobs.rounded(prevButton, 14f)
        prevButton.setOnClickListener { previous() }
        footer.addView(prevButton, Ui.lp(Ui.WRAP, Ui.WRAP))
        stopButton = Ui.text(c, tr("Arrêter la recette"), 20f, T.BAR_TEXT, Ui.MEDIUM).apply {
            isClickable = true
            setOnClickListener { stopRecipe() }
            setShadowLayer(Ui.u(3).toFloat(), 0f, Ui.u(1).toFloat(), T.SHADOW)
            setPadding(Ui.u(18), Ui.u(16), Ui.u(18), Ui.u(16))
            minimumHeight = Ui.u(54)
        }
        Knobs.id(stopButton, "cook.stop")
        Knobs.rounded(stopButton, 14f)
        footer.addView(stopButton, Ui.lp(Ui.WRAP, Ui.WRAP))

        // Voile pleine largeur en bas, même famille que celui du haut (40 %, fondu continu).
        root.addView(Ui.bottomScrim(c), FrameLayout.LayoutParams(Ui.MATCH, Ui.u(80), Gravity.START or Gravity.BOTTOM))

        // Le pied vit tout en bas à gauche, sur une ligne, séparé par un filet vertical.
        val separator = android.view.View(c).apply { setBackgroundColor(T.BAR_BORDER) }
        footer.addView(separator, LinearLayout.LayoutParams(Ui.u(1), Ui.u(24)).apply {
            leftMargin = Ui.u(14)
            rightMargin = Ui.u(14)
        })
        // Remet le filet entre les deux liens. Marges réduites : le padding des boutons
        // élargit déjà l'espace entre les libellés.
        footer.removeView(separator)
        footer.addView(separator, 1, LinearLayout.LayoutParams(Ui.u(1), Ui.u(24)).apply {
            leftMargin = Ui.u(4)
            rightMargin = Ui.u(4)
        })
        root.addView(footer, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.START or Gravity.BOTTOM).apply {
            // Marges compensées par le padding interne des boutons : position visuelle inchangée.
            leftMargin = Ui.u(26)
            bottomMargin = Ui.u(4)
        })

        // Même pied, à droite : sauter l'étape sans passer par la molette.
        skipButton = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        skipButton.addView(Ui.text(c, tr("Étape suivante"), 20f, T.BAR_TEXT, Ui.MEDIUM).apply {
            setShadowLayer(Ui.u(3).toFloat(), 0f, Ui.u(1).toFloat(), T.SHADOW)
        })
        val nextMark = Ui.chevron(c, T.BAR_TEXT)
        nextMark.setShadow(Ui.u(3).toFloat(), 0f, Ui.u(1).toFloat(), T.SHADOW)
        skipButton.addView(nextMark, LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)).apply { leftMargin = Ui.u(6) })
        skipButton.isClickable = true
        // Même zone tactile élargie que les boutons de gauche.
        skipButton.setPadding(Ui.u(18), Ui.u(16), Ui.u(18), Ui.u(16))
        skipButton.minimumHeight = Ui.u(54)
        Knobs.id(skipButton, "cook.next")
        Knobs.rounded(skipButton, 14f)
        skipButton.setOnClickListener { confirmSkip() }
        root.addView(skipButton, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.END or Gravity.BOTTOM).apply {
            rightMargin = Ui.u(26)
            bottomMargin = Ui.u(4)
        })

        val left = Ui.vertical(c)
        leftColumn = left
        left.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP))
        root.addView(left, FrameLayout.LayoutParams(Ui.u(CARD_WIDTH), Ui.WRAP, Gravity.START or Gravity.CENTER_VERTICAL).apply {
            leftMargin = Ui.u(44)
            // Centre de l'écran, pas de la zone sous la barre haute.
            bottomMargin = Ui.u(35)
        })

        // Pesée : médaillon circulaire à droite, sorti de la carte.
        val dial = WeighDial(c).apply { onTare = { a.machine.tare() } }
        weighDial = dial
        root.addView(dial, FrameLayout.LayoutParams(Ui.u(335), Ui.u(335), Gravity.END or Gravity.CENTER_VERTICAL).apply {
            rightMargin = Ui.u(104)
            bottomMargin = Ui.u(35)
        })

        // L'outil quitte la carte : panneau blanc en bas à droite, gros bol et flèche animée.
        accessoryRow = Ui.vertical(c, Gravity.CENTER_HORIZONTAL)
        accessoryRow.background = Ui.round(T.CARD_GLASS, 32f)
        accessoryRow.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(16))
        val arrow = Ui.arrowInto(c)
        ObjectAnimator.ofFloat(arrow, "translationY", 0f, Ui.u(8).toFloat()).apply {
            duration = 620
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            start()
        }
        kneadPhoto = ImageView(c).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
        }
        accessoryRow.addView(kneadPhoto, LinearLayout.LayoutParams(Ui.u(64), Ui.u(64)))
        accessoryRow.addView(arrow, LinearLayout.LayoutParams(Ui.u(40), Ui.u(40)))
        accessoryPhoto = ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        accessoryRow.addView(accessoryPhoto, LinearLayout.LayoutParams(Ui.u(180), Ui.u(180)))
        accessoryLabel = Ui.text(c, "", 20f, Ui.TEXT2, Ui.MEDIUM).apply {
            // Jamais plus de deux lignes : un libellé trop long ne doit plus jamais déborder
            // du panneau (repli de sécurité, le découpage « · outil » valide déjà les noms courts).
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        accessoryRow.addView(accessoryLabel, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP))
        accessoryRow.visibility = View.GONE
        // Largeur FIXE : le panneau ne peut plus s'élargir et recouvrir la carte de gauche.
        root.addView(accessoryRow, FrameLayout.LayoutParams(Ui.u(300), Ui.WRAP, Gravity.END or Gravity.CENTER_VERTICAL).apply {
            rightMargin = Ui.u(40)
        })

        // Contrôle Turbo hors carte, à droite, comme le médaillon de pesée.
        val panel = FrameLayout(c)
        panel.visibility = View.GONE
        turboPanel = panel
        root.addView(panel, FrameLayout.LayoutParams(Ui.u(335), Ui.WRAP, Gravity.END or Gravity.CENTER_VERTICAL).apply {
            rightMargin = Ui.u(32)
        })
        panel.translationY = -Ui.u(35).toFloat()

        reconcile(a.snapshot)
        render()
        return root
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
            ImageLoader.load(photo, a.app.recipes.imageFile(recipe.image), Ui.u(560), a.app.recipes.fallbackPhoto(recipe.id))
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
        a.app.timers.stopWith(handTimerLabel(index))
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
        // Sauter une étape doit avancer : sinon le bouton semblait ne rien faire.
        if (index >= recipe.steps.size - 1) finishRecipe() else go(index + 1)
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
                stepNumber.text = "—"
                adjustedCheck.visibility = View.GONE
                personnaliser.visibility = View.GONE
                text.text = tr("Cette recette ne contient pas d'étapes.")
                weighDial?.visibility = View.GONE
                prevButton.visibility = View.INVISIBLE
                settingsRow.visibility = View.GONE
                if (::accessoryRow.isInitialized) accessoryRow.visibility = View.GONE
                panel.removeAllViews()
                panel.visibility = View.GONE
                details.removeAllViews()
                actionBox.removeAllViews()
                return
            }
            val step = recipe.steps[index]
            val machine = machineAt(index)
            stepNumber.text = "%02d".format(index + 1)
            val detected = accessoryOf(step, machine)
            val w = step.weigh
            if (::weighLine.isInitialized) {
                weighLine.visibility = if (w != null) View.VISIBLE else View.GONE
                if (w != null) weighLine.text = weighText(a.snapshot.weightG, w.grams, a.snapshot.hasSample)
            }
            val body = if (machine?.program == StepProgram.TURBO) {
                tr("%d impulsions sur la touche Turbo", maxOf(1, machine.pulses))
            } else {
                contextWithoutTool(step, machine, detected)
            }
            setStepText(stepHeadline(step, machine), body)
            // Une étape faite n'affiche plus l'outil : le contexte a déjà perdu son « · outil ».
            if (w != null) {
                // La pesée se fait toujours dans le bol : si la consigne ne le nomme pas
                // en fin de phrase, le médaillon montre quand même le bol.
                weighDial?.setTool(detected?.asset ?: "accessories/mixing_bowl_256.webp")
                updateAccessory(null)
            } else {
                updateAccessory(if (index in done) null else detected)
            }
            updatePersonnaliser()
            weighDial?.visibility = if (w != null) View.VISIBLE else View.GONE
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
        val editable = machineAt(index) != null && !activeJob()
        personnaliser.visibility = if (editable) View.VISIBLE else View.GONE
        adjustedCheck.visibility = if (adjustments.containsKey(index)) View.VISIBLE else View.GONE
    }

    /** Mot d'attaque 40 px puis la suite 24 px, dans le même paragraphe. */
    private fun setStepText(headline: String, body: String) {
        val joined = if (body.isBlank()) headline else "$headline $body"
        val sp = android.text.SpannableString(joined)
        val headEnd = headline.length
        sp.setSpan(android.text.style.AbsoluteSizeSpan(Ui.u(40)), 0, headEnd, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sp.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, headEnd, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sp.setSpan(android.text.style.ForegroundColorSpan(Ui.TEXT), 0, headEnd, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (body.isNotBlank()) {
            sp.setSpan(android.text.style.AbsoluteSizeSpan(Ui.u(24)), headEnd + 1, joined.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(android.text.style.ForegroundColorSpan(Ui.TEXT2), headEnd + 1, joined.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        text.text = sp
    }

    /** Titre court de la carte : le premier mot de la consigne, en capitales. */
    private fun stepHeadline(step: Step, machine: StepMachine?): String {
        val source = step.text.ifBlank { machine?.summary ?: "" }.trim()
        val first = source.split(Regex("\\s+")).firstOrNull().orEmpty().trim('.', ',', ':', '!', '?', '…')
        val clean = first.replace(Regex("[^\\p{L}\\p{N}-]"), "")
        return if (clean.isEmpty()) tr("ÉTAPE %d", index + 1) else clean.uppercase()
    }

    /**
     * Contexte de l'étape : la suite de la consigne, avec le premier « dans le/la/les/l' »
     * transformé en séparateur « · outil » — UNIQUEMENT quand la suite est un nom court
     * (« Panier de cuisson »). Une phrase complète (« Bol mixeur. Effeuiller les autres… »)
     * n'est pas un outil : elle reste dans le texte, sinon le panneau d'outil se garnissait
     * d'un paragraphe entier et débordait sur la carte.
     */
    /** Outil de l'étape : celui nommé en fin de consigne, ou la lame pour un Turbo. */
    private fun accessoryOf(step: Step, machine: StepMachine?): ToolHint? {
        // Un pas Turbo n'a pas de panneau d'outil : la lame est dans la pastille d'impulsion.
        if (machine?.program == StepProgram.TURBO) return null
        val sub = stepSubtitle(step, machine)
        val cut = sub.lastIndexOf(" · ")
        if (cut < 0) return null
        val tail = sub.substring(cut + 3)
        val asset = AccessoryArt.assetFor(tail) ?: return null
        return ToolHint(asset, tail, AccessoryArt.isKnead(tail))
    }

    /** « 0 g / 330 g » : poids mesuré / cible, ou seulement le mesuré sans cible. */
    private fun weighText(grams: Int, target: Int, hasSample: Boolean): String {
        val measured = if (hasSample) "$grams g" else "— g"
        return if (target > 0) "$measured / $target g" else measured
    }

    /** Retire de la consigne le « · outil » que la photo remplace, pour ne pas le répéter. */
    private fun contextWithoutTool(step: Step, machine: StepMachine?, tool: ToolHint?): String {
        val sub = stepSubtitle(step, machine)
        if (tool == null) return sub
        val cut = sub.lastIndexOf(" · ")
        return if (cut >= 0) sub.substring(0, cut).trimEnd() else sub
    }

    private fun updateAccessory(tool: ToolHint?) {
        if (!::accessoryRow.isInitialized) return
        val main = when {
            tool == null -> null
            tool.intoBowl -> DesignAssets.bitmap(c, "accessories/mixing_bowl_256.webp")
            else -> DesignAssets.bitmap(c, tool.asset)
        }
        if (tool == null || main == null) {
            accessoryRow.visibility = View.GONE
            return
        }
        accessoryRow.visibility = View.VISIBLE
        if (tool.intoBowl) {
            kneadPhoto.visibility = View.VISIBLE
            DesignAssets.bitmap(c, tool.asset)?.let { kneadPhoto.setImageBitmap(it) }
            accessoryPhoto.layoutParams = LinearLayout.LayoutParams(Ui.u(120), Ui.u(120))
        } else {
            kneadPhoto.visibility = View.GONE
            accessoryPhoto.layoutParams = LinearLayout.LayoutParams(Ui.u(180), Ui.u(180))
        }
        accessoryPhoto.setImageBitmap(main)
        accessoryLabel.text = tool.label
        accessoryRow.post { alignAccessory() }
    }

    private fun stepSubtitle(step: Step, machine: StepMachine?): String {
        val source = step.text.ifBlank { machine?.summary ?: "" }.trim()
        val words = source.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size <= 1) return source
        val body = words.drop(1).joinToString(" ").trim()
        val match = Regex(" dans (?:le|la|les|l['’])\\s*").find(body)
        if (match != null) {
            val head = body.substring(0, match.range.first).trimEnd('.', ' ')
            val tail = body.substring(match.range.last + 1).trim()
            if (head.isNotEmpty() && isToolLabel(tail)) {
                val pretty = tail.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                return "$head · $pretty"
            }
        }
        val rest = body.trimEnd('.', ' ')
        if (rest.isEmpty()) return machine?.summary ?: source
        return rest
    }

    /** Un nom d'outil tient en peu de mots et ne contient aucune phrase coupée par un point. */
    private fun isToolLabel(tail: String): Boolean {
        val t = tail.trim()
        if (t.isEmpty() || t.contains('.')) return false
        return t.split(Regex("\\s+")).size <= 4
    }

    private fun machineAt(i: Int): StepMachine? = adjustments[i] ?: recipe.steps.getOrNull(i)?.machine

    // ------------------------------------------------------------------ réglages machine (à gauche)

    private fun buildPanel() {
        panel.removeAllViews()
        details.removeAllViews()
        val currentStep = recipe.steps.getOrNull(index)
        val m = machineAt(index)
        val notice = currentStep?.notice
        if (notice != null) {
            details.addView(
                Ui.text(c, notice, 20f, Ui.TEXT2, Ui.MEDIUM).apply { setLineSpacing(0f, 1.1f) },
                Ui.lp(t = 8),
            )
        }
        // Ce que le robot ne fait pas n'est pas une anomalie : c'est un geste à faire à côté, dit
        // comme une consigne. Une précision propre à l'étape (sous-vide, fermentation) la remplace.
        val external = currentStep?.externalAction
        if (external != null && currentStep.notice == null) {
            details.addView(
                Ui.text(c, tr("À faire %s. Le robot ne bouge pas pour cette étape.", external.how),
                    20f, Ui.WARN, Ui.MEDIUM).apply { setLineSpacing(0f, 1.1f) },
                Ui.lp(t = 6),
            )
        }
        if (m == null) {
            settingsRow.visibility = View.GONE
            panel.visibility = View.GONE
            details.visibility = if (details.childCount > 0) View.VISIBLE else View.GONE
            return
        }
        settingsRow.visibility = View.VISIBLE
        panel.visibility = View.VISIBLE
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        if (m.program == StepProgram.TURBO) {
            val label = tr("Impulsions") + if (m.pulses > 0) " × ${m.pulses}" else " " + tr("au besoin")
            row.addView(setting(Icon.Kind.BOLT, label, Ui.TEXT2, Ui.ACCENT), Ui.lp(Ui.WRAP, Ui.WRAP, r = 20))
        } else {
            if (m.seconds > 0) {
                row.addView(setting(Icon.Kind.CLOCK, Ui.duration(m.seconds), Ui.TEXT2, Ui.TEXT2), Ui.lp(Ui.WRAP, Ui.WRAP, r = 20))
            }
            if (m.tempC > 0) {
                row.addView(
                    setting(Icon.Kind.THERMO, "${Mcc.celsiusForLevel(m.temperatureLevel)} °C", T.TEMP_INK, T.TEMP_INK),
                    Ui.lp(Ui.WRAP, Ui.WRAP, r = 20),
                )
            }
            if (m.speed > 0) {
                row.addView(setting(Icon.Kind.SPEED, tr("Vitesse %d", m.speed), Ui.COOL, Ui.COOL))
            }
        }
        // L'icône de personnalisation suit directement les réglages, avec l'espacement
        // minimal d'une commande distincte (pas de ressort vers l'extrême droite).
        (personnaliser.parent as? android.view.ViewGroup)?.removeView(personnaliser)
        row.addView(personnaliser, LinearLayout.LayoutParams(Ui.u(30), Ui.u(30)).apply { leftMargin = Ui.u(12) })
        panel.addView(row)

        if (m.reverse) details.addView(detailLine(Icon.Kind.REVERSE, tr("Sens") + " " + tr("Inverse"), Ui.COOL))
        if (m.accessory != Accessory.BLADE) {
            details.addView(detailLine(Icon.Kind.WHISK, tr("Accessoire") + " " + m.accessory.label, Ui.WARN))
        }

        val chained = if (a.prefs.chainSteps) chainLength(index) else 0
        if (chained > 0) {
            val next = (index + 1..index + chained).mapNotNull { machineAt(it)?.summary }
            val list = next.take(4).joinToString("\n") { "• $it" } +
                if (next.size > 4) "\n" + tr("… et %d autres", next.size - 4) else ""
            details.addView(
                Ui.text(c, tr("Puis, enchaînés automatiquement :") + "\n" + list, 20f, Ui.TEXT3)
                    .apply { setLineSpacing(0f, 1.1f) },
                Ui.lp(t = 8),
            )
        }

        val violations = m.violations()
        if (violations.isNotEmpty()) {
            details.addView(
                Ui.text(
                    c,
                    tr("Réglage refusé par la sécurité : %s. Utilisez la cuisson manuelle.", violations.first().message),
                    20f,
                    Ui.WARN,
                ).apply { setLineSpacing(0f, 1.1f) },
                Ui.lp(t = 8),
            )
        }
        details.visibility = if (details.childCount > 0) View.VISIBLE else View.GONE
    }

    /** Élément du bloc de réglages : icône + valeur, en une ligne. */
    private fun setting(icon: Icon.Kind, value: String, color: Int, iconColor: Int): View {
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Icon(c, icon, iconColor), LinearLayout.LayoutParams(Ui.u(24), Ui.u(24)).apply { rightMargin = Ui.u(8) })
        row.addView(Ui.text(c, value, 20f, color, Ui.MEDIUM))
        return row
    }

    /** Ligne secondaire sous le bloc : sens, accessoire. */
    private fun detailLine(icon: Icon.Kind, value: String, color: Int): View {
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Icon(c, icon, color), LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)).apply { rightMargin = Ui.u(8) })
        row.addView(Ui.text(c, value, 20f, Ui.TEXT2, Ui.MEDIUM))
        return row
    }

    // ------------------------------------------------------------------ zone d'action

    private fun buildAction() {
        actionBox.removeAllViews()
        turboBtn = null
        turboPanel?.visibility = View.GONE
        val n = recipe.steps.size
        if (index !in 0 until n) return
        val step = recipe.steps[index]
        val m = machineAt(index)
        val s = a.snapshot
        // Le Turbo piloté à l'appui n'est pas un programme qui verrouille l'écran : sans cela,
        // le bouton était détruit pendant l'appui continu.
        val active = (s.turboActive && m?.program != StepProgram.TURBO) ||
            (s.jobActive && s.state != JobState.FINISHED && s.state != JobState.ABORTED)
        val mine = launchedStep >= 0 && index >= launchedStep && index < launchedStep + launchedCount
        val isDone = index in done
        val isSkipped = index in skipped
        val isStopped = stoppedStep == index
        val needsReview = step.needsReview && index !in reviewed && !adjustments.containsKey(index)
        val violations = m?.violations().orEmpty()
        val blocked = violations.isNotEmpty() || (needsReview && violations.isEmpty())

        if (s.hasFault) {
            addDetail(tr("Alerte machine"), Ui.DANGER)
            return
        }
        if (active) {
            if (!mine) addDetail(tr("Un programme est en cours"), Ui.WARN)
            return
        }
        if (isDone || isSkipped) {
            nextAction()
            if (m?.program == StepProgram.TURBO) {
                secondary(tr("Refaire le Turbo"), Icon.Kind.REVERSE) { redoTurbo() }
            }
            return
        }
        // Étape à faire dehors (programme absent de cette machine, four, friteuse…) : elle se
        // traite comme une étape à la main, minuteur compris, plutôt que d'être bloquée.
        if (m == null || RecipeCompat.externalFor(m) != null) {
            handTimerAction(step)
            primary(tr("Étape faite"), Icon.Kind.CHECK, true) { completeCurrent() }
            return
        }
        // Le Turbo passe avant la vérification : il n'a pas de réglage à contrôler, et c'est
        // le seul chemin vers les impulsions sans passer par le mode manuel.
        if (m.program == StepProgram.TURBO) {
            turboControl(m)
            primary(tr("Étape faite"), Icon.Kind.CHECK, true) { completeCurrent() }
            return
        }
        if (m.accessory == Accessory.FOOD_PROCESSOR) {
            secondary(tr("Passer l'étape"), Icon.Kind.CHECK) { skipped += index; render() }
        }
        if (needsReview && violations.isEmpty()) {
            primary(tr("J'ai vérifié ce réglage"), Icon.Kind.CHECK, true, textSize = 20f) {
                reviewed += index
                render()
            }
            return
        }
        // Réglage refusé par la sécurité : quand une baisse honnête existe (vitesse, température ou
        // durée au-dessus du permis), la proposer d'un appui plutôt que de renvoyer au mode manuel.
        if (violations.isNotEmpty()) {
            val fixed = PermittedSetting.of(m)
            if (fixed != null) {
                secondary(tr("Cuisiner avec %s", PermittedSetting.changes(m, fixed)), Icon.Kind.WRENCH) {
                    GuidedProgress.setAdjustment(a.prefs, index, fixed)
                    adjustments[index] = fixed
                    reviewed += index
                    render()
                }
            }
        }
        primary(
            if (isStopped) tr("Relancer") else tr("Démarrer la cuisson"),
            Icon.Kind.PLAY,
            !blocked,
        ) { launch() }
    }

    /**
     * Étape à la main : un minuteur de cuisine, avec la durée lue dans le texte de l'étape
     * (« laisser reposer 30 min »). La machine ne fait rien, mais le temps compte.
     */
    private fun handTimerAction(step: Step) {
        timerButtonText = null
        val timers = a.app.timers
        val label = handTimerLabel(index)
        val ringing = timers.ringing.firstOrNull { it.label == label }
        val running = timers.runningWith(label)
        when {
            ringing != null -> secondary(tr("Minuteur sonné · OK"), Icon.Kind.CHECK) { timers.stop(ringing.id) }
            running != null -> {
                val b = secondary(timerButtonLabel(running), Icon.Kind.TIMER) { timers.stop(running.id) }
                timerButtonText = b.getChildAt(1) as? TextView
            }
            else -> {
                val seconds = StepDurations.find(step.text) ?: return
                secondary(tr("Minuteur de %s", StepDurations.label(seconds)), Icon.Kind.TIMER) {
                    timers.start(label, seconds * 1000L)
                    a.chime(1)
                    timersKey = ""
                    render()
                }
            }
        }
    }

    private fun handTimerLabel(i: Int): String = tr("Étape %d", i + 1)

    private fun timerButtonLabel(t: app.toquechef.core.time.KitchenTimer): String =
        tr("Minuteur · %s · arrêter", Ui.clock(t.remaining(a.app.timers.now())))

    override fun onTimersChanged() {
        if (recipe.steps.getOrNull(index)?.machine != null) return
        val timers = a.app.timers
        val label = handTimerLabel(index)
        val key = "${index}|${timers.runningWith(label)?.id ?: -1}|${timers.ringing.any { it.label == label }}"
        if (key != timersKey) {
            timersKey = key
            buildAction()
            view.post { if (a.current === this@CookScreen) a.knobTargetsChanged() }
        } else {
            val t = timers.runningWith(label) ?: return
            timerButtonText?.text = timerButtonLabel(t)
        }
    }

    /** Pastille Turbo seule, décalée vers le haut ; compteur sous le mot « Impulsion ». */
    private fun turboControl(m: StepMachine) {
        val host = turboPanel ?: return
        host.visibility = View.VISIBLE
        val max = maxOf(1, m.pulses)
        val count = GuidedProgress.turboPulses(a.prefs, index).coerceIn(0, max)
        if (turboStep != index) {
            turboStep = index
            host.removeAllViews()
            host.background = null
            host.elevation = 0f
            host.setPadding(0, 0, 0, 0)
            val counter = Ui.text(c, "", 21f, T.ON_BLOOM, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
            turboCounter = counter
            val button = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = Ui.round(Ui.BLOOM_DEEP, 999f, Ui.BLOOM_BORDER, 1f)
                // Ombre unique : celle du TurboShadow, directionnelle. L'élévation système
                // ajoutait un halo sur la gauche.
                elevation = 0f
                isClickable = true
                setPadding(Ui.u(24), Ui.u(24), Ui.u(24), Ui.u(24))
                addView(
                    ImageView(c).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        DesignAssets.bitmap(c, "accessories/blade_256.webp")?.let { setImageBitmap(it) }
                    },
                    LinearLayout.LayoutParams(Ui.u(108), Ui.u(108)),
                )
                addView(
                    Ui.text(c, tr("Impulsion"), 24f, T.ON_BLOOM, Ui.MEDIUM),
                    LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { topMargin = Ui.u(4) },
                )
                addView(counter, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { topMargin = Ui.u(8) })
                turboPress = TurboPress(a) { on ->
                    animate().scaleX(if (on) 0.93f else 1f).scaleY(if (on) 0.93f else 1f).setDuration(120).start()
                }
                setOnTouchListener { v, e ->
                    when (e.action) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            a.chime(1)
                            turboPress?.press(m.accessory)
                        }
                        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                            if (turboPress?.release() == true) {
                                GuidedProgress.setTurboPulses(
                                    a.prefs,
                                    index,
                                    (GuidedProgress.turboPulses(a.prefs, index) + 1).coerceAtMost(max),
                                )
                                render()
                            }
                        }
                    }
                    true
                }
            }
            // Même ombre portée que les molettes du mode manuel (disque flouté décalé).
            val shadow = app.toquechef.ui.design.TurboShadow(c)
            val stage = FrameLayout(c).apply {
                clipChildren = false
                clipToPadding = false
                addView(shadow, FrameLayout.LayoutParams(Ui.u(266), Ui.u(266), Gravity.CENTER))
                addView(button, FrameLayout.LayoutParams(Ui.u(230), Ui.u(230), Gravity.CENTER))
            }
            host.addView(stage, LinearLayout.LayoutParams(Ui.u(266), Ui.u(230)))
        }
        turboCounter?.text = tr("%d sur %d", count, max)
    }

    /** Aligne le centre du panneau d'outil sur le centre réel de la carte. */
    private fun alignAccessory() {
        if (!::accessoryRow.isInitialized || accessoryRow.visibility != View.VISIBLE) return
        val cardCenter = leftColumn.top + leftColumn.translationY + leftColumn.height / 2f
        accessoryRow.translationY = cardCenter - (accessoryRow.top + accessoryRow.height / 2f)
    }

    /** Rouvre un pas Turbo déjà fait sans quitter l'étape. */
    private fun redoTurbo() {
        done.remove(index)
        skipped.remove(index)
        GuidedProgress.redo(a.prefs, index)
        GuidedProgress.setTurboPulses(a.prefs, index, 0)
        reviewed += index
        render()
    }

    private fun addDetail(text: String, color: Int) {
        details.addView(Ui.text(c, text, 20f, color, Ui.MEDIUM), Ui.lp(t = 8))
        details.visibility = View.VISIBLE
    }

    /** Bouton de progression quand aucune action de cuisson n'est disponible. */
    private fun nextAction() {
        if (!canAdvance()) return
        val label = if (index >= recipe.steps.size - 1) tr("Terminer") else tr("Étape suivante")
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.isBaselineAligned = false
        row.setPadding(Ui.u(22), 0, Ui.u(16), 0)
        row.minimumHeight = Ui.u(PRIMARY_HEIGHT)
        Ui.focusable(row, 999f, normal = Ui.BLOOM_DEEP, pressed = Ui.BLOOM_DEEP_PRESSED)
        row.addView(Ui.text(c, label, 20f, Ui.ON_BLOOM, Ui.MEDIUM), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        row.addView(Icon(c, Icon.Kind.CHEVRON, Ui.ON_BLOOM), LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)))
        row.contentDescription = label
        row.setOnClickListener { forward() }
        actionBox.addView(row, LinearLayout.LayoutParams(Ui.MATCH, Ui.u(PRIMARY_HEIGHT)))
    }

    private fun primary(label: String, icon: Icon.Kind, enabled: Boolean, textSize: Float = 22f,
                        onClick: () -> Unit): View {
        val b = Ui.button(c, label, Ui.Style.PRIMARY, icon, height = PRIMARY_HEIGHT, textSize = textSize) { onClick() }
        Ui.focusable(b, 999f, normal = Ui.BLOOM_DEEP, pressed = Ui.BLOOM_DEEP_PRESSED)
        b.setPadding(Ui.u(22), 0, Ui.u(22), 0)
        b.minimumHeight = Ui.u(PRIMARY_HEIGHT)
        b.layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.u(PRIMARY_HEIGHT))
        Ui.setButtonEnabled(b, enabled)
        Knobs.id(b, "cook.primary")
        actionBox.addView(b)
        return b
    }

    private fun secondary(label: String, icon: Icon.Kind, onClick: () -> Unit): LinearLayout {
        val b = Ui.button(c, label, Ui.Style.SECONDARY, icon, height = 52, textSize = 20f) { onClick() }
        actionBox.addView(b, LinearLayout.LayoutParams(Ui.MATCH, Ui.u(52)).apply { topMargin = Ui.u(12) })
        return b
    }

    private fun updateNavigation() {
        val n = recipe.steps.size
        if (n == 0) {
            prevButton.visibility = View.INVISIBLE
            if (::skipButton.isInitialized) skipButton.visibility = View.GONE
            return
        }
        val enabled = index > 0 && !activeJob()
        prevButton.visibility = View.VISIBLE
        prevButton.alpha = if (enabled) 1f else T.DISABLED_ALPHA
        prevButton.isClickable = enabled
        val canSkip = index < n - 1 && !activeJob()
        skipButton.visibility = if (canSkip) View.VISIBLE else View.GONE
        skipButton.isClickable = canSkip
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
        // L'utilisateur vient d'appuyer lui-même sur « Terminer » : une note de confirmation
        // suffit. Le carillon répété n'a plus de sens ici, il prévient un utilisateur absent.
        a.chime(1)
        a.toast(tr("Bon appétit !"), Ui.SURFACE, Ui.OK)
        a.back()
    }

    private fun editStep() {
        if (activeJob()) return
        val m = machineAt(index) ?: return
        val original = recipe.steps[index].machine ?: m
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
        if (activeJob() && !stopRequested) {
            a.toast(tr("Arrêtez le programme pour quitter"), Ui.WARN)
            return false
        }
        return true
    }

    /**
     * Quitte la recette en laissant la progression intacte : le programme en cours est arrêté,
     * la fiche proposera « Reprendre ». À distinguer de l'annulation, qui efface la progression.
     */
    private fun stopRecipe() {
        val active = activeJob() || a.snapshot.jobActive || a.snapshot.turboActive
        val message = if (active) {
            tr("Le programme en cours sera arrêté. La progression sera effacée.")
        } else {
            tr("La progression sera effacée.")
        }
        a.confirm(
            tr("Arrêter la recette ?"),
            message,
            tr("Arrêter la recette"),
            no = tr("Continuer"),
            danger = true,
        ) {
            if (a.snapshot.jobActive || a.snapshot.turboActive) a.machine.stop()
            GuidedProgress.reset(a.prefs)
            stopRequested = true
            a.back()
        }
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
                    val next = index + 1
                    val autoNext =
                        !stopRequested && next < recipe.steps.size && recipe.steps[next].autoContinue
                    // L'utilisateur s'est peut-être éloigné pendant la cuisson : la mélodie est
                    // relancée jusqu'à son retour (un appui l'arrête) — un plat terminé mérite
                    // tout autant d'être annoncé. Sauf si l'étape suivante s'enchaîne toute seule :
                    // la machine redémarrera d'elle-même, pas besoin de prévenir.
                    if (!autoNext) a.stepDone()
                    if (autoNext) {
                        val pause = recipe.steps[index].pauseAfterMs.coerceAtLeast(0)
                        val handler = android.os.Handler(android.os.Looper.getMainLooper())
                        handler.postDelayed({
                            if (!stopRequested && a.current === this@CookScreen && next < recipe.steps.size) {
                                go(next)
                                handler.post { if (a.current === this@CookScreen) launch() }
                            }
                        }, pause)
                    }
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
        if (!s.turboActive) turboPress?.onEnded()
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
            weighDial?.update(s.weightG, w.grams, s.hasSample)
            if (::weighLine.isInitialized) weighLine.text = weighText(s.weightG, w.grams, s.hasSample)
        }
        turboBtn?.let { t ->
            t.isEnabled = !s.busy || s.turboActive
            t.alpha = if (t.isEnabled) 1f else 0.35f
        }
        val key = stateKey(s)
        if (key != lastStateKey) {
            lastStateKey = key
            if (!rendering) {
                updatePersonnaliser()
                buildPanel()
                buildAction()
                updateNavigation()
                // Les boutons de l'étape viennent d'être reconstruits : la liste des commandes
                // change réellement. On rebinde sans toucher au ring ni à l'édition en cours.
                actionBox.post { if (a.current === this@CookScreen) a.knobTargetsChanged() }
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
                    .apply { setLineSpacing(-Ui.u(6).toFloat(), 1f) },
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
        col.addView(Ui.text(c, body, 21f, if (i in done) Ui.TEXT2 else Ui.TEXT).apply { setLineSpacing(-Ui.u(6).toFloat(), 1f) })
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
