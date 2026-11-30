package app.toquechef.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.util.concurrent.Executors

/** Chargement d'images économe en mémoire (sous-échantillonnage + cache) pour 1 Go de RAM. */
object ImageLoader {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val exec = Executors.newFixedThreadPool(2) { r -> Thread(r, "toquechef-images").apply { priority = Thread.MIN_PRIORITY } }
    private val main = Handler(Looper.getMainLooper())

    /**
     * Affiche [file] ; si elle manque ou ne se décode pas, affiche [fallback]. Une carte ne doit
     * jamais rester vide, même quand deux recettes se partagent un nom de fichier.
     */
    fun load(view: ImageView, file: File?, targetWidth: Int, fallback: File? = null) {
        val tag = file?.absolutePath
        view.tag = tag
        view.setImageDrawable(null)
        val target = file ?: fallback
        if (target == null) return
        val key = target.absolutePath + "@" + targetWidth
        cache.get(key)?.let { view.setImageBitmap(it); return }
        exec.execute {
            var bmp = decode(target, targetWidth)
            if (bmp == null && fallback != null && fallback != target) bmp = decode(fallback, targetWidth)
            if (bmp == null) return@execute
            cache.put(key, bmp)
            main.post { if (view.tag == tag) view.setImageBitmap(bmp) }
        }
    }

    private fun decode(file: File, targetWidth: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        })
    } catch (_: Throwable) {
        null
    }
}
