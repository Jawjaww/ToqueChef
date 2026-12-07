package app.toquechef.core.recipes

import java.text.Normalizer

/**
 * Associe un outil nommé dans une consigne (« Bol mixeur », « Pétrin », « Panier de cuisson »…)
 * à sa photo dans `assets/accessories`.
 *
 * Les images sont transparentes et gardées en 256 px : l'appelant les dessine à la taille d'une
 * ligne de texte (26 px), sans toucher au fichier. Un outil sans photo (le fouet) renvoie null et
 * garde son icône vectorielle habituelle.
 */
object AccessoryArt {
    fun assetFor(label: String): String? {
        val n = normalize(label)
        return when {
            n.contains("bol") || n.contains("bowl") -> "accessories/mixing_bowl_256.webp"
            n.contains("petrin") || n.contains("knead") -> "accessories/knead_256.webp"
            n.contains("panier") || n.contains("basket") -> "accessories/basket_256.webp"
            n.contains("lame") || n.contains("blade") -> "accessories/blade_256.webp"
            else -> null
        }
    }

    /** Le pétrin est le seul outil qui se présente « dans le bol ». */
    fun isKnead(label: String): Boolean {
        val n = normalize(label)
        return n.contains("petrin") || n.contains("knead")
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
}
