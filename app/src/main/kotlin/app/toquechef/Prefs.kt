package app.toquechef

import android.content.Context
import android.content.SharedPreferences
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.i18n.trKey

/**
 * Réglages persistants, lisibles par les deux processus (interface et machine).
 * Écriture synchrone (commit) : le processus machine relit le fichier juste après.
 */
// commit() partout, volontairement (voir l'en-tête) : ApplySharedPref préfère apply(), asynchrone.
@Suppress("ApplySharedPref")
class Prefs(context: Context) {
    @Suppress("DEPRECATION")
    private val p: SharedPreferences = context.getSharedPreferences("toquechef", Context.MODE_MULTI_PROCESS)

    enum class Mode(val key: String, private val fr: String) {
        DEMO("demo", trKey("Démo (base simulée)")),
        TWIN("twin", trKey("Jumeau numérique (PC)")),
        HARDWARE("hardware", trKey("Machine réelle"));

        val label: String get() = tr(fr)

        companion object {
            fun of(k: String?) = values().firstOrNull { it.key == k } ?: DEMO
        }
    }

    /** Nombre de personnes du dernier programme : la plupart du temps, il ne change pas. */
    var people: Int
        get() = p.getInt("people", 3).coerceIn(1, 8)
        set(v) {
            p.edit().putInt("people", v.coerceIn(1, 8)).commit()
        }

    var mode: Mode
        get() = Mode.of(p.getString("mode", null))
        set(v) {
            p.edit().putString("mode", v.key).commit()
        }

    /** Langue de l'interface : « auto » (celle du système), « fr » ou « en ». */
    var language: String
        get() = p.getString("language", I18n.AUTO) ?: I18n.AUTO
        set(v) {
            p.edit().putString("language", v).commit()
        }

    var twinHost: String
        get() = p.getString("twinHost", "127.0.0.1") ?: "127.0.0.1"
        set(v) {
            p.edit().putString("twinHost", v).commit()
        }

    var twinPort: Int
        get() = p.getInt("twinPort", 8765)
        set(v) {
            p.edit().putInt("twinPort", v).commit()
        }

    var serialDevice: String
        get() = p.getString("serialDevice", "/dev/ttyMT0") ?: "/dev/ttyMT0"
        set(v) {
            p.edit().putString("serialDevice", v).commit()
        }

    var vendorPackage: String
        get() = p.getString("vendorPackage", "de.silpion.mc2") ?: "de.silpion.mc2"
        set(v) {
            p.edit().putString("vendorPackage", v).commit()
        }

    var requireBowl: Boolean
        get() = p.getBoolean("requireBowl", false)
        set(v) {
            p.edit().putBoolean("requireBowl", v).commit()
        }

    /** Montée progressive de la vitesse quand le contenu est chaud (≥ 60 °C). */
    var hotRamp: Boolean
        get() = p.getBoolean("hotRamp", true)
        set(v) {
            p.edit().putBoolean("hotRamp", v).commit()
        }

    /** Recettes : enchaîner sans appui les étapes machine qui se suivent sans geste à faire. */
    var chainSteps: Boolean
        get() = p.getBoolean("chainSteps", true)
        set(v) {
            p.edit().putBoolean("chainSteps", v).commit()
        }

    var sound: Boolean
        get() = p.getBoolean("sound", true)
        set(v) {
            p.edit().putBoolean("sound", v).commit()
        }

    /** Fuseau horaire : « auto » (d'après la connexion Internet) ou un identifiant IANA choisi à la main. */
    var timeZone: String
        get() = p.getString("timeZone", "auto") ?: "auto"
        set(v) {
            p.edit().putString("timeZone", v).commit()
        }

    /** Dernier fuseau appliqué avec succès (affiché dans les réglages). */
    var lastZone: String
        get() = p.getString("lastZone", "") ?: ""
        set(v) {
            p.edit().putString("lastZone", v).commit()
        }

    /** Programmes masqués de l'écran Programmes (clés de [app.toquechef.ui.screens.Programme]). */
    var hiddenPrograms: Set<String>
        get() = p.getStringSet("hiddenPrograms", emptySet())?.toHashSet() ?: HashSet()
        set(v) {
            p.edit().putStringSet("hiddenPrograms", HashSet(v)).commit()
        }

    /** Veille de l'écran : minutes sans toucher à rien avant de baisser la lumière (0 : jamais). */
    var standbyMinutes: Int
        get() = p.getInt("standbyMinutes", 10)
        set(v) {
            p.edit().putInt("standbyMinutes", v.coerceIn(0, 120)).commit()
        }

    /** Ordre de la liste des recettes : « alpha », « recent », « rated ». */
    var recipeSort: String
        get() = p.getString("recipeSort", "alpha") ?: "alpha"
        set(v) {
            p.edit().putString("recipeSort", v).commit()
        }

    var autoSync: Boolean
        get() = p.getBoolean("autoSync", true)
        set(v) {
            p.edit().putBoolean("autoSync", v).commit()
        }

    /** Cible d'interprétation des recettes : Connect MC2 ou Smart MC3. */
    var deviceTarget: app.toquechef.core.robot.DeviceTarget
        get() = runCatching {
            app.toquechef.core.robot.DeviceTarget.valueOf(p.getString("deviceTarget", "MC2") ?: "MC2")
        }.getOrDefault(app.toquechef.core.robot.DeviceTarget.MC2)
        set(v) {
            p.edit().putString("deviceTarget", v.name).commit()
        }

    /** Ajoute les recettes communautaires du site aux recettes officielles. */
    var onlineCommunity: Boolean
        get() = p.getBoolean("onlineCommunity", false)
        set(v) {
            p.edit().putBoolean("onlineCommunity", v).commit()
        }

    var lastSyncMs: Long
        get() = p.getLong("lastSyncMs", 0)
        set(v) {
            p.edit().putLong("lastSyncMs", v).commit()
        }

    var lastSyncResult: String
        get() = p.getString("lastSyncResult", "") ?: ""
        set(v) {
            p.edit().putString("lastSyncResult", v).commit()
        }

    /**
     * Heure du dernier plantage non rattrapé (0 : aucun). Le service machine, relancé par Android
     * après la mort du processus, s'en sert pour ramener l'interface au lieu de laisser l'écran
     * d'accueil (l'appli d'origine) reprendre la main.
     */
    /** Version du format des photos téléchargées (2 = sans User-Agent, images réelles). */
    var photoFormat: Int
        get() = p.getInt("photoFormat", 3)
        set(v) {
            p.edit().putInt("photoFormat", v).commit()
        }

    /** Version de la règle de dédoublonnage (2 = MC2 conservée + recettes communautaires). */
    var dedupeRule: Int
        get() = p.getInt("dedupeRule", 0)
        set(v) {
            p.edit().putInt("dedupeRule", v).commit()
        }

    var crashAt: Long
        get() = p.getLong("crashAt", 0)
        set(v) {
            p.edit().putLong("crashAt", v).commit()
        }

    /** Heure de la dernière relance après plantage, et nombre de relances récentes (anti-boucle). */
    var relaunchAt: Long
        get() = p.getLong("relaunchAt", 0)
        set(v) {
            p.edit().putLong("relaunchAt", v).commit()
        }

    var relaunchCount: Int
        get() = p.getInt("relaunchCount", 0)
        set(v) {
            p.edit().putInt("relaunchCount", v).commit()
        }

    var vendorSession: Boolean
        get() = p.getBoolean("vendorSession", false)
        set(v) {
            p.edit().putBoolean("vendorSession", v).commit()
        }

    /** Bouton « Retour à ToqueChef » à afficher : ToqueChef a ouvert une autre appli (robot sans bouton Accueil). */
    var returnBubble: Boolean
        get() = p.getBoolean("returnBubble", false)
        set(v) {
            p.edit().putBoolean("returnBubble", v).commit()
        }

    /** Ouvrir ToqueChef au démarrage du robot (désactivé par « Revenir à l'appli d'origine »). */
    var bootLaunch: Boolean
        get() = p.getBoolean("bootLaunch", true)
        set(v) {
            p.edit().putBoolean("bootLaunch", v).commit()
        }

    var knobLeft: Int
        get() = p.getInt("knobLeft", -1)
        set(v) {
            p.edit().putInt("knobLeft", v).commit()
        }

    var knobRight: Int
        get() = p.getInt("knobRight", -1)
        set(v) {
            p.edit().putInt("knobRight", v).commit()
        }

    var knobPress: Int
        get() = p.getInt("knobPress", -1)
        set(v) {
            p.edit().putInt("knobPress", v).commit()
        }

    /** Identifiant Android du périphérique physique ayant fourni les touches de la molette. */
    var knobDeviceId: Int
        get() = p.getInt("knobDeviceId", -1)
        set(v) {
            p.edit().putInt("knobDeviceId", v).commit()
        }

    var lastCrashMs: Long
        get() = p.getLong("lastCrashMs", 0)
        set(v) {
            p.edit().putLong("lastCrashMs", v).commit()
        }

    var welcomeDone: Boolean
        get() = p.getBoolean("welcomeDone", false)
        set(v) {
            p.edit().putBoolean("welcomeDone", v).commit()
        }

    var builtinVersion: Int
        get() = p.getInt("builtinVersion", 0)
        set(v) {
            p.edit().putInt("builtinVersion", v).commit()
        }

    /** Recette guidée en cours (id + étape), pour reprendre après un redémarrage. */
    var guidedRecipe: String
        get() = p.getString("guidedRecipe", "") ?: ""
        set(v) {
            p.edit().putString("guidedRecipe", v).commit()
        }

    var guidedStep: Int
        get() = p.getInt("guidedStep", 0)
        set(v) {
            p.edit().putInt("guidedStep", v).commit()
        }

    /** Étapes faites de la recette active, sous la forme « 0,1,2 ». */
    var guidedDone: String
        get() = p.getString("guidedDone", "") ?: ""
        set(v) {
            p.edit().putString("guidedDone", v).commit()
        }

    /** Étapes passées explicitement (« Passer cette étape »), non faites. */
    var guidedSkipped: String
        get() = p.getString("guidedSkipped", "") ?: ""
        set(v) {
            p.edit().putString("guidedSkipped", v).commit()
        }

    /** Étape machine lancée depuis la recette, pour retrouver le programme après redémarrage. */
    var guidedRunningStep: Int
        get() = p.getInt("guidedRunningStep", -1)
        set(v) {
            p.edit().putInt("guidedRunningStep", v).commit()
        }

    /**
     * Réglages ajustés de la recette active, encodés par `GuidedProgress`.
     * Le réglage d'exécution ne modifie jamais la recette Lidl elle-même.
     */
    var guidedTurboPulses: String
        get() = p.getString("guidedTurboPulses", "") ?: ""
        set(v) {
            p.edit().putString("guidedTurboPulses", v).commit()
        }

    var guidedAdjustments: String
        get() = p.getString("guidedAdjustments", "") ?: ""
        set(v) {
            p.edit().putString("guidedAdjustments", v).commit()
        }
}
