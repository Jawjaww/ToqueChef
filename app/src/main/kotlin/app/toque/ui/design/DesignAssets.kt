package app.toque.ui.design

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

    /** Part du bas de l'image qui contient le bol, sur les photos de programmes (mesuré : 58 %). */
    private const val BOWL_FRACTION = 0.42f

    /**
     * Le **bol seul** : même image, recadrée au bas. Les photos de programmes montrent un accessoire
     * en haut et l'appareil en bas ; l'écran de choix n'a besoin que du second, qui remplit mieux le
     * cadre qu'une image entière entourée de blanc.
     */
    fun bowl(context: Context, path: String): Bitmap? {
        val key = "bowl:$path"
        cache.get(key)?.let { return it }
        val full = bitmap(context, path) ?: return null
        val top = (full.height * (1f - BOWL_FRACTION)).toInt().coerceIn(0, full.height - 1)
        return try {
            val cropped = Bitmap.createBitmap(full, 0, top, full.width, full.height - top)
            // Puis on resserre sur le sujet : sans ça, la marge blanche fait paraître le bol petit
            // et CENTER_CROP rognait ses flancs.
            val tight = trimWhite(cropped)
            cache.put(key, tight)
            tight
        } catch (_: Exception) {
            full
        }
    }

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

    /** Rogne les marges blanches autour du sujet, avec 4 px de respiration. */
    private fun trimWhite(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = pixels[y * w + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                // Blanc du studio : on garde tout ce qui s'en écarte nettement.
                if (minOf(r, g, b) < 238) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return source
        val pad = 4
        val x0 = (left - pad).coerceAtLeast(0)
        val y0 = (top - pad).coerceAtLeast(0)
        val x1 = (right + pad).coerceAtMost(w - 1)
        val y1 = (bottom + pad).coerceAtMost(h - 1)
        return Bitmap.createBitmap(source, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }
}
