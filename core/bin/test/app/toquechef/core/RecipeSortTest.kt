package app.toquechef.core

import app.toquechef.core.i18n.I18n
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeFilter
import app.toquechef.core.recipes.RecipeSort
import app.toquechef.core.recipes.SearchIndex
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Ordre de la liste : alphabétique (favoris d'abord), récentes (date du site, la plus récente
 * d'abord, les fiches sans date en dernier), mieux notées.
 */
class RecipeSortTest {
    @Before fun french() {
        I18n.select("fr")
    }

    private fun r(id: String, title: String, date: String = "", rating: Double = 0.0, count: Int = 0, fav: Boolean = false) =
        Recipe(id = id, title = title, date = date, rating = rating, ratingCount = count, favorite = fav, totalMinutes = 20)

    private val recipes = listOf(
        r("a", "Blanquette", rating = 4.8, count = 12),
        r("b", "Tarte aux pommes", date = "2026-04-19 09:00:02", rating = 4.1, count = 300),
        r("c", "Curry de poulet", date = "2026-11-28 18:30:00", rating = 4.9, count = 4, fav = true),
        r("d", "Soupe de lentilles", date = "2025-01-02 10:00:00", rating = 0.0, count = 0),
    )

    private val index = SearchIndex.of(recipes)

    private fun ids(sort: RecipeSort) =
        index.search("", RecipeFilter(), sort).map { it.entry.id }

    @Test fun alphabeticalKeepsFavouritesFirst() {
        // Curry, Blanquette, Soupe, Tarte — le favori passe devant son ordre alphabétique.
        assertEquals(listOf("c", "a", "d", "b"), ids(RecipeSort.ALPHA))
    }

    @Test fun recentPutsTheLatestFirstAndTheUndatedLast() {
        // 2026-11-28, puis 2026-04-19, puis 2025-01-02, puis la fiche sans date.
        assertEquals(listOf("c", "b", "d", "a"), ids(RecipeSort.RECENT))
    }

    @Test fun bestRatedFirstThenTheMostReviewed() {
        assertEquals(listOf("c", "a", "b", "d"), ids(RecipeSort.RATED))
        // À note égale, celle qui a le plus d'avis passe devant ; sans note, en dernier.
        val tie = SearchIndex.of(listOf(
            r("x", "Un", rating = 4.0, count = 2),
            r("y", "Deux", rating = 4.0, count = 90),
            r("z", "Trois", rating = 0.0),
        ))
        assertEquals(listOf("y", "x", "z"), tie.search("", RecipeFilter(), RecipeSort.RATED).map { it.entry.id })
    }

    @Test fun aSearchPutsRelevanceBeforeTheChosenOrder() {
        val hits = index.search("tarte", RecipeFilter(), RecipeSort.RECENT)
        assertEquals("b", hits.first().entry.id)
    }

    @Test fun theOrderKeySurvivesThePreference() {
        assertEquals(RecipeSort.RECENT, RecipeSort.of("recent"))
        assertEquals(RecipeSort.RATED, RecipeSort.of("rated"))
        assertEquals(RecipeSort.ALPHA, RecipeSort.of("n'importe quoi"))
        assertEquals(RecipeSort.ALPHA, RecipeSort.of(null))
    }

    @Test fun theDateSurvivesTheRecipeCodec() {
        val text = app.toquechef.core.recipes.RecipeCodec.encode(recipes[1])
        val back = app.toquechef.core.recipes.RecipeCodec.decode(text)!!
        assertEquals("2026-04-19 09:00:02", back.date)
        // Une recette qui n'a pas de date la garde vide.
        assertEquals("", app.toquechef.core.recipes.RecipeCodec.decode(
            app.toquechef.core.recipes.RecipeCodec.encode(recipes[0]))!!.date)
    }
}
