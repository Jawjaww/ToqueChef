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
import app.toquechef.core.machine.EggDoneness
import app.toquechef.core.machine.EggPilot
import app.toquechef.core.machine.EggSize
import app.toquechef.core.machine.PortionGuide
import app.toquechef.core.recipes.adapt.AdaptedStep
import app.toquechef.core.recipes.adapt.Mc3Adapter
import app.toquechef.core.recipes.adapt.RawStep
import app.toquechef.core.robot.DeviceTarget
import app.toquechef.core.robot.RecipeCompat
import app.toquechef.core.robot.RobotProfiles
import kotlin.math.ceil

/**
 * Recettes publiées sur monsieur-cuisine.com, lues directement par l'API publique du site
 * (sans compte, sans l'appli d'origine) puis converties au modèle de ToqueChef.
 *
 * Seules les recettes officielles du Monsieur Cuisine connect sont demandées. Chaque étape
 * porte son réglage machine (mode « customized », balance, turbo, vapeur, rissoler, pétrir).
 */
object McOnline {
    const val API = "https://mc-api.tecpal.com"
    /** Monsieur Cuisine connect. */
    const val DEVICE = "MC2.0"
    const val PAGE_SIZE = 100
    /** Préfixe des identifiants ToqueChef des recettes du site (« mc- » : celles de l'appli d'origine). */
    const val ID_PREFIX = "web-"

    /** En-têtes attendus par l'API ; « device-type: web » fait renvoyer le nom des ingrédients. */
    fun headers(language: String): Map<String, String> =
        linkedMapOf("Accept" to "application/json", "Accept-Language" to language, "device-type" to "web")

    /** Source du catalogue demandé au site. */
    enum class SourceFilter { OFFICIAL, COMMUNITY, ALL }

    fun listUrl(page: Int, source: SourceFilter = SourceFilter.OFFICIAL, device: String = DEVICE): String {
        val base = "$API/api/v2/recipes/page/$page/size/$PAGE_SIZE?filters%5BdeviceTypes%5D%5B%5D=$device"
        return when (source) {
            SourceFilter.OFFICIAL -> "$base&filters%5Bsource%5D%5B%5D=official"
            SourceFilter.COMMUNITY -> "$base&filters%5Bsource%5D%5B%5D=member"
            SourceFilter.ALL -> base
        }
    }

    fun recipeUrl(apiId: Long): String = "$API/api/v2/recipes/$apiId"

    fun toqueId(apiId: Long): String = ID_PREFIX + apiId

    /**
     * Nom de fichier local d'une photo. Deux recettes peuvent partager le même dernier segment
     * d'URL (« aioli.jpg ») tout en étant deux images différentes : sans l'empreinte de l'URL
     * complète, la seconde écrasait la première et les deux fiches montraient la même photo.
     */
    fun localPhotoName(url: String): String {
        val base = url.substringAfterLast('/').substringBefore('?')
        return "$base-${Integer.toHexString(url.hashCode())}"
    }

    /** Langue des recettes d'après celle de l'interface (le français par défaut). */
    fun languageFor(uiCode: String): String = when (uiCode.substringBefore('-').lowercase()) {
        "fr" -> "fr-FR"
        "de" -> "de-DE"
        "it" -> "it-IT"
        "es" -> "es-ES"
        "nl" -> "nl-NL"
        "pl" -> "pl-PL"
        "cs" -> "cs-CZ"
        "pt" -> "pt-PT"
        "en" -> "en-US"
        else -> "fr-FR"
    }

    class Entry(
        val apiId: Long,
        val updated: String,
        val name: String,
        val author: String = "",
        val rating: Double = 0.0,
        val ratingCount: Int = 0,
    ) {
        /** Empreinte enregistrée dans l'index de synchro : fiche modifiée, ou seulement sa note. */
        val stamp: String get() = "$updated|${ratingText(rating)}|$ratingCount|$author"
    }

    /** Date de mise à jour d'une empreinte d'index (les anciens index n'ont que la date). */
    fun updatedOf(stamp: String?): String? = stamp?.substringBefore('|')

    private fun ratingText(r: Double): String = String.format(java.util.Locale.US, "%.2f", r)

    class Page(val total: Int, val totalPages: Int, val entries: List<Entry>)

    private fun Any?.long(): Long? = when (this) {
        is Number -> toLong()
        is String -> trim().toLongOrNull()
        else -> null
    }

    /** Une page de la liste des recettes (résumés : identifiant, date de mise à jour, nom). */
    fun parsePage(json: String): Page {
        val d = Json.parse(json).obj()["data"].obj()
        val entries = d["recipes"].list().mapNotNull { any ->
            val r = any.obj()
            val id = r["id"].long() ?: return@mapNotNull null
            Entry(
                id, r.str("lastUpdated").orEmpty(), r.str("name")?.trim().orEmpty(),
                author = r["author"].obj().str("name")?.trim().orEmpty(),
                rating = (r.double("rating") ?: 0.0).coerceIn(0.0, 5.0),
                ratingCount = (r.int("totalRating") ?: 0).coerceAtLeast(0),
            )
        }
        return Page(d.int("total") ?: entries.size, d.int("totalPage") ?: 1, entries)
    }

    /** Fiche complète (réponse de [recipeUrl]) convertie en recette ToqueChef ; null si inutilisable. */
    fun parseRecipe(json: String, target: DeviceTarget = RobotProfiles.active.target): Recipe? {
        val r = Json.parse(json).obj()["data"].obj()["recipe"].obj()
        val apiId = r["id"].long() ?: return null
        val title = r.str("name")?.trim().orEmpty()
        if (title.isEmpty()) return null

        val sizes = r["servingSizes"].list().map { it.obj() }
        val defaultSize = r.int("defaultServingSizeId")
        val size = sizes.firstOrNull { it.int("id") == defaultSize } ?: sizes.firstOrNull() ?: emptyMap()

        val categories = r["categories"].list().mapNotNull { it.obj().str("name")?.trim()?.takeIf { n -> n.isNotEmpty() } }
        val tags = r["tags"].list().mapNotNull { t ->
            (if (t is String) t else t.obj().str("name"))?.trim()?.takeIf { it.isNotEmpty() }
        }

        val notes = ArrayList<String>()
        val servingUnit = size.str("servingUnit")?.trim().orEmpty()
        val amount = size.int("amount") ?: 0
        if (amount > 0 && servingUnit.isNotEmpty() && !servingUnit.lowercase().startsWith("portion") &&
            !servingUnit.lowercase().startsWith("pers")) notes += tr("Pour %d %s", amount, servingUnit)
        plain(r.str("description"))?.let { notes += it }
        plain(r.str("hintsAndTips"))?.let { notes += it }

        val ingredientGroups = ingredients(size)
        val evidence = "$title ${plain(r.str("description")).orEmpty()} ${categories.joinToString(" ")} " +
            ingredientGroups.flatMap { g -> g.items.map { it.name } }.joinToString(" ")
        val rawSteps = size["steps"].list().map { it.obj() }
        // Cible MC3 : passthrough strict, aucune règle MC2, aucune commande machine adaptée.
        val steps = if (target == DeviceTarget.MC3) {
            rawSteps.sortedBy { it.int("order") ?: 0 }.mapNotNull { s ->
                val text = s.str("description")?.trim().orEmpty().ifEmpty { s.str("name")?.trim().orEmpty() }
                text.takeIf { it.isNotEmpty() }?.let { Step(it) }
            }
        } else {
            steps(rawSteps, target, evidence)
        }
        if (steps.isEmpty()) plain(size.str("instruction"))?.let { notes += it }

        val devices = r["deviceTypes"].list().mapNotNull { (it as? String)?.trim() }
        // MC0.5 : ancien Monsieur Cuisine. Mêmes modes de réglage que le Connect (machine() les
        // couvre : customized, steaming, roasting, kneading, turbo, scale), mais on ne reprend pas
        // les réglages sans les faire vérifier : durées, températures et vitesses datent d'un autre
        // appareil, seul le contrôle de sécurité du Connect tranchera au démarrage.
        val legacy05 = devices.contains("MC0.5") && !devices.contains("MC2.0") && !devices.contains("MC3.0")
        val origin = when {
            legacy05 -> RecipeOrigin.MC05
            devices.contains("MC3.0") && !devices.contains("MC2.0") -> RecipeOrigin.MC3_ADAPTED
            else -> RecipeOrigin.MC2
        }
        val finalSteps = if (legacy05) steps.map { if (it.machine != null) it.copy(needsReview = true) else it } else steps
        val adaptationNotes = ArrayList<String>()
        if (origin == RecipeOrigin.MC3_ADAPTED && target == DeviceTarget.MC3) {
            adaptationNotes += tr("Recette MC3 importée en passthrough : aucune adaptation MC2 appliquée.")
        } else if (origin == RecipeOrigin.MC3_ADAPTED) {
            adaptationNotes += tr("Recette Monsieur Cuisine Smart (MC3) adaptée pour le Connect.")
        }
        for (action in steps.mapNotNull { it.externalAction }.distinct()) {
            adaptationNotes += tr("Étape externe nécessaire : %s.", action.label)
        }

        val thumb = r["thumbnail"].obj().str("landscape") ?: r["detailsImage"].obj().str("landscape")
        val recipe = Recipe(
            id = toqueId(apiId),
            title = title,
            category = categories.firstOrNull().orEmpty(),
            tags = (categories.drop(1) + tags).distinct(),
            servings = amount,
            prepMinutes = r.int("preparationDuration") ?: 0,
            totalMinutes = r.int("duration") ?: 0,
            difficulty = (r.int("complexityLevel") ?: 1).coerceIn(1, 3),
            ingredients = ingredientGroups,
            steps = finalSteps,
            source = if (r.str("source").orEmpty().equals("member", ignoreCase = true)) {
                RecipeSource.COMMUNITY
            } else {
                RecipeSource.IMPORTED
            },
            image = thumb?.trim().orEmpty(),
            notes = notes.joinToString("\n\n"),
            author = r["author"].obj().str("name")?.trim().orEmpty(),
            rating = (r.double("rating") ?: 0.0).coerceIn(0.0, 5.0),
            ratingCount = (r.int("totalRating") ?: 0).coerceAtLeast(0),
            rawJson = json,
            origin = origin,
            target = target,
            adaptationNotes = adaptationNotes,
        )
        // Ce que cette machine ne fait pas est renvoyé dehors ici, une fois : les écrans n'ont
        // ensuite qu'à suivre les étapes, sans se demander si elles sont exécutables.
        return RecipeCompat.adapt(recipe)
    }

    /** Recette déjà téléchargée dont seuls l'auteur ou la note ont changé sur le site. */
    /** Note, auteur et date de mise à jour du site, sans retélécharger la fiche. */
    fun withScore(r: Recipe, e: Entry): Recipe =
        r.copy(author = e.author.ifEmpty { r.author }, rating = e.rating, ratingCount = e.ratingCount,
            date = e.updated.ifEmpty { r.date })

    // ------------------------------------------------------------------ avis

    /** Identifiant sur le site d'une recette ToqueChef téléchargée du site, sinon null. */
    fun apiIdOf(toqueId: String): Long? =
        if (toqueId.startsWith(ID_PREFIX)) toqueId.removePrefix(ID_PREFIX).toLongOrNull() else null

    /** Avis publics d'une recette (le serveur exige un en-tête X-Request-Id, voir [reviewHeaders]). */
    fun reviewsUrl(apiId: Long, page: Int, size: Int = 10): String =
        "$API/api/v1/recipe-reviews/recipes/$apiId/reviews?page=$page&size=$size"

    fun reviewHeaders(language: String): Map<String, String> =
        headers(language) + ("X-Request-Id" to java.util.UUID.randomUUID().toString())

    class Review(val author: String, val rating: Int, val message: String, val date: String, val reply: String)

    class ReviewPage(val total: Int, val page: Int, val totalPages: Int, val reviews: List<Review>)

    fun parseReviews(json: String): ReviewPage {
        val d = Json.parse(json).obj()["data"].obj()
        val reviews = d["reviews"].list().mapNotNull { any ->
            val r = any.obj()
            if (r.bool("isReported") == true) return@mapNotNull null
            val message = plain(r.str("message")).orEmpty()
            val rating = (r.int("rating") ?: 0).coerceIn(0, 5)
            if (message.isEmpty() && rating == 0) return@mapNotNull null
            val reply = when (val c = r["comment"]) {
                is String -> c
                is Map<*, *> -> c.obj().str("message") ?: c.obj().str("comment") ?: c.obj().str("text")
                else -> null
            }.let { plain(it) }.orEmpty()
            Review(
                author = r["author"].obj().str("name")?.trim().orEmpty(),
                rating = rating,
                message = message,
                date = r.str("updatedAt")?.trim()?.substringBefore(' ').orEmpty(),
                reply = reply,
            )
        }
        val total = d.int("total") ?: reviews.size
        return ReviewPage(total, d.int("currentPage") ?: 1, (d.int("totalPage") ?: 1).coerceAtLeast(1), reviews)
    }

    private fun ingredients(size: Map<String, Any?>): List<IngredientGroup> {
        val groupNames = LinkedHashMap<Long, String>()
        size["ingredientGroups"].list().map { it.obj() }.sortedBy { it.int("order") ?: 0 }.forEach { g ->
            val id = g["id"].long() ?: return@forEach
            groupNames[id] = g.str("name")?.trim().orEmpty()
        }
        val byGroup = LinkedHashMap<Long?, MutableList<Ingredient>>()
        byGroup[null] = ArrayList()
        for (id in groupNames.keys) byGroup[id] = ArrayList()
        size["ingredients"].list().map { it.obj() }.sortedBy { it.int("order") ?: 0 }.forEach { i ->
            val name = i.str("name")?.trim().orEmpty()
            if (name.isEmpty()) return@forEach
            val group = i["ingredientGroupId"].long()?.takeIf { it in groupNames }
            byGroup.getOrPut(group) { ArrayList() } += Ingredient(
                qty = i.str("amount")?.trim()?.removeSuffix(".0").orEmpty(),
                unit = i.str("unit")?.trim().orEmpty(),
                name = name,
            )
        }
        return byGroup.mapNotNull { (id, items) ->
            if (items.isEmpty()) null else IngredientGroup(if (id == null) "" else groupNames[id].orEmpty(), items)
        }
    }

    /**
     * Étapes. Dans l'API, le réglage machine est souvent une étape à part, sans texte (« Mode »),
     * qui suit l'étape décrivant le geste : on le rattache à cette étape quand elle n'a pas déjà
     * un réglage. Tout réglage importé est à vérifier par l'utilisateur avant d'être lancé.
     */
    private fun steps(raw: List<Map<String, Any?>>, target: DeviceTarget, evidence: String): List<Step> {
        val out = ArrayList<Step>()
        for (s in raw.sortedBy { it.int("order") ?: 0 }) {
            val description = s.str("description")?.trim().orEmpty()
            val name = s.str("name")?.trim().orEmpty()
            val ds = s["deviceSetting"]?.obj()?.takeIf { it.isNotEmpty() }
            val text = description.ifEmpty { if (ds == null) name else "" }
            if (ds == null) {
                if (text.isNotEmpty()) {
                    // Aucun réglage machine : l'étape se fait à la main. S'il s'agit d'un
                    // appareil nommé (four, friteuse), il est retenu comme action externe pour
                    // que la fiche recette l'annonce avant de commencer.
                    out += Step(text, externalAction = externalFor(text))
                }
                continue
            }
            val mode = ds.str("mode")?.trim()?.lowercase().orEmpty()
            val settings = ds["settings"].list().map { it.obj() }.sortedBy { it.int("order") ?: 0 }.ifEmpty { listOf(emptyMap()) }
            val baseText = text.ifEmpty { name }

            if (mode == "slow_cooking") {
                val total = (settings.firstOrNull()?.int("time") ?: 0).coerceAtLeast(1)
                val temp = settings.firstOrNull()?.int("temperature") ?: 0
                val chunk = 99 * 60
                val phases = ceil(total.toDouble() / chunk).toInt().coerceAtLeast(1)
                for (i in 0 until phases) {
                    val seconds = minOf(chunk, total - i * chunk)
                    val label = if (phases > 1) {
                        tr("Mijotage — phase %d/%d", i + 1, phases)
                    } else {
                        tr("Mijotage")
                    }
                    out += Step(
                        text = label,
                        machine = StepMachine(StepProgram.MANUAL, seconds = seconds, speed = 1, tempC = temp),
                        needsReview = false,
                        notice = tr("Mijotage : %d °C pendant %d min, phase %d/%d.", temp, seconds / 60, i + 1, phases),
                        autoContinue = i < phases - 1,
                        pauseAfterMs = 5_000,
                    )
                }
                continue
            }

            if (mode == "ramp") {
                for ((i, st) in settings.withIndex()) {
                    val speedF = (st["speedFloat"] as? Number)?.toDouble() ?: st.int("speed")?.toDouble() ?: 0.0
                    val speed = ceil(speedF).toInt().coerceIn(0, 10)
                    out += Step(
                        text = if (i == 0) baseText.ifEmpty { tr("Rampe de vitesses") } else tr("Palier %d", i + 1),
                        machine = StepMachine(
                            StepProgram.MANUAL,
                            seconds = (st.int("time") ?: 0).coerceAtLeast(0),
                            speed = speed,
                            tempC = (st.int("temperature") ?: 0).coerceAtLeast(0),
                        ),
                        needsReview = false,
                        notice = tr("Palier MC3 adapté en réglage manuel."),
                        autoContinue = i < settings.lastIndex,
                    )
                }
                continue
            }

            if (mode == "cooking_eggs") {
                val size = when (ds.str("size")?.lowercase()) {
                    "small" -> EggSize.SMALL
                    "large" -> EggSize.LARGE
                    else -> EggSize.MEDIUM
                }
                val doneness = when (ds.str("texture")?.lowercase()) {
                    "soft" -> EggDoneness.SOFT
                    "medium" -> EggDoneness.MEDIUM
                    else -> EggDoneness.HARD
                }
                val plan = EggPilot.plan(size, doneness)
                out += Step(
                    text = baseText.ifEmpty { tr("Cuire les œufs") },
                    machine = StepMachine(StepProgram.STEAM, seconds = plan.seconds),
                    needsReview = false,
                    notice = tr("Programme œufs MC3 mappé sur la vapeur MC2 (%s, %s).", size.label, doneness.label),
                )
                continue
            }

            if (mode == "fermentation") {
                val seconds = (settings.firstOrNull()?.int("time") ?: 0).coerceAtLeast(0)
                val temp = settings.firstOrNull()?.int("temperature") ?: 0
                val adapted = Mc3Adapter.adaptFermentation(
                    RawStep(mode, temp, seconds, "$baseText $evidence"), target,
                ).first()
                if (adapted.delegated) {
                    out += Step(
                        baseText.ifEmpty { tr("Fermentation") },
                        externalAction = ExternalAction.FERMENTATION,
                        needsReview = true,
                        notice = adapted.message,
                    )
                } else {
                    out += Step(
                        baseText.ifEmpty { tr("Yaourt") },
                        machine = StepMachine(StepProgram.FERMENT, seconds = adapted.seconds, tempC = adapted.temperatureC),
                        needsReview = false,
                        notice = adapted.message,
                    )
                }
                continue
            }

            if (mode == "sous_vide" || mode == "precleaning") {
                val action = if (mode == "sous_vide") ExternalAction.SOUS_VIDE else ExternalAction.OTHER
                val detail = if (mode == "sous_vide") {
                    tr("Sous-vide : utilisez un sac adapté et un équipement externe ; le MC2 ne réalise pas le bain sous-vide.")
                } else {
                    tr("Nettoyage du bol : réalisez-le manuellement, le MC2 ne pilote pas ce programme.")
                }
                out += Step(baseText.ifEmpty { action.label }, externalAction = action, needsReview = true, notice = detail)
                continue
            }

            for ((k, st) in settings.withIndex()) {
                val label = if (k == 0) text else ""
                if (mode == "scale") {
                    val grams = st.int("weight") ?: 0
                    if (grams <= 0) {
                        if (label.isNotEmpty()) out += Step(label)
                        continue
                    }
                    val weighLabel = label.ifEmpty { name }.take(40)
                    out += Step(
                        label.ifEmpty { tr("Peser %d g", grams) },
                        weigh = Weigh(weighLabel, grams, liquid = PortionGuide.liquidFor("$label $name")),
                    )
                    continue
                }
                if (mode == "food_processor") {
                    val seconds = (st.int("time") ?: 0).coerceAtLeast(1)
                    out += Step(
                        text = label.ifEmpty { baseText.ifEmpty { tr("Trancheuse-râpe") } },
                        machine = StepMachine(
                            StepProgram.MANUAL,
                            seconds = seconds,
                            speed = 5,
                            accessory = Accessory.FOOD_PROCESSOR,
                        ),
                        needsReview = true,
                        notice = tr("Trancheuse-râpe : étape pilotée par le MC2 à vitesse 5. Si l'accessoire est absent, passez cette étape."),
                    )
                    continue
                }
                if (mode == "puree" || mode == "smoothie") {
                    val seconds = (st.int("time") ?: 0).coerceAtLeast(1)
                    out += Step(
                        text = label.ifEmpty { baseText.ifEmpty { tr("Mixer") } },
                        machine = StepMachine(StepProgram.MANUAL, seconds = seconds, speed = 10),
                        needsReview = false,
                        notice = tr("Mixage MC3 adapté en manuel, vitesse 10."),
                    )
                    continue
                }
                val action = externalFor("$label $text $name")
                val machine = machine(mode, st, ds.bool("reverse") ?: false, text.ifEmpty { name })
                if (machine == null) {
                    val note = tr("À faire à la main : le robot n'a pas de programme « %s ».", mode)
                    out += Step(if (label.isEmpty()) note else "$label\n$note", externalAction = ExternalAction.OTHER, notice = note)
                    continue
                }
                val previous = out.lastOrNull()
                if (label.isEmpty() && previous != null && previous.machine == null && previous.weigh == null && previous.text.isNotEmpty()) {
                    out[out.size - 1] = previous.copy(
                        machine = machine,
                        needsReview = true,
                        externalAction = action ?: previous.externalAction,
                        // La consigne de l'action externe est écrite par l'écran de cuisson, dans
                        // la langue du moment : la figer ici la rendrait obsolète au premier
                        // changement de langue.
                        notice = previous.notice,
                    )
                } else {
                    out += Step(
                        label.ifEmpty { machine.summary },
                        machine = machine,
                        needsReview = true,
                        externalAction = action,
                    )
                }
            }
        }
        return out
    }

    private fun machine(mode: String, st: Map<String, Any?>, reverse: Boolean, text: String): StepMachine? {
        val seconds = (st.int("time") ?: 0).coerceAtLeast(0)
        return when {
            mode == "customized" -> {
                val speedF = (st["speedFloat"] as? Number)?.toDouble() ?: st.int("speed")?.toDouble() ?: 0.0
                val speed = Math.ceil(speedF).toInt().coerceIn(0, 10)
                StepMachine(
                    program = StepProgram.MANUAL,
                    seconds = seconds,
                    speed = speed,
                    tempC = (st.int("temperature") ?: 0).coerceAtLeast(0),
                    reverse = reverse,
                    accessory = if (text.lowercase().contains("fouet") && speed <= 4) Accessory.WHISK else Accessory.BLADE,
                )
            }
            mode == "turbo" -> StepMachine(program = StepProgram.TURBO, seconds = seconds, pulses = maxOf(1, seconds))
            mode == "steaming" -> StepMachine(program = StepProgram.STEAM, seconds = seconds)
            mode == "roasting" -> StepMachine(program = StepProgram.TOAST, seconds = seconds)
            mode.startsWith("kneading") -> StepMachine(program = StepProgram.KNEAD, seconds = seconds)
            else -> null
        }
    }

    private fun externalFor(text: String): ExternalAction? {
        val t = text.lowercase()
        return when {
            Regex("\\bfour\\b").containsMatchIn(t) -> ExternalAction.OVEN
            Regex("\\bairfryer\\b").containsMatchIn(t) -> ExternalAction.AIRFRYER
            Regex("\\bfriteuse\\b").containsMatchIn(t) -> ExternalAction.FRYER
            Regex("\\bsous[- ]vide\\b").containsMatchIn(t) -> ExternalAction.SOUS_VIDE
            Regex("\\b(?:r[âa]pe|r[âa]per|trancheuse)\\b").containsMatchIn(t) -> ExternalAction.MANUAL_GRATER
            else -> null
        }
    }

    /** Texte brut à partir d'un éventuel HTML léger. */
    fun plain(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val t = html
            .replace(Regex("(?i)<br\\s*/?>|</p>|</li>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&rsquo;", "’")
            .lines().joinToString("\n") { it.replace(Regex("[ \\t\u00a0]{2,}"), " ").trim() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return t.ifEmpty { null }
    }
}
