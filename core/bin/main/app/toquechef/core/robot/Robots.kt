package app.toquechef.core.robot

import app.toquechef.core.i18n.tr
import app.toquechef.core.i18n.trKey
import app.toquechef.core.protocol.Mcc

/**
 * Ce qu'une base **sait faire**. Une recette ne montre que ce que la machine peut exécuter ;
 * ce qui reste hors de ses moyens est dit, pas dégradé en silence ([RecipeCompat]).
 *
 * C'est autre chose que [DeviceTarget] : le DeviceTarget dit *pour quel robot une recette a été
 * écrite* (et donc comment l'adapter), la capacité dit *ce que cette machine-ci sait exécuter*.
 * Les deux vivent sur la même [RobotProfile] : `target` pour lire, `capabilities` pour exécuter.
 */
enum class Feature(private val fr: String) {
    MANUAL(trKey("Cuisson manuelle")),

    /** Chauffer lame à l'arrêt (vitesse 0 avec une température). */
    HEAT_NO_STIR(trKey("Chauffe sans mélange")),
    KNEAD(trKey("Pétrir")),
    STEAM(trKey("Vapeur")),
    TOAST(trKey("Rissoler")),
    TURBO(trKey("Turbo")),

    /** Yaourt : chauffe douce, lame arrêtée, pendant des heures. */
    YOGURT(trKey("Yaourt")),

    MIXER(trKey("Mixer")),
    SMOOTHIE(trKey("Smoothie")),
    CLEANING(trKey("Nettoyage")),
    SOUS_VIDE(trKey("Sous-vide")),
    SLOW_COOK(trKey("Mijoter")),
    RICE(trKey("Cuire du riz")),
    KETTLE(trKey("Chauffer l'eau"));

    val label: String get() = tr(fr)
}

/**
 * Les moyens d'une base : les programmes qu'elle a, et les bornes qu'elle impose.
 * Tout ce que les écrans proposent et tout ce que la sécurité accepte en découle.
 */
data class Capabilities(
    val features: Set<Feature>,
    /** Températures possibles en cuisson manuelle, en °C (sans 0). */
    val temperaturesC: List<Int>,
    val maxSpeed: Int = 10,
    val reverse: Boolean = true,
    val scale: Boolean = true,
    /** La base mesure le régime réel du moteur (sinon : délai d'arrêt avant de repartir). */
    val measuresSpeed: Boolean = true,
) {
    fun has(f: Feature): Boolean = f in features

    /** La plus basse des [temperaturesC], calculée une fois. */
    val lowestTempC: Int? = temperaturesC.minOrNull()
}

/**
 * Fiche d'un modèle de robot : comment lui parler, ce qu'il sait faire, quelle appli d'origine il
 * utilise. Le fork ne pilote que le Connect ; ajouter un robot = une fiche de plus.
 */
class RobotProfile(
    val id: String,
    val brand: String,
    val name: String,
    /** Références sur l'étiquette sous le robot. */
    val models: List<String>,
    val vendorPackage: String,
    val capabilities: Capabilities,
    /** Comment lire une recette Lidl écrite pour ce robot (voir [DeviceTarget]). */
    val target: DeviceTarget = DeviceTarget.MC2,
) {
    val displayName: String get() = "$brand $name"
}

object RobotProfiles {
    val MC_CONNECT = RobotProfile(
        id = "mc-connect",
        brand = "Monsieur Cuisine",
        name = "Connect",
        models = listOf("SKMC 1200", "SKMC 1100"),
        vendorPackage = "de.silpion.mc2",
        capabilities = Capabilities(
            features = setOf(
                Feature.MANUAL, Feature.HEAT_NO_STIR, Feature.KNEAD, Feature.STEAM,
                Feature.TOAST, Feature.TURBO, Feature.YOGURT,
            ),
            temperaturesC = Mcc.TEMPERATURE_LEVELS.filter { it > 0 },
        ),
    )

    val ALL: List<RobotProfile> = listOf(MC_CONNECT)

    fun byId(id: String?): RobotProfile? = ALL.firstOrNull { it.id == id }

    /** Le robot que cette installation pilote. */
    @Volatile
    var active: RobotProfile = MC_CONNECT
}
