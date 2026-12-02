package app.toquechef.core.recipes

/** Recette candidate à la conservation dans un groupe de recettes de même contenu. */
data class DupCandidate(
    val id: String,
    val origin: RecipeOrigin,
    val source: RecipeSource,
    val favorite: Boolean,
    val machineSteps: Int,
    val ratingCount: Int,
)

/**
 * Décision de conservation entre recettes identiques (même titre, même durée, mêmes ingrédients).
 *
 * La seule différence entre elles est souvent l'appareil d'origine (MC2, MC3, MC0.5) : afficher
 * deux fois la même recette n'a pas de sens. Règles :
 *  - la version **MC2** est conservée ;
 *  - les recettes **communautaires** sont toujours conservées : leur contenu peut différer ;
 *  - les copies MC3/MC0.5 d'un contenu déjà couvert par MC2 ou par une recette communautaire
 *    sont écartées ;
 *  - sans MC2 ni communautaire, on garde la meilleure (favorite, puis étapes machine, puis notes).
 */
object DupPolicy {
    fun keepers(group: List<DupCandidate>): List<String> {
        if (group.size <= 1) return group.map { it.id }
        val mc2 = group.filter { it.source != RecipeSource.COMMUNITY && it.origin == RecipeOrigin.MC2 }
        val community = group.filter { it.source == RecipeSource.COMMUNITY }
        val out = ArrayList<String>(community.size + 1)
        if (mc2.isNotEmpty()) out += best(mc2).id
        out += community.map { it.id }
        if (out.isEmpty()) out += best(group).id
        return out
    }

    private fun score(c: DupCandidate): Int =
        (if (c.favorite) 1_000_000 else 0) + c.machineSteps * 1_000 + c.ratingCount

    private fun best(list: List<DupCandidate>): DupCandidate =
        list.maxWithOrNull(compareBy { score(it) }) ?: list.first()
}
