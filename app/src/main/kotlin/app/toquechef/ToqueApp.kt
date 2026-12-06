package app.toquechef

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process
import app.toquechef.core.i18n.I18n
import app.toquechef.machine.MachineClient
import app.toquechef.recipes.RecipeRepo
import app.toquechef.recipes.Reviews
import app.toquechef.recipes.SyncRunner
import app.toquechef.ui.MainActivity
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

class ToqueChefApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var log: Logbook
        private set
    val machine: MachineClient by lazy { MachineClient(this) }
    val recipes: RecipeRepo by lazy { RecipeRepo(this) }
    val reviews: Reviews by lazy { Reviews(this) }
    val timers: KitchenTimers by lazy { KitchenTimers(this) }
    /** La synchronisation des recettes, suivie depuis n'importe quel écran. */
    val sync: SyncRunner by lazy { SyncRunner(this, prefs, recipes, log) }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        log = Logbook(this)
        LanguageFiles.install(this, log)
        I18n.select(I18n.resolve(prefs.language, Locale.getDefault().language).code)
        if (!isMainProcess()) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                log.crash("interface", error)
                val now = System.currentTimeMillis()
                val recent = now - prefs.lastCrashMs < 10_000
                prefs.lastCrashMs = now
                if (recent) throw error // évite une boucle de relances
                // Relance discrète de l'interface ; le processus machine, lui, continue.
                val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val pi = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE)
                (getSystemService(Context.ALARM_SERVICE) as AlarmManager).set(AlarmManager.RTC, System.currentTimeMillis() + 800, pi)
                Process.killProcess(Process.myPid())
                System.exit(10)
            } catch (_: Throwable) {
                previous?.uncaughtException(thread, error)
            }
        }
        // Racines récentes absentes d'Android 6 (voir ExtraRoots) : sans elles, le téléchargement
        // d'une mise à jour depuis GitHub échoue sur « Trust anchor for certification path not found ».
        try {
            HttpsURLConnection.setDefaultSSLSocketFactory(ExtraRoots.socketFactory(this))
        } catch (e: Throwable) {
            log.crash("réseau", e)
        }
        log.write("interface", "démarrage")
        // Pas de synchronisation root automatique au lancement : sur ce robot, Magisk
        // affiche un prompt au boot et le refuse. L'heure réseau Android suffit ; le
        // réglage manuel reste dans Réglages › Date et heure.
        // TimeSync.start(this, prefs, log)
    }

    private fun isMainProcess(): Boolean {
        val pid = Process.myPid()
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val name = am.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName ?: return true
        return name == packageName
    }

    companion object {
        fun of(c: Context): ToqueChefApp = c.applicationContext as ToqueChefApp
    }
}
