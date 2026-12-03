package app.toquechef.recipes

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.toquechef.Http
import app.toquechef.core.i18n.I18n
import app.toquechef.core.recipes.McOnline

/**
 * Avis publics des recettes de monsieur-cuisine.com, lus à l'ouverture de la fiche.
 *
 * Stratégie : **le moins de travail possible pour la tablette**. Un avis déjà lu ne se retélécharge
 * jamais — ni au bout d'un temps, ni quand il change. Peu importe qu'un avis date : trois avis
 * suffisent à se faire une idée, et qui veut la discussion à jour va sur le site.
 *
 * Deux niveaux de cache, du plus rapide au plus lent :
 *  - en mémoire ([cache], 40 pages) : quelques microsecondes, pour la session en cours ;
 *  - sur disque ([store], fichier `avis.db`) : quelques millisecondes et un décodage JSON, mais
 *    il survit au redémarrage et marche hors ligne. Rien n'y est jamais supprimé : une page lue
 *    une fois est une page gratuite pour toujours.
 *
 * Le réseau n'est donc sollicité qu'**une seule fois par page et par recette**, dans toute la vie
 * de l'application sur le robot.
 */
class Reviews(context: Context) {
    private val app = context.applicationContext
    private val language: String get() = McOnline.languageFor(I18n.code)

    private val cache = object : LinkedHashMap<String, McOnline.ReviewPage>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, McOnline.ReviewPage>?) = size > 40
    }

    /** Page [page] des avis ; lève une exception si rien n'est en cache et que le site est injoignable. */
    fun load(apiId: Long, page: Int): McOnline.ReviewPage {
        val key = "$language/$apiId/$page"
        synchronized(cache) { cache[key] }?.let { return it }
        stored(key)?.let { text ->
            val parsed = try {
                McOnline.parseReviews(text)
            } catch (_: Exception) {
                null
            }
            if (parsed != null) {
                synchronized(cache) { cache[key] = parsed }
                return parsed
            }
        }
        val text = Http.get(McOnline.reviewsUrl(apiId, page), McOnline.reviewHeaders(language)).body
        val parsed = McOnline.parseReviews(text)
        synchronized(cache) { cache[key] = parsed }
        // Une réponse vide est enregistrée aussi : la recette n'a pas d'avis, inutile de redemander.
        save(key, text)
        return parsed
    }

    // ------------------------------------------------------------------ disque

    private val store: SQLiteOpenHelper by lazy {
        object : SQLiteOpenHelper(app, "avis.db", null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE reviews (key TEXT PRIMARY KEY, json TEXT NOT NULL, fetched INTEGER NOT NULL)")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
    }

    private fun stored(key: String): String? = try {
        store.readableDatabase.rawQuery("SELECT json FROM reviews WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun save(key: String, json: String) {
        try {
            store.writableDatabase.execSQL(
                "INSERT OR REPLACE INTO reviews (key, json, fetched) VALUES (?, ?, ?)",
                arrayOf(key, json, System.currentTimeMillis()),
            )
        } catch (_: Exception) {
            // Un cache qui n'écrit pas ne doit pas empêcher d'afficher ce qu'on vient de lire.
        }
    }
}
