package app.toquechef.machine

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.PowerManager
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import app.toquechef.Logbook
import app.toquechef.Prefs
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.machine.Accessory
import app.toquechef.core.machine.ControllerConfig
import app.toquechef.core.machine.FifoTransport
import app.toquechef.core.machine.JobState
import app.toquechef.core.machine.MachineEvent
import app.toquechef.core.machine.MachineLoop
import app.toquechef.core.machine.MonotonicClock
import app.toquechef.core.machine.RootSerialTransport
import app.toquechef.core.machine.SimBoard
import app.toquechef.core.machine.SimTransport
import app.toquechef.core.machine.Snapshot
import app.toquechef.core.machine.TcpTransport
import app.toquechef.core.machine.Transport
import app.toquechef.core.machine.Verdict
import java.io.File
import app.toquechef.core.protocol.Direction
import app.toquechef.ui.MainActivity

/**
 * Service de pilotage, dans son propre processus (« :machine ») : un plantage de l'interface
 * n'interrompt jamais un programme en cours, qui se termine et s'arrête normalement.
 */
class MachineService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val clients = ArrayList<Messenger>()
    private var loop: MachineLoop? = null
    private var sim: SimBoard? = null
    private var lastSent: Snapshot? = null
    private var lastSentAt = 0L
    private var lastNotified = ""
    private lateinit var prefs: Prefs
    private lateinit var log: Logbook

    private val messenger = Messenger(Handler(Looper.getMainLooper()) { msg ->
        try {
            handle(msg)
        } catch (t: Throwable) {
            log.write("machine", "message ${msg.what} en échec : $t")
        }
        true
    })

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        log = Logbook(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                // Marque le plantage : le service est relancé par Android (START_STICKY) et
                // ramènera l'interface, au lieu de laisser l'appli d'origine reprendre l'écran.
                prefs.crashAt = System.currentTimeMillis()
                loop?.emergencyStop()
                log.crash("machine", error)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
        startForeground(NOTIFICATION_ID, notification(tr("Base moteur"), tr("Démarrage…")))
        createLoop()
        maybeRelaunchAfterCrash()
        main.postDelayed(watch, 10_000)
    }

    /**
     * L'appli vient de mourir d'une exception non rattrapée : Android recrée ce service, mais rien
     * ne ramène l'interface — l'écran d'accueil (l'appli d'origine) reprend la main. On relance donc
     * ToqueChef, avec un plafond de trois relances par deux minutes pour ne pas boucler si elle
     * plante au démarrage.
     */
    private fun maybeRelaunchAfterCrash() {
        val now = System.currentTimeMillis()
        val crashed = prefs.crashAt
        if (crashed <= 0 || now - crashed !in 1..15_000L) return
        prefs.crashAt = 0
        // Plus de plafond définitif : ToqueChef est l'écran d'accueil, il doit revenir.
        if (now - prefs.relaunchAt > 120_000L) prefs.relaunchCount = 0
        prefs.relaunchAt = now
        prefs.relaunchCount += 1
        Handler(Looper.getMainLooper()).postDelayed({
            if (MainActivity.visible) return@postDelayed
            try {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                log.write("machine", "interface relancée après un plantage")
            } catch (t: Throwable) {
                log.write("machine", "relance impossible : $t")
            }
        }, 1_200)
    }

    private var watchAttempts = 0
    private var nextWatchAt = 0L

    /** Surveille le battement de l'interface : si elle meurt, ce processus-ci la relance. */
    private val watch = object : Runnable {
        override fun run() {
            try {
                checkUi()
            } catch (t: Throwable) {
                log.write("machine", "watchdog : $t")
            }
            main.postDelayed(this, 5_000)
        }
    }

    private fun checkUi() {
        val now = System.currentTimeMillis()
        val am = getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mainAlive = am.runningAppProcesses?.any { it.processName == packageName } == true
        val beat = java.io.File(filesDir, "ui.alive")
        val beatAt = if (beat.exists()) beat.lastModified() else 0L
        // Interface vivante et battement frais : rien à faire.
        if (mainAlive && beatAt > now - 20_000) {
            watchAttempts = 0
            return
        }
        // Processus absent, ou interface figée depuis plus de 20 s : on la ramène.
        if (mainAlive && beatAt == 0L) {
            // Démarrage en cours : on laisse une chance au premier battement.
            if (++watchAttempts <= 6) return
        }
        // Session avec l'appli d'origine : c'est elle qui doit être devant, pas ToqueChef.
        if (prefs.vendorSession) return
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!power.isInteractive) return
        if (now < nextWatchAt) return
        watchAttempts += 1
        nextWatchAt = now + when {
            watchAttempts <= 3 -> 0L
            watchAttempts <= 6 -> 10_000L
            else -> 60_000L
        }
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            log.write("machine", "interface relancée par le watchdog (battement périmé)")
        } catch (t: Throwable) {
            log.write("machine", "watchdog : relance impossible : $t")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        main.removeCallbacks(watch)
        loop?.shutdown()
        loop = null
        super.onDestroy()
    }

    private fun createLoop() {
        loop?.shutdown()
        prefs = Prefs(this) // relit le fichier écrit par l'interface
        val mode = prefs.mode
        sim = null
        val factory: () -> Transport = when (mode) {
            Prefs.Mode.DEMO -> {
                val board = SimBoard(MonotonicClock)
                sim = board
                ({ SimTransport(board) })
            }
            Prefs.Mode.TWIN -> {
                val host = prefs.twinHost
                val port = prefs.twinPort
                ({ TcpTransport(host, port) })
            }
            Prefs.Mode.HARDWARE -> {
                val appToSerial = File(filesDir, "serial.in")
                val serialToApp = File(filesDir, "serial.out")
                if (appToSerial.exists() && serialToApp.exists()) {
                    ({ FifoTransport(appToSerial, serialToApp) })
                } else {
                    val dev = prefs.serialDevice
                    val vendor = prefs.vendorPackage
                    ({ RootSerialTransport(dev, 4800, vendor) })
                }
            }
        }
        val l = MachineLoop(
            transportFactory = factory,
            config = ControllerConfig(requireBowl = prefs.requireBowl, hotRamp = prefs.hotRamp),
            onSnapshot = { s -> main.post { publish(s) } },
            onEvent = { e -> main.post { broadcastEvent(e) } },
            log = { line -> log.write("machine", line) },
            // Boucle bloquée et rien ne la débloque : le chien de garde a déjà envoyé des STOP ; on
            // abandonne le processus. Android relance le service (START_STICKY) et la nouvelle
            // boucle émet des trames STOP.
            onUnrecoverable = {
                log.write("machine", "boucle bloquée : le processus machine est abandonné pour repartir proprement")
                Process.killProcess(Process.myPid())
            },
        )
        loop = l
        l.start()
        log.write("machine", "boucle démarrée en mode ${mode.label}")
    }

    private fun publish(raw: Snapshot) {
        val s = raw.copy(linkError = loop?.lastOpenError.orEmpty())
        val now = System.currentTimeMillis()
        val prev = lastSent
        val changed = prev == null || prev.copy(sampleAgeMs = 0, txFrames = 0, rxFrames = 0, txHex = "") !=
            s.copy(sampleAgeMs = 0, txFrames = 0, rxFrames = 0, txHex = "")
        if (!changed && now - lastSentAt < 1_000) return
        lastSent = s
        lastSentAt = now
        val m = Message.obtain(null, Ipc.SNAPSHOT)
        m.data = Ipc.snapshotToBundle(s)
        send(m)
        updateNotification(s)
    }

    private fun updateNotification(s: Snapshot) {
        val text = when {
            s.hasFault -> tr("Alerte : %s", s.faultMessage)
            s.state == JobState.RUNNING -> tr("%s · reste %s", s.jobLabel, formatClock(s.remainingMs))
            s.state == JobState.PAUSED -> tr("%s en pause", s.jobLabel)
            else -> s.link.label + if (s.transportName.isNotEmpty()) " · ${s.transportName}" else ""
        }
        if (text == lastNotified) return
        lastNotified = text
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification(tr("Base moteur"), text))
    }

    private fun broadcastEvent(e: MachineEvent) {
        val m = Message.obtain(null, Ipc.EVENT)
        m.data = Bundle().apply {
            putString("type", e.type.name)
            putString("message", e.message)
        }
        send(m)
        log.write("évènement", "${e.type} ${e.message}")
    }

    private fun send(template: Message) {
        val dead = ArrayList<Messenger>()
        for (c in clients) {
            try {
                val m = Message.obtain(template)
                c.send(m)
            } catch (_: RemoteException) {
                dead += c
            }
        }
        clients.removeAll(dead)
        template.recycle()
    }

    private fun reply(to: Messenger?, id: Int, v: Verdict) {
        if (to == null) return
        val m = Message.obtain(null, Ipc.REPLY, id, 0)
        m.data = Ipc.verdictToBundle(v)
        try {
            to.send(m)
        } catch (_: RemoteException) {
        }
    }

    private fun handle(msg: Message) {
        val l = loop ?: return
        val to = msg.replyTo
        val id = msg.arg1
        val data = msg.data
        data.getString(Ipc.LANG)?.let { if (it != I18n.code) I18n.select(it) }
        when (msg.what) {
            Ipc.REGISTER -> {
                if (to != null && clients.none { it.binder == to.binder }) clients += to
                lastSent = null
            }
            Ipc.UNREGISTER -> clients.removeAll { it.binder == to?.binder }
            Ipc.START_JOB -> {
                val spec = Ipc.bundleToJob(data)
                if (spec == null) reply(to, id, Verdict.refuse("ipc", tr("Programme illisible")))
                else l.post { c -> reply(to, id, c.startJob(spec)) }
            }
            Ipc.PAUSE -> l.post { c -> reply(to, id, c.pause()) }
            Ipc.RESUME -> {
                val hot = data.getBoolean("hot")
                l.post { c -> reply(to, id, c.resume(hot)) }
            }
            Ipc.STOP -> l.post { c -> reply(to, id, c.stop()) }
            Ipc.CLEAR -> l.post { c -> c.clearFinished(); reply(to, id, Verdict.OK) }
            Ipc.ADJUST -> {
                val speed = if (data.containsKey("speed")) data.getInt("speed") else null
                val temp = if (data.containsKey("temp")) data.getInt("temp") else null
                val dir = if (data.containsKey("reverse"))
                    (if (data.getBoolean("reverse")) Direction.COUNTER_CLOCKWISE else Direction.CLOCKWISE) else null
                val total = if (data.containsKey("totalMs")) data.getLong("totalMs") else null
                val hot = data.getBoolean("hot")
                l.post { c -> reply(to, id, c.adjust(speed, temp, dir, total, hot)) }
            }
            Ipc.TURBO_DOWN -> {
                val acc = try { Accessory.valueOf(data.getString("accessory") ?: "") } catch (_: Exception) { Accessory.BLADE }
                l.post { c -> reply(to, id, c.turboPress(acc)) }
            }
            Ipc.TURBO_UP -> l.post { c -> c.turboRelease() }
            Ipc.TARE -> l.post { c -> c.tare() }
            Ipc.ACK_FAULT -> l.post { c -> reply(to, id, c.acknowledgeFault()) }
            Ipc.RECONFIGURE -> Thread {
                val busy = try { l.call { it.busy } } catch (_: Exception) { true }
                main.post {
                    if (busy) reply(to, id, Verdict.refuse("busy", tr("Impossible pendant un programme")))
                    else {
                        createLoop()
                        reply(to, id, Verdict.OK)
                    }
                }
            }.start()
            Ipc.SUSPEND_PORT -> Thread {
                val ok = try { l.suspendPort() } catch (_: Exception) { false }
                reply(to, id, if (ok) Verdict.OK else Verdict.refuse("busy", tr("Arrêtez d'abord le programme en cours")))
            }.start()
            Ipc.RESUME_PORT -> {
                l.resumePort()
                reply(to, id, Verdict.OK)
            }
            Ipc.SIM -> {
                val b = sim
                if (b != null) {
                    if (data.containsKey("lid")) b.lidOpen = data.getBoolean("lid")
                    if (data.containsKey("error")) b.errorCode = data.getInt("error")
                    if (data.containsKey("weight")) b.contentWeightG = data.getInt("weight")
                }
            }
        }
    }

    private fun notification(title: String, text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) {
            ensureChannel()
            Notification.Builder::class.java.getConstructor(Context::class.java, String::class.java).newInstance(this, CHANNEL)
        } else Notification.Builder(this)
        return b.setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    /** Canal de notification (Android 8+), créé par réflexion pour rester compatible Android 6. */
    private fun ensureChannel() {
        try {
            val cls = Class.forName("android.app.NotificationChannel")
            val channel = cls.getConstructor(String::class.java, CharSequence::class.java, Int::class.javaPrimitiveType)
                .newInstance(CHANNEL, tr("Base moteur"), 2)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE)
            nm.javaClass.getMethod("createNotificationChannel", cls).invoke(nm, channel)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 7
        private const val CHANNEL = "machine"

        fun formatClock(ms: Long): String {
            val s = (ms + 999) / 1000
            // Locale.ROOT : des chiffres d'horloge, pas un texte à localiser.
            return if (s >= 3600) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
            else String.format(java.util.Locale.ROOT, "%02d:%02d", s / 60, s % 60)
        }
    }
}
