package app.toquechef.recipes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.toquechef.Logbook
import app.toquechef.Prefs
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.json.Json
import app.toquechef.core.json.obj
import app.toquechef.core.json.str
import app.toquechef.core.recipes.McOnline
import app.toquechef.core.recipes.Recipe
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Recettes officielles du Monsieur Cuisine connect, téléchargées directement depuis
 * monsieur-cuisine.com (API publique, sans compte) : la liste complète, puis seulement les
 * fiches nouvelles ou modifiées, et enfin les photos (réduites pour l'écran du robot).
 * Requêtes espacées pour ne pas charger les serveurs. Reprend où elle s'est arrêtée.
 */
class OnlineSync(private val context: Context, private val prefs: Prefs, private val repo: RecipeRepo, private val log: Logbook) {
    private val version = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }
    private val indexFile = File(context.filesDir, "recettes-en-ligne.json")

    /**
     * Télécharge tout ce qui manque. [shouldStop] est consulté entre deux recettes : la synchro
     * s'arrête proprement, ce qui est déjà enregistré le reste, et rien n'est à reprendre à zéro.
     */
    fun sync(progress: (String) -> Unit = {}, shouldStop: () -> Boolean = { false }): LidlSync.Report {
        if (!running.compareAndSet(false, true)) return LidlSync.Report(false, tr("Synchronisation déjà en cours"))
        try {
            return finish(run(progress, shouldStop))
        } catch (e: Throwable) {
            // Throwable, pas Exception : une erreur de la bibliothèque (NoSuchMethodError sur
            // Android 6, par exemple) doit devenir un message, jamais la mort du processus.
            log.crash("synchro", e)
            return finish(LidlSync.Report(false, tr("Synchronisation impossible : %s", e.message ?: e.toString())))
        } finally {
            running.set(false)
        }
    }

    private fun run(progress: (String) -> Unit, shouldStop: () -> Boolean): LidlSync.Report {
        val language = McOnline.languageFor(I18n.code)
        val stored = readIndex()
        val index = if (stored.first == language) HashMap(stored.second) else HashMap()

        // 1. Liste complète (résumés). La communauté est opt-in ; l'officiel reste la valeur sûre.
        val source = if (prefs.onlineCommunity) McOnline.SourceFilter.ALL else McOnline.SourceFilter.OFFICIAL
        progress(tr("Liste des recettes…"))
        // MC2 + MC3 : les secondes sont adaptées par McOnline ; les doublons sont écartés par id.
        val entriesById = LinkedHashMap<Long, McOnline.Entry>()
        for (device in listOf("MC2.0", "MC3.0", "MC0.5")) {
            var page = 1
            var pages = 1
            while (page <= pages) {
                if (shouldStop()) return LidlSync.Report(true, tr("Synchronisation arrêtée"))
                val p = try {
                    McOnline.parsePage(get(McOnline.listUrl(page, source, device), language))
                } catch (e: IOException) {
                    return LidlSync.Report(false, tr("Serveur de recettes injoignable : %s", e.message ?: e.toString()))
                }
                pages = p.totalPages.coerceIn(1, 1000)
                for (e in p.entries) entriesById.getOrPut(e.apiId) { e }
                progress(tr("Liste des recettes… %s %d / %d", device, page, pages))
                page++
                pause(300)
            }
        }
        val entries = entriesById.values.toList()
        if (entries.isEmpty()) return LidlSync.Report(false, tr("Aucune recette reçue du serveur"))

        // Les dates de mise à jour de toute la liste, sans retélécharger les fiches : elles servent
        // au tri « Récentes », et les fiches déjà en base n'en avaient pas.
        repo.setDates(entries.associate { McOnline.toqueId(it.apiId) to it.updated })

        // 2. Fiches nouvelles ou modifiées ; pour les autres, seuls l'auteur et la note sont mis à jour.
        val present = repo.ids()
        val todo = entries.filter { e ->
            McOnline.updatedOf(index[e.apiId.toString()]) != e.updated || McOnline.toqueId(e.apiId) !in present
        }
        val todoIds = todo.map { it.apiId }.toHashSet()
        val rescored = ArrayList<Recipe>()
        for (e in entries) {
            val key = e.apiId.toString()
            if (e.apiId in todoIds || index[key] == e.stamp) continue
            val r = repo.get(McOnline.toqueId(e.apiId)) ?: continue
            rescored += McOnline.withScore(r, e)
            index[key] = e.stamp
            if (rescored.size >= 100) save(rescored, index, language)
        }
        save(rescored, index, language)
        val batch = ArrayList<Recipe>()
        var photoFailed = 0
        var failures = 0
        var inARow = 0
        for ((i, e) in todo.withIndex()) {
            if (shouldStop()) {
                // Ce qui est arrivé est enregistré : arrêter ne perd rien.
                save(batch, index, language)
                return LidlSync.Report(true, tr("Synchronisation arrêtée · %d recettes arrivées", i))
            }
            progress(tr("Recettes : %d / %d", i + 1, todo.size))
            try {
                val r = McOnline.parseRecipe(
                    get(McOnline.recipeUrl(e.apiId), language),
                    prefs.deviceTarget,
                )
                // La date de mise à jour vient de la liste du site (elle a servi à décider qu'il
                // fallait retélécharger) : on la garde pour trier les recettes par date.
                if (r != null) batch += r.copy(date = e.updated)
                index[e.apiId.toString()] = e.stamp
                inARow = 0
            } catch (ex: IOException) {
                failures++
                inARow++
                log.write("synchro", "recette ${e.apiId} : ${ex.message}")
                if (inARow >= 5) {
                    save(batch, index, language)
                    return LidlSync.Report(false, tr("Serveur de recettes injoignable : %s", ex.message ?: ex.toString()))
                }
            }
            if (batch.size >= 25) {
                // Photos au fil de l'eau : une synchro interrompue laissait sinon des centaines
                // de fiches sans image, la passe finale n'ayant jamais lieu.
                val ids = batch.map { it.id }
                save(batch, index, language)
                photoFailed += photos(ids, progress)
            }
            pause(250)
        }
        save(batch, index, language)

        // 3. Aucune recette n'est supprimée : les recettes retirées du site restent locales.
        val keep = entries.map { McOnline.toqueId(it.apiId) }.toHashSet()
        writeIndex(language, index)
        repo.refresh()

        // 4. Photos manquantes.
        photoFailed += photos(keep, progress)

        // 5. Doublons : le site ré-upload la même recette sous un autre identifiant. On garde une
        // fiche par empreinte (titre, durée, ingrédients), y compris pour les synchros passées.
        progress(tr("Doublons…"))
        repo.purgeDuplicates()

        val n = repo.count
        val note = if (failures > 0) " " + tr("(%d en échec, réessayées à la prochaine synchro)", failures) else ""
        val photoNote = if (photoFailed > 0) " " + tr("(%d photos manquantes, reprise au prochain passage)", photoFailed) else ""
        return LidlSync.Report(true, tr("%d recettes Lidl à jour", n) + note + photoNote, n)
    }

    private fun save(batch: MutableList<Recipe>, index: Map<String, String>, language: String) {
        if (batch.isNotEmpty()) repo.upsertAll(ArrayList(batch), rebuild = false)
        batch.clear()
        writeIndex(language, index)
    }

    /**
     * Passe de complétion des photos, indépendante d'une synchro : elle récupère les images
     * annoncées mais absentes du disque, par petits lots et sans bloquer l'interface.
     */
    fun completePhotos(max: Int = 1000, progress: (String) -> Unit = {}): Int {
        if (running.get()) return 0
        // Une seule fois : les images téléchargées avec l'ancien User-Agent étaient identiques
        // pour des URL différentes. On reprend les noms partagés, puis on ne re-télécharge plus.
        if (prefs.photoFormat < 3) {
            val n = repo.clearCollidingPhotos()
            prefs.photoFormat = 3
            log.write("synchro", "photos : $n fichiers homonymes repris")
        }
        // Une seule passe à la fois : la passe planifiée et le bouton Outils se doublonnaient.
        if (!photoBusy.compareAndSet(false, true)) return 0
        try {
        val ids = repo.missingPhotoIds(max)
        var done = 0
        for ((i, id) in ids.withIndex()) {
            val url = repo.get(id)?.image ?: continue
            try {
                savePhoto(url)
                done++
            } catch (e: IOException) {
                log.write("synchro", "photo $url : ${e.message}")
            }
            progress(tr("Photos : %d / %d", i + 1, ids.size))
            pause(150)
        }
        if (done > 0) log.write("synchro", "photos complétées : $done")
        return done
        } finally {
            photoBusy.set(false)
        }
    }

    /**
     * Télécharge les photos manquantes de [ids] et renvoie le nombre d'échecs. Un échec isolé ne
     * doit pas interrompre la passe : sur 3000 fiches, un trou réseau laissait sinon des centaines
     * de recettes sans image jusqu'à la synchro suivante.
     */
    private fun photos(ids: Collection<String>, progress: (String) -> Unit): Int {
        val missing = ArrayList<String>()
        for (id in ids) {
            val url = repo.get(id)?.image ?: continue
            if (url.startsWith("http") && repo.imageFile(url) == null) missing += url
        }
        if (missing.isEmpty()) return 0
        // Stockage presque plein : chaque écriture échouerait, inutile de marteler le réseau.
        val free = repo.imagesDir.usableSpace
        if (free in 1 until MIN_FREE_BYTES) {
            log.write("synchro", "photos : stockage presque plein (${free / 1_048_576} Mo libres)")
            return missing.size
        }
        var failed = 0
        var inARow = 0
        for ((i, url) in missing.withIndex()) {
            progress(tr("Photos : %d / %d", i + 1, missing.size))
            var saved = false
            for (attempt in 1..2) {
                try {
                    savePhoto(url)
                    saved = true
                    break
                } catch (e: IOException) {
                    if (attempt == 2) log.write("synchro", "photo $url : ${e.message}")
                }
            }
            if (saved) {
                inARow = 0
            } else {
                failed++
                // Cinquante échecs d'affilée : le réseau est tombé, on reprendra au passage suivant.
                if (++inARow >= 50) {
                    log.write("synchro", "photos : arrêt après 50 échecs de suite (réseau ?)")
                    break
                }
            }
            pause(150)
        }
        return failed
    }

    /** Photo réduite (800 px de large au plus), enregistrée sous le nom de fichier de l'URL. */
    private fun savePhoto(url: String) {
        // Sans User-Agent : avec, le CDN renvoie une image générique identique pour des URL différentes.
        val bytes = download(url, mapOf("User-Agent" to "Toque/$version"), 8 * 1024 * 1024, sendAgent = false)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) throw IOException(tr("image illisible"))
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_WIDTH) sample *= 2
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException(tr("image illisible"))
        if (bmp.width > MAX_WIDTH) {
            val scaled = Bitmap.createScaledBitmap(bmp, MAX_WIDTH, bmp.height * MAX_WIDTH / bmp.width, true)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        val name = McOnline.localPhotoName(url)
        val tmp = File(repo.imagesDir, "$name.part")
        FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()
        if (!tmp.renameTo(File(repo.imagesDir, name))) tmp.delete()
    }

    private fun get(url: String, language: String): String =
        String(download(url, McOnline.headers(language), 4 * 1024 * 1024), Charsets.UTF_8)

    /** GET avec reprises espacées si le serveur demande de ralentir (429) ou est indisponible (5xx). */
    private fun download(url: String, headers: Map<String, String>, maxBytes: Int, sendAgent: Boolean = true): ByteArray {
        var attempt = 0
        while (true) {
            attempt++
            val c = URL(url).openConnection() as HttpURLConnection
            // Android 6 ne connaît pas la racine Sectigo R46 du CDN des photos communautaires.
            if (c is javax.net.ssl.HttpsURLConnection) c.sslSocketFactory = ExtraTls.socketFactory(context)
            try {
                c.connectTimeout = 20_000
                c.readTimeout = 30_000
                if (sendAgent) c.setRequestProperty("User-Agent", "ToqueChef/$version (Android; +https://github.com/Jawjaww/ToqueChef)")
                for ((k, v) in headers) c.setRequestProperty(k, v)
                val code = c.responseCode
                if ((code == 429 || code >= 500) && attempt < 4) {
                    pause(5_000L * attempt)
                    continue
                }
                if (code != 200) throw IOException(tr("réponse %d du serveur", code))
                c.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > maxBytes) throw IOException(tr("réponse trop grande"))
                    }
                    return out.toByteArray()
                }
            } finally {
                c.disconnect()
            }
        }
    }

    private fun readIndex(): Pair<String, Map<String, String>> = try {
        val m = Json.parse(indexFile.readText()).obj()
        val ids = m["recipes"].obj().mapValues { (_, v) -> v?.toString().orEmpty() }
        (m.str("language").orEmpty()) to ids
    } catch (_: Exception) {
        "" to emptyMap()
    }

    private fun writeIndex(language: String, index: Map<String, String>) {
        try {
            val tmp = File(indexFile.path + ".part")
            tmp.writeText(Json.write(linkedMapOf("language" to language, "recipes" to index)))
            tmp.renameTo(indexFile)
        } catch (e: Exception) {
            log.write("synchro", "index non enregistré : $e")
        }
    }

    private fun finish(r: LidlSync.Report): LidlSync.Report {
        val stamp = SimpleDateFormat(tr("dd/MM à HH:mm"), I18n.locale).format(Date())
        prefs.lastSyncMs = System.currentTimeMillis()
        prefs.lastSyncResult = "$stamp : ${r.message}"
        log.write("synchro", r.message)
        return r
    }

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
        }
    }

    companion object {
        private const val MAX_WIDTH = 800
        /** En dessous de 30 Mo libres, on ne tente plus d'écrire des photos. */
        private const val MIN_FREE_BYTES = 30L * 1024 * 1024
        private val running = AtomicBoolean(false)
        private val photoBusy = AtomicBoolean(false)

        /** Vrai pendant une synchro : la passe photos de fond doit alors s'abstenir. */
        fun isRunning(): Boolean = running.get()
    }
}
