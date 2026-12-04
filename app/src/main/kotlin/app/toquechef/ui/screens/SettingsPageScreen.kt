package app.toquechef.ui.screens
import app.toquechef.ui.Knobs

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.Prefs
import app.toquechef.TimeSync
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.RootShell
import app.toquechef.core.machine.Snapshot
import app.toquechef.core.time.ZoneLookup
import app.toquechef.core.update.Release
import app.toquechef.keyboard.Keyboards
import app.toquechef.machine.SerialBridge
import app.toquechef.recipes.LidlSync
import app.toquechef.recipes.SyncRunner
import app.toquechef.recipes.OnlineSync
import app.toquechef.ui.Icon
import app.toquechef.ui.MainActivity
import app.toquechef.ui.Screen
import app.toquechef.ui.Ui
import app.toquechef.ui.design.T
import app.toquechef.update.Updater

/** Les six sujets de la page Réglages, chacun avec sa page. */
enum class SettingsPage(val title: String, val icon: Icon.Kind) {
    MACHINE(tr("Machine"), Icon.Kind.POT),
    SAFETY(tr("Sécurité"), Icon.Kind.WARNING),
    LANGUAGE("Langue · Language", Icon.Kind.INFO),
    CLOCK(tr("Date et heure"), Icon.Kind.CLOCK),
    RECIPES(tr("Recettes Lidl"), Icon.Kind.BOOK),
    TOOLS(tr("Outils"), Icon.Kind.WRENCH),
    UPDATES(tr("Mises à jour"), Icon.Kind.SYNC),
}

/**
 * Une page de réglages, un seul sujet.
 *
 * Le comportement est celui de l'ancienne page unique, déplacé tel quel : mêmes préférences,
 * mêmes actions, mêmes textes. Seule la mise en page change — une colonne, une carte.
 */
class SettingsPageScreen(a: MainActivity, private val page: SettingsPage) : Screen(a) {
    override val title = page.title

    private var modeRow: LinearLayout? = null
    private var twinBox: LinearLayout? = null
    private var host: EditText? = null
    private var port: EditText? = null
    private var syncText: TextView? = null
    private var bowlText: TextView? = null
    private var linkText: TextView? = null
    private var timeText: TextView? = null
    private var updText: TextView? = null
    private var keyboardText: TextView? = null
    private var updButtons: LinearLayout? = null

    private var settingTime = false
    private var mode = a.prefs.mode
    /** Résultat de synchro déjà annoncé par un toast, pour ne pas le répéter au retour. */
    private var announcedResult: LidlSync.Report? = null
    private var stopRow: View? = null

    private enum class Upd { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, INSTALLING, ERROR }
    private val updater by lazy { Updater(a) }
    private var upd = Upd.IDLE
    private var release: Release? = null
    private var updMessage = ""
    private var updPercent = 0

    private val w = SettingsWidgets

    override fun build(): View {
        val col = Ui.vertical(c)
        col.setPadding(Ui.u(28), Ui.u(14), Ui.u(28), Ui.u(28))
        when (page) {
            SettingsPage.MACHINE -> buildMachine(col)
            SettingsPage.SAFETY -> buildSafety(col)
            SettingsPage.LANGUAGE -> buildLanguage(col)
            SettingsPage.CLOCK -> buildClock(col)
            SettingsPage.RECIPES -> buildRecipes(col)
            SettingsPage.TOOLS -> buildTools(col)
            SettingsPage.UPDATES -> buildUpdates(col)
        }
        return Ui.scrollBar(c, col)
    }

    // ------------------------------------------------------------------ machine

    private fun buildMachine(col: LinearLayout) {
        val card = w.section(c, col, tr("Machine"), Icon.Kind.POT)
        val modes = Ui.horizontal(c)
        modeRow = modes
        card.addView(modes, Ui.lp(t = 4))
        val twin = Ui.horizontal(c)
        twinBox = twin
        val h = w.field(c, a.prefs.twinHost, tr("Hôte"))
        val p = w.numberField(c, a.prefs.twinPort.toString(), "Port")
        Knobs.text(h, "settings.host")
        Knobs.text(p, "settings.port")
        Knobs.rounded(h, 16f)
        Knobs.rounded(p, 16f)
        host = h
        port = p
        twin.addView(h, LinearLayout.LayoutParams(0, Ui.u(58), 1f).apply { rightMargin = Ui.u(10) })
        twin.addView(p, LinearLayout.LayoutParams(Ui.u(120), Ui.u(58)))
        card.addView(twin, Ui.lp(t = 12))
        val link = Ui.text(c, "", 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.15f) }
        linkText = link
        card.addView(link, Ui.lp(t = 12))
        card.addView(Ui.button(c, tr("Appliquer"), Ui.Style.PRIMARY, Icon.Kind.CHECK, height = 58) { applyMode() },
            Ui.lp(Ui.WRAP, Ui.WRAP, t = 14))
        renderModes()

        // Programmes affichés sur l'écran Programmes. Le réglage est ici et pas là-bas : un
        // programme masqué doit rester récupérable, sinon il disparaît pour de bon.
        val progs = w.section(c, col, tr("Programmes affichés"), Icon.Kind.MENU)
        for (prog in Programme.values()) {
            progs.addView(
                w.toggle(c, prog.title, prog.key !in a.prefs.hiddenPrograms) { shown ->
                    val next = HashSet(a.prefs.hiddenPrograms)
                    if (shown) next.remove(prog.key) else next.add(prog.key)
                    a.prefs.hiddenPrograms = next
                },
                Ui.lp(t = 10),
            )
        }

        // Veille de l'écran : la tablette du robot reste allumée des heures.
        val screen = w.section(c, col, tr("Écran"), Icon.Kind.CLOCK)
        val options = listOf("0" to tr("Jamais"), "2" to tr("2 min"), "5" to tr("5 min"), "10" to tr("10 min"), "30" to tr("30 min"))
        // Le menu garde son libellé : on le met à jour à la main après le choix.
        var combo: View? = null
        combo = w.dropdown(a, options, a.prefs.standbyMinutes.toString()) { code ->
            a.prefs.standbyMinutes = code.toIntOrNull() ?: 10
            (combo as? LinearLayout)?.getChildAt(0)?.let { (it as? TextView)?.text = options.first { o -> o.first == code }.second }
            a.standbyChanged()
        }
        screen.addView(combo, Ui.lp(Ui.MATCH, Ui.u(56), t = 4))
        screen.addView(
            Ui.text(c, tr("Sans toucher à rien depuis ce temps, l'écran baisse la lumière et affiche l'heure. Un appui sur l'écran ou la molette le rallume ; rien n'est perdu."), 18f, Ui.TEXT3)
                .apply { setLineSpacing(0f, 1.15f) },
            Ui.lp(t = 6),
        )
    }

    // ------------------------------------------------------------------ sécurité

    private fun buildSafety(col: LinearLayout) {
        val card = w.section(c, col, tr("Sécurité"), Icon.Kind.WARNING)
        card.addView(w.toggle(c, tr("Exiger la détection du bol"), a.prefs.requireBowl) { on ->
            a.prefs.requireBowl = on
            a.machine.reconfigure { a.refusal(it) }
        })
        val bowl = Ui.text(c, "", 20f, Ui.TEXT3).apply { setLineSpacing(0f, 1.1f) }
        bowlText = bowl
        card.addView(bowl, Ui.lp(t = 6))
        card.addView(w.toggle(c, tr("Montée progressive de la vitesse si le contenu est chaud"), a.prefs.hotRamp) { on ->
            a.prefs.hotRamp = on
            a.machine.reconfigure { a.refusal(it) }
        }, Ui.lp(t = 10))
        card.addView(Ui.text(c, tr("À partir de 60 °C, la lame atteint sa vitesse en 2 à 3 secondes pour éviter les projections. À froid, elle y va directement."),
            16f, Ui.TEXT3).apply { setLineSpacing(0f, 1.1f) }, Ui.lp(t = 6))
        card.addView(w.toggle(c, tr("Enchaîner les étapes machine des recettes"), a.prefs.chainSteps) { a.prefs.chainSteps = it }, Ui.lp(t = 10))
        card.addView(Ui.text(c, tr("Les réglages qui se suivent sans geste à faire entre eux partent ensemble d'un seul appui sur Lancer : la lame passe directement à la vitesse et à la température suivantes."),
            16f, Ui.TEXT3).apply { setLineSpacing(0f, 1.1f) }, Ui.lp(t = 6))
        card.addView(w.toggle(c, tr("Sons"), a.prefs.sound) { a.prefs.sound = it }, Ui.lp(t = 10))
        onSnapshot(a.snapshot)
    }

    // ------------------------------------------------------------------ langue

    private fun buildLanguage(col: LinearLayout) {
        val card = w.section(c, col, "Langue · Language", Icon.Kind.INFO)
        val options = listOf(I18n.AUTO to tr("Automatique (langue du système)")) + I18n.languages.map { it.code to it.name }
        card.addView(w.dropdown(a, options, a.prefs.language) { code ->
            a.prefs.language = code
            a.applyLanguage()
        }, Ui.lp(Ui.MATCH, Ui.u(58), t = 4))
        keyboardSection(col)
    }

    /**
     * Clavier du robot. Android 6 ne laisse pas une appli changer le clavier du système : le choix passe
     * par root, et on relit le réglage d'Android pour vérifier que le changement a bien eu lieu.
     */
    private fun keyboardSection(col: LinearLayout) {
        val card = w.section(c, col, tr("Clavier"), Icon.Kind.SETTINGS)
        val keyboards = Keyboards(c)
        val entries = try { keyboards.list() } catch (_: Exception) { emptyList() }
        val current = entries.firstOrNull { it.current }
        val status = Ui.text(c, if (current != null) tr("Clavier actif : %s", current.name) else tr("Clavier actif : inconnu"), 20f, Ui.TEXT2)
        keyboardText = status
        card.addView(status, Ui.lp(t = 4))
        if (entries.size > 1) {
            card.addView(w.dropdown(a, entries.map { it.id to it.name }, current?.id ?: entries.first().id) { id ->
                changeKeyboard(keyboards, id)
            }, Ui.lp(Ui.MATCH, Ui.u(58), t = 10))
        }
        val settings = current?.settings
        if (settings != null) {
            card.addView(w.link(c, tr("Réglages du clavier")) {
                try { c.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
            }, Ui.lp(t = 10))
        }
    }

    private fun changeKeyboard(keyboards: Keyboards, id: String) {
        val before = keyboardText?.text?.toString().orEmpty()
        keyboardText?.text = tr("Changement de clavier…")
        Thread {
            var error: String? = null
            try {
                keyboards.use(id)
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            }
            a.runOnUiThread {
                if (error != null) {
                    keyboardText?.text = before
                    a.toast(error, Ui.DANGER)
                } else {
                    keyboardText?.text = tr("Clavier choisi")
                    a.toast(tr("Clavier choisi"))
                }
            }
        }.start()
    }

    // ------------------------------------------------------------------ heure

    private fun buildClock(col: LinearLayout) {
        val card = w.section(c, col, tr("Date et heure"), Icon.Kind.CLOCK)
        val zones = listOf(ZoneLookup.AUTO to tr("Automatique (d'après la connexion Internet)")) +
            (ZoneLookup.COMMON + listOf(TimeSync.current(), a.prefs.timeZone))
                .filter { it != ZoneLookup.AUTO }.distinct().map { it to it.replace('_', ' ') }
        card.addView(w.dropdown(a, zones, a.prefs.timeZone) { z ->
            a.prefs.timeZone = z
            setClock()
        }, Ui.lp(Ui.MATCH, Ui.u(58), t = 4))
        val text = Ui.text(c, "", 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.15f) }
        timeText = text
        card.addView(text, Ui.lp(t = 10))
        card.addView(Ui.button(c, tr("Mettre à l'heure"), Ui.Style.SECONDARY, Icon.Kind.SYNC, height = 52) { setClock() },
            Ui.lp(Ui.WRAP, Ui.WRAP, t = 10))
        refreshTime()
    }

    // ------------------------------------------------------------------ recettes

    private fun buildRecipes(col: LinearLayout) {
        val card = w.section(c, col, tr("Recettes Lidl"), Icon.Kind.BOOK)
        card.addView(Ui.text(c, tr("ToqueChef télécharge lui-même les recettes officielles du Monsieur Cuisine connect sur monsieur-cuisine.com (sans compte)."),
            17f, Ui.TEXT2).apply { setLineSpacing(0f, 1.15f) })
        val text = Ui.text(c, "", 20f, Ui.TEXT)
        syncText = text
        card.addView(text, Ui.lp(t = 10))
        val b1 = Ui.horizontal(c)
        b1.addView(Ui.button(c, tr("Synchroniser"), Ui.Style.PRIMARY, Icon.Kind.SYNC, height = 58) { sync(online = true) }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        // L'arrêt n'a de sens que pendant : la ligne apparaît et disparaît avec la synchro.
        val stop = Ui.button(c, tr("Arrêter"), Ui.Style.SECONDARY, Icon.Kind.STOP, height = 58) { a.app.sync.cancel() }
        b1.addView(stop, Ui.lp(Ui.WRAP, Ui.WRAP, l = 10))
        stopRow = stop
        card.addView(b1, Ui.lp(t = 12))
        card.addView(Ui.text(c, tr("Autre source : les recettes déjà présentes dans l'appli d'origine du robot (remplacent celles du site)."),
            16f, Ui.TEXT3).apply { setLineSpacing(0f, 1.1f) }, Ui.lp(t = 12))
        val b2 = Ui.horizontal(c)
        b2.addView(Ui.button(c, tr("Importer de l'appli d'origine"), Ui.Style.SECONDARY, height = 52) { sync(online = false) }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        b2.addView(Ui.button(c, tr("Ouvrir l'appli d'origine"), Ui.Style.GHOST, Icon.Kind.LINK, height = 52) { a.openVendorApp() })
        card.addView(b2, Ui.lp(t = 6))
        card.addView(w.toggle(c, tr("Synchro automatique chaque nuit"), a.prefs.autoSync) { a.prefs.autoSync = it }, Ui.lp(t = 10))
        card.addView(w.toggle(c, tr("Inclure les recettes de la communauté"), a.prefs.onlineCommunity) {
            a.prefs.onlineCommunity = it
            refreshSync()
        }, Ui.lp(t = 8))
        card.addView(Ui.text(c, tr("Les recettes communautaires ne sont pas officielles : leurs réglages sont à vérifier. Les désactiver les retire au prochain sync."),
            16f, Ui.TEXT3).apply { setLineSpacing(0f, 1.1f) }, Ui.lp(t = 4))
        refreshSync()
    }

    // ------------------------------------------------------------------ outils

    private fun buildTools(col: LinearLayout) {
        // Des tuiles, pas des lignes pleine largeur : cinq outils tiennent en deux rangées, avec
        // de l'air autour, et l'œil les range d'un coup.
        val card = w.section(c, col, tr("Outils"), Icon.Kind.SETTINGS)
        val tools = listOf(
            Item(tr("Diagnostic"), tr("Base moteur"), Icon.Kind.WARNING) { a.push(DiagnosticsScreen(a)) },
            Item(tr("Bouton rotatif"), tr("Molette"), Icon.Kind.SETTINGS) { a.push(KnobScreen(a)) },
            Item(tr("Journal"), tr("Activité"), Icon.Kind.BOOK) { a.push(LogScreen(a)) },
            Item(tr("Android"), tr("Réglages système"), Icon.Kind.SETTINGS) { a.openAndroidSettings() },
            Item(tr("Écran d'accueil"), "ToqueChef", Icon.Kind.HOME) { a.openHomeSettings() },
            Item(tr("Appli d'origine"), tr("Revenir"), Icon.Kind.BACK) { restoreVendor() },
        )
        // Largeur fixe : une rangée incomplète garde des tuiles de la même taille.
        val tileW = ((Ui.widthUnits - 2 * 28 - 2 * 20 - 2 * 12) / 3f).toInt()
        var row: LinearLayout? = null
        for ((i, item) in tools.withIndex()) {
            if (i % 3 == 0) {
                row = Ui.horizontal(c, Gravity.TOP)
                card.addView(row, LinearLayout.LayoutParams(Ui.MATCH, Ui.u(TOOL_H)).apply { topMargin = if (i == 0) Ui.u(6) else Ui.u(14) })
            }
            val tile = FrameLayout(c)
            tile.background = Ui.round(Ui.SURFACE2, T.CORNER_SHARP, Ui.STROKE, 1f)
            Knobs.rounded(tile, T.CORNER_SHARP)
            tile.isClickable = true
            tile.setOnClickListener { item.onClick() }
            val column = Ui.vertical(c, Gravity.CENTER)
            column.addView(Icon(c, item.icon, Ui.ACCENT), Ui.lp(Ui.u(30), Ui.u(30)))
            column.addView(Ui.text(c, item.title, 20f, Ui.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }, Ui.lp(t = 6))
            column.addView(Ui.text(c, item.hint, 20f, Ui.TEXT3).apply { gravity = Gravity.CENTER }, Ui.lp(t = 2))
            tile.addView(column, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
                marginStart = Ui.u(10); marginEnd = Ui.u(10)
            })
            row?.addView(tile, LinearLayout.LayoutParams(Ui.u(tileW), Ui.MATCH).apply {
                if (i % 3 != 2) rightMargin = Ui.u(12)
            })
        }
        val version = versionName()
        card.addView(Ui.text(c, tr("ToqueChef %s · protocole d'après le Monsieur Cuisine Developer SDK (licence MIT). " +
            "Projet indépendant, non affilié à Lidl ni à SilverCrest.", version), 18f, Ui.TEXT3).apply { setLineSpacing(0f, 1.1f) },
            Ui.lp(t = 18))
    }

    private data class Item(val title: String, val hint: String, val icon: Icon.Kind, val onClick: () -> Unit)

    private companion object {
        const val TOOL_H = 118
    }

    /** Mises à jour : son propre écran, pour que la page Outils n'ait jamais à défiler. */
    private fun buildUpdates(col: LinearLayout) {
        val card = w.section(c, col, tr("Mises à jour"), Icon.Kind.INFO)
        val text = Ui.text(c, "", 22f, Ui.TEXT2).apply { setLineSpacing(0f, 1.2f) }
        updText = text
        card.addView(text)
        val buttons = Ui.horizontal(c)
        updButtons = buttons
        card.addView(buttons, Ui.lp(t = 14))
        Updater.onInstallError = { msg -> updateFailed(msg) }
        renderUpdate()
    }

    private fun versionName(): String =
        try { a.packageManager.getPackageInfo(a.packageName, 0).versionName } catch (_: Exception) { "?" }

    // ------------------------------------------------------------------ machine : logique

    private fun renderModes() {
        val row = modeRow ?: return
        row.removeAllViews()
        for (m in Prefs.Mode.values()) {
            row.addView(Ui.toggleChip(c, when (m) {
                Prefs.Mode.DEMO -> tr("Démo")
                Prefs.Mode.TWIN -> tr("Jumeau (PC)")
                Prefs.Mode.HARDWARE -> tr("Machine réelle")
            }, mode == m) { mode = m; renderModes() }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        }
        twinBox?.visibility = if (mode == Prefs.Mode.TWIN) View.VISIBLE else View.GONE
        linkText?.text = when (mode) {
            Prefs.Mode.DEMO -> tr("Base moteur simulée : pour essayer l'appli sur n'importe quel appareil Android.")
            Prefs.Mode.TWIN -> tr("Jumeau numérique du SDK lancé sur un PC (tools/twin.py). Avec « adb reverse tcp:8765 tcp:8765 », gardez 127.0.0.1.")
            Prefs.Mode.HARDWARE -> tr("Pilote le vrai moteur par le port série. Exige le root. L'appli d'origine est coupée du moteur (réversible).")
        }
    }

    private fun applyMode() {
        if (a.snapshot.busy) {
            a.toast(tr("Arrêtez d'abord le programme en cours"), Ui.WARN)
            return
        }
        if (mode == Prefs.Mode.HARDWARE && a.prefs.mode != Prefs.Mode.HARDWARE) {
            a.confirm(
                tr("Piloter la vraie machine"),
                tr("ToqueChef va prendre le contrôle du moteur et de la chauffe à la place de l'appli d'origine.\n\n" +
                    "Premier essai : bol vide, couvercle fermé, à portée de l'interrupteur principal. " +
                    "Si quoi que ce soit semble anormal, coupez l'interrupteur."),
                tr("Continuer"), danger = true,
            ) { prepareHardware() }
            return
        }
        save()
    }

    private fun save() {
        a.prefs.mode = mode
        a.prefs.bootLaunch = true
        a.prefs.twinHost = host?.text?.toString()?.trim().orEmpty().ifEmpty { "127.0.0.1" }
        a.prefs.twinPort = port?.text?.toString()?.trim()?.toIntOrNull() ?: 8765
        a.machine.reconfigure { v -> if (v.ok) a.toast(tr("Mode : %s", mode.label), Ui.OK) else a.refusal(v) }
        a.refreshTitle()
    }

    private fun prepareHardware() {
        a.toast(tr("Vérifications…"))
        Thread {
            val problems = ArrayList<String>()
            if (!RootShell.available()) problems += tr("accès root refusé")
            val sync = LidlSync(a, a.prefs, a.app.recipes, a.app.log)
            if (problems.isEmpty() && sync.installed()) {
                if (sync.components().hardwareService != null && !sync.setVendorHardware(false))
                    problems += tr("impossible de couper l'appli d'origine du moteur")
                sync.forceStop()
            }
            view.post {
                if (problems.isNotEmpty()) {
                    a.confirm(tr("Machine réelle indisponible"), problems.joinToString("\n") { "• $it" }, "OK", tr("Fermer")) {}
                } else save()
            }
        }.start()
    }

    private fun restoreVendor() {
        if (a.snapshot.busy) {
            a.toast(tr("Arrêtez d'abord le programme en cours"), Ui.WARN)
            return
        }
        a.confirm(
            tr("Revenir à l'appli d'origine"),
            tr("ToqueChef libère le moteur, rend l'accès à l'appli Monsieur Cuisine d'origine et passe en mode Démo. " +
                "ToqueChef ne s'ouvrira plus au démarrage du robot."),
            tr("Revenir"),
        ) {
            a.machine.suspendPort { v ->
                if (!v.ok) {
                    a.refusal(v)
                    return@suspendPort
                }
                Thread {
                    // Le pont root doit rendre /dev/ttyMT0 avant l'appli stock.
                    if (!SerialBridge.stop(a)) {
                        view.post {
                            a.toast(tr("Impossible de libérer le port série : le moteur reste sur ToqueChef."), Ui.WARN)
                            a.machine.resumePort()
                        }
                        return@Thread
                    }
                    val sync = LidlSync(a, a.prefs, a.app.recipes, a.app.log)
                    val enabled = sync.setVendorHardware(true)
                    val launch = sync.components().launch
                    val failed = !enabled || launch == null
                    if (failed) SerialBridge.start(a)
                    view.post {
                        if (failed) {
                            a.toast(tr("Appli d'origine indisponible (root ?)"), Ui.WARN)
                            a.machine.resumePort()
                        } else {
                            a.prefs.mode = Prefs.Mode.DEMO
                            a.prefs.bootLaunch = false
                            a.machine.reconfigure { }
                            a.startActivity(launch!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }.start()
            }
        }
    }

    // ------------------------------------------------------------------ recettes : logique

    private fun sync(online: Boolean) {
        if (!online && a.prefs.mode != Prefs.Mode.HARDWARE) {
            a.toast(tr("Disponible une fois ToqueChef installé sur le robot (mode Machine réelle)"), Ui.WARN)
            return
        }
        val kind = if (online) SyncRunner.Kind.ONLINE else SyncRunner.Kind.IMPORT
        if (!a.app.sync.start(kind)) a.toast(tr("Une synchronisation est déjà en cours"), Ui.TEXT2)
        refreshSync()
    }

    /** Mise à jour de la ligne d'état ; elle tient compte d'une synchro lancée depuis un autre écran. */
    private fun refreshSync() {
        val runner = a.app.sync
        val running = runner.running != null
        stopRow?.visibility = if (running) View.VISIBLE else View.GONE
        if (running) {
            syncText?.text = runner.message
        } else {
            val last = a.prefs.lastSyncResult
            syncText?.text = (if (last.isEmpty()) tr("Jamais synchronisé") else tr("Dernière synchro le %s", last)) +
                "\n" + tr("%d recettes dans ToqueChef", a.app.recipes.count)
        }
        val done = runner.lastResult
        if (done != null && done !== announcedResult) {
            announcedResult = done
            a.toast(done.message, if (done.ok) Ui.OK else Ui.WARN)
        }
    }

    override fun onSyncChanged() {
        if (page == SettingsPage.RECIPES) refreshSync()
    }

    // ------------------------------------------------------------------ heure : logique

    private fun refreshTime(message: String? = null) {
        val zone = TimeSync.current()
        val how = if (a.prefs.timeZone == ZoneLookup.AUTO) tr("automatique") else tr("choisi à la main")
        timeText?.text = tr("Il est %s · fuseau %s (%s)", TimeSync.clock(), zone.replace('_', ' '), how) +
            (message?.let { "\n" + it } ?: "")
    }

    private fun setClock() {
        if (settingTime) return
        settingTime = true
        timeText?.text = tr("Réglage de l'heure…")
        Thread {
            val r = try {
                TimeSync(a, a.prefs, a.app.log).run()
            } catch (e: Exception) {
                TimeSync.Result(false, TimeSync.current(), e.message ?: e.toString())
            }
            a.runOnUiThread {
                settingTime = false
                refreshTime(if (r.ok) null else r.message)
                if (r.ok) a.toast(r.message, Ui.OK)
            }
        }.start()
    }

    // ------------------------------------------------------------------ mises à jour

    private fun renderUpdate() {
        val text = updText ?: return
        val buttons = updButtons ?: return
        val r = release
        val installed = tr("Version installée : %s", updater.installedVersion)
        text.setTextColor(if (upd == Upd.ERROR) Ui.WARN else if (upd == Upd.AVAILABLE) Ui.TEXT else Ui.TEXT2)
        text.text = when (upd) {
            Upd.IDLE -> installed + "\n" + tr("Les nouvelles versions sont publiées sur GitHub.")
            Upd.CHECKING -> installed + "\n" + tr("Recherche sur GitHub…")
            Upd.UP_TO_DATE -> installed + "\n" + tr("ToqueChef est à jour.")
            Upd.AVAILABLE -> installed + "\n" + tr("Nouvelle version disponible : %s", r?.version) + notes(r)
            Upd.DOWNLOADING -> tr("Téléchargement de la version %s… %d %%", r?.version, updPercent)
            Upd.INSTALLING -> tr("Installation de la version %s… ToqueChef va redémarrer.\n" +
                "Si Android demande une confirmation, touchez « Installer ».", r?.version)
            Upd.ERROR -> installed + "\n" + updMessage
        }
        buttons.removeAllViews()
        when (upd) {
            Upd.IDLE, Upd.UP_TO_DATE, Upd.ERROR ->
                buttons.addView(Ui.button(c, tr("Rechercher une mise à jour"), Ui.Style.PRIMARY, Icon.Kind.SYNC, height = 58) { checkUpdate() })
            Upd.AVAILABLE -> {
                buttons.addView(Ui.button(c, tr("Installer la version %s", r?.version), Ui.Style.PRIMARY, Icon.Kind.CHECK, height = 58) { installUpdate() },
                    Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
                buttons.addView(Ui.button(c, tr("Plus tard"), Ui.Style.GHOST, height = 58) { upd = Upd.IDLE; renderUpdate() })
            }
            else -> {}
        }
    }

    private fun notes(r: Release?): String {
        val text = r?.notes?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(4)?.joinToString("\n") ?: ""
        if (text.isEmpty()) return ""
        return "\n\n" + if (text.length > 280) text.substring(0, 280) + "…" else text
    }

    private fun checkUpdate() {
        if (upd == Upd.CHECKING || upd == Upd.DOWNLOADING || upd == Upd.INSTALLING) return
        upd = Upd.CHECKING
        renderUpdate()
        Thread {
            try {
                val r = updater.latest()
                view.post {
                    release = r
                    upd = if (updater.isNewer(r)) Upd.AVAILABLE else Upd.UP_TO_DATE
                    renderUpdate()
                    if (upd == Upd.AVAILABLE) installUpdate()
                }
            } catch (e: Updater.Failure) {
                view.post { upd = Upd.ERROR; updMessage = e.message ?: tr("Erreur"); renderUpdate() }
            } catch (e: Exception) {
                a.app.log.crash("maj", e)
                view.post { upd = Upd.ERROR; updMessage = tr("Erreur inattendue : %s", e.message); renderUpdate() }
            }
        }.start()
    }

    private fun installUpdate() {
        val r = release ?: return
        if (a.snapshot.busy) {
            a.toast(tr("Arrêtez d'abord le programme en cours"), Ui.WARN)
            return
        }
        a.confirm(
            tr("Version %s disponible", r.version),
            notes(r).trim().let { if (it.isEmpty()) "" else it + "\n\n" } +
                tr("ToqueChef va la télécharger depuis GitHub, l'installer puis redémarrer (environ une minute). " +
                    "Le moteur reste arrêté pendant l'opération."),
            tr("Installer"), tr("Plus tard"), icon = Icon.Kind.SYNC,
        ) {
            a.machine.suspendPort { v ->
                if (!v.ok) { a.refusal(v); return@suspendPort }
                upd = Upd.DOWNLOADING
                updPercent = 0
                renderUpdate()
                Thread {
                    try {
                        val file = updater.download(r) { p -> view.post { updPercent = p; renderUpdate() } }
                        view.post { upd = Upd.INSTALLING; renderUpdate() }
                        updater.install(file)
                    } catch (e: Updater.Failure) {
                        view.post { updateFailed(e.message ?: tr("Erreur")) }
                    } catch (e: Exception) {
                        a.app.log.crash("maj", e)
                        view.post { updateFailed(tr("Erreur inattendue : %s", e.message)) }
                    }
                }.start()
            }
        }
    }

    private fun updateFailed(message: String) {
        a.machine.resumePort()
        upd = Upd.ERROR
        updMessage = message
        renderUpdate()
        a.toast(message, Ui.WARN)
    }

    override fun onShow() {
        mode = a.prefs.mode
        if (page == SettingsPage.MACHINE) renderModes()
        if (page == SettingsPage.RECIPES) refreshSync()
        if (page == SettingsPage.CLOCK) refreshTime()
    }

    override fun onSnapshot(s: Snapshot) {
        val bowl = bowlText ?: return
        bowl.text = if (s.hasSample) tr("Capteur du bol en ce moment : %s. Vérifiez qu'il change quand vous retirez le bol avant d'activer cette option.",
            if (s.bowlDetected) tr("bol détecté") else tr("bol NON détecté")) else tr("Base non connectée")
    }
}
