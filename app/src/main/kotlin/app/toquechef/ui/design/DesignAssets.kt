package app.toquechef.ui.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache

/**
 * Charge une image de `assets/` une seule fois et la garde en mémoire.
 *
 * Les pastilles et les cartes se redessinent souvent : relire le fichier à chaque apparition
 * coûterait cher sur la tablette du robot. Le cache est borné pour ne jamais peser lourd.
 */
object DesignAssets {
    private val cache = LruCache<String, Bitmap>(24)

    fun bitmap(context: Context, path: String): Bitmap? {
        cache.get(path)?.let { return it }
        return try {
            context.assets.open(path).use { stream ->
                val bitmap = BitmapFactory.decodeStream(stream) ?: return null
                cache.put(path, bitmap)
                bitmap
            }
        } catch (_: Exception) {
            null
        }
    }
}
