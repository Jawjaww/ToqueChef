package app.toquechef.recipes

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper
import app.toquechef.core.recipes.Recipe
import android.util.Log
import app.toquechef.core.recipes.DupCandidate
import app.toquechef.core.recipes.DupPolicy
import app.toquechef.core.recipes.IngredientIndex
import app.toquechef.core.recipes.McOnline
import app.toquechef.core.recipes.RecipeCodec
import app.toquechef.core.recipes.RecipeSource
import app.toquechef.core.recipes.SearchIndex
import app.toquechef.core.recipes.TextNorm
import java.io.File
import java.util.concurrent.Executors

/**
 * Recettes Lidl copiées localement (SQLite) + index de recherche en mémoire.
 * L'appli fonctionne entièrement hors ligne ; seule la synchro passe par le réseau.
 */
class RecipeRepo(private val context: Context) : IngredientIndex {
    private val helper = object : SQLiteOpenHelper(context, "recettes.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE recipes (id TEXT PRIMARY KEY, title TEXT NOT NULL, json TEXT NOT NULL, updated INTEGER NOT NULL, dedupe_key TEXT NOT NULL DEFAULT '', machine_steps INTEGER NOT NULL DEFAULT 0, rating_count INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE favorites (id TEXT PRIMARY KEY)")
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS ingredients_fts USING fts4(recipe_id, text)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN dedupe_key TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN machine_steps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipes ADD COLUMN rating_count INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS ingredients_fts USING fts4(recipe_id, text)")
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

    val imagesDir: File get() = File(context.filesDir, "images").apply { mkdirs() }

    fun onChange(l: () -> Unit): () -> Unit {
        listeners += l
        return { listeners -= l }
    }

    private fun notifyChanged() = main.post { for (l in ArrayList(listeners)) l() }

    fun load() = exec.execute {
        migrateRows()
        rebuild()
        // Base migrée depuis la v1 : le FTS des ingrédients est vide, on le remplit en fond.
        backfillIngredients()
    }

    /** Bases migrées depuis la v1 : les colonnes ajoutées sont vides, on les remplit depuis le JSON. */
    private fun migrateRows() {
        val db = helper.writableDatabase
        val ids = ArrayList<String>()
        db.rawQuery("SELECT id FROM recipes WHERE dedupe_key = ''", null).use { c ->
            while (c.moveToNext()) ids += c.getString(0)
        }
        if (ids.isEmpty()) return
        db.beginTransaction()
        try {
            for (id in ids) {
                val json = db.rawQuery("SELECT json FROM recipes WHERE id = ?", arrayOf(id)).use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: continue
                val r = try {
                    RecipeCodec.decode(json, RecipeSource.IMPORTED)
                } catch (_: Exception) {
                    null
                } ?: continue
                db.execSQL(
                    "UPDATE recipes SET dedupe_key = ?, machine_steps = ?, rating_count = ? WHERE id = ?",
                    arrayOf(r.duplicateKey(), r.machineSteps, r.ratingCount, id),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        Log.i("ToqueChef", "colonnes de dédoublonnage remplies : ${ids.size}")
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
    private fun rebuild() {
        val db = helper.readableDatabase
        val favs = HashSet<String>()
        db.rawQuery("SELECT id FROM favorites", null).use { c -> while (c.moveToNext()) favs += c.getString(0) }
        synchronized(favorites) {
            favorites.clear()
            favorites += favs
        }
        try {
            val builder = SearchIndex.Builder(this)
            db.rawQuery("SELECT json FROM recipes", null).use { c ->
                while (c.moveToNext()) {
                    val r = try {
                        RecipeCodec.decode(c.getString(0), RecipeSource.IMPORTED)
                    } catch (_: Exception) {
                        null
                    }
                    if (r == null) continue
                    builder.add(r.copy(favorite = r.id in favs))
                }
            }
            index = builder.build()
        } catch (t: Throwable) {
            // On ne remplace pas un index utilisable par rien : la réparation reste possible.
            Log.e("ToqueChef", "index non reconstruit (${t.javaClass.simpleName}) : ${index.entries.size} recettes conservées")
        }
        loaded = true
        notifyChanged()
    }

    val count: Int get() = index.entries.size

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

    fun setFavorite(id: String, favorite: Boolean) {
        synchronized(favorites) { if (favorite) favorites += id else favorites -= id }
        exec.execute {
            val db = helper.writableDatabase
            if (favorite) db.execSQL("INSERT OR IGNORE INTO favorites (id) VALUES (?)", arrayOf(id))
            else db.execSQL("DELETE FROM favorites WHERE id = ?", arrayOf(id))
            rebuild()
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
            val now = System.currentTimeMillis()
            for (r in recipes) {
                val v = ContentValues()
                v.put("id", r.id)
                v.put("title", r.title)
                v.put("json", RecipeCodec.encode(r.copy(favorite = false)))
                v.put("updated", now)
                db.insertWithOnConflict("recipes", null, v, SQLiteDatabase.CONFLICT_REPLACE)
                if (r.favorite) db.execSQL("INSERT OR IGNORE INTO favorites (id) VALUES (?)", arrayOf(r.id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        rebuild()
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
                    v.put("dedupe_key", r.duplicateKey())
                    v.put("machine_steps", r.machineSteps)
                    v.put("rating_count", r.ratingCount)
                    db.insertWithOnConflict("recipes", null, v, SQLiteDatabase.CONFLICT_REPLACE)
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
                if (rebuild) rebuild() else pendingRebuild = true
            }
        }.get()
    }

    /** Reconstruit l'index seulement si des recettes ont été mises à jour (pas pour un ajout). */
    fun flushIndex() {
        exec.submit {
            if (pendingRebuild) {
                pendingRebuild = false
                rebuild()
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
            if (rebuild) rebuild()
        }.get()
    }

    /** Recharge l'index de recherche (après des mises à jour sans [rebuild]). */
    fun refresh() {
        exec.submit { rebuild() }.get()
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
            rebuild()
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
        rebuild()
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
