package app.toquechef.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.Prefs
import app.toquechef.ToqueChefApp
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.EventType
import app.toquechef.core.machine.JobSpec
import app.toquechef.core.machine.JobState
import app.toquechef.core.machine.MachineEvent
import app.toquechef.core.machine.PauseReason
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.machine.Snapshot
import app.toquechef.core.machine.Verdict
import app.toquechef.core.ui.KnobDirectionFilter
import app.toquechef.core.ui.KnobGroup
import app.toquechef.core.ui.DurationKnob
import app.toquechef.core.ui.ImeVisibility
import app.toquechef.core.ui.KnobPhaseDecoder
import app.toquechef.core.ui.TemperatureLock
import app.toquechef.machine.SerialBridge
import app.toquechef.core.ui.TemperatureTurn
import app.toquechef.recipes.LidlSync
import app.toquechef.recipes.OnlineSync
import app.toquechef.recipes.SyncService
import app.toquechef.ui.design.T
import app.toquechef.ui.screens.CookScreen
import app.toquechef.ui.screens.HomeScreen
import app.toquechef.ui.screens.SettingsScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap

/** Écran d'accueil du robot (lanceur) : une seule activité, des écrans empilés. */
class MainActivity : Activity() {
    lateinit var app: ToqueChefApp
        private set
    private lateinit var root: FrameLayout
    private lateinit var content: FrameLayout
    private lateinit var overlay: FrameLayout
    private lateinit var topBar: TopBar
    private lateinit var machineBar: MachineBar
    private lateinit var baseBanner: BaseBanner
    private var baseWaitStart = 0L
    private val stack = ArrayList<Screen>()
    /** Écran qui a lancé le travail en cours : la barre machine y ramène d'un clic. */
    private var jobOwner: Screen? = null
    /** Photo plein écran de l'écran courant, posée derrière le chrome. */
    private var screenBackground: View? = null
    private val main = Handler(Looper.getMainLooper())
    private var unsubscribe: (() -> Unit)? = null
    private var unsubscribeEvents: (() -> Unit)? = null
    private var unsubscribeTimers: (() -> Unit)? = null
    private var unsubscribeSync: (() -> Unit)? = null
    private var tone: ToneGenerator? = null
    /** Le carillon de fin de cuisson, avec sa relance (voir [KitchenBell]). */
    val bell: KitchenBell by lazy { KitchenBell(this) }
    private var toastView: TextView? = null
    var knobListener: ((KeyEvent) -> Unit)? = null

    private lateinit var standby: Standby
    private lateinit var focusOverlay: KnobFocusOverlay
    private lateinit var contentNav: KnobNav
    private lateinit var overlayNav: KnobNav
    private val focusIds = WeakHashMap<Screen, String>()
    private var overlayReturnId: String? = null
    private var pressEpoch = -1
    private var pressDownSeen = false
    private var keyboardVisible = false
    /** Dernière entrée était la molette : le prochain écran/dialogue garde un focus visible. */
    private var knobMode = false
    private var scrollAccumulator = 0f
    private val knobDirection = KnobDirectionFilter()

    /**
     * Molette calibrée : les deux phases d'un cran arrivent séparément (F6/F7). On les regroupe
     * par paires ; une phase isolée ne compte qu'après le délai de paire.
     */
    private val knobPhase = KnobPhaseDecoder()
    private var knobFlushScheduled = false
    private var knobLastPhaseAt = 0L
    private val tempLock = TemperatureLock()
    private val durationKnob = DurationKnob()
    private val tempCommit = Runnable { flushTempCommit() }
    private val knobFlush = Runnable { flushKnobPhases() }

    private var lastMachineBarVisible = false


    /** Voile fixe derrière la barre haute quand une photo plein écran est affichée. */
    private lateinit var scrim: View
    private var chromeOnPhoto = false

    val prefs: Prefs get() = app.prefs
    val machine get() = app.machine
    val snapshot: Snapshot get() = app.machine.snapshot

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = ToqueChefApp.of(this)
        // Le canevas de l'appli est celui du robot : 1024 × 600, quelles que soient les
        // caractéristiques de l'écran. Sur un téléphone, le tout est mis à l'échelle et
        // centré dans une zone noire ; le reste du téléphone n'est pas modifié.
        Ui.init(1024, 600)
        // Fond gris très clair en dégradé vertical : plus neutre que l'ivoire, il s'accorde
        // avec la face des molettes et laisse la lumière venir du haut.
        val backdrop = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(T.BG_TOP, T.BG_BOTTOM),
        )
        window.setBackgroundDrawable(backdrop)

        root = FrameLayout(this)
        root.background = backdrop.constantState?.newDrawable()?.mutate()
        // API 26+ : le focus blanc natif est remplacé par nos anneaux explicites.
        if (Build.VERSION.SDK_INT >= 26) root.defaultFocusHighlightEnabled = false
        // Voile du haut : un simple dégradé statique de 120 px, uniquement sur les photos
        // plein écran. Pas de flou, pas de couche plein écran : le coût est négligeable.
        scrim = Ui.topScrim(this).apply { visibility = View.GONE }
        root.addView(scrim, FrameLayout.LayoutParams(Ui.MATCH, Ui.u(70), Gravity.TOP))

        val column = Ui.vertical(this)
        topBar = TopBar(this)
        column.addView(topBar, Ui.lp(Ui.MATCH, Ui.u(70)))
        content = FrameLayout(this)
        // Le conteneur peut prendre le focus natif : c'est lui, et non le premier EditText de
        // la page, qui accueille le focus à l'ouverture. Un champ texte ne doit pas voler le
        // focus (ni afficher son curseur) tant que l'utilisateur ne l'a pas demandé.
        content.isFocusable = true
        content.isFocusableInTouchMode = true
        // API 26+ : le conteneur ne peint pas le halo de focus natif, réservé aux anneaux ToqueChef.
        if (Build.VERSION.SDK_INT >= 26) content.defaultFocusHighlightEnabled = false
        column.addView(content, Ui.lp(Ui.MATCH, 0, 1f))
        machineBar = MachineBar(this)
        column.addView(machineBar, Ui.lp(Ui.MATCH, Ui.WRAP))
        root.addView(column, Ui.flp())
        baseBanner = BaseBanner(this)
        root.addView(baseBanner, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        ).apply { topMargin = Ui.u(76) })
        overlay = FrameLayout(this)
        overlay.visibility = View.GONE
        root.addView(overlay, Ui.flp())

        // Ring unique, au-dessus du contenu, du chrome et des overlays. Il ne prend ni focus ni
        // toucher : c'est uniquement un indicateur d'usage de la molette.
        focusOverlay = KnobFocusOverlay(this, root)
        root.addView(focusOverlay, Ui.flp())
        standby = Standby(this, root)
        contentNav = KnobNav(this, focusOverlay)
        overlayNav = KnobNav(this, focusOverlay)

        root.viewTreeObserver.addOnGlobalLayoutListener {
            updateKeyboardState()
            activeNav().onLayoutChanged()
        }
        root.viewTreeObserver.addOnScrollChangedListener {
            if (activeNav().ringVisible) activeNav().onLayoutChanged()
        }

        // Viewport 1024 × 600 : l'appli garde exactement le rendu du robot sur n'importe quel
        // écran, sans toucher à la résolution système du téléphone.
        val viewport = FrameLayout(this)
        viewport.setBackgroundColor(T.BAR_SOLID)
        viewport.addView(root, FrameLayout.LayoutParams(Ui.u(1024), Ui.u(600), Gravity.CENTER))
        viewport.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val scale = minOf(viewport.width / 1024f, viewport.height / 600f)
            root.pivotX = Ui.u(512).toFloat()
            root.pivotY = Ui.u(300).toFloat()
            root.scaleX = scale
            root.scaleY = scale
        }
        setContentView(viewport)

        try {
            tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
        } catch (_: RuntimeException) {
        }
        // Un minuteur de cuisine qui arrive à zéro prévient, quel que soit l'écran.
        app.timers.onRing = { chime(3) }

        app.machine.connect()
        app.recipes.load()
        SyncService.schedule(this)
        push(HomeScreen(this))
        if (reopenSettings) {
            reopenSettings = false
            push(SettingsScreen(this))
        }
    }

    /** Applique la langue choisie dans les réglages : l'interface est reconstruite, on revient aux réglages. */
    fun applyLanguage() {
        I18n.select(I18n.resolve(prefs.language, Locale.getDefault().language).code)
        reopenSettings = true
        recreate()
    }

    override fun onStart() {
        super.onStart()
        unsubscribe = app.machine.onSnapshot { s ->
            topBar.update(s)
            updateBaseBanner(s)
            machineBar.update(s)
            applyMachineBarVisibility()
            stack.lastOrNull()?.onSnapshot(s)
            val visible = machineBar.visibility == View.VISIBLE
            if (overlay.visibility == View.VISIBLE) {
                lastMachineBarVisible = visible
                overlayNav.onValuesChanged()
            } else if (visible != lastMachineBarVisible) {
                lastMachineBarVisible = visible
                contentNav.onTargetsChanged()
            } else {
                contentNav.onValuesChanged()
            }
        }
        unsubscribeEvents = app.machine.onEvent { e -> onMachineEvent(e) }
        // Un minuteur de cuisine compte même quand la machine dort : la barre se rafraîchit à la
        // seconde, et l'écran courant peut en dépendre (bouton d'étape à la main).
        standby.start()
        unsubscribeSync = app.sync.listen { current?.onSyncChanged() }
        unsubscribeTimers = app.timers.listen {
            machineBar.refreshTimer()
            applyMachineBarVisibility()
            stack.lastOrNull()?.onTimersChanged()
        }
        topBar.startClock()
    }

    private var photoPassScheduled = false
    private var dedupeScheduled = false

    /** Applique une fois la nouvelle règle de doublons aux installations existantes. */
    private val dedupeOnce = object : Runnable {
        override fun run() {
            app.log.write("synchro", "doublons : règle=${prefs.dedupeRule}")
            if (prefs.dedupeRule >= 3) return
            Thread {
                try {
                    app.recipes.purgeDuplicates()
                    prefs.dedupeRule = 3
                    app.log.write("synchro", "doublons : règle MC2/communauté appliquée")
                } catch (t: Throwable) {
                    app.log.write("synchro", "doublons : $t")
                }
            }.start()
        }
    }

    /**
     * Passe de fond qui complète les photos manquantes. Volontairement différée (60 s), une image
     * à la fois, priorité basse et plafonnée : elle ne doit jamais peser sur le démarrage.
     */
    private val photoPass = object : Runnable {
        override fun run() {
            app.log.write("synchro", "passe photos : busy=${snapshot.busy} sync=${OnlineSync.isRunning()}")
            // Une synchro en cours a la priorité ; sinon la passe tourne en fond, même pendant la cuisson.
            if (!OnlineSync.isRunning()) {
                Thread {
                    try {
                        val n = OnlineSync(this@MainActivity, prefs, app.recipes, app.log).completePhotos(1000)
                        if (n > 0) app.log.write("synchro", "photos complétées : $n")
                    } catch (t: Throwable) {
                        app.log.write("synchro", "photos : $t")
                    }
                }.apply { priority = Thread.MIN_PRIORITY }.start()
            }
            // Reprise automatique : rien à toucher, même après une coupure ou une synchro.
            main.postDelayed(this, 15 * 60_000L)
        }
    }

    private val heartbeat = object : Runnable {
        override fun run() {
            // Fichier et non SharedPreferences : le service tourne dans un autre processus et
            // ne verrait pas une valeur écrite ici.
            try {
                java.io.File(filesDir, "ui.alive").writeText(System.currentTimeMillis().toString())
            } catch (_: Throwable) {
            }
            main.postDelayed(this, 5_000)
        }
    }

    override fun onResume() {
        super.onResume()
        visible = true
        try {
            java.io.File(filesDir, "ui.alive").writeText(System.currentTimeMillis().toString())
        } catch (_: Throwable) {
        }
        main.removeCallbacks(heartbeat)
        main.postDelayed(heartbeat, 5_000)
        if (!photoPassScheduled) {
            photoPassScheduled = true
            main.postDelayed(photoPass, 15_000)
        }
        if (!dedupeScheduled) {
            dedupeScheduled = true
            app.log.write("synchro", "planification : doublons dans 5 s, photos dans 15 s")
            main.postDelayed(dedupeOnce, 5_000)
        }
        immersive()
        prefs.returnBubble = false
        ReturnBubble.stop(this)
        if (prefs.vendorSession) endVendorSession()
    }

    override fun onStop() {
        visible = false
        main.removeCallbacks(heartbeat)
        knobReset()
        // Une calibration interrompue ne doit pas continuer à avaler les touches au retour.
        knobListener = null
        unsubscribe?.invoke()
        unsubscribeEvents?.invoke()
        unsubscribeTimers?.invoke()
        unsubscribeSync?.invoke()
        standby.stop()
        topBar.stopClock()
        super.onStop()
    }

    override fun onDestroy() {
        knobReset()
        bell.stop()
        tone?.release()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
    }

    // ------------------------------------------------------------------ navigation

    val current: Screen? get() = stack.lastOrNull()
    val depth: Int get() = stack.size

    fun push(s: Screen) {
        hideKeyboard()
        stack.lastOrNull()?.let {
            focusIds[it] = contentNav.currentId
            it.onHide()
        }
        stack += s
        show(s)
    }

    /** Remplace l'écran courant (pas de retour vers lui). */
    fun replace(s: Screen) {
        hideKeyboard()
        stack.removeLastOrNull()?.let {
            focusIds[it] = contentNav.currentId
            it.onHide()
        }
        stack += s
        show(s)
    }

    fun back() {
        if (stack.size <= 1) return
        val top = stack.last()
        if (!top.canLeave()) return
        hideKeyboard()
        focusIds[top] = contentNav.currentId
        top.onHide()
        stack.removeAt(stack.size - 1)
        show(stack.last())
    }

    fun home() {
        if (stack.lastOrNull()?.canLeave() == false) return
        hideKeyboard()
        stack.lastOrNull()?.let { focusIds[it] = contentNav.currentId }
        while (stack.size > 1) stack.removeAt(stack.size - 1).onHide()
        show(stack.first())
    }

    /** L'écran du dessus décide : une fiche de recette n'hérite jamais de la barre « Terminé ». */
    /** Explique la connexion à la base au lieu de laisser une pastille « base absente ». */
    private fun updateBaseBanner(s: Snapshot) {
        val demo = prefs.mode == Prefs.Mode.DEMO
        if (demo || s.ready || s.hasFault) {
            baseBanner.visibility = View.GONE
            baseWaitStart = 0L
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (baseWaitStart == 0L) baseWaitStart = now
        baseBanner.update(s, now - baseWaitStart) {
            app.machine.reconfigure { v -> if (!v.ok) toast(v.message, Ui.WARN) }
        }
    }

    private fun applyMachineBarVisibility() {
        // La barre suit le programme **partout** : on doit pouvoir ouvrir la recette suivante, les
        // réglages ou la balance pendant que ça cuit, et garder le Stop sous la main. Elle s'efface
        // d'elle-même quand plus rien ne tourne, et un minuteur de cuisine la garde de la même façon.
        val s = snapshot
        val busy = s.jobActive || s.turboActive || s.hasFault
        when {
            busy || app.timers.active -> machineBar.visibility = View.VISIBLE
            stack.lastOrNull()?.hideMachineBar != false -> machineBar.visibility = View.GONE
        }
    }

    private fun show(s: Screen) {
        knobReset()
        (currentFocus as? EditText)?.clearFocus()
        content.removeAllViews()
        val v = s.view
        (v.parent as? FrameLayout)?.removeView(v)
        content.addView(v, Ui.flp())
        // Le focus reste au conteneur : aucun champ texte de la page ne s'ouvre avec le curseur
        // ni ne bloque la molette avant que l'utilisateur l'ait choisi.
        content.requestFocus()
        val bg = s.background()
        installBackground(bg)
        chromeOnPhoto = bg != null
        topBar.setTitle(s.title, s.destination ?: parentTitle())
        topBar.setChrome(s.chrome, chromeOnPhoto)
        s.onShow()
        applyMachineBarVisibility()
        // Changer de page alors que le programme est terminé ferme sa barre, comme « OK ».
        val st = snapshot.state
        if (st == JobState.FINISHED || st == JobState.ABORTED) app.machine.clearFinished()
        s.onSnapshot(snapshot)
        val saved = focusIds.remove(s)
        // Après la mise en page : les cibles ne sont visibles qu'une fois la vue attachée.
        content.post {
            if (current !== s) return@post
            contentNav.attach(
                listOf(
                    topBar to KnobGroup.CHROME,
                    content to KnobGroup.CONTENT,
                    machineBar to KnobGroup.MACHINE,
                ),
                initialId = saved,
                showRing = knobMode,
                group = KnobGroup.CONTENT,
            )
        }
    }

    /**
     * Retour au travail en cours : la barre machine est cliquable et ramène à l'écran qui a
     * lancé le programme (la recette guidée, le programme ou la cuisson manuelle), même après
     * être passé par l'accueil. L'instance est conservée : son état et sa vue sont réutilisés.
     */
    fun returnToJob() {
        val owner = jobOwner ?: return
        if (stack.lastOrNull() === owner) return
        stack.lastOrNull()?.let { focusIds[it] = contentNav.currentId }
        val index = stack.indexOf(owner)
        if (index >= 0) {
            while (stack.size - 1 > index) stack.removeAt(stack.size - 1).onHide()
            show(owner)
        } else {
            push(owner)
        }
    }

    private fun installBackground(v: View?) {
        screenBackground?.let { root.removeView(it) }
        screenBackground = v
        if (v != null) {
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            root.addView(v, 0, Ui.flp())
        }
        if (::scrim.isInitialized) scrim.visibility = if (v != null) View.VISIBLE else View.GONE
    }

    /** Réapplique le chrome de l'écran courant (cuisson ou normal). */
    fun refreshChrome() {
        topBar.setChrome(current?.chrome ?: ChromeStyle.Brand, chromeOnPhoto)
    }

    /** Nom de l'écran où l'on revient, ou null sur l'accueil. */
    private fun parentTitle(): String? =
        if (stack.size > 1) stack[stack.size - 2].title else null

    fun refreshTitle() {
        current?.let { topBar.setTitle(it.title, parentTitle()) }
    }

    override fun onBackPressed() {
        if (overlay.visibility == View.VISIBLE) {
            closeOverlay()
            return
        }
        back()
    }

    // ------------------------------------------------------------------ bouton rotatif

    private enum class KnobAction { PREV, NEXT, PRESS }

    private fun activeNav(): KnobNav = if (overlay.visibility == View.VISIBLE) overlayNav else contentNav

    /** Fenêtre d'observation demandée par la cible courante (200 ms pour la durée). */
    private fun isKnobDevice(deviceId: Int): Boolean = prefs.knobDeviceId < 0 || prefs.knobDeviceId == deviceId

    private fun knobAction(event: KeyEvent): KnobAction? {
        if (!isKnobDevice(event.deviceId)) return null
        val k = event.keyCode
        // Sans calibration enregistrée, la molette du robot est reconnue par ses touches
        // natives : F6/F7 sont les deux phases, F5 est l'appui. La calibration reste une
        // surcharge pour un autre périphérique.
        val left = if (prefs.knobLeft >= 0) prefs.knobLeft == k
        else k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_F7
        val right = if (prefs.knobRight >= 0) prefs.knobRight == k
        else k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_F6
        val press = if (prefs.knobPress >= 0) prefs.knobPress == k
        else k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_F5
        return when {
            left -> KnobAction.PREV
            right -> KnobAction.NEXT
            press -> KnobAction.PRESS
            else -> null
        }
    }

    /**
     * Molette mécanique calibrée : elle envoie deux phases (F6/F7) pour un même cran. On les
     * décode par couples ; le clavier/souris non calibré garde l'ancien filtre direct.
     */
    private val phaseKnob: Boolean
        get() = prefs.knobLeft >= 0 && prefs.knobRight >= 0 && prefs.knobLeft != prefs.knobRight

    /** Jette toute phase en attente et retire le flush : aucun cran ne doit changer d'écran. */
    private fun knobReset() {
        Log.d(TEMP_LOG, "RESET")
        main.removeCallbacks(knobFlush)
        knobFlushScheduled = false
        knobPhase.reset()
        knobDirection.reset()
        main.removeCallbacks(tempCommit)
        tempLock.reset()
        durationKnob.reset()
        scrollAccumulator = 0f
    }

    private fun flushTempCommit() {
        tempLock.flush(SystemClock.uptimeMillis())?.let { applyTempTurn(it) }
    }

    private fun applyDurationTurn(turn: app.toquechef.core.ui.DurationTurn) {
        val nav = activeNav()
        val target = nav.currentTarget()
        if (!nav.isEditing || target?.id != "manual.time") {
            Log.d(TEMP_LOG, "TIME DROP dir=${turn.direction} minutes=${turn.minutes}")
            return
        }
        knobMode = true
        Log.d(TEMP_LOG, "TIME APPLY dir=${turn.direction} minutes=${turn.minutes} debug=${durationKnob.debug()}")
        target.adjustable?.knobAdjustMinutes(turn.direction, turn.minutes)
        nav.onValuesChanged()
    }

    private fun applyTempTurn(turn: TemperatureTurn) {
        val nav = activeNav()
        val target = nav.currentTarget()
        if (!nav.isEditing || target?.id != "manual.temp") {
            Log.d(TEMP_LOG, "TEMP DROP dir=${turn.direction} levels=${turn.levels}")
            return
        }
        knobMode = true
        target.adjustable?.knobFocus(true)
        Log.d(TEMP_LOG, "TEMP APPLY dir=${turn.direction} levels=${turn.levels}")
        repeat(turn.levels) { target.adjustable?.knobAdjust(turn.direction) }
        nav.onValuesChanged()
    }

    private fun flushKnobPhases() {
        knobFlushScheduled = false
        val at = SystemClock.uptimeMillis()
        val turn = knobPhase.flush(at, KNOB_PHASE_WINDOW_MS)
        if (turn != null) {
            val nav = activeNav()
            val target = nav.currentTarget()
            if (nav.isEditing && target?.id == "manual.time") {
                val dirs = knobPhase.lastNotchDirections
                Log.d(TEMP_LOG, "TIME TURN dir=${turn.direction} steps=${turn.steps} notches=${turn.notches} dirs=$dirs debugBefore=${durationKnob.debug()}")
                val accepted = durationKnob.accept(dirs, at)
                if (accepted != null) {
                    applyDurationTurn(accepted)
                } else {
                    Log.d(TEMP_LOG, "TIME IGNORE dirs=$dirs debugAfter=${durationKnob.debug()}")
                }
            } else {
                knobMode = true
                Log.d(TEMP_LOG, "MAIN APPLY target=${nav.currentId} dir=${turn.direction} steps=${turn.steps}")
                nav.onRotate(turn.direction, turn.steps)
            }
        }
        if (knobPhase.hasPending()) {
            // Phase seule : elle devient un cran dès que le délai de paire est écoulé.
            val wait = (KnobPhaseDecoder.PAIR_GAP_MS - (at - knobLastPhaseAt))
                .coerceIn(30L, KnobPhaseDecoder.PAIR_GAP_MS)
            knobFlushScheduled = true
            main.postDelayed(knobFlush, wait)
        }
    }

    private fun rotate(action: KnobAction, nav: KnobNav, event: KeyEvent) {
        val direction = if (action == KnobAction.NEXT) 1 else -1
        val at = if (event.eventTime > 0L) event.eventTime else SystemClock.uptimeMillis()
        val target = nav.currentTarget()
        val tempKey = event.keyCode == KeyEvent.KEYCODE_F6 || event.keyCode == KeyEvent.KEYCODE_F7
        if (tempKey) {
            Log.d(TEMP_LOG, "KEY k=${event.keyCode} at=$at target=${target?.id} editing=${nav.isEditing}")
        }
        if (tempKey && nav.isEditing && target?.id == "manual.temp") {
            // Molette de température : le premier cran lent verrouille le sens. Les phases
            // rapides ne peuvent plus l'inverser ; elles accélèrent dans ce sens.
            val phase = if (event.keyCode == KeyEvent.KEYCODE_F6) 1 else -1
            Log.d(TEMP_LOG, "TEMP KEY k=${event.keyCode} phase=$phase at=$at debugBefore=${tempLock.debug()}")
            val turn = tempLock.feed(phase, at)
            Log.d(TEMP_LOG, "TEMP LOCK turn=$turn debugAfter=${tempLock.debug()}")
            turn?.let { applyTempTurn(it) }
            main.removeCallbacks(tempCommit)
            main.postDelayed(tempCommit, TEMP_COMMIT_MS)
            return
        }
        if (phaseKnob || event.keyCode == KeyEvent.KEYCODE_F6 || event.keyCode == KeyEvent.KEYCODE_F7) {
            Log.d(TEMP_LOG, "MAIN FEED dir=$direction target=${target?.id} editing=${nav.isEditing}")
            knobLastPhaseAt = at
            knobPhase.feed(direction, at)
            if (!knobFlushScheduled) {
                knobFlushScheduled = true
                main.postDelayed(knobFlush, KNOB_PHASE_WINDOW_MS)
            }
        } else {
            knobDirection.accept(direction, at)?.let {
                knobMode = true
                nav.onRotate(it.direction, it.steps)
            }
        }
    }

    /**
     * Le clavier système reste maître de ses événements : ToqueChef ne navigue pas derrière lui et
     * ne ferme jamais le clavier tout seul. Le watcher est réévalué à chaque événement/layout.
     *
     * La visibilité se mesure sur la zone réellement visible de la fenêtre, pas avec
     * [InputMethodManager.isActive] : ce dernier reste vrai tant qu'un `EditText` a le focus,
     * même sans clavier, et rendait la molette inerte sur la page Recettes.
     */
    private fun updateKeyboardState() {
        val frame = Rect()
        root.getWindowVisibleDisplayFrame(frame)
        val imeShown = ImeVisibility.isShown(root.rootView.height, frame.bottom)
        setKeyboardState(currentFocus is EditText && imeShown)
    }

    /** Un seul point de bascule pour l'état clavier des deux parcours (contenu et overlay). */
    private fun setKeyboardState(visible: Boolean) {
        if (visible == keyboardVisible) return
        keyboardVisible = visible
        if (visible) {
            knobReset()
        } else {
            // Le focus natif d'un EditText dessinerait son propre highlight alors que le ring
            // ToqueChef est masqué : on rend le focus au conteneur, qui ne dessine rien.
            (currentFocus as? EditText)?.clearFocus()
            content.requestFocus()
        }
        contentNav.setKeyboardVisible(visible)
        overlayNav.setKeyboardVisible(visible)
    }

    fun showKeyboardFor(edit: EditText) {
        // Le focus seul n'ouvre pas le clavier (showSoftInputOnFocus=false) ; l'appui, lui,
        // demande explicitement le clavier existant. On remet le drapeau à false après.
        edit.requestFocus()
        edit.post {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            // L'IME s'affiche de façon asynchrone : on suspend la navigation dès maintenant,
            // puis on re-vérifie une fois le clavier posé (ou son échec éventuel).
            setKeyboardState(true)
            main.postDelayed({ updateKeyboardState() }, 350)
        }
    }

    /** À appeler quand la liste réelle des commandes change (page reconstruite, bouton masqué). */
    fun knobTargetsChanged() = activeNav().onTargetsChanged()

    /** Mise à jour de valeurs : ne doit ni changer l'index ni réafficher le ring. */
    fun knobValuesChanged() = activeNav().onValuesChanged()

    /** Défilement/redimensionnement : le ring suit, l'index ne bouge pas. */
    fun knobLayoutChanged() = activeNav().onLayoutChanged()

    /** Le réglage de veille vient de changer : on réarme le décompte tout de suite. */
    fun standbyChanged() = standby.kick()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Un cran de molette ou une touche réveille aussi : le robot n'a pas que l'écran tactile.
        standby.touch()
        // Toucher ou presser un bouton, c'est acquitter : le carillon d'étape rend l'arme.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) bell.stop()
        // F5 est l'appui de la molette. Pendant une rotation active, un F5 parasite peut
        // partir : on l'ignore le temps de la fenêtre, mais le clic normal reste actif.
        if (event.keyCode == KeyEvent.KEYCODE_F5 && knobFlushScheduled) return true
        knobListener?.let { l ->
            if (event.action == KeyEvent.ACTION_DOWN) l(event)
            return true
        }
        val action = knobAction(event)
        if (action == null) return super.dispatchKeyEvent(event)
        updateKeyboardState()
        if (keyboardVisible) {
            pressEpoch = -1
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount > 0) return true
            val nav = activeNav()
            when (action) {
                KnobAction.PREV, KnobAction.NEXT -> rotate(action, nav, event)
                KnobAction.PRESS -> {
                    pressDownSeen = true
                    // La pression termine le geste de rotation : pas de cran fantôme ensuite.
                    knobReset()
                    knobMode = true
                    pressEpoch = nav.epoch
                    nav.onPress()
                }
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_UP) {
            // Android peut consommer l'ACTION_DOWN qui fait sortir de « touch mode » : dans ce
            // cas très précis, le relâchement révèle le ring sans activer de commande invisible.
            if (action == KnobAction.PRESS && !pressDownSeen && !keyboardVisible) {
                val nav = activeNav()
                if (!nav.ringVisible) {
                    knobMode = true
                    nav.onPress()
                }
            }
            // Consommé même si l'écran a changé entre-temps : une pression qui a ouvert un écran
            // ou un dialogue ne doit rien activer dans la nouvelle fenêtre.
            pressDownSeen = false
            pressEpoch = -1
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL) {
            if (!isKnobDevice(event.deviceId)) return super.dispatchGenericMotionEvent(event)
            updateKeyboardState()
            if (keyboardVisible) return super.dispatchGenericMotionEvent(event)
            // Encodeur rotatif (AXIS_SCROLL) ou molette (AXIS_VSCROLL). On accumule les fractions
            // sans throttle temporel : aucun cran ne doit être perdu sur une rotation rapide.
            val v = event.getAxisValue(AXIS_SCROLL).let { if (it == 0f) -event.getAxisValue(MotionEvent.AXIS_VSCROLL) else it }
            if (v == 0f) return super.dispatchGenericMotionEvent(event)
            scrollAccumulator += v
            if (kotlin.math.abs(scrollAccumulator) >= 0.5f) {
                val direction = if (scrollAccumulator > 0f) 1 else -1
                scrollAccumulator = 0f
                knobMode = true
                knobDirection.accept(direction, event.eventTime)
                    ?.let { activeNav().onRotate(it.direction, it.steps) }
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        standby.touch()
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) bell.stop()
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            knobMode = false
            pressDownSeen = false
            knobReset()
            val nav = activeNav()
            nav.onTouchDown()
            nav.onTouchAt(ev.rawX, ev.rawY)
        }
        val handled = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            updateKeyboardState()
            // Un tap peut ouvrir le clavier après le relâchement : on re-vérifie une fois l'IME
            // posé, sinon le premier cran suivant passerait derrière un clavier déjà visible.
            main.postDelayed({ updateKeyboardState() }, 250)
        }
        return handled
    }

    // ------------------------------------------------------------------ évènements machine

    private fun onMachineEvent(e: MachineEvent) {
        current?.onEvent(e)
        when (e.type) {
            EventType.JOB_STARTED -> bell.stop()
            // Le carillon répété des étapes guidées est armé par l'écran de cuisson ; le petit
            // accord générique ne sonnerait que par-dessus.
            EventType.JOB_FINISHED -> if (current !is CookScreen) chime(2)
            EventType.FAULT -> { chime(3); toast(e.message, Ui.DANGER) }
            EventType.LID_OPENED -> if (snapshot.busy || snapshot.state != null) toast(tr("Couvercle ouvert : pause"), Ui.WARN)
            EventType.JOB_PAUSED -> if (e.message != PauseReason.USER.label) toast(e.message, Ui.WARN)
            EventType.TURBO_END -> toast(e.message, Ui.TEXT2)
            else -> Unit
        }
    }

    /**
     * Fin d'une cuisson (étape guidée ou plat terminé) : la signature sonore, relancée tant que
     * personne n'a acquitté. L'utilisateur a pu s'éloigner ; un appui, un cran ou un nouveau
     * programme coupe tout.
     */
    fun stepDone() {
        if (!prefs.sound) return
        bell.recipeDone()
    }

    fun chime(times: Int = 1) {
        if (!prefs.sound) return
        val t = tone ?: return
        for (i in 0 until times) main.postDelayed({
            try {
                t.startTone(if (times >= 3) ToneGenerator.TONE_PROP_NACK else ToneGenerator.TONE_PROP_ACK, 180)
            } catch (_: RuntimeException) {
            }
        }, i * 260L)
    }

    // ------------------------------------------------------------------ dialogues et messages

    /** Message éphémère ; [background] permet un succès franchement vert, texte blanc. */
    fun toast(message: String, color: Int = Ui.TEXT, background: Int = Ui.SURFACE3) {
        toastView?.let { root.removeView(it) }
        val t = Ui.text(this, message, 20f, color, Ui.MEDIUM)
        t.setPadding(Ui.u(24), Ui.u(14), Ui.u(24), Ui.u(14))
        t.background = Ui.round(background, 40f, if (background == Ui.SURFACE3) Ui.STROKE else background, 1f)
        t.gravity = Gravity.CENTER
        t.maxWidth = Ui.u(820)
        val lp = Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        lp.bottomMargin = Ui.u(110)
        root.addView(t, lp)
        toastView = t
        t.alpha = 0f
        t.animate().alpha(1f).setDuration(150).start()
        main.postDelayed({
            if (toastView === t) {
                t.animate().alpha(0f).setDuration(200).withEndAction { root.removeView(t); if (toastView === t) toastView = null }.start()
            }
        }, 3_200)
    }

    fun refusal(v: Verdict) {
        if (!v.ok) toast(v.message, Ui.WARN)
    }

    /**
     * Affiche une carte modale au centre de l'écran.
     *
     * @param height hauteur de la carte en unités de la grille ; 0 la laisse s'ajuster au contenu.
     *   Les modales de recette (étapes, avis) fixent une hauteur pour garder un pied d'action visible.
     */
    fun showOverlay(card: View, width: Int = 640, dismissOnScrim: Boolean = true, height: Int = 0) {
        hideKeyboard()
        knobReset()
        overlayReturnId = contentNav.currentId
        overlay.removeAllViews()
        overlay.setBackgroundColor(Ui.SCRIM)
        overlay.isClickable = true
        overlay.setOnClickListener { if (dismissOnScrim) closeOverlay() }
        Knobs.notTarget(overlay)
        card.isClickable = true
        overlay.addView(card, Ui.flp(Ui.u(width), if (height > 0) Ui.u(height) else Ui.WRAP, Gravity.CENTER))
        overlay.visibility = View.VISIBLE
        overlay.alpha = 0f
        overlay.animate().alpha(1f).setDuration(120).start()
        overlay.post {
            if (overlay.visibility != View.VISIBLE) return@post
            overlayNav.attach(listOf(overlay to KnobGroup.CONTENT), initialId = null, showRing = knobMode)
        }
    }

    fun closeOverlay() {
        knobReset()
        val returnId = overlayReturnId
        overlayReturnId = null
        overlay.visibility = View.GONE
        overlay.removeAllViews()
        overlayNav.detach()
        contentNav.onTargetsChanged()
        contentNav.restoreFocus(returnId, knobMode)
    }

    /** Dialogue de confirmation. */
    fun confirm(title: String, message: String, yes: String, no: String = tr("Annuler"),
                danger: Boolean = false, icon: Icon.Kind = Icon.Kind.WARNING, onYes: () -> Unit) {
        val card = Ui.card(this, 28f, Ui.SURFACE2)
        card.setPadding(Ui.u(32), Ui.u(28), Ui.u(32), Ui.u(26))
        val head = Ui.horizontal(this)
        head.addView(Icon(this, icon, if (danger) Ui.DANGER else Ui.ACCENT), LinearLayout.LayoutParams(Ui.u(34), Ui.u(34)).apply { rightMargin = Ui.u(14) })
        head.addView(Ui.text(this, title, 26f, Ui.TEXT, Ui.MEDIUM))
        card.addView(head)
        card.addView(Ui.text(this, message, 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.2f) }, Ui.lp(t = 16, b = 26))
        val row = Ui.horizontal(this, Gravity.END or Gravity.CENTER_VERTICAL)
        row.addView(Ui.button(this, no, Ui.Style.GHOST, height = 60) { closeOverlay() })
        row.addView(Ui.spacer(this, w = 14))
        row.addView(Ui.button(this, yes, if (danger) Ui.Style.DANGER else Ui.Style.PRIMARY, height = 60) {
            closeOverlay()
            onYes()
        })
        card.addView(row)
        showOverlay(card, 680)
    }

    /**
     * Démarre un programme ; si le contenu est chaud, demande d'abord la confirmation
     * de mixage (comme l'appli d'origine, mais avant tout mouvement).
     */
    fun startJob(spec: JobSpec, onHotConfirmed: () -> Unit = {}, done: (Verdict) -> Unit = {}) {
        jobOwner = current
        machine.start(spec) { v ->
            if (!v.ok && v.has(SafetyPolicy.HOT_BLEND) && v.violations.size == 1) {
                confirm(
                    tr("Contenu chaud"),
                    tr("Le bol est à %d °C. Mixer chaud peut provoquer des projections.\n\n" +
                        "Vérifiez que le couvercle est verrouillé, que le gobelet est en place et que le bol n'est pas trop rempli.", snapshot.actualTempC) +
                        if (prefs.hotRamp) " " + tr("La vitesse montera progressivement.") else "",
                    tr("Mixer quand même"), icon = Icon.Kind.THERMO,
                ) {
                    onHotConfirmed()
                    machine.start(spec.copy(hotBlendConfirmed = true)) { v2 -> refusal(v2); done(v2) }
                }
            } else {
                refusal(v)
                done(v)
            }
        }
    }

    fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val focus = currentFocus
        focus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
        // On rend tout de suite le focus au conteneur : même si l'IME termine son animation de
        // fermeture, l'état clavier est déjà faux et la molette repart au cran suivant.
        (focus as? EditText)?.clearFocus()
        content.requestFocus()
        setKeyboardState(false)
        main.postDelayed({ updateKeyboardState() }, 300)
    }

    // ------------------------------------------------------------------ appli d'origine

    /** Retour depuis l'appli d'origine : on la coupe du moteur, on reprend la main, on importe. */
    private fun endVendorSession() {
        prefs.vendorSession = false
        toast(tr("Reprise de la main sur le robot…"))
        Thread {
            val sync = LidlSync(this, prefs, app.recipes, app.log)
            sync.forceStop()
            sync.setVendorHardware(false)
            val bridge = SerialBridge.start(this)
            main.post {
                if (bridge) {
                    machine.resumePort()
                } else {
                    toast(tr("Pont série indisponible : reconnexion à la base…"), Ui.WARN)
                    machine.reconfigure { }
                }
            }
            val r = sync.importNow()
            // L'appli d'origine a été réactivée pour la session : on la re-neutralise aussitôt.
            sync.disableVendor()
            main.post { toast(r.message, if (r.ok) Ui.OK else Ui.WARN) }
        }.start()
    }

    fun openVendorApp() {
        if (snapshot.busy) {
            toast(tr("Arrêtez d'abord le programme en cours"), Ui.WARN)
            return
        }
        confirm(
            tr("Réactiver l'appli d'origine"),
            tr("L'appli Monsieur Cuisine d'origine est désactivée pour libérer la mémoire du robot.\n\n" +
                "La réactiver l'ouvre et se synchronise avec les serveurs Lidl comme d'habitude. Elle sera " +
                "re-désactivée dès votre retour à ToqueChef."),
            tr("Continuer"), icon = Icon.Kind.SYNC, danger = true,
        ) {
            confirm(
                tr("Confirmer la réactivation"),
                tr("ToqueChef libère le moteur. Revenez ensuite avec le bouton « Retour à ToqueChef » : " +
                    "les recettes seront importées et l'appli d'origine re-désactivée."),
                tr("Réactiver l'appli d'origine"), danger = true,
            ) {
            machine.suspendPort { v ->
                if (!v.ok) { refusal(v); return@suspendPort }
                Thread {
                    // Sans bouton de retour, impossible de revenir à ToqueChef : on n'ouvre pas.
                    if (!ReturnBubble.ensurePermission(this)) {
                        main.post {
                            toast(tr("Impossible d'afficher le bouton « Retour à ToqueChef » (root ?) : ouverture annulée"), Ui.WARN)
                            machine.resumePort()
                        }
                        return@Thread
                    }
                    // Le pont root garde sinon /dev/ttyMT0 : le moteur de l'appli
                    // d'origine ne pourrait pas s'ouvrir.
                    if (!SerialBridge.stop(this)) {
                        main.post {
                            toast(tr("Impossible de libérer le port série : le moteur reste sur ToqueChef."), Ui.WARN)
                            machine.resumePort()
                        }
                        return@Thread
                    }
                    val sync = LidlSync(this, prefs, app.recipes, app.log)
                    sync.ensureVendorEnabled()
                    val enabled = sync.setVendorHardware(true)
                    val launch = sync.components().launch
                    val failed = !enabled || launch == null
                    if (failed) SerialBridge.start(this)
                    main.post {
                        if (failed) {
                            toast(tr("Appli d'origine indisponible (root ?)"), Ui.WARN)
                            machine.resumePort()
                        } else {
                            prefs.vendorSession = true
                            prefs.returnBubble = true
                            ReturnBubble.start(this)
                            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }.start()
            }
            }
        }
    }

    /** Paramètres Android (accès caché), avec le bouton « Retour à ToqueChef » pour en revenir. */
    fun openAndroidSettings() {
        Thread {
            val ok = ReturnBubble.ensurePermission(this)
            main.post {
                if (!ok) {
                    toast(tr("Impossible d'afficher le bouton « Retour à ToqueChef » (root ?) : ouverture annulée"), Ui.WARN)
                    return@post
                }
                prefs.returnBubble = true
                ReturnBubble.start(this)
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    prefs.returnBubble = false
                    ReturnBubble.stop(this)
                }
            }
        }.start()
    }

    /**
     * Ouvre l'écran Android « Application d'accueil ». Choisir ToqueChef évite de retomber sur
     * l'appli d'origine après un plantage : Android relance directement l'accueil. Le bouton
     * « Retour à ToqueChef » reste posé sur les réglages système pour revenir.
     */
    fun openHomeSettings() {
        Thread {
            val ok = ReturnBubble.ensurePermission(this)
            main.post {
                if (!ok) {
                    toast(tr("Impossible d'afficher le bouton « Retour à ToqueChef » (root ?) : ouverture annulée"), Ui.WARN)
                    return@post
                }
                prefs.returnBubble = true
                ReturnBubble.start(this)
                toast(tr("Choisis ToqueChef comme écran d'accueil : le robot y reviendra même après un plantage."))
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    try {
                        startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        prefs.returnBubble = false
                        ReturnBubble.stop(this)
                    }
                }
            }
        }.start()
    }

    companion object {
        private var reopenSettings = false

        /**
         * Vrai quand l'interface est au premier plan. Le service machine s'en sert pour ne pas
         * relancer une interface déjà visible après un plantage.
         */
        @Volatile
        var visible = false

        /** MotionEvent.AXIS_SCROLL (API 26), valeur fixe pour Android 6. */
        private const val AXIS_SCROLL = 26

        /** Fenêtre courte : le couple F6/F7 est reconnu sans attendre. */
        private const val KNOB_PHASE_WINDOW_MS = 150L

        private const val TEMP_LOG = "TempKnob"

        /** Calme qui confirme un cran lent de température. */
        private const val TEMP_COMMIT_MS = 280L


        private val clockFormat = SimpleDateFormat("HH:mm", Locale.FRANCE)

        /** Heure affichée ; le fuseau peut changer en cours de route (réglage automatique). */
        fun now(): String {
            clockFormat.timeZone = java.util.TimeZone.getDefault()
            return clockFormat.format(Date())
        }
    }
}
