package app.toquechef.core

import app.toquechef.core.recipes.DupCandidate
import app.toquechef.core.recipes.DupPolicy
import app.toquechef.core.recipes.RecipeOrigin
import app.toquechef.core.recipes.RecipeSource
import org.junit.Assert.assertEquals
import org.junit.Test

class DupPolicyTest {

    private fun c(id: String, origin: RecipeOrigin, source: RecipeSource = RecipeSource.IMPORTED,
                  favorite: Boolean = false, steps: Int = 0, rating: Int = 0) =
        DupCandidate(id, origin, source, favorite, steps, rating)

    @Test fun mc2WinsOverMc3() {
        val keep = DupPolicy.keepers(listOf(c("mc3", RecipeOrigin.MC3_ADAPTED), c("mc2", RecipeOrigin.MC2)))
        assertEquals(listOf("mc2"), keep)
    }

    @Test fun communityIsKeptWithMc2() {
        val keep = DupPolicy.keepers(
            listOf(c("mc2", RecipeOrigin.MC2), c("comm", RecipeOrigin.MC2, RecipeSource.COMMUNITY)),
        )
        assertEquals(setOf("mc2", "comm"), keep.toSet())
    }

    @Test fun communityIsKeptWithoutMc2() {
        val keep = DupPolicy.keepers(
            listOf(c("mc3", RecipeOrigin.MC3_ADAPTED), c("comm", RecipeOrigin.MC3_ADAPTED, RecipeSource.COMMUNITY)),
        )
        assertEquals(listOf("comm"), keep)
    }

    @Test fun legacyCopyIsDroppedWhenCommunityCoversIt() {
        val keep = DupPolicy.keepers(
            listOf(
                c("mc3", RecipeOrigin.MC3_ADAPTED),
                c("mc05", RecipeOrigin.MC05),
                c("comm", RecipeOrigin.MC2, RecipeSource.COMMUNITY),
            ),
        )
        assertEquals(listOf("comm"), keep)
    }

    @Test fun withoutMc2NorCommunityTheBestIsKept() {
        val keep = DupPolicy.keepers(
            listOf(
                c("mc05", RecipeOrigin.MC05, steps = 1, rating = 40),
                c("mc3", RecipeOrigin.MC3_ADAPTED, steps = 4, rating = 10),
            ),
        )
        assertEquals(listOf("mc3"), keep)
    }

    @Test fun favoriteBreaksTies() {
        val keep = DupPolicy.keepers(
            listOf(c("a", RecipeOrigin.MC05, steps = 5), c("b", RecipeOrigin.MC05, favorite = true)),
        )
        assertEquals(listOf("b"), keep)
    }

    @Test fun singleEntryStays() {
        assertEquals(listOf("x"), DupPolicy.keepers(listOf(c("x", RecipeOrigin.MC2))))
    }
}
