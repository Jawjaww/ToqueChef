package app.toquechef.core.recipes

import java.text.Normalizer

object TextNorm {
    private val MARKS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val STOP = hashSetOf(
        "de", "du", "des", "la", "le", "les", "l", "d", "et", "a", "au", "aux", "en", "un", "une",
        "pour", "sur", "par", "ou", "son", "sa", "ses", "mon", "ma", "mes", "the", "of", "with", "y",
        "recette", "recettes",
    )

    fun normalize(s: String): String {
        var t = s.lowercase().replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")
        t = Normalizer.normalize(t, Normalizer.Form.NFD)
        t = MARKS.replace(t, "")
        t = NON_ALNUM.replace(t, " ")
        return t.trim()
    }

    /** Pluriels français simples : pommes -> pomme, choux -> chou, gâteaux -> gateau. */
    fun stem(w: String): String = when {
        w.length > 4 && w.endsWith("aux") -> w.dropLast(1)
        w.length > 3 && (w.endsWith("s") || w.endsWith("x")) && !w.endsWith("ss") -> w.dropLast(1)
        else -> w
    }

    fun tokens(s: String, keepStopWords: Boolean = false): List<String> =
        tokensFromNormalized(normalize(s), keepStopWords)

    /** Mots d'un texte **déjà** passé par [normalize] : la liste des recettes enregistre ce texte, on ne le refait pas. */
    fun tokensFromNormalized(n: String, keepStopWords: Boolean = false): List<String> {
        if (n.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        for (w in n.split(' ')) {
            if (w.isEmpty()) continue
            if (!keepStopWords && w in STOP) continue
            out += stem(w)
        }
        return out
    }

    /** Distance de Damerau-Levenshtein (transpositions adjacentes) bornée par [max]. */
    fun distance(a: String, b: String, max: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        val n = a.length
        val m = b.length
        var prev2 = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
            val t = prev2
            prev2 = prev
            prev = cur
            cur = t
        }
        return prev[m]
    }
}

/** Ordre de la liste de recettes. */
enum class RecipeSort(val key: String) {
    /** Favoris d'abord, puis alphabétique : l'ordre historique. */
    ALPHA("alpha"),
    /** Dernière mise à jour sur le site, la plus récente d'abord ; les fiches sans date en dernier. */
    RECENT("recent"),
    /** Meilleure note d'abord, à note égale la mieux notée (plus d'avis). */
    RATED("rated");

    companion object {
        fun of(key: String?): RecipeSort = values().firstOrNull { it.key == key } ?: ALPHA
    }
}

/** Filtres de la liste de recettes. */
data class RecipeFilter(
    val category: String = "",
    val favoritesOnly: Boolean = false,
    val source: RecipeSource? = null,
    val maxMinutes: Int = 0,
)

/** Recherche par ingrédients hors mémoire : renvoie l'identifiant de recette -> nombre de termes trouvés. */
interface IngredientIndex {
    fun idsFor(terms: List<String>): Map<String, Int>
}

/**
 * Index de recherche en mémoire, volontairement réduit : titre, catégories et tags.
 *
 * Les ingrédients et les étapes ne sont plus indexés ici : c'était l'essentiel du tas sur
 * cette tablette d'1 Go, et la cause des OutOfMemoryError. La recherche par ingrédients est
 * déléguée à [IngredientIndex] (FTS de la base, sur disque) ; celle des étapes n'est plus
 * proposée. On construit l'index recette par recette avec [Builder], sans jamais garder la
 * liste complète des recettes en mémoire.
 */
class SearchIndex private constructor(
    private val entryList: MutableList<Entry>,
    private var vocabulary: Array<String>,
    private val postings: HashMap<String, HashMap<Int, Int>>,
    private val ingredients: IngredientIndex?,
    /** Faux tant que les mots des titres n'ont pas été indexés (voir [ensurePostings]). */
    postingsReady: Boolean = true,
) {

    val entries: List<Entry> get() = synchronized(lock) { ArrayList(entryList) }

    /** Nombre de recettes indexées (sans copier la liste). */
    val size: Int get() = synchronized(lock) { entryList.size }

    /** Une recette par son identifiant, sans parcourir la liste. */
    fun find(id: String): Entry? = synchronized(lock) { byId[id] }

    /** Ajout et recherche partagent ce verrou : l'index peut grandir pendant qu'on cherche. */
    private val lock = Any()
    private var vocabDirty = false
    /** Les mots ne sont pas encore indexés : coûteux (normalisation + découpage de 3 300 titres). */
    private var postingsReady = postingsReady
    /** Catégories, recalculées au prochain appel après un ajout (l'index grandit par morceaux). */
    private var cats: List<String>? = null

    class Entry(
        val id: String,
        val title: String,
        val category: String,
        val tags: List<String>,
        val favorite: Boolean,
        val source: RecipeSource,
        val totalMinutes: Int,
        val image: String,
        val machineSteps: Int,
        val normTitle: String,
        val rating: Double = 0.0,
        val ratingCount: Int = 0,
        /** Dernière mise à jour sur le site (« 2026-04-19 09:00:02 ») ; vide si inconnue. */
        val date: String = "",
    )

    data class Hit(val entry: Entry, val score: Double, val matched: Int)

    private val byId: HashMap<String, Entry> = HashMap<String, Entry>().apply {
        for (e in this@SearchIndex.entryList) put(e.id, e)
    }

    fun contains(id: String): Boolean = synchronized(lock) { byId.containsKey(id) }

    /**
     * Ajoute une recette à l'index vivant, sans reconstruction : c'est ce qui rend une recette
     * nouvellement synchronisée immédiatement visible et cherchable.
     */
    fun append(r: Recipe) {
        synchronized(lock) {
            if (byId.containsKey(r.id)) return
            val index = entryList.size
            val e = Entry(r.id, r.title, r.category, r.tags, r.favorite, r.source, r.totalMinutes, r.image,
                r.machineSteps, TextNorm.normalize(r.title), r.rating, r.ratingCount)
            entryList += e
            byId[r.id] = e
            if (postingsReady) {
                fun addText(text: String, w: Int) {
                    for (t in TextNorm.tokens(text)) {
                        val p = postings.getOrPut(t) { HashMap(4) }
                        val old = p[index] ?: 0
                        if (w > old) p[index] = w
                    }
                }
                addText(r.title, W_TITLE)
                addText(r.category, W_TAG)
                for (t in r.tags) addText(t, W_TAG)
                vocabDirty = true
            }
            cats = null
        }
    }

    /**
     * Indexe les mots des titres, catégories et étiquettes. Fait après coup et **une seule fois** :
     * c'est ce qui permet d'afficher la liste sans attendre la normalisation de 3 300 titres.
     */
    fun ensurePostings() = synchronized(lock) { ensurePostingsLocked() }

    private fun ensurePostingsLocked() {
        if (postingsReady) return
        for ((index, e) in entryList.withIndex()) {
            fun addWords(words: List<String>, w: Int) {
                for (t in words) {
                    val p = postings.getOrPut(t) { HashMap(4) }
                    val old = p[index] ?: 0
                    if (w > old) p[index] = w
                }
            }
            // Le titre est déjà normalisé : on ne refait que le découpage et le radical.
            addWords(TextNorm.tokensFromNormalized(e.normTitle), W_TITLE)
            addWords(TextNorm.tokens(e.category), W_TAG)
            for (t in e.tags) addWords(TextNorm.tokens(t), W_TAG)
        }
        postingsReady = true
        vocabDirty = true
    }

    private fun vocab(): Array<String> {
        if (vocabDirty) {
            vocabulary = postings.keys.toTypedArray().also { java.util.Arrays.sort(it) }
            vocabDirty = false
        }
        return vocabulary
    }

    /** Construit l'index recette par recette : pic mémoire = une recette + les postings. */
    class Builder(private val ingredients: IngredientIndex? = null, private val withPostings: Boolean = true) {
        private val list = ArrayList<Entry>()
        private val postings = HashMap<String, HashMap<Int, Int>>()

        val size: Int get() = list.size

        fun add(r: Recipe): Builder = addEntry(
            Entry(r.id, r.title, r.category, r.tags, r.favorite, r.source, r.totalMinutes, r.image,
                r.machineSteps, TextNorm.normalize(r.title), r.rating, r.ratingCount, r.date),
        )

        /** Ajout d'une entrée déjà construite : la liste se lit depuis la base, sans décoder de fiche. */
        fun addEntry(e: Entry): Builder {
            val index = list.size
            list += e
            if (withPostings) {
                fun addText(text: String, w: Int) {
                    for (t in TextNorm.tokens(text)) {
                        val p = postings.getOrPut(t) { HashMap(4) }
                        val old = p[index] ?: 0
                        if (w > old) p[index] = w
                    }
                }
                addText(e.title, W_TITLE)
                addText(e.category, W_TAG)
                for (t in e.tags) addText(t, W_TAG)
            }
            return this
        }

        fun build(): SearchIndex {
            val vocabulary = postings.keys.toTypedArray().also { java.util.Arrays.sort(it) }
            return SearchIndex(ArrayList(list), vocabulary, postings, ingredients, postingsReady = withPostings)
        }
    }

    companion object {
        private const val W_TITLE = 10
        private const val W_TAG = 5

        fun of(recipes: List<Recipe>, ingredients: IngredientIndex? = null): SearchIndex =
            Builder(ingredients).apply { for (r in recipes) add(r) }.build()
    }

    val categories: List<String>
        get() = synchronized(lock) {
            cats ?: entryList.map { it.category }.filter { it.isNotBlank() }.distinct()
                .sortedBy { TextNorm.normalize(it) }.also { cats = it }
        }

    private fun prefixMatches(token: String): List<String> {
        val vocab = vocab()
        var lo = java.util.Arrays.binarySearch(vocab, token)
        if (lo < 0) lo = -lo - 1
        val out = ArrayList<String>()
        var i = lo
        while (i < vocab.size && vocab[i].startsWith(token) && out.size < 64) {
            out += vocab[i]
            i++
        }
        return out
    }

    /** Termes candidats pour un mot de la requête, avec leur qualité de correspondance. */
    private fun candidates(token: String): Map<String, Double> {
        val c = HashMap<String, Double>()
        if (postings.containsKey(token)) c[token] = 1.0
        if (token.length >= 2) for (t in prefixMatches(token)) if (t != token) c[t] = maxOf(c[t] ?: 0.0, 0.75)
        if (token.length >= 4) {
            val max = if (token.length >= 8) 2 else 1
            for (t in vocab()) {
                if (c.containsKey(t)) continue
                if (kotlin.math.abs(t.length - token.length) > max) continue
                if (t[0] != token[0] && token.length < 6) continue
                val d = TextNorm.distance(token, t, max)
                if (d <= max) c[t] = if (d == 1) 0.55 else 0.35
            }
        }
        return c
    }

    private fun accepts(e: Entry, f: RecipeFilter): Boolean {
        if (f.category.isNotEmpty() && e.category != f.category) return false
        if (f.favoritesOnly && !e.favorite) return false
        if (f.source != null && e.source != f.source) return false
        if (f.maxMinutes > 0 && (e.totalMinutes <= 0 || e.totalMinutes > f.maxMinutes)) return false
        return true
    }

    fun search(
        query: String,
        filter: RecipeFilter = RecipeFilter(),
        sort: RecipeSort = RecipeSort.ALPHA,
        limit: Int = Int.MAX_VALUE,
    ): List<Hit> = synchronized(lock) {
        val tokens = TextNorm.tokens(query).distinct()
        if (tokens.isEmpty()) {
            // La liste entière ne dépend pas des mots : elle s'affiche même si l'index des mots
            // est encore en train de se construire.
            return entries.filter { accepts(it, filter) }
                .map { Hit(it, 0.0, 0) }
                .sortedWith(order(sort))
                .take(limit)
        }
        ensurePostingsLocked()
        val perToken = tokens.map { tok ->
            val scores = HashMap<Int, Double>()
            for ((term, quality) in candidates(tok)) {
                val p = postings[term] ?: continue
                for ((doc, weight) in p) {
                    val s = quality * weight
                    if (s > (scores[doc] ?: 0.0)) scores[doc] = s
                }
            }
            scores
        }
        val normQuery = TextNorm.normalize(query)
        val totals = HashMap<Int, Double>()
        val counts = HashMap<Int, Int>()
        for (scores in perToken) for ((doc, s) in scores) {
            totals[doc] = (totals[doc] ?: 0.0) + s
            counts[doc] = (counts[doc] ?: 0) + 1
        }
        val hits = ArrayList<Hit>()
        for ((doc, total) in totals) {
            val e = entries[doc]
            if (!accepts(e, filter)) continue
            val matched = counts[doc] ?: 0
            var score = total
            if (matched == tokens.size) score += 100.0
            if (e.normTitle.startsWith(normQuery)) score += 20.0 else if (e.normTitle.contains(normQuery)) score += 10.0
            if (e.favorite) score += 1.0
            hits += Hit(e, score, matched)
        }
        val full = hits.filter { it.matched == tokens.size }
        val result = if (full.isNotEmpty()) full else hits
        // La pertinence passe avant l'ordre choisi ; à pertinence égale, l'ordre de la liste.
        val byScore = compareByDescending<Hit> { it.score }
        return result.sortedWith(byScore.then(order(sort))).take(limit)
    }

    /**
     * Comparateur de l'ordre choisi.
     *
     * - [RecipeSort.ALPHA] : favoris d'abord, puis alphabétique.
     * - [RecipeSort.RECENT] : les dates du site s'écrivent « 2026-04-19 09:00:02 », donc l'ordre
     *   alphabétique est l'ordre chronologique ; les fiches sans date (import de l'appli d'origine)
     *   passent en dernier.
     * - [RecipeSort.RATED] : meilleure note d'abord, puis celle qui a le plus d'avis.
     */
    private fun order(sort: RecipeSort): Comparator<Hit> = when (sort) {
        RecipeSort.ALPHA -> compareByDescending<Hit> { it.entry.favorite }.thenBy { it.entry.normTitle }
        RecipeSort.RECENT -> compareBy<Hit> { it.entry.date.isEmpty() }.thenByDescending { it.entry.date }.thenBy { it.entry.normTitle }
        RecipeSort.RATED -> compareByDescending<Hit> { it.entry.rating }.thenByDescending { it.entry.ratingCount }.thenBy { it.entry.normTitle }
    }

    /**
     * « Qu'est-ce que je peux faire avec… » : cherche les ingrédients dans le FTS de la base et
     * classe par nombre d'ingrédients présents. Séparé de [search] pour ne pas peser sur la RAM.
     */
    fun withIngredients(list: List<String>, filter: RecipeFilter = RecipeFilter(), limit: Int = Int.MAX_VALUE): List<Hit> = synchronized(lock) {
        val wanted = list.map { it.trim() }.filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return emptyList()
        val lookup = ingredients ?: return emptyList()
        val matched = lookup.idsFor(wanted)
        val out = ArrayList<Hit>(matched.size)
        for ((id, count) in matched) {
            val e = byId[id] ?: continue
            if (!accepts(e, filter)) continue
            out += Hit(e, count.toDouble(), count)
        }
        return out.sortedWith(compareByDescending<Hit> { it.matched }.thenBy { it.entry.normTitle }).take(limit)
    }
}
