package app.toquechef.core.recipes

import app.toquechef.core.i18n.tr
import app.toquechef.core.json.Json
import app.toquechef.core.json.bool
import app.toquechef.core.json.double
import app.toquechef.core.json.int
import app.toquechef.core.json.list
import app.toquechef.core.json.obj
import app.toquechef.core.json.str
import app.toquechef.core.machine.Accessory
import app.toquechef.core.machine.JobKind
import app.toquechef.core.machine.JobSpec
import app.toquechef.core.machine.Liquid
import app.toquechef.core.machine.PortionGuide
import app.toquechef.core.machine.Programs
import app.toquechef.core.machine.SafetyPolicy
import app.toquechef.core.machine.Setting
import app.toquechef.core.machine.StirMode
import app.toquechef.core.machine.Violation
import app.toquechef.core.protocol.Direction
import app.toquechef.core.protocol.Mcc
import app.toquechef.core.protocol.Operation

/** Recettes Lidl importées (site ou appli d'origine), communauté du site, ou recettes perso. */
enum class RecipeSource { IMPORTED, COMMUNITY, USER }

/** Appareil d'origine de la recette, pour le libellé et l'adaptation. */
enum class RecipeOrigin { MC2, MC3_ADAPTED, MC05, USER }

/** Étape qui ne peut pas être exécutée par le MC2 et doit être faite manuellement. */
enum class ExternalAction {
    OVEN, AIRFRYER, FRYER, FERMENTATION, SOUS_VIDE, MANUAL_GRATER, OTHER;

    /**
     * La consigne, qui complète « à faire… » : « à faire au four », « à faire à la main ».
     * Séparée du [label] parce que celui-ci est un titre (« Four ») et non un morceau de phrase.
     */
    val how: String
        get() = when (this) {
            OVEN -> tr("au four")
            AIRFRYER -> tr("à l'airfryer")
            FRYER -> tr("à la friteuse")
            FERMENTATION -> tr("en fermentation (four à 40 °C ou yaourtière)")
            SOUS_VIDE -> tr("sous vide (bain-marie ou four vapeur)")
            MANUAL_GRATER -> tr("à la main, à la râpe")
            OTHER -> tr("à la main, hors du robot")
        }

    val label: String
        get() = when (this) {
            OVEN -> tr("Four")
            AIRFRYER -> tr("Airfryer")
            FRYER -> tr("Friteuse")
            FERMENTATION -> tr("Fermentation")
            SOUS_VIDE -> tr("Sous-vide")
            MANUAL_GRATER -> tr("Râpe manuelle")
            OTHER -> tr("Appareil externe")
        }
}

data class Ingredient(
    val qty: String = "",
    val unit: String = "",
    val name: String,
    val note: String = "",
    /**
     * Quantité de la recette quand l'utilisateur l'a adaptée (voir [RecipeAdjustments]) ; vide sinon.
     * Non enregistrée : elle ne sert qu'à l'affichage et aux reportes d'une source à l'autre.
     */
    val originalQty: String = "",
) {
    val display: String
        get() = buildString {
            if (qty.isNotBlank()) append(qty.trim()).append(' ')
            if (unit.isNotBlank()) append(unit.trim()).append(' ')
            append(name.trim())
            if (note.isNotBlank()) append(", ").append(note.trim())
        }
}

data class IngredientGroup(val title: String = "", val items: List<Ingredient>)

enum class StepProgram(val key: String, val kind: JobKind) {
    MANUAL("manuel", JobKind.MANUAL),
    /** Repos : moteur et chauffe coupés, le minuteur continue. C'est la phase qui finit une cuisson. */
    REST("repos", JobKind.MANUAL),
    KNEAD("petrir", JobKind.KNEAD),
    STEAM("vapeur", JobKind.STEAM),
    TOAST("rissoler", JobKind.TOAST),
    FERMENT("fermenter", JobKind.MANUAL),
    TURBO("turbo", JobKind.TURBO);

    companion object {
        fun of(key: String?): StepProgram? = values().firstOrNull { it.key == key?.trim()?.lowercase() }
    }
}

/** Réglage machine d'une étape, en unités humaines (secondes, °C). */
data class StepMachine(
    val program: StepProgram = StepProgram.MANUAL,
    val seconds: Int = 0,
    val speed: Int = 0,
    val tempC: Int = 0,
    val reverse: Boolean = false,
    val accessory: Accessory = Accessory.BLADE,
    /** Turbo : nombre d'impulsions conseillées. */
    val pulses: Int = 0,
    /** Sauté : façon de brasser, sans effet sur les autres programmes. */
    val stir: StirMode = StirMode.PULSES,
) {
    /** Même réglage, durée remplacée : sert au récapitulatif et à la prolongation. */
    fun withSeconds(s: Int): StepMachine = copy(seconds = s)

    val temperatureLevel: Int get() = Mcc.levelAtMost(tempC)

    val summary: String
        get() = when (program) {
            StepProgram.TURBO -> if (pulses > 0) "Turbo × $pulses" else "Turbo"
            StepProgram.KNEAD -> JobKind.KNEAD.label + " " + SafetyPolicy.formatDuration(seconds * 1000L)
            StepProgram.STEAM -> JobKind.STEAM.label + " " + SafetyPolicy.formatDuration(seconds * 1000L)
            StepProgram.TOAST -> JobKind.TOAST.label + " " + SafetyPolicy.formatDuration(seconds * 1000L)
            StepProgram.FERMENT -> tr("Yaourt") + " " + SafetyPolicy.formatDuration(seconds * 1000L) +
                if (tempC > 0) " · $tempC °C" else ""
            StepProgram.REST -> tr("Repos") + " " + SafetyPolicy.formatDuration(seconds * 1000L)
            StepProgram.MANUAL -> buildString {
                append(SafetyPolicy.formatDuration(seconds * 1000L))
                if (tempC > 0) append(" · ").append(Mcc.celsiusForLevel(temperatureLevel)).append(" °C")
                append(" · ").append(tr("vitesse %d", speed))
                if (reverse) append(" · ").append(tr("inverse"))
                when (accessory) {
                    Accessory.WHISK -> append(" · ").append(tr("fouet"))
                    Accessory.FOOD_PROCESSOR -> append(" · ").append(tr("trancheuse-râpe"))
                    else -> Unit
                }
            }
        }

    /** Travail exécutable par la machine (sauf Turbo, piloté à l'appui). */
    fun toJob(label: String, hotBlendConfirmed: Boolean = false): JobSpec? {
        val ms = seconds * 1000L
        return when (program) {
            StepProgram.MANUAL -> Programs.manual(
                speed, temperatureLevel,
                if (reverse) Direction.COUNTER_CLOCKWISE else Direction.CLOCKWISE,
                ms, accessory, hotBlendConfirmed, label,
            )
            // La vitesse du pétrissage dépend de la pâte : une pâte liquide tourne plus lentement.
            StepProgram.KNEAD -> Programs.knead(ms, if (speed > 0) speed else 4).copy(label = label)
            StepProgram.STEAM -> Programs.steam(ms).copy(label = label)
            StepProgram.TOAST -> Programs.toast(ms, stir).copy(label = label)
            StepProgram.FERMENT -> Programs.yogurt(ms, tempC).copy(label = label)
            StepProgram.REST -> Programs.rest(ms).copy(label = label)
            StepProgram.TURBO -> null
        }
    }

    /** Problèmes de sécurité indépendants de l'état de la machine. */
    fun violations(): List<Violation> {
        if (program == StepProgram.TURBO) {
            val v = ArrayList<Violation>()
            if (accessory == Accessory.WHISK) v += Violation("accessory_turbo", tr("Pas de Turbo avec le fouet"))
            return v
        }
        val v = ArrayList<Violation>()
        if (tempC != 0 && Mcc.levelForCelsius(tempC) < 0)
            v += Violation("temp_table", tr("Température %d °C absente de la machine", tempC))
        val job = toJob("vérification") ?: return v
        v += SafetyPolicy.checkJob(job, null)
        return v
    }

    val valid: Boolean get() = violations().isEmpty()
}

/** Unité d'affichage d'une pesée : grammes pour les solides, centilitres pour les liquides. */
enum class MeasureUnit { GRAM, CENTILITRE }

/** Cible calculée depuis la pesée précédente plutôt que fixée d'avance. */
enum class Derive { NONE, WATER_FROM_PREVIOUS }

data class Weigh(
    val label: String,
    val grams: Int,
    val unit: MeasureUnit = MeasureUnit.GRAM,
    val derive: Derive = Derive.NONE,
    /** Liquide reconnu : sa densité permet d'afficher un volume fiable. */
    val liquid: Liquid? = null,
    /** Poids réellement mesuré à cette étape : rempli par l'écran, lu par les étapes déduites. */
    var measuredG: Int = 0,
    /**
     * Poids de la recette quand l'utilisateur l'a adapté (ou quand un nombre de personnes l'a fait
     * suivre) ; 0 sinon. Non enregistré : sert à comparer et à revenir à la valeur d'origine.
     */
    val originalGrams: Int = 0,
)

data class Step(
    val text: String,
    val machine: StepMachine? = null,
    val weigh: Weigh? = null,
    /** Réglage importé non vérifié : l'utilisateur doit le confirmer avant d'exécuter. */
    val needsReview: Boolean = false,
    /** Action externe à faire hors MC2, sans commande machine. */
    val externalAction: ExternalAction? = null,
    /** Message court affiché avec l'étape. */
    val notice: String? = null,
    /** Enchaîne automatiquement l'étape suivante (mijotage par phases). */
    val autoContinue: Boolean = false,
    /** Pause entre deux phases automatiques. */
    val pauseAfterMs: Long = 0,
)

data class Recipe(
    val id: String,
    val title: String,
    val category: String = "",
    val tags: List<String> = emptyList(),
    val servings: Int = 0,
    val prepMinutes: Int = 0,
    val totalMinutes: Int = 0,
    val difficulty: Int = 1,
    val ingredients: List<IngredientGroup> = emptyList(),
    val steps: List<Step> = emptyList(),
    val source: RecipeSource = RecipeSource.IMPORTED,
    val image: String = "",
    val favorite: Boolean = false,
    val notes: String = "",
    /** Qui a publié la recette (vide si inconnu). */
    val author: String = "",
    /** Note moyenne sur 5 et nombre de notes sur monsieur-cuisine.com (0 : aucune). */
    val rating: Double = 0.0,
    val ratingCount: Int = 0,
    /** Réponse API originale de la recette MC3, jamais modifiée. */
    val rawJson: String? = null,
    /** Langue de la recette (« de-DE ») quand elle n'est pas celle de l'interface ; vide sinon. */
    val language: String = "",
    /**
     * Dernière mise à jour de la fiche sur monsieur-cuisine.com (« 2026-04-19 09:00:02 »), telle que
     * le site l'annonce. Vide pour une recette qui n'en vient pas (import de l'appli d'origine) :
     * ces recettes se rangent après les autres quand on trie par date.
     */
    val date: String = "",
    val origin: RecipeOrigin = RecipeOrigin.MC2,
    val target: app.toquechef.core.robot.DeviceTarget = app.toquechef.core.robot.DeviceTarget.MC2,
    val adaptationNotes: List<String> = emptyList(),
) {
    val machineSteps: Int get() = steps.count { it.machine != null }
    val allIngredients: List<Ingredient> get() = ingredients.flatMap { it.items }

    /**
     * Empreinte de contenu : le site publie la même recette sous plusieurs identifiants
     * (ré-uploads). Deux fiches de même titre, même durée et mêmes ingrédients sont la même
     * recette ; on garde la meilleure et on écarte les autres.
     */
    fun duplicateKey(): String {
        val ings = allIngredients.map { TextNorm.normalize(it.name) }.filter { it.isNotEmpty() }.sorted().joinToString("|")
        return TextNorm.normalize(title) + "#" + totalMinutes + "#" + ings
    }
}

/** Format de fichier « toquechef-recettes-1 » (JSON lisible et éditable). */
object RecipeCodec {
    const val FORMAT = "toquechef-recettes-1"

    fun toMap(r: Recipe): Map<String, Any?> = linkedMapOf(
        "id" to r.id,
        "title" to r.title,
        "category" to r.category,
        "tags" to r.tags,
        "servings" to r.servings,
        "prepMinutes" to r.prepMinutes,
        "totalMinutes" to r.totalMinutes,
        "difficulty" to r.difficulty,
        "source" to r.source.name.lowercase(),
        "image" to r.image,
        "favorite" to r.favorite,
        "notes" to r.notes,
        "author" to r.author,
        "rating" to r.rating,
        "ratingCount" to r.ratingCount,
        "date" to r.date,
        "rawJson" to r.rawJson,
        "origin" to r.origin.name.lowercase(),
        "target" to r.target.name.lowercase(),
        "adaptationNotes" to r.adaptationNotes,
        "ingredients" to r.ingredients.map { g ->
            linkedMapOf(
                "group" to g.title,
                "items" to g.items.map { linkedMapOf("qty" to it.qty, "unit" to it.unit, "name" to it.name, "note" to it.note) },
            )
        },
        "steps" to r.steps.map { s ->
            val m = linkedMapOf<String, Any?>("text" to s.text)
            s.machine?.let { mc ->
                m["machine"] = linkedMapOf(
                    "program" to mc.program.key, "seconds" to mc.seconds, "speed" to mc.speed,
                    "tempC" to mc.tempC, "reverse" to mc.reverse,
                    "accessory" to mc.accessory.name.lowercase(), "pulses" to mc.pulses,
                    "stir" to mc.stir.name.lowercase(),
                )
            }
            s.weigh?.let { w ->
                m["weigh"] = linkedMapOf(
                    "label" to w.label,
                    "grams" to w.grams,
                    "liquid" to w.liquid?.name?.lowercase(),
                )
            }
            s.externalAction?.let { m["externalAction"] = it.name.lowercase() }
            s.notice?.let { m["notice"] = it }
            if (s.autoContinue) m["autoContinue"] = true
            if (s.pauseAfterMs > 0) m["pauseAfterMs"] = s.pauseAfterMs
            if (s.needsReview) m["needsReview"] = true
            m
        },
    )

    fun fromMap(m: Map<String, Any?>, fallbackSource: RecipeSource = RecipeSource.IMPORTED): Recipe? {
        val title = m.str("title")?.trim().orEmpty()
        if (title.isEmpty()) return null
        val id = m.str("id")?.trim().takeUnless { it.isNullOrEmpty() } ?: slug(title)
        val source = RecipeSource.values().firstOrNull { it.name.equals(m.str("source"), true) } ?: fallbackSource
        val groups = m["ingredients"].list().mapNotNull { gAny ->
            val g = gAny.obj()
            val items = g["items"].list().mapNotNull { iAny ->
                when (iAny) {
                    is String -> if (iAny.isBlank()) null else Ingredient(name = iAny.trim())
                    else -> {
                        val i = iAny.obj()
                        val name = i.str("name")?.trim().orEmpty()
                        if (name.isEmpty()) null
                        else Ingredient(i.str("qty").orEmpty(), i.str("unit").orEmpty(), name, i.str("note").orEmpty())
                    }
                }
            }
            if (items.isEmpty()) null else IngredientGroup(g.str("group").orEmpty(), items)
        }
        val steps = m["steps"].list().mapNotNull { sAny ->
            val s = sAny.obj()
            val text = s.str("text")?.trim().orEmpty()
            val mc = s["machine"]?.obj()?.let { parseMachine(it) }
            val w = s["weigh"]?.obj()?.let { wm ->
                val g = wm.int("grams") ?: 0
                if (g > 0) {
                    val label = wm.str("label").orEmpty()
                    Weigh(label, g, liquid = PortionGuide.liquidFor(label))
                } else null
            }
            if (text.isEmpty() && mc == null) null else Step(
                text, mc, w, s.bool("needsReview") ?: false,
                externalAction = ExternalAction.values().firstOrNull { it.name.equals(s.str("externalAction"), true) },
                notice = s.str("notice")?.trim()?.takeIf { it.isNotEmpty() },
                autoContinue = s.bool("autoContinue") ?: false,
                pauseAfterMs = (s["pauseAfterMs"] as? Number)?.toLong() ?: 0L,
            )
        }
        return Recipe(
            id = id,
            title = title,
            category = m.str("category").orEmpty(),
            tags = m["tags"].list().mapNotNull { (it as? String)?.trim()?.takeIf { t -> t.isNotEmpty() } },
            servings = m.int("servings") ?: 0,
            prepMinutes = m.int("prepMinutes") ?: 0,
            totalMinutes = m.int("totalMinutes") ?: 0,
            difficulty = (m.int("difficulty") ?: 1).coerceIn(1, 3),
            ingredients = groups,
            // Ce que cette machine ne fait pas est renvoyé dehors, y compris pour les recettes
            // enregistrées avant que ce modèle existe.
            steps = steps.map { app.toquechef.core.robot.RecipeCompat.adapt(it) },
            source = source,
            image = m.str("image").orEmpty(),
            favorite = m.bool("favorite") ?: false,
            notes = m.str("notes").orEmpty(),
            author = m.str("author")?.trim().orEmpty(),
            rating = (m.double("rating") ?: 0.0).coerceIn(0.0, 5.0),
            ratingCount = (m.int("ratingCount") ?: 0).coerceAtLeast(0),
            date = m.str("date")?.trim().orEmpty(),
            rawJson = m.str("rawJson")?.takeIf { it.isNotEmpty() },
            origin = RecipeOrigin.values().firstOrNull { it.name.equals(m.str("origin"), true) } ?: RecipeOrigin.MC2,
            target = app.toquechef.core.robot.DeviceTarget.values().firstOrNull { it.name.equals(m.str("target"), true) }
                ?: app.toquechef.core.robot.DeviceTarget.MC2,
            adaptationNotes = m["adaptationNotes"].list().mapNotNull { (it as? String)?.takeIf { t -> t.isNotEmpty() } },
        )
    }

    private fun parseMachine(m: Map<String, Any?>): StepMachine? {
        val program = StepProgram.of(m.str("program")) ?: return null
        val acc = Accessory.values().firstOrNull { it.name.equals(m.str("accessory"), true) } ?: Accessory.BLADE
        return StepMachine(
            program = program,
            seconds = (m.int("seconds") ?: 0).coerceAtLeast(0),
            speed = m.int("speed") ?: 0,
            tempC = m.int("tempC") ?: 0,
            reverse = m.bool("reverse") ?: false,
            accessory = acc,
            pulses = (m.int("pulses") ?: 0).coerceAtLeast(0),
            stir = StirMode.values().firstOrNull { it.name.equals(m.str("stir"), true) } ?: StirMode.PULSES,
        )
    }

    fun encode(r: Recipe, pretty: Boolean = false): String = Json.write(toMap(r), pretty)

    fun decode(text: String, fallbackSource: RecipeSource = RecipeSource.IMPORTED): Recipe? =
        fromMap(Json.parse(text).obj(), fallbackSource)

    fun encodeFile(recipes: List<Recipe>): String =
        Json.write(linkedMapOf("format" to FORMAT, "recipes" to recipes.map { toMap(it) }), pretty = true)

    /** Lit un fichier de recettes ; les entrées illisibles sont ignorées et comptées. */
    fun decodeFile(text: String, fallbackSource: RecipeSource): Pair<List<Recipe>, Int> {
        val root = Json.parse(text)
        val entries = when (root) {
            is List<*> -> root
            is Map<*, *> -> root.obj()["recipes"].list()
            else -> emptyList()
        }
        var bad = 0
        val out = ArrayList<Recipe>(entries.size)
        for (e in entries) {
            val r = try {
                fromMap(e.obj(), fallbackSource)
            } catch (_: Exception) {
                null
            }
            if (r == null) bad++ else out += r
        }
        return out to bad
    }

    fun slug(text: String): String {
        val base = TextNorm.normalize(text).replace(' ', '-').trim('-')
        return if (base.isEmpty()) "recette-" + System.currentTimeMillis() else base.take(48)
    }
}

/** Exécute un réglage d'étape à la main (utile pour le mode manuel pré-rempli). */
fun StepMachine.toSetting(): Setting = Setting(
    when (program) {
        StepProgram.MANUAL -> Operation.STANDARD
        StepProgram.KNEAD -> Operation.KNEAD
        StepProgram.STEAM -> Operation.STEAM
        StepProgram.TOAST -> Operation.TOAST
        StepProgram.FERMENT -> Operation.STANDARD
        StepProgram.REST -> Operation.STOP
        StepProgram.TURBO -> Operation.TURBO
    },
    speed, temperatureLevel, if (reverse) Direction.COUNTER_CLOCKWISE else Direction.CLOCKWISE,
)
