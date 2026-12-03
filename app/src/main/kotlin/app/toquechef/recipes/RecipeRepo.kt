package app.toquechef.recipes

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.toquechef.core.recipes.Recipe
import android.util.Log
import app.toquechef.core.recipes.DupCandidate
import app.toquechef.core.recipes.DupPolicy
import app.toquechef.core.recipes.IngredientIndex
import app.toquechef.core.recipes.McOnline
import app.toquechef.core.recipes.RecipeAdjustments
import app.toquechef.core.recipes.RecipeCodec
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.adjusted
import app.toquechef.core.recipes.SearchIndex
import app.toquechef.core.recipes.TextNorm
import java.io.File
import java.util.concurrent.Executors

/**
 * Recettes Lidl copiées localement (SQLite) + index de recherche en mémoire.
 * L'appli fonctionne entièrement hors ligne ; seule la synchro passe par le réseau.
 */
class RecipeRepo(private val context: Context) : IngredientIndex {
    private val helper = object : SQLiteOpenHelper(context, "recettes.db", null, 7) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE recipes (" + COLUMNS + ")")
            db.execSQL("CREATE TABLE favorites (id TEXT PRIMARY KEY)")
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS ingredients_fts USING fts4(recipe_id, text)")
            db.execSQL("CREATE TABLE IF NOT EXISTS adjustments (id TEXT PRIMARY KEY, json TEXT NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS summary (" + SUMMARY_COLUMNS + ")")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN dedupe_key TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN machine_steps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipes ADD COLUMN rating_count INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS ingredients_fts USING fts4(recipe_id, text)")
            }
            if (oldVersion < 3) {
                db.execSQL("CREATE TABLE IF NOT EXISTS adjustments (id TEXT PRIMARY KEY, json TEXT NOT NULL)")
            }
            if (oldVersion < 4) {
                // Ce que la liste des recettes affiche, sorti du JSON.
                db.execSQL("ALTER TABLE recipes ADD COLUMN minutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipes ADD COLUMN image TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN category TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN rating REAL NOT NULL DEFAULT 0")
                // -1 : les colonnes ci-dessus ne sont pas encore remplies depuis le JSON.
                db.execSQL("ALTER TABLE recipes ADD COLUMN source INTEGER NOT NULL DEFAULT -1")
            }
            if (oldVersion < 5) {
                // Table séparée, et c'est tout l'intérêt : les lignes de `recipes` portent le JSON de
                // la fiche (20 Ko). Les lire pour la liste obligeait SQLite à traverser ces pages,
                // 66 Mo à chaque démarrage. `summary` tient en quelques dizaines de kilo-octets.
                db.execSQL("CREATE TABLE IF NOT EXISTS summary (" + SUMMARY_COLUMNS + ")")
            }
            if (oldVersion < 7) {
                // Date de mise à jour du site, pour trier « Récentes » sans lire de JSON.
                db.execSQL("ALTER TABLE summary ADD COLUMN date TEXT NOT NULL DEFAULT ''")
            }
            if (oldVersion < 6) {
                // Le titre normalisé de la recherche, calculé une fois pour toutes. Sans lui, il fallait
                // normaliser 3 300 titres à chaque démarrage (2 s sur la tablette).
                db.execSQL("ALTER TABLE summary ADD COLUMN norm TEXT NOT NULL DEFAULT ''")
            }
        }
    }
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "toquechef-recettes").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val main = Handler(Looper.getMainLooper())
    private val listeners = ArrayList<() -> Unit>()

    @Volatile var index: SearchIndex = SearchIndex.of(emptyList())
        private set
    @Volatile var loaded = false
        private set
    @Volatile private var pendingRebuild = false
    private val favorites = HashSet<String>()

    /** Adaptations de l'utilisateur (quantités, pesées, nombre de personnes), par recette. */
    private val adjustments = HashMap<String, RecipeAdjustments>()
    @Volatile private var adjustmentsLoaded = false

    val imagesDir: File get() = File(context.filesDir, "images").apply { mkdirs() }

    fun onChange(l: () -> Unit): () -> Unit {
        listeners += l
        return { listeners -= l }
    }

    private fun notifyChanged() = main.post { for (l in ArrayList(listeners)) l() }

    private companion object {
        /** Recettes relues depuis leur JSON à chaque paquet du remplissage des colonnes. */
        const val BACKFILL_BATCH = 200
        /** Garde-fou : 200 paquets de 200, bien au-delà de ce que le catalogue demande. */
        const val MAX_BACKFILL_ROUNDS = 200
        /** Table des lignes de liste : ce que le démarrage lit, sans toucher au JSON. */
        const val SUMMARY_COLUMNS = "id TEXT PRIMARY KEY, title TEXT NOT NULL, category TEXT NOT NULL DEFAULT ''," +
            " tags TEXT NOT NULL DEFAULT '', image TEXT NOT NULL DEFAULT '', minutes INTEGER NOT NULL DEFAULT 0," +
            " source INTEGER NOT NULL DEFAULT 0, machine_steps INTEGER NOT NULL DEFAULT 0," +
            " rating REAL NOT NULL DEFAULT 0, rating_count INTEGER NOT NULL DEFAULT 0," +
            " norm TEXT NOT NULL DEFAULT '', date TEXT NOT NULL DEFAULT ''"
        /** Séparateur des étiquettes dans leur colonne (absent des titres et des étiquettes). */
        const val TAG_SEP = "\n"

        /** Schéma de la table : colonnes d'affichage à côté du JSON, jamais à la place. */
        const val COLUMNS = "id TEXT PRIMARY KEY, title TEXT NOT NULL, json TEXT NOT NULL, updated INTEGER NOT NULL," +
            " dedupe_key TEXT NOT NULL DEFAULT '', machine_steps INTEGER NOT NULL DEFAULT 0," +
            " rating_count INTEGER NOT NULL DEFAULT 0, minutes INTEGER NOT NULL DEFAULT 0," +
            " image TEXT NOT NULL DEFAULT '', category TEXT NOT NULL DEFAULT '', tags TEXT NOT NULL DEFAULT ''," +
            " rating REAL NOT NULL DEFAULT 0, source INTEGER NOT NULL DEFAULT -1"

        fun joinTags(r: Recipe): String = r.tags.joinToString(TAG_SEP)

        fun splitTags(text: String): List<String> =
            if (text.isEmpty()) emptyList() else text.split(TAG_SEP).filter { it.isNotBlank() }
    }

    fun load() = exec.execute {
        // 1. La liste d'abord : une seule requête sur des colonnes, sans décoder de JSON.
        loadIndexFromColumns()
        // 2. Puis le reste, en fond : les recettes déjà en base depuis une version précédente
        //    n'ont pas encore ces colonnes, on les remplit depuis le JSON par paquets.
        backfillColumns()
        // Index des mots pour la recherche : construit en fond, une fois la liste affichée.
        index.ensurePostings()
        notifyChanged()
        backfillIngredients()
    }

    /** Remplit `ingredients_fts` s'il est vide (première ouverture après la migration v2). */
    private fun backfillIngredients() {
        val db = helper.writableDatabase
        val n = db.rawQuery("SELECT count(*) FROM ingredients_fts", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (n > 0) return
        var done = 0
        db.beginTransaction()
        try {
            db.rawQuery("SELECT id, json FROM recipes", null).use { c ->
                while (c.moveToNext()) {
                    val r = try {
                        RecipeCodec.decode(c.getString(1), RecipeSource.IMPORTED)
                    } catch (_: Exception) {
                        null
                    }
                    if (r == null) continue
                    db.execSQL("INSERT INTO ingredients_fts (recipe_id, text) VALUES (?, ?)", arrayOf(c.getString(0), ingredientText(r)))
                    done++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        Log.i("ToqueChef", "ingredients_fts rempli : $done recettes indexées")
    }

    /**
     * Reconstruit l'index recette par recette, sans jamais garder la liste complète : sur cette
     * tablette d'1 Go, c'est ce qui a provoqué les OutOfMemoryError. Un échec mémoire conserve
     * l'index précédent au lieu de publier un catalogue vide.
     */
    /**
     * Construit l'index depuis les **colonnes** de la table, sans décoder une seule fiche JSON :
     * c'est ce qui rend la liste disponible en quelques centaines de millisecondes, là où lire les
     * 3 300 documents prenait des minutes sur la tablette du robot.
     */
    private fun loadIndexFromColumns() {
        val started = SystemClock.uptimeMillis()
        val db = helper.readableDatabase
        val favs = HashSet<String>()
        db.rawQuery("SELECT id FROM favorites", null).use { c -> while (c.moveToNext()) favs += c.getString(0) }
        synchronized(favorites) {
            favorites.clear()
            favorites += favs
        }
        // Les mots des titres ne sont pas indexés ici : 3 300 normalisations, c'est ce qui mettait
        // plusieurs secondes. L'index des mots se construit après l'affichage (voir ensurePostings).
        val builder = SearchIndex.Builder(this, withPostings = false)
        var rows = 0
        db.rawQuery("SELECT id, title, category, tags, image, minutes, source, machine_steps, rating, rating_count, norm, date FROM summary", null).use { c ->
            while (c.moveToNext()) {
                rows++
                val id = c.getString(0)
                val source = RecipeSource.values().getOrElse(c.getInt(6)) { RecipeSource.IMPORTED }
                val norm = c.getString(10).ifEmpty { c.getString(1).lowercase() }
                builder.addEntry(
                    SearchIndex.Entry(
                        id = id,
                        title = c.getString(1),
                        category = c.getString(2),
                        tags = splitTags(c.getString(3)),
                        favorite = id in favs,
                        source = source,
                        totalMinutes = c.getInt(5),
                        image = c.getString(4),
                        machineSteps = c.getInt(7),
                        normTitle = norm,
                        rating = c.getDouble(8),
                        ratingCount = c.getInt(9),
                        date = c.getString(11),
                    ),
                )
            }
        }
        index = builder.build()
        loaded = true
        notifyChanged()
        val read = SystemClock.uptimeMillis() - started
        Log.i("ToqueChef", "liste : $rows lignes lues en $read ms, index prêt en ${SystemClock.uptimeMillis() - started} ms")
    }

    /**
     * Remplit les colonnes d'affichage des recettes enregistrées par une version précédente, depuis
     * leur JSON, par paquets de [BACKFILL_BATCH]. La liste est déjà utilisable : elle se complète
     * (photos, durées, catégories) au fil des paquets. Une fiche illisible est marquée remplie pour
     * ne pas être relue à chaque démarrage.
     */
    private fun backfillColumns() {
        val db = helper.writableDatabase
        val started = SystemClock.uptimeMillis()
        var done = 0
        var rounds = 0
        while (rounds++ < MAX_BACKFILL_ROUNDS) {
            val rows = ArrayList<Pair<String, String>>(BACKFILL_BATCH)
            db.rawQuery("SELECT r.id, r.json FROM recipes r LEFT JOIN summary s ON s.id = r.id " +
                "WHERE s.id IS NULL LIMIT $BACKFILL_BATCH", null).use { c ->
                while (c.moveToNext()) rows += c.getString(0) to c.getString(1)
            }
            if (rows.isEmpty()) break
            db.beginTransaction()
            try {
                for ((id, json) in rows) {
                    val r = try {
                        RecipeCodec.decode(json, RecipeSource.IMPORTED)
                    } catch (_: Exception) {
                        null
                    }
                    if (r == null) {
                        // Illisible : une ligne de liste minimale (titre déjà en base), pas de relecture.
                        putSummary(db, id, title = "", category = "", tags = "", image = "", minutes = 0,
                            source = RecipeSource.IMPORTED, machineSteps = 0, rating = 0.0, ratingCount = 0)
                        continue
                    }
                    db.execSQL("UPDATE recipes SET dedupe_key = ?, machine_steps = ?, rating_count = ? WHERE id = ?",
                        arrayOf(r.duplicateKey(), r.machineSteps, r.ratingCount, id))
                    putSummary(db, id, r.title, r.category, joinTags(r), r.image, r.totalMinutes,
                        r.source, r.machineSteps, r.rating, r.ratingCount)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            done += rows.size
            loadIndexFromColumns()
        }
        if (done > 0) Log.i("ToqueChef", "colonnes d'affichage remplies : $done recettes en ${SystemClock.uptimeMillis() - started} ms")
    }

    val count: Int get() = index.size

    /** Lecture d'une recette (rapide : une seule ligne). */
    fun get(id: String): Recipe? {
        helper.readableDatabase.rawQuery("SELECT json FROM recipes WHERE id = ?", arrayOf(id)).use { c ->
            if (!c.moveToFirst()) return null
            val r = try {
                RecipeCodec.decode(c.getString(0), RecipeSource.IMPORTED)
            } catch (_: Exception) {
                null
            } ?: return null
            return r.copy(favorite = isFavorite(id))
        }
    }

    fun isFavorite(id: String): Boolean = synchronized(favorites) { id in favorites }

    /**
     * Dates de mise à jour du site pour une liste de recettes déjà en base, sans retélécharger ni
     * relire les fiches : la liste sait ainsi trier « Récentes » dès la première synchro qui suit
     * l'arrivée de cette colonne.
     */
    fun setDates(dates: Map<String, String>) {
        if (dates.isEmpty()) return
        exec.execute {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                for ((id, date) in dates) {
                    if (date.isEmpty()) continue
                    db.execSQL("UPDATE summary SET date = ? WHERE id = ? AND date != ?", arrayOf(date, id, date))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    /** La recette avec les adaptations de l'utilisateur (quantités et pesées corrigées). */
    fun getAdjusted(id: String): Recipe? = get(id)?.let { it.adjusted(adjustmentsOf(it.id)) }

    /** Adaptations de l'utilisateur pour cette recette. Conservées d'une synchronisation à l'autre. */
    fun adjustmentsOf(id: String): RecipeAdjustments {
        if (!adjustmentsLoaded) loadAdjustments()
        return synchronized(adjustments) { adjustments[id] } ?: RecipeAdjustments()
    }

    private fun loadAdjustments() {
        synchronized(adjustments) {
            if (adjustmentsLoaded) return
            helper.readableDatabase.rawQuery("SELECT id, json FROM adjustments", null).use { c ->
                while (c.moveToNext()) {
                    val a = RecipeAdjustments.decode(c.getString(1))
                    if (!a.isEmpty) adjustments[c.getString(0)] = a
                }
            }
            adjustmentsLoaded = true
        }
    }

    private val adjustedListeners = ArrayList<(String) -> Unit>()

    /** Adaptations d'une recette changées (page de la recette) ; rappel sur le fil principal. */
    fun onAdjusted(l: (String) -> Unit): () -> Unit {
        synchronized(adjustedListeners) { adjustedListeners += l }
        return { synchronized(adjustedListeners) { adjustedListeners -= l } }
    }

    fun setAdjustments(id: String, a: RecipeAdjustments) {
        if (!adjustmentsLoaded) loadAdjustments()
        synchronized(adjustments) { if (a.isEmpty) adjustments.remove(id) else adjustments[id] = a }
        main.post { for (l in synchronized(adjustedListeners) { ArrayList(adjustedListeners) }) l(id) }
        exec.execute {
            val db = helper.writableDatabase
            if (a.isEmpty) db.delete("adjustments", "id = ?", arrayOf(id))
            else db.insertWithOnConflict("adjustments", null, ContentValues().apply {
                put("id", id)
                put("json", a.encode())
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun setFavorite(id: String, favorite: Boolean) {
        synchronized(favorites) { if (favorite) favorites += id else favorites -= id }
        exec.execute {
            val db = helper.writableDatabase
            if (favorite) db.execSQL("INSERT OR IGNORE INTO favorites (id) VALUES (?)", arrayOf(id))
            else db.execSQL("DELETE FROM favorites WHERE id = ?", arrayOf(id))
            loadIndexFromColumns()
        }
    }

    /**
     * Remplace tout le catalogue par l'import du jour (miroir de l'appli d'origine).
     * Les favoris sont conservés ; ceux marqués dans l'appli d'origine sont ajoutés.
     */
    fun replaceAll(recipes: List<Recipe>) {
        exec.submit { replaceAllNow(recipes) }.get()
    }

    private fun replaceAllNow(recipes: List<Recipe>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("recipes", null, null)
            db.delete("summary", null, null)
            val now = System.currentTimeMillis()
            for (r in recipes) {
                val v = ContentValues()
                v.put("id", r.id)
                v.put("title", r.title)
                v.put("json", RecipeCodec.encode(r.copy(favorite = false)))
                v.put("updated", now)
                putColumns(v, r)
                db.insertWithOnConflict("recipes", null, v, SQLiteDatabase.CONFLICT_REPLACE)
                putSummary(db, r)
                if (r.favorite) db.execSQL("INSERT OR IGNORE INTO favorites (id) VALUES (?)", arrayOf(r.id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        loadIndexFromColumns()
    }

    /** Écrit la ligne de liste (table `summary`) : c'est elle que le démarrage lit. */
    private fun putSummary(
        db: SQLiteDatabase, id: String, title: String, category: String, tags: String, image: String,
        minutes: Int, source: RecipeSource, machineSteps: Int, rating: Double, ratingCount: Int, date: String = "",
    ) {
        db.insertWithOnConflict("summary", null, ContentValues().apply {
            put("id", id)
            put("title", title)
            put("category", category)
            put("tags", tags)
            put("image", image)
            put("minutes", minutes)
            put("source", source.ordinal)
            put("machine_steps", machineSteps)
            put("rating", rating)
            put("rating_count", ratingCount)
            // Un titre sans lettre latine se normalise en chaîne vide : on garde alors le titre en
            // minuscules, sinon la ligne serait reprise indéfiniment par le remplissage.
            put("norm", TextNorm.normalize(title).ifEmpty { title.lowercase() })
            put("date", date)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** La même ligne, depuis une fiche complète. */
    private fun putSummary(db: SQLiteDatabase, r: Recipe) =
        putSummary(db, r.id, r.title, r.category, joinTags(r), r.image, r.totalMinutes, r.source,
            r.machineSteps, r.rating, r.ratingCount, r.date)

    /**
     * Les colonnes que la liste lit au démarrage, écrites en une fois avec la ligne. Les garder à
     * jour ici évite de relire le JSON plus tard ([backfillColumns] ne concerne que l'existant).
     */
    private fun putColumns(v: ContentValues, r: Recipe) {
        v.put("dedupe_key", r.duplicateKey())
        v.put("machine_steps", r.machineSteps)
        v.put("rating_count", r.ratingCount)
        v.put("minutes", r.totalMinutes)
        v.put("image", r.image)
        v.put("category", r.category)
        v.put("tags", joinTags(r))
        v.put("source", r.source.ordinal)
        v.put("rating", r.rating)
    }

    /**
     * Ajoute ou met à jour des recettes (favoris conservés). Les **ajouts** entrent dans l'index
     * vivant aussitôt, sans reconstruction : une recette synchronisée est visible et cherchable
     * immédiatement. Seules les **mises à jour** marquent le catalogue à reconstruire, et ce
     * rebuild est groupé (fin de synchro via [flushIndex], ou tout de suite si [rebuild]).
     */
    fun upsertAll(recipes: List<Recipe>, rebuild: Boolean = true) {
        exec.submit {
            val db = helper.writableDatabase
            val added = ArrayList<Recipe>()
            var changed = false
            db.beginTransaction()
            try {
                val now = System.currentTimeMillis()
                for (r in recipes) {
                    if (index.contains(r.id)) changed = true else added += r.copy(favorite = isFavorite(r.id))
                    val v = ContentValues()
                    v.put("id", r.id)
                    v.put("title", r.title)
                    v.put("json", RecipeCodec.encode(r.copy(favorite = false)))
                    v.put("updated", now)
                    putColumns(v, r)
                    db.insertWithOnConflict("recipes", null, v, SQLiteDatabase.CONFLICT_REPLACE)
                    putSummary(db, r)
                    // Ingrédients hors mémoire : le FTS sert la recherche « par ingrédients ».
                    db.delete("ingredients_fts", "recipe_id = ?", arrayOf(r.id))
                    db.execSQL("INSERT INTO ingredients_fts (recipe_id, text) VALUES (?, ?)", arrayOf(r.id, ingredientText(r)))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            for (r in added) index.append(r)
            if (added.isNotEmpty()) notifyChanged()
            if (changed) {
                if (rebuild) loadIndexFromColumns() else pendingRebuild = true
            }
        }.get()
    }

    /** Reconstruit l'index seulement si des recettes ont été mises à jour (pas pour un ajout). */
    fun flushIndex() {
        exec.submit {
            if (pendingRebuild) {
                pendingRebuild = false
                loadIndexFromColumns()
            }
        }.get()
    }

    /**
     * Diagnostic rapide des photos : [total, sans URL, fichier absent, présent]. Sans décodage
     * d'image, pour rester utilisable sur 3400 recettes.
     */
    fun photoStats(): IntArray = exec.submit<IntArray> {
        var total = 0
        var empty = 0
        var missing = 0
        helper.readableDatabase.rawQuery("SELECT json FROM recipes", null).use { c ->
            while (c.moveToNext()) {
                val r = try {
                    RecipeCodec.decode(c.getString(0), RecipeSource.IMPORTED)
                } catch (_: Exception) {
                    null
                } ?: continue
                total++
                if (r.image.isBlank()) {
                    empty++
                    continue
                }
                if (imageFileExact(r.image) == null) missing++ else Unit
            }
        }
        intArrayOf(total, empty, missing, total - empty - missing)
    }.get()

    /** Identifiants des recettes dont la photo est annoncée mais absente du disque. */
    fun missingPhotoIds(max: Int): List<String> = exec.submit<List<String>> {
        val out = ArrayList<String>()
        helper.readableDatabase.rawQuery("SELECT id, json FROM recipes", null).use { c ->
            while (c.moveToNext() && out.size < max) {
                val r = try {
                    RecipeCodec.decode(c.getString(1), RecipeSource.IMPORTED)
                } catch (_: Exception) {
                    null
                } ?: continue
                if (r.image.startsWith("http") && imageFileExact(r.image) == null) out += r.id
            }
        }
        out
    }.get()

    /** Identifiants de toutes les recettes enregistrées. */
    fun ids(): Set<String> = exec.submit<Set<String>> {
        val out = HashSet<String>()
        helper.readableDatabase.rawQuery("SELECT id FROM recipes", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        out
    }.get()

    /** Supprime les recettes absentes de [keep] (catalogue miroir de la source). */
    fun removeAllExcept(keep: Set<String>, rebuild: Boolean = true) {
        exec.submit {
            val db = helper.writableDatabase
            val gone = ArrayList<String>()
            db.rawQuery("SELECT id FROM recipes", null).use { c -> while (c.moveToNext()) c.getString(0).let { if (it !in keep) gone += it } }
            db.beginTransaction()
            try {
                for (id in gone) {
                    db.delete("recipes", "id = ?", arrayOf(id))
                    db.delete("ingredients_fts", "recipe_id = ?", arrayOf(id))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            if (rebuild) loadIndexFromColumns()
        }.get()
    }

    /** Recharge l'index de recherche (après des mises à jour sans [rebuild]). */
    fun refresh() {
        exec.submit { loadIndexFromColumns() }.get()
    }

    /**
     * Le site publie la même recette sous plusieurs appareils (MC2, MC3, MC0.5) et parfois en
     * communautaire. On ne garde qu'une version MC2 par contenu, **plus** les recettes
     * communautaires (leur contenu peut différer) ; les copies MC3/MC0.5 déjà couvertes sont
     * écartées. Voir [DupPolicy] pour les cas limites.
     */
    fun purgeDuplicates() = exec.submit {
        val db = helper.writableDatabase
        val groups = LinkedHashMap<String, MutableList<String>>()
        db.rawQuery("SELECT id, dedupe_key FROM recipes", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val key = c.getString(1) ?: ""
                if (key.isEmpty()) continue
                groups.getOrPut(key) { ArrayList(2) } += id
            }
        }
        val drop = ArrayList<String>()
        db.beginTransaction()
        try {
            for (ids in groups.values) {
                if (ids.size < 2) continue
                val candidates = ArrayList<DupCandidate>(ids.size)
                for (id in ids) {
                    val json = db.rawQuery("SELECT json FROM recipes WHERE id = ?", arrayOf(id)).use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: continue
                    val r = try {
                        RecipeCodec.decode(json, RecipeSource.IMPORTED)
                    } catch (_: Exception) {
                        null
                    } ?: continue
                    candidates += DupCandidate(id, r.origin, r.source, isFavorite(id), r.machineSteps, r.ratingCount)
                }
                if (candidates.size < 2) continue
                val keep = DupPolicy.keepers(candidates).toHashSet()
                for (item in candidates) {
                    if (item.id in keep) continue
                    drop += item.id
                    if (item.favorite && keep.none { isFavorite(it) }) {
                        db.execSQL("INSERT OR IGNORE INTO favorites (id) VALUES (?)", arrayOf(keep.first()))
                    }
                    db.delete("favorites", "id = ?", arrayOf(item.id))
                    db.delete("recipes", "id = ?", arrayOf(item.id))
                    db.delete("ingredients_fts", "recipe_id = ?", arrayOf(item.id))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (drop.isNotEmpty()) {
            loadIndexFromColumns()
            notifyChanged()
        }
    }.get()

    /** Texte FTS d'une recette : ingrédients normalisés (accents et pluriels neutralisés). */
    private fun ingredientText(r: Recipe): String =
        r.allIngredients.joinToString(" ") { i -> TextNorm.tokens(i.name).joinToString(" ") }

    /** Recherche par ingrédients dans le FTS : id -> nombre de termes voulus présents. */
    override fun idsFor(terms: List<String>): Map<String, Int> {
        val wanted = terms.map { TextNorm.tokens(it) }.filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return emptyMap()
        val counts = HashMap<String, Int>()
        val db = helper.readableDatabase
        for (tokens in wanted) {
            val match = tokens.joinToString(" ") { "$it*" }
            val ids = HashSet<String>()
            try {
                db.rawQuery("SELECT recipe_id FROM ingredients_fts WHERE text MATCH ?", arrayOf(match)).use { c ->
                    while (c.moveToNext()) ids += c.getString(0)
                }
            } catch (_: Exception) {
                continue
            }
            for (id in ids) counts[id] = (counts[id] ?: 0) + 1
        }
        return counts
    }

    /** « Réparer le catalogue » : remplit le FTS s'il est vide, puis reconstruit l'index. */
    fun repairCatalogue() = exec.submit {
        backfillIngredients()
        loadIndexFromColumns()
    }.get()

    /**
     * Supprime les fichiers des noms de base portés par plusieurs URL : leurs images ont été
     * téléchargées avec un User-Agent qui faisait renvoyer la même image générique. La passe
     * suivante les reprend, une fois, sans User-Agent.
     */
    fun clearCollidingPhotos(): Int = exec.submit<Int> {
        val urlsByBase = HashMap<String, MutableList<String>>()
        helper.readableDatabase.rawQuery("SELECT json FROM recipes", null).use { c ->
            while (c.moveToNext()) {
                val r = try {
                    RecipeCodec.decode(c.getString(0), RecipeSource.IMPORTED)
                } catch (_: Exception) {
                    null
                } ?: continue
                if (!r.image.startsWith("http")) continue
                val base = r.image.substringAfterLast('/').substringBefore('?')
                urlsByBase.getOrPut(base) { ArrayList(2) } += r.image
            }
        }
        var removed = 0
        for ((base, urls) in urlsByBase) {
            if (urls.size < 2) continue
            for (u in urls) {
                val f = File(imagesDir, McOnline.localPhotoName(u))
                if (f.exists() && f.delete()) removed++
            }
            for (n in listOf(base, "large-$base", "small-$base")) {
                val f = File(imagesDir, n)
                if (f.exists() && f.delete()) removed++
            }
        }
        photoPoolAt = 0
        removed
    }.get()

    @Volatile private var photoPool: List<File> = emptyList()
    @Volatile private var photoPoolAt = 0L

    /**
     * Photo de repli quand la photo exacte manque : n'importe laquelle du disque, choisie de
     * façon stable pour une recette donnée. Une carte ne doit jamais rester vide.
     */
    fun fallbackPhoto(seed: String): File? {
        val now = System.currentTimeMillis()
        if (now - photoPoolAt > 60_000) {
            synchronized(this) {
                if (now - photoPoolAt > 60_000) {
                    photoPool = imagesDir.listFiles()?.filter { it.isFile && it.length() > 0 } ?: emptyList()
                    photoPoolAt = now
                }
            }
        }
        val pool = photoPool
        if (pool.isEmpty()) return null
        val h = seed.hashCode().toLong()
        val i = ((if (h < 0) -h else h) % pool.size).toInt()
        return pool[i]
    }

    /**
     * Fichier **propre à cette URL** (nom + empreinte). C'est lui que la passe photos doit
     * exiger : deux recettes peuvent partager un nom de fichier avec des images différentes,
     * et l'ancien fichier au nom simple appartient à l'une des deux seulement.
     */
    fun imageFileExact(url: String): File? {
        if (!url.startsWith("http")) return null
        val f = File(imagesDir, McOnline.localPhotoName(url))
        return if (f.exists() && f.length() > 0) f else null
    }

    fun imageFile(name: String): File? {
        if (name.isBlank()) return null
        val clean = name.substringAfterLast('/').substringBefore('?')
        // D'abord le nom propre à l'URL (deux recettes peuvent partager « aioli.jpg »), puis les
        // anciens noms : fichiers déjà téléchargés, et photos copiées de l'appli d'origine.
        val candidates = ArrayList<String>(4)
        if (name.startsWith("http")) candidates += McOnline.localPhotoName(name)
        candidates += "large-$clean"
        candidates += clean
        candidates += "small-$clean"
        for (candidate in candidates) {
            val f = File(imagesDir, candidate)
            if (f.exists() && f.length() > 0) return f
        }
        return null
    }

    fun runInBackground(block: () -> Unit) = exec.execute(block)
}
