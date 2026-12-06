package app.toquechef.ui.screens
import app.toquechef.ui.Knobs
import app.toquechef.ui.screens.ScaleScreen
import app.toquechef.ui.KnobAdjustable

import android.animation.Animator
import android.util.Log
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.core.design.DialGrids
import app.toquechef.core.i18n.tr
import app.toquechef.core.i18n.trKey
import app.toquechef.core.machine.Accessory
import app.toquechef.core.machine.JobKind
import app.toquechef.core.machine.JobState
import app.toquechef.core.machine.Limits
import app.toquechef.core.machine.Programs
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.machine.Snapshot
import app.toquechef.core.ui.DurationStep
import app.toquechef.core.protocol.Direction
import app.toquechef.core.protocol.Mcc
import app.toquechef.ui.Icon
import app.toquechef.ui.MainActivity
import app.toquechef.ui.ChromeStyle
import app.toquechef.ui.Screen
import app.toquechef.ui.TurboPress
import app.toquechef.ui.Ui
import app.toquechef.ui.design.Click
import app.toquechef.ui.design.Dial
import app.toquechef.ui.design.HoldRoundButton
import app.toquechef.ui.design.PlayButton
import app.toquechef.ui.design.MiniCircle
import app.toquechef.ui.design.ToggleRoundButton
import app.toquechef.ui.design.T
import kotlin.math.roundToInt

/**
 * Cuisson manuelle : nouvelle présentation, logique moteur et politique de sécurité inchangées.
 *
 * Avec [onApply], le même écran devient l'éditeur d'une étape de recette : il ne démarre rien,
 * applique les réglages à l'étape et revient au guide. C'est ce qui évite de « sortir de la
 * recette » quand on veut seulement ajuster une durée ou une vitesse.
 */
class ManualScreen(
    a: MainActivity,
    preset: app.toquechef.core.recipes.StepMachine? = null,
    private val onApply: ((app.toquechef.core.recipes.StepMachine) -> Unit)? = null,
    private val original: app.toquechef.core.recipes.StepMachine? = null,
) : Screen(a) {
    override val hideMachineBar: Boolean get() = false
    // Un seul libellé en haut : « Cuisson manuelle » + « Mode manuel » empilés faisait double emploi.
    override val title = if (onApply != null) tr("Ajuster l'étape") else tr("Mode manuel")
    override val chrome: ChromeStyle
        get() = ChromeStyle.Context(title, if (onApply != null) tr("Réglage de l'étape") else "")
    private var seconds = preset?.seconds?.takeIf { it > 0 } ?: 60
    private var displaySeconds = seconds
    private var timeAnim: ValueAnimator? = null
    private val timeAnimMs = 220L
    private var tempLevel = preset?.temperatureLevel ?: 0
    // En chauffe, la vitesse descend jusqu'à 0 : la lame reste à l'arrêt (chauffe sans mélange).
    private var speed = (preset?.speed ?: 2).coerceIn(0, 10).let { if (it == 0 && tempLevel == 0) 1 else it }
    private var reverse = preset?.reverse == true && (preset?.speed ?: 1) > 0
    private var accessory = preset?.accessory ?: Accessory.BLADE
    private var selected = 0
    private var held = false
    private var applied = false
    private var discard = false
    private var applyButton: View? = null
    private val initialSeconds = seconds
    private val initialTemp = tempLevel
    private val initialSpeed = speed
    private val initialReverse = reverse
    private val initialAccessory = accessory
    private val dropLift = Runnable { if (!held) liftSelected(false) }

    private lateinit var timeDial: Dial
    private lateinit var tempDial: Dial
    private lateinit var speedDial: Dial
    private lateinit var directionToggle: ToggleRoundButton
    private lateinit var startButton: PlayButton
    private lateinit var hint: TextView
    private lateinit var turbo: HoldRoundButton
    private lateinit var turboPress: TurboPress
    private lateinit var weightMini: MiniCircle
    private lateinit var tempMini: MiniCircle
    private lateinit var dialGroup: LinearLayout

    private var live = false
    private var wasLive = false
    private var pendingEdit = false
    private var timeEdited = false
    private var configuredSeconds = seconds
    private var actualTemp = 0
    private var hasSample = false
    private val pushLive = Runnable { sendAdjust() }

    override fun build(): View {
        // Tout le décor est calculé pour le canevas réel, avant de construire le moindre élément.
        val grid = DialGrids.solve(Ui.widthUnits, Ui.heightUnits, SIDE_PAD, V_PAD, CHROME)
        val DIAL = grid.dial
        val DIAL_TOP = grid.top
        val GROUP_GAP = grid.gap
        val BAND_DY = grid.bandDy
        val CONTROL = grid.control
        val BADGE = grid.badge

        val dash = FrameLayout(c)
        dash.setPadding(Ui.u(SIDE_PAD), Ui.u(V_PAD), Ui.u(SIDE_PAD), Ui.u(V_PAD))

        // --- Coins hauts : poids à gauche, température à droite. Pastilles calées sur la marge
        // du contenu, et assez petites pour rester en dehors des couronnes de crans.
        // Poids à gauche : pastille-bouton — un appui ouvre l'écran de pesée.
        weightMini = MiniCircle(c, Icon.Kind.SCALE, showBar = true, size = BADGE.toInt(), onClick = { a.push(ScaleScreen(a)) })
        weightMini.contentDescription = tr("Peser")
        tempMini = MiniCircle(c, Icon.Kind.THERMO, size = BADGE.toInt())

        // --- Les trois cadrans, à taille et à position FIXES. La hauteur retenue est celle du cas
        // le plus contraint (barre machine affichée) : rien ne bouge plus quand un programme
        // démarre, sauf le bouton Démarrer qui s'efface.
        timeDial = Dial(c, Icon.Kind.CLOCK, size = DIAL.toInt())
        speedDial = Dial(c, Icon.Kind.SPEED, Icon.Kind.SPEED, size = DIAL.toInt())
        tempDial = Dial(c, Icon.Kind.THERMO, size = DIAL.toInt())

        directionToggle = ToggleRoundButton(c, size = CONTROL.toInt()) { setReverse(!reverse) }
        // Même pictogramme retourné : le sens inverse se lit comme le sens normal, inversé.
        directionToggle.configure(
            tr("Inverse"), Icon.Kind.SYNC,
            tr("Sens normal"), Icon.Kind.SYNC,
            flipOn = true,
        )
        turbo = HoldRoundButton(c, tr("Turbo"), onDown = {
            turboPress.press(accessory)
        }, onUp = {
            turboPress.release()
        }, size = CONTROL.toInt())
        turboPress = TurboPress(a) { pressed -> turbo.setPressedVisual(pressed) }
        // Le maintien n'est pas validé sur le matériel : Turbo reste tactile.
        Knobs.ignore(turbo)

        // --- Trois cadrans resserrés, centrés : ils n'ont plus besoin d'échancrures larges,
        // puisque les commandes sont positionnées indépendamment, dans la bande basse.
        val contentW = Ui.widthUnits - 2 * SIDE_PAD
        val rowWidth = grid.rowWidth
        val rowLeft = (contentW - rowWidth) / 2f
        val c1 = rowLeft + DIAL / 2f
        val c2 = c1 + DIAL + GROUP_GAP
        val c3 = c2 + DIAL + GROUP_GAP

        val all = listOf(timeDial, speedDial, tempDial)
        dialGroup = Ui.horizontal(c, Gravity.CENTER_HORIZONTAL)
        for ((index, dial) in all.withIndex()) {
            dial.onSelect = { selected = index; refresh() }
            dial.onMinus = { change(index, -1) }
            dial.onPlus = { change(index, 1) }
            val id = when (index) {
                DIAL_TIME -> "manual.time"
                DIAL_SPEED -> "manual.speed"
                else -> "manual.temp"
            }
            Knobs.adjustable(dial.focusControl(), object : KnobAdjustable {
                // La Durée reçoit son pas du verrou de sens : 1 min pour les cinq premiers
                // crans, 10 min ensuite. Vitesse et température restent strictement à ±1.
                override fun knobAdjustMinutes(direction: Int, minutes: Int): Boolean {
                    if (index != DIAL_TIME) return false
                    val maxSeconds = ((if (speed > 6) Limits.MAX_MS_HIGH_SPEED else Limits.MAX_MS_DEFAULT) / 1000).toInt()
                    val from = if (timeAnim != null) displaySeconds else seconds
                    val target = DurationStep.next(seconds, direction, maxSeconds, minutes)
                    Log.d("TempKnob", "DURATION CHANGE old=$seconds new=$target dir=$direction minutes=$minutes")
                    if (target != seconds) {
                        seconds = target
                        animateTime(from, target)
                    }
                    afterEdit(DIAL_TIME)
                    return true
                }

                override fun knobAdjust(delta: Int): Boolean {
                    change(index, delta)
                    return true
                }

                override fun knobBeginEdit() {
                    if (index == DIAL_TEMP) Log.d("TempKnob", "BEGIN EDIT")
                    selected = index
                    held = true
                    updateSelection()
                    Click.play(c)
                    liftSelected(true)
                }

                override fun knobEndEdit() {
                    if (index == DIAL_TEMP) Log.d("TempKnob", "END EDIT")
                    held = false
                    liftSelected(false)
                }

                override fun knobFocus(focused: Boolean) {
                    if (focused) {
                        selected = index
                    } else if (selected == index) {
                        selected = -1
                    }
                    updateSelection()
                }
            }, id)
            Knobs.ownFocusVisual(dial.focusControl())
            dialGroup.addView(
                dial,
                LinearLayout.LayoutParams(Ui.u(DIAL), Ui.MATCH).apply {
                    if (index > 0) leftMargin = Ui.u(GROUP_GAP)
                },
            )
        }
        dash.addView(
            dialGroup,
            FrameLayout.LayoutParams(Ui.MATCH, Ui.u(DIAL), Gravity.TOP).apply { topMargin = Ui.u(DIAL_TOP) },
        )

        // --- Deux commandes symétriques de part et d'autre de l'axe du bouton Lecture :
        // sens de rotation à gauche, turbo à droite. Rien d'autre dans la bande basse : pas de
        // vue supplémentaire à mesurer ni à redrawer (matériel à RAM limitée).
        // La largeur doit couvrir le disque ET sa pénombre (spread = 13), sinon l'ombre est rognée.
        val buttonWidth = CONTROL + 2 * 13
        val bandTop = DIAL_TOP + DIAL / 2 + BAND_DY
        // L'écart latéral laisse la place au disque du bouton Lecture (diamètre 112) plus une
        // marge aérée de chaque côté ; la même distance des deux côtés garantit la symétrie.
        val sideGap = 56f + 14f
        val placed = listOf(
            directionToggle to (contentW / 2f - sideGap - buttonWidth),
            turbo to (contentW / 2f + sideGap),
        )
        for ((control, x) in placed) {
            dash.addView(
                control,
                FrameLayout.LayoutParams(Ui.u(buttonWidth), Ui.WRAP, Gravity.TOP or Gravity.START).apply {
                    leftMargin = Ui.u(x)
                    topMargin = Ui.u(bandTop)
                },
            )
        }

        // --- Démarrer : seul élément mobile, dans l'angle bas-droit.
        startButton = PlayButton(c) { start() }
        dash.addView(
            startButton,
            // Centré dans la zone basse, très près du bord : la pièce d'action ne concurrence
            // plus les molettes, elle les clôt.
            FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = Ui.u(8)
                bottomMargin = Ui.u(8)
            },
        )
        // Éditeur d'étape de recette : rien ne se lance ici, on applique et on revient au guide.
        if (onApply != null) {
            startButton.visibility = View.GONE
            val row = Ui.horizontal(c, Gravity.CENTER)
            row.addView(
                Ui.button(c, tr("Réinitialiser"), Ui.Style.GHOST, height = 48, textSize = 20f) { resetToOriginal() },
                Ui.lp(Ui.WRAP, Ui.WRAP, r = 12),
            )
            val apply = Ui.button(c, tr("Appliquer"), Ui.Style.PRIMARY, Icon.Kind.CHECK, height = 64, textSize = 22f) {
                applySettings()
            }
            applyButton = apply
            row.addView(apply)
            dash.addView(
                row,
                FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                    bottomMargin = Ui.u(8)
                },
            )
        }

        // Pastilles d'angle.
        dash.addView(weightMini, FrameLayout.LayoutParams(Ui.u(BADGE), Ui.u(BADGE), Gravity.TOP or Gravity.START))
        dash.addView(tempMini, FrameLayout.LayoutParams(Ui.u(BADGE), Ui.u(BADGE), Gravity.TOP or Gravity.END))

        // Message d'aide : superposé dans la bande libre du haut, entre les deux pastilles. Il ne
        // participe à aucune mesure, donc il ne peut rien déplacer quand il apparaît.
        hint = Ui.text(c, "", T.Type.SMALL, T.WARN).apply {
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.05f)
            visibility = View.GONE
        }
        dash.addView(
            hint,
            FrameLayout.LayoutParams(Ui.MATCH, Ui.u(44), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                leftMargin = Ui.u(BADGE + 20)
                rightMargin = Ui.u(BADGE + 20)
                topMargin = Ui.u(2)
            },
        )

        refresh()
        return dash
    }

    /** Position absolue dans la grille du tableau de bord, en unités 1024×600. */
    private fun at(x: Int, y: Int, w: Int, h: Int, gravity: Int = Gravity.TOP or Gravity.START) =
        FrameLayout.LayoutParams(Ui.u(w), Ui.u(h), gravity).apply {
            leftMargin = Ui.u(x)
            topMargin = Ui.u(y)
        }

    private val tempSteps: IntArray get() = intArrayOf(0) + (1..19).toList().toIntArray()

    private companion object {
        const val DIAL_TIME = 0
        const val DIAL_SPEED = 1
        const val DIAL_TEMP = 2

        /** Marges et gouttières de la grille, en unités. */
        const val SIDE_PAD = 10f
        const val V_PAD = 8f
        /** Décor fixe au-dessus et au-dessous du contenu : barre du haut + barre machine. */
        const val CHROME = 156f
    }

    /**
     * Compteur du cadran, toujours en `mm:ss`. [Ui.clock] ajoute un troisième groupe au-delà
     * d'une heure (« 1:23:00 »), ce qui rendait le nombre trop large : il entrait dans l'orbite du
     * repère et se faisait traverser par lui. Le maximum utile est 99 min, donc deux groupes
     * suffisent toujours.
     */
    private fun dialClock(totalSeconds: Int): String {
        val s = totalSeconds.coerceIn(0, 99 * 60 + 59)
        return String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    private fun nextSeconds(s: Int, dir: Int): Int {
        val step = when {
            dir > 0 && s < 60 || dir < 0 && s <= 60 -> 5
            dir > 0 && s < 600 || dir < 0 && s <= 600 -> 30
            else -> 60
        }
        val max = ((if (speed > 6) Limits.MAX_MS_HIGH_SPEED else Limits.MAX_MS_DEFAULT) / 1000).toInt()
        return (s + dir * step).coerceIn(5, max)
    }

    private fun change(card: Int, dir: Int) {
        if (card == DIAL_TIME) stopTimeAnimation()
        when (card) {
            DIAL_TIME -> seconds = nextSeconds(seconds, dir)
            DIAL_TEMP -> {
                val index = tempSteps.indexOf(tempLevel).coerceAtLeast(0)
                tempLevel = tempSteps[(index + dir).coerceIn(0, tempSteps.size - 1)]
                Log.d("TempKnob", "CHANGE dir=$dir level=$tempLevel temp=${Mcc.celsiusForLevel(tempLevel)}")
                if (tempLevel > 0 && speed > Limits.MAX_SPEED_HEATED) {
                    speed = Limits.MAX_SPEED_HEATED
                    a.toast(tr("En chauffe, vitesse %d maximum", Limits.MAX_SPEED_HEATED))
                }
            }
            DIAL_SPEED -> {
                var max = 10
                var why = trKey("Vitesse %d maximum")
                if (tempLevel > 0) { max = Limits.MAX_SPEED_HEATED; why = trKey("En chauffe, vitesse %d maximum") }
                if (reverse && max > Limits.MAX_SPEED_REVERSE) { max = Limits.MAX_SPEED_REVERSE; why = trKey("En sens inverse, vitesse %d maximum") }
                if (accessory.maxSpeed < max) { max = accessory.maxSpeed; why = trKey("Avec le fouet, vitesse %d maximum") }
                // Le cran 0 est toujours accessible : c'est l'état neutre/arrêt (icône « lame
                // barrée »). Le « vitesse 1 minimum » n'est vérifié qu'au lancement — voir start().
                val next = (speed + dir).coerceIn(0, 10)
                if (next > max) {
                    a.toast(tr(why, max))
                    // Parti au-dessus du maximum (réglage de recette) : « − » ramène au maximum.
                    if (dir < 0) speed = max
                } else speed = next
                if (speed == 0) {
                    // Rien ne tourne : le sens n'a plus de sens, et la chaleur n'est pas brassée.
                    reverse = false
                    if (tempLevel > Limits.MAX_TEMP_LEVEL_NO_STIR) {
                        tempLevel = Limits.MAX_TEMP_LEVEL_NO_STIR
                        a.toast(tr("Sans mélange, %d °C maximum", Mcc.celsiusForLevel(Limits.MAX_TEMP_LEVEL_NO_STIR)))
                    }
                }
            }
        }
        afterEdit(card)
    }

    /** Applique une modification du cadran et pousse l'édition vers la machine. */
    private fun afterEdit(card: Int) {
        val snapshot = a.snapshot
        val maxSeconds = ((if (speed > 6) Limits.MAX_MS_HIGH_SPEED else Limits.MAX_MS_DEFAULT) / 1000).toInt()
        if (seconds > maxSeconds) seconds = maxSeconds
        refresh()
        if (live && snapshot.kind?.name == "MANUAL") {
            if (card == DIAL_TIME) timeEdited = true
            pendingEdit = true
            view.removeCallbacks(pushLive)
            view.postDelayed(pushLive, 350)
        }
    }

    private fun setReverse(value: Boolean) {
        // Sans mélange, il n'y a pas de sens de rotation : rien ne tourne.
        if (speed == 0) return
        if (value && speed > Limits.MAX_SPEED_REVERSE) {
            speed = Limits.MAX_SPEED_REVERSE
            a.toast(tr("En sens inverse, vitesse %d maximum", Limits.MAX_SPEED_REVERSE))
        }
        reverse = value
        refresh()
        if (live) {
            pendingEdit = true
            view.removeCallbacks(pushLive)
            view.postDelayed(pushLive, 200)
        }
    }

    private fun spec(hot: Boolean = false) = Programs.manual(
        speed, tempLevel, if (reverse) Direction.COUNTER_CLOCKWISE else Direction.CLOCKWISE,
        seconds * 1000L, accessory, hot,
    )

    private fun start() {
        if (onApply != null) {
            applySettings()
            return
        }
        // Vitesse 0 sans chauffe : état neutre permis au réglage, mais le moteur exige une lame
        // qui tourne. Le message n'apparaît qu'ici — à l'appui sur Lecture — et non pendant la
        // rotation de la molette.
        if (speed == 0 && tempLevel == 0) {
            a.toast(tr("Sans chauffe, vitesse 1 minimum"))
            return
        }
        val snapshot = a.snapshot
        if (snapshot.state == JobState.PAUSED && snapshot.kind?.name == "MANUAL") {
            a.machine.resume(snapshot.hotBlendConfirmed) { a.refusal(it) }
            return
        }
        configuredSeconds = seconds
        a.startJob(spec())
    }

    /** Éditeur d'étape : construit le réglage effectif, le valide, puis revient au guide. */
    private fun applySettings() {
        val callback = onApply ?: return
        val warnings = SafetyPolicy.checkJob(spec(), if (a.snapshot.hasSample) a.snapshot.actualTempC else null)
            .filter { it.code != SafetyPolicy.HOT_BLEND }
        if (warnings.isNotEmpty()) {
            setHint(warnings.first().message)
            a.toast(warnings.first().message, Ui.WARN)
            return
        }
        val machine = app.toquechef.core.recipes.StepMachine(
            program = app.toquechef.core.recipes.StepProgram.MANUAL,
            seconds = seconds,
            speed = speed,
            tempC = Mcc.celsiusForLevel(tempLevel),
            reverse = reverse,
            accessory = accessory,
        )
        callback(machine)
        applied = true
        a.back()
    }

    /** Remet les cadrans sur le réglage d'origine de la recette, sans l'appliquer tout de suite. */
    private fun resetToOriginal() {
        val m = original ?: return
        seconds = m.seconds.takeIf { it > 0 } ?: seconds
        tempLevel = m.temperatureLevel
        speed = m.speed.coerceIn(0, 10).let { if (it == 0 && tempLevel == 0) 1 else it }
        reverse = m.reverse && speed > 0
        accessory = m.accessory
        refresh()
    }

    private fun changed(): Boolean =
        seconds != initialSeconds || tempLevel != initialTemp || speed != initialSpeed ||
            reverse != initialReverse || accessory != initialAccessory

    override fun onHide() {
        stopTimeAnimation()
    }

    override fun canLeave(): Boolean {
        if (onApply == null || applied || discard || !changed()) return true
        a.confirm(
            tr("Abandonner les modifications ?"),
            tr("Le réglage de l'étape ne sera pas modifié."),
            tr("Abandonner"),
            danger = true,
        ) {
            discard = true
            a.back()
        }
        return false
    }

    private fun sendAdjust() {
        pendingEdit = false
        val snapshot = a.snapshot
        if (!snapshot.jobActive || snapshot.kind?.name != "MANUAL") return
        // La durée n'est renvoyée que si elle a été modifiée : changer la vitesse ne relance pas le minuteur.
        val total: Long? = if (timeEdited) snapshot.elapsedMs + seconds * 1000L else null
        timeEdited = false
        a.machine.adjust(speed, tempLevel, reverse, total, snapshot.hotBlendConfirmed) { verdict ->
            if (!verdict.ok && verdict.has(SafetyPolicy.HOT_BLEND)) {
                a.confirm(
                    tr("Contenu chaud"),
                    tr("Le bol est à %d °C. Passer à la vitesse %d ?", a.snapshot.actualTempC, speed),
                    tr("Confirmer"),
                    icon = Icon.Kind.THERMO,
                ) {
                    a.machine.adjust(speed, tempLevel, reverse, total, true) { a.refusal(it) }
                }
            } else a.refusal(verdict)
        }
    }

    /**
     * Vocabulaire d'origine du projet : il décrivait déjà la nature de la consigne
     * (« Tiédir », « Cuisson », « Ébullition », « Sans chauffe »). On le réutilise au lieu
     * de le remplacer, et on accole la mesure réelle.
     */
    private fun tempQuality(): String {
        if (tempLevel == 0) return tr("Sans chauffe")
        val t = Mcc.celsiusForLevel(tempLevel)
        return when {
            t >= 100 -> tr("Ébullition")
            t >= 60 -> tr("Cuisson")
            else -> tr("Tiédir")
        }
    }

    private fun tempValue(): String = if (tempLevel > 0) Mcc.celsiusForLevel(tempLevel).toString() else "0"

    /**
     * Légende de la molette de température : la qualité seule (« Sans chauffe », « Cuisson »…).
     * La température mesurée y était accolée, mais le texte devenait trop long et se faisait
     * tronquer (« No heat · Me… »). Elle reste visible dans la pastille du coin haut-droit et
     * dans la barre machine : la molette n'a pas besoin de la répéter.
     */
    private fun tempLegend(): String = tempQuality()

    private fun tempProgress(): Float =
        if (tempLevel > 0) (Mcc.celsiusForLevel(tempLevel) / 130f).coerceIn(0f, 1f) else 0f

    private fun measuredMarker(): Float? =
        if (hasSample) (actualTemp / 130f).coerceIn(0f, 1f) else null

    /**
     * Pictogramme de la molette de vitesse, piloté par le scénario :
     * sécurité d'abord (couvercle ouvert ou défaut : le moteur ne peut pas tourner),
     * puis le sens de rotation, puis la plage de l'accessoire.
     * - 0 : lame barrée — les lames ne tournent pas ;
     * - 1 à 4 : fouet — plage douce de mélange ;
     * - 5 à 10 : lame — rotation rapide.
     */
    private fun speedIcon(): Pair<Icon.Kind, Boolean> {
        val s = a.snapshot
        if (s.lidOpen || s.hasFault) return Icon.Kind.WARNING to false
        if (reverse && speed > 0) return Icon.Kind.REVERSE to false
        if (speed == 0) return Icon.Kind.BLADE to true
        if (speed <= 4) return Icon.Kind.WHISK to false
        return Icon.Kind.BLADE to false
    }

    private fun applySpeedIcon() {
        val (kind, slash) = speedIcon()
        speedDial.setIcon(kind, slash)
    }

    private fun speedLegend(): String = when (speed) {
        0 -> tr("Sans mélange")
        1 -> tr("Mijoter")
        2, 3 -> tr("Mélanger")
        in 4..6 -> tr("Hacher")
        else -> tr("Mixer")
    } + if (reverse) " · " + tr("inverse") else ""

    private fun refreshTimeOnly(shown: Int) {
        val legend = if (live) tr("restant") else if (speed > 6) "max 15 min" else "max 99 min"
        timeDial.set(dialClock(shown), "", legend, (shown / 5940f).coerceIn(0f, 1f))
    }

    private fun animateTime(from: Int, to: Int) {
        stopTimeAnimation()
        displaySeconds = from
        val anim = ValueAnimator.ofInt(from, to)
        anim.duration = timeAnimMs
        anim.interpolator = DecelerateInterpolator()
        anim.addUpdateListener {
            displaySeconds = it.animatedValue as Int
            refreshTimeOnly(displaySeconds)
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (timeAnim !== animation) return
                timeAnim = null
                displaySeconds = seconds
                refreshTimeOnly(displaySeconds)
            }
        })
        timeAnim = anim
        anim.start()
    }

    private fun stopTimeAnimation() {
        val anim = timeAnim ?: return
        timeAnim = null
        anim.cancel()
        displaySeconds = seconds
    }

    private fun refresh() {
        if (timeAnim == null) displaySeconds = seconds
        refreshTimeOnly(displaySeconds)

        tempDial.set(tempValue(), "°C", tempLegend(), tempProgress(), measuredMarker())
        speedDial.set(speed.toString(), "", speedLegend(), speed / 10f,
            if (a.snapshot.speedLevel > 0) (a.snapshot.speedLevel / 10f).coerceIn(0f, 1f) else null)
        applySpeedIcon()

        updateSelection()
        directionToggle.set(reverse)
        directionToggle.setButtonEnabled(speed > 0)

        val warnings = SafetyPolicy.checkJob(spec(), if (a.snapshot.hasSample) a.snapshot.actualTempC else null)
            .filter { it.code != SafetyPolicy.HOT_BLEND }
        // « Vitesse minimale » n'est pas un état à signaler en continu : le rappel n'apparaît
        // qu'au moment de lancer (voir start()).
        setHint(warnings.firstOrNull { it.code != "speed_min" }?.message ?: idleHint())
        if (onApply != null) {
            startButton.visibility = View.GONE
            applyButton?.let {
                Ui.setButtonEnabled(it, warnings.isEmpty() && !a.snapshot.jobActive && !a.snapshot.turboActive && !a.snapshot.hasFault)
            }
        } else {
            // « Vitesse 0 sans chauffe » n'est pas un défaut bloquant : le bouton reste actif
            // pour que l'appui sur Lecture explique la règle au lieu de rester muet.
            startButton.setEnabledState(warnings.all { it.code == "speed_min" })
        }
    }

    override fun onSnapshot(s: Snapshot) {
        if (!s.turboActive) turboPress.onEnded()
        hasSample = s.hasSample
        actualTemp = if (s.hasSample) s.actualTempC else 0
        tempDial.set(tempValue(), "°C", tempLegend(), tempProgress(), measuredMarker())
        speedDial.set(speed.toString(), "", speedLegend(), speed / 10f,
            if (s.speedLevel > 0) (s.speedLevel / 10f).coerceIn(0f, 1f) else null)
        applySpeedIcon()

        // La température est lue dans chaque trame de la base : l'afficher ne demande rien à la
        // machine, qui échantillonne déjà sa sonde pour réguler.
        // Une trame vieille de plus d'une seconde n'est plus une mesure : elle passe en gris.
        val fresh = s.hasSample && s.sampleAgeMs in 0..1000
        // Au-delà du seuil de sécurité à chaud, la valeur devient une alerte et non un décor.
        val hot = s.actualTempC >= app.toquechef.core.machine.Limits.HOT_C
        val tone = when {
            !fresh -> null
            hot -> Ui.DANGER
            s.actualTempC >= 40 -> Ui.WARN
            else -> Ui.COOL
        }
        tempMini.set(if (fresh) "${s.actualTempC} °C" else "—", fresh, tone)
        tempMini.contentDescription =
            if (fresh) tr("Température actuelle : %d °C", s.actualTempC) else tr("Température inconnue")
        // Pendant une cuisson, la balance ne mesure plus rien d'exploitable : on l'éteint plutôt
        // que d'afficher un nombre qui ne bouge pas.
        val weighable = s.hasSample && !s.jobActive
        weightMini.set(if (weighable) "${s.weightG} g" else "—", weighable)
        weightMini.contentDescription =
            if (weighable) tr("Balance : %d g", s.weightG) else tr("Pesée indisponible en cuisson")

        val manualJob = s.kind?.name == "MANUAL" &&
            (s.state == JobState.RUNNING || s.state == JobState.STARTING || s.state == JobState.PAUSED)
        live = onApply == null && manualJob && s.state != JobState.PAUSED
        timeDial.repeatEnabled = true
        tempDial.repeatEnabled = !live
        speedDial.repeatEnabled = !live
        directionToggle.setButtonEnabled(speed > 0)

        if (live && !pendingEdit) {
            val remaining = ((s.remainingMs + 999) / 1000).toInt().coerceAtLeast(1)
            if (remaining != seconds) {
                seconds = remaining
                timeDial.set(dialClock(seconds), "", tr("restant"), (seconds / 5940f).coerceIn(0f, 1f))
            }
        }
        if (wasLive && !live && !manualJob) {
            seconds = configuredSeconds
            refresh()
        }
        wasLive = live

        val busy = s.busy
        // La barre machine a son propre bouton de reprise : Démarrer laisse la place entière
        // à la zone basse dès qu'un programme est actif.
        if (onApply != null) {
            startButton.visibility = View.GONE
            val warnings = SafetyPolicy.checkJob(spec(), if (s.hasSample) s.actualTempC else null)
                .filter { it.code != SafetyPolicy.HOT_BLEND }
            applyButton?.let { Ui.setButtonEnabled(it, warnings.isEmpty() && !s.jobActive && !s.turboActive && !s.hasFault) }
        } else {
            startButton.visibility = if (s.jobActive || s.turboActive || s.hasFault) View.GONE else View.VISIBLE
            startButton.setLabel(if (s.state == JobState.PAUSED && manualJob) tr("Reprendre") else tr("Démarrer"))
        }
        turbo.setButtonEnabled(!busy || s.turboActive)
        if (live) setHint(tr("Réglages appliqués en direct"))
        else if (!busy) refreshHintOnly()
    }

    private fun refreshHintOnly() {
        val warnings = SafetyPolicy.checkJob(spec(), if (a.snapshot.hasSample) a.snapshot.actualTempC else null)
            .filter { it.code != SafetyPolicy.HOT_BLEND }
        setHint(warnings.firstOrNull { it.code != "speed_min" }?.message ?: idleHint())
    }

    /** Rappel affiché quand rien ne s'oppose au démarrage. */
    private fun idleHint(): String = when {
        speed == 0 && tempLevel > 0 -> tr("Sans mélange : surveillez la cuisson")
        a.snapshot.hot && speed >= 4 -> tr("Contenu chaud : confirmation demandée")
        else -> ""
    }

    /** La ligne d'aide ne réserve de la place que lorsqu'elle a quelque chose à dire. */
    private fun setHint(text: String) {
        hint.text = text
        hint.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }


    /**
     * Le clic de la molette mécanique passe d'un cadran à l'autre. Le robot a son propre bouton
     * pour démarrer : ici, le clic ne sert qu'à choisir sur quel cadran la rotation agit.
     */
    // Deux pipelines distincts, dans cet ordre et sans rien d'autre entre eux.
    //
    // APPUI  : l'icône passe à l'orange et le clic sonne. C'est la première chose faite, avant
    //          tout recalcul : rien ne doit retarder la couleur sous le doigt.
    // RELÂCHE : la couronne redescend.


    /** Icône orange sur le cadran actif, grise sur les autres — sans recalculer les valeurs. */
    private fun updateSelection() {
        timeDial.select(selected == DIAL_TIME)
        speedDial.select(selected == DIAL_SPEED)
        tempDial.select(selected == DIAL_TEMP)
    }

    /** Couronne soulevée : seulement sur le cadran actif, et seulement pendant la manipulation. */
    private fun liftSelected(up: Boolean) {
        timeDial.lift(up && selected == DIAL_TIME)
        speedDial.lift(up && selected == DIAL_SPEED)
        tempDial.lift(up && selected == DIAL_TEMP)
    }
}
