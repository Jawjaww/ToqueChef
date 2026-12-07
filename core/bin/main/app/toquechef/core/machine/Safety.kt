package app.toquechef.core.machine

import app.toquechef.core.i18n.tr
import app.toquechef.core.i18n.trKey
import app.toquechef.core.protocol.Direction
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.protocol.Operation

/** Accessoire monté dans le bol : il limite la vitesse autorisée. */
enum class Accessory(private val fr: String, val maxSpeed: Int) {
    BLADE(trKey("Lame"), 10),
    WHISK(trKey("Fouet"), 4),
    /** Trancheuse-râpe : pilotée par le moteur du MC2, vitesse recommandée 5. */
    FOOD_PROCESSOR(trKey("Trancheuse-râpe"), 5);

    val label: String get() = tr(fr)
}

/** Réglage machine transmis à la base pendant une phase. */
data class Setting(
    val operation: Operation,
    val speed: Int,
    val temperatureLevel: Int,
    val direction: Direction,
) {
    val heated: Boolean get() = temperatureLevel > 0
    val temperatureC: Int get() = Mcc.celsiusForLevel(temperatureLevel)
    val isRest: Boolean get() = operation == Operation.STOP

    companion object {
        val STOP = Setting(Operation.STOP, 0, 0, Direction.CLOCKWISE)
        fun rest(direction: Direction = Direction.CLOCKWISE) = Setting(Operation.STOP, 0, 0, direction)
    }
}

enum class JobKind(private val fr: String) {
    MANUAL(trKey("Cuisson manuelle")),
    KNEAD(trKey("Pétrir")),
    STEAM(trKey("Vapeur")),
    TOAST(trKey("Rissoler")),
    REST(trKey("Repos")),
    TURBO(trKey("Turbo"));

    val label: String get() = tr(fr)
}

data class Phase(val setting: Setting, val durationMs: Long)

/**
 * Brassage du programme Sauté (opération TOAST).
 *
 * La lame tourne toujours lentement et en sens inverse : c'est ce qui évite de déchiqueter.
 * Reste à choisir si elle tourne, et comment.
 */
enum class StirMode {
    /** Lame arrêtée : on remue à la main, rien n'est brassé. */
    OFF,
    /** 5 s à vitesse 1 puis 30 s à l'arrêt : le réglage d'origine, qui n'attache pas. */
    PULSES,
    /** Vitesse 1 continue en sens inverse, pour les préparations qui n'attachent pas. */
    SLOW,
}

/**
 * Description complète d'un travail à exécuter. Les phases sont rejouées en boucle si
 * [cyclic] jusqu'à [totalMs], sinon enchaînées une seule fois.
 */
data class JobSpec(
    val kind: JobKind,
    val label: String,
    val phases: List<Phase>,
    val totalMs: Long,
    val cyclic: Boolean,
    val accessory: Accessory = Accessory.BLADE,
    val hotBlendConfirmed: Boolean = false,
    /** Fermentation Yaourt : durée longue et chauffe sans brassage. */
    val ferment: Boolean = false,
    /**
     * Chauffe lame à l'arrêt (vitesse 0 avec une température) : autorisé à petite température,
     * en sens normal seulement, et la chaleur n'étant pas brassée, plafonné par
     * [Limits.MAX_TEMP_LEVEL_NO_STIR]. Voir [SafetyPolicy.checkSetting].
     */
    val noStir: Boolean = false,
)

/** Raison précise d'un refus, affichable telle quelle. */
data class Violation(val code: String, val message: String)

object Limits {
    const val MAX_SPEED_HEATED = 3
    const val MAX_SPEED_REVERSE = 3
    const val MAX_SPEED_KNEAD = 4
    /** Niveau 17 = 120 °C : sans mélange, la chaleur n'est pas répartie, on ne monte pas plus haut. */
    const val MAX_TEMP_LEVEL_NO_STIR = 17
    const val HOT_C = 60
    const val MAX_MS_HIGH_SPEED = 15 * 60_000L    // vitesse > 6
    const val MAX_MS_DEFAULT = 99 * 60_000L
    const val MAX_MS_KNEAD = 120_000L
    const val MAX_MS_TOAST = 840_000L
    const val MAX_MS_TURBO_PRESS = 20_000L
    const val MAX_MS_FERMENT = 12 * 3600_000L
    const val MAX_C_FERMENT = 45
    const val MIN_MS = 1_000L
}

/**
 * Règles de sécurité. Reprend toutes les limites de l'appli d'origine (vitesse en chauffe,
 * sens inverse, durées, Turbo) et en ajoute : accessoire fouet, confirmation de mixage
 * chaud, températures uniquement issues de la table d'origine.
 */
object SafetyPolicy {

    fun checkSetting(
        setting: Setting,
        kind: JobKind,
        accessory: Accessory,
        actualTemperatureC: Int?,
        hotBlendConfirmed: Boolean,
        allowNoStir: Boolean = false,
    ): List<Violation> {
        val v = ArrayList<Violation>(2)
        if (setting.speed !in 0..10) v += Violation("speed_range", tr("Vitesse hors plage (0 à 10)"))
        if (setting.temperatureLevel !in 0..19) v += Violation("temp_range", tr("Température hors table"))
        if (v.isNotEmpty()) return v
        if (setting.isRest) return v

        val expectedOp = when (kind) {
            // Vitesse 0 avec une température : la base chauffe par l'opération Vapeur (voir
            // Programs.manualOperation), sinon par l'opération standard.
            JobKind.MANUAL -> Programs.manualOperation(setting.speed, setting.temperatureLevel)
            JobKind.KNEAD -> Operation.KNEAD
            JobKind.STEAM -> Operation.STEAM
            JobKind.TOAST -> Operation.TOAST
            JobKind.TURBO -> Operation.TURBO
            JobKind.REST -> Operation.STOP
        }
        if (setting.operation != expectedOp) v += Violation("operation", tr("Opération incohérente avec le programme"))

        when (kind) {
            JobKind.MANUAL -> {
                if (setting.speed < 1 && !(allowNoStir && setting.heated))
                    v += Violation("speed_min", tr("Vitesse minimale : 1"))
                // Chauffer sans brasser (lame à l'arrêt) : la chaleur n'est pas répartie, on plafonne et on
                // garde le sens normal. Règle inactive tant que le mode n'est pas exposé (allowNoStir).
                if (setting.speed == 0 && setting.temperatureLevel > Limits.MAX_TEMP_LEVEL_NO_STIR)
                    v += Violation("no_stir_temp", tr("Sans mélange, %d °C maximum", Mcc.celsiusForLevel(Limits.MAX_TEMP_LEVEL_NO_STIR)))
                if (setting.speed == 0 && setting.direction != Direction.CLOCKWISE)
                    v += Violation("no_stir_dir", tr("Sans mélange : sens normal uniquement"))
                if (setting.heated && setting.speed > Limits.MAX_SPEED_HEATED)
                    v += Violation("heated_speed", tr("En chauffe, vitesse %d maximum", Limits.MAX_SPEED_HEATED))
                if (setting.direction == Direction.COUNTER_CLOCKWISE && setting.speed > Limits.MAX_SPEED_REVERSE)
                    v += Violation("reverse_speed", tr("En sens inverse, vitesse %d maximum", Limits.MAX_SPEED_REVERSE))
            }
            JobKind.KNEAD -> {
                if (setting.speed > Limits.MAX_SPEED_KNEAD) v += Violation("knead_speed", tr("Pétrissage : vitesse 4 maximum"))
                if (setting.heated) v += Violation("knead_heat", tr("Pas de chauffe en pétrissage"))
            }
            JobKind.TOAST -> {
                if (setting.speed > 1) v += Violation("toast_speed", tr("Rissoler : vitesse 1 maximum"))
                if (setting.direction != Direction.COUNTER_CLOCKWISE) v += Violation("toast_dir", tr("Rissoler se fait en sens inverse"))
            }
            JobKind.STEAM -> {
                if (setting.speed > 1) v += Violation("steam_speed", tr("Vapeur : vitesse 1 maximum"))
            }
            JobKind.REST -> Unit
            JobKind.TURBO -> {
                if (setting.speed != 10) v += Violation("turbo_speed", tr("Turbo = vitesse 10"))
                if (setting.heated) v += Violation("turbo_heat", tr("Turbo sans chauffe uniquement"))
                if (setting.direction != Direction.CLOCKWISE) v += Violation("turbo_dir", tr("Turbo en sens normal uniquement"))
                if (actualTemperatureC != null && actualTemperatureC >= Limits.HOT_C)
                    v += Violation("turbo_hot", tr("Turbo interdit : contenu à %d °C (≥ %d °C)", actualTemperatureC, Limits.HOT_C))
            }
        }
        if (setting.speed > accessory.maxSpeed)
            v += Violation("accessory_speed", tr("%s : vitesse %d maximum", accessory.label, accessory.maxSpeed))
        if (accessory == Accessory.WHISK && kind == JobKind.TURBO)
            v += Violation("accessory_turbo", tr("Pas de Turbo avec le fouet"))
        if (kind != JobKind.TURBO && actualTemperatureC != null && actualTemperatureC >= Limits.HOT_C &&
            setting.speed >= 4 && !hotBlendConfirmed
        ) v += Violation(HOT_BLEND, tr("Contenu chaud (%d °C) : confirmez le mixage à vitesse %d", actualTemperatureC, setting.speed))
        return v
    }

    /** Durée maximale autorisée pour un travail, d'après son réglage le plus rapide. */
    fun maxDurationMs(spec: JobSpec): Long {
        if (spec.ferment) return Limits.MAX_MS_FERMENT
        val fastest = spec.phases.maxOfOrNull { it.setting.speed } ?: 0
        val base = if (fastest > 6) Limits.MAX_MS_HIGH_SPEED else Limits.MAX_MS_DEFAULT
        return when (spec.kind) {
            JobKind.KNEAD -> minOf(base, Limits.MAX_MS_KNEAD)
            JobKind.TOAST -> minOf(base, Limits.MAX_MS_TOAST)
            JobKind.TURBO -> Limits.MAX_MS_TURBO_PRESS
            else -> base
        }
    }

    fun checkJob(spec: JobSpec, actualTemperatureC: Int?): List<Violation> {
        val v = ArrayList<Violation>()
        if (spec.phases.isEmpty()) v += Violation("no_phase", tr("Programme vide"))
        if (spec.kind != JobKind.REST && spec.phases.all { it.setting.isRest })
            v += Violation("only_rest", tr("Aucune phase active"))
        if (spec.totalMs < Limits.MIN_MS) v += Violation("too_short", tr("Durée trop courte"))
        if (spec.ferment) {
            if (spec.phases.size != 1) v += Violation("ferment_phases", tr("Fermentation : une seule phase"))
            val s = spec.phases.firstOrNull()?.setting
            if (s != null && (s.speed != 0 || !s.heated || s.temperatureC > Limits.MAX_C_FERMENT)) {
                v += Violation("ferment", tr("Fermentation : lame arrêtée, %d °C maximum", Limits.MAX_C_FERMENT))
            }
        }
        val max = maxDurationMs(spec)
        if (spec.totalMs > max) v += Violation("too_long", tr("Durée maximale : %s", formatDuration(max)))
        for (p in spec.phases) {
            if (p.durationMs <= 0) v += Violation("phase_duration", tr("Phase de durée nulle"))
            for (x in checkSetting(p.setting, spec.kind, spec.accessory, actualTemperatureC, spec.hotBlendConfirmed,
                    allowNoStir = spec.ferment || spec.noStir))
                if (v.none { it.code == x.code }) v += x
        }
        return v
    }

    const val HOT_BLEND = "hot_blend"

    fun formatDuration(ms: Long): String {
        val s = ms / 1000
        return when {
            s < 60 -> "${s} s"
            s % 60 == 0L -> "${s / 60} min"
            else -> "${s / 60} min ${s % 60} s"
        }
    }
}

/** Programmes prédéfinis, repris de l'appli d'origine (valeurs du build 292). */
object Programs {
    private val CCW = Direction.COUNTER_CLOCKWISE
    private val CW = Direction.CLOCKWISE

    /**
     * Opération d'un réglage manuel. Sans mélange (vitesse 0 avec une température), la base chauffe
     * par l'opération Vapeur, comme le programme Vapeur : l'opération standard refuse la lame à
     * l'arrêt. Voir [Programs.manual].
     */
    fun manualOperation(speed: Int, temperatureLevel: Int): Operation =
        if (speed == 0 && temperatureLevel > 0) Operation.STEAM else Operation.STANDARD

    /** Sens envoyé à la base pour un réglage manuel : sans mélange, toujours le sens normal, comme en Vapeur. */
    fun manualDirection(speed: Int, direction: Direction): Direction = if (speed == 0) CW else direction

    fun manual(
        speed: Int, temperatureLevel: Int, direction: Direction, durationMs: Long,
        accessory: Accessory = Accessory.BLADE, hotBlendConfirmed: Boolean = false, label: String = JobKind.MANUAL.label,
    ) = JobSpec(
        kind = JobKind.MANUAL,
        label = label,
        phases = listOf(Phase(Setting(manualOperation(speed, temperatureLevel), speed, temperatureLevel,
            manualDirection(speed, direction)), durationMs)),
        totalMs = durationMs,
        cyclic = false,
        accessory = accessory,
        hotBlendConfirmed = hotBlendConfirmed,
        noStir = speed == 0 && temperatureLevel > 0,
    )

    /**
     * Pétrir : 15 s inverse, repos, puis sens normal. La vitesse dépend de la pâte — une pâte
     * liquide se travaille plus doucement qu'une pâte à pain. 45 s par défaut, 2 min max.
     */
    fun knead(durationMs: Long = 45_000L, speed: Int = 4) = JobSpec(
        kind = JobKind.KNEAD,
        label = JobKind.KNEAD.label,
        phases = listOf(
            Phase(Setting(Operation.KNEAD, speed, 0, CCW), 15_000L),
            Phase(Setting.rest(CCW), 1_000L),
            Phase(Setting(Operation.KNEAD, speed, 0, CW), 104_000L),
        ),
        totalMs = durationMs,
        cyclic = true,
    )

    /**
     * Vapeur à 120 °C. Vitesse 0 : la lame ne tourne pas (l'appli d'origine la faisait parfois
     * tourner en vapeur, ce que beaucoup d'utilisateurs signalent).
     */
    fun steam(durationMs: Long = 20 * 60_000L) = JobSpec(
        kind = JobKind.STEAM,
        label = JobKind.STEAM.label,
        phases = listOf(Phase(Setting(Operation.STEAM, 0, 17, CW), durationMs)),
        totalMs = durationMs,
        cyclic = false,
    )

    /** Rissoler : 130 °C, sens inverse. Le brassage se choisit : impulsions (défaut), continu ou arrêté. */
    fun toast(durationMs: Long = 420_000L, stir: StirMode = StirMode.PULSES): JobSpec = when (stir) {
        StirMode.OFF -> JobSpec(
            kind = JobKind.TOAST,
            label = JobKind.TOAST.label,
            phases = listOf(Phase(Setting(Operation.TOAST, 0, 19, CCW), durationMs)),
            totalMs = durationMs,
            cyclic = false,
        )
        StirMode.SLOW -> JobSpec(
            kind = JobKind.TOAST,
            label = JobKind.TOAST.label,
            phases = listOf(Phase(Setting(Operation.TOAST, 1, 19, CCW), durationMs)),
            totalMs = durationMs,
            cyclic = false,
        )
        StirMode.PULSES -> JobSpec(
            kind = JobKind.TOAST,
            label = JobKind.TOAST.label,
            phases = listOf(
                Phase(Setting(Operation.TOAST, 1, 19, CCW), 5_000L),
                Phase(Setting(Operation.TOAST, 0, 19, CCW), 30_000L),
            ),
            totalMs = durationMs,
            cyclic = true,
        )
    }

    /**
     * Repos : la machine est à l'arrêt (moteur et chauffe coupés), le minuteur continue. Sert de
     * phase finale à une cuisson par absorption, où l'on n'ouvre pas le couvercle.
     */
    /** Yaourt Connect : 37 ou 45 °C, sans brassage, 6 à 12 h. */
    fun yogurt(durationMs: Long = 8 * 3600_000L, tempC: Int = 37) =
        // Chauffe sans mélange : même chemin que la cuisson manuelle lame à l'arrêt (opération vapeur).
        manual(0, Mcc.levelAtMost(tempC), CW, durationMs, label = tr("Yaourt")).copy(ferment = true)

    fun rest(durationMs: Long = 10 * 60_000L) = JobSpec(
        kind = JobKind.REST,
        label = tr("Repos"),
        phases = listOf(Phase(Setting.rest(CW), durationMs)),
        totalMs = durationMs,
        cyclic = false,
    )

    fun turboSetting() = Setting(Operation.TURBO, 10, 0, CW)
}
