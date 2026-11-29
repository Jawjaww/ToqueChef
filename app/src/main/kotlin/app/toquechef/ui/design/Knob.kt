package app.toquechef.ui.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.toquechef.ui.Ui
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Molette rotative, reproduite du modèle `docs/design/rotary-dial-reference-clean.jpg`.
 *
 * Géométrie mesurée sur la référence (rayon du disque = 1 R) :
 * - plat intérieur très clair, quasi uniné, dont le bord est légèrement plus sombre en bas à gauche ;
 * - **chanfrein** entre 0,83 R et 0,97 R : pente régulière, plus claire en bas à droite ;
 * - arête extérieure lumineuse entre 0,97 R et 1,03 R, elle-même entourée d'une **seconde arête**
 *   concentrique fine vers 1,10 R ;
 * - couronne de crans (pastilles arrondies) de 1,03 R à 1,16 R, neutres pour la partie non
 *   parcourue, ocre pour la partie parcourue ;
 * - bille métallique en saillie qui orbite avec la valeur, présentée à plat (lumière fixe).
 *
 * Tout le décor fixe est peint dans un alpha-bitmap transparent : aucun dégradé ne peut laisser de
 * rectangle autour du cadran.
 */
internal object Knob {
    // --- Mesures sur la référence (rayon du bouton = 1) ---
    // Face plane jusqu'à 0,92 R, chanfrein de 0,92 à 1,00 R (~8 %), couleur constante le long du
    // rayon : c'est un plan incliné, pas un galbe.
    private const val DOME_EDGE = 0.920f
    private const val BEVEL_EDGE = 1.000f
    const val TICK_INNER = 1.060f
    const val TICK_OUTER = 1.165f

    /** Face : 223 de luminance, uniforme. */
    private val face = rgb(0xFF, 0xFF, 0xFF)

    /**
     * Écart maximal du dégradé de face, en niveaux de luminance. La face gauche monte de cette
     * valeur, la face droite descend d'autant : ~13 niveaux d'écart au total. Assez appuyé pour que
     * le creux se lise franchement, sans devenir un aplat contrasté.
     */
    /** Écart entre la pente éclairée (à droite) et celle qui s'en détourne (à gauche). */
    private const val FACE_SLOPE = 15.0f
    /** Le centre reçoit un peu moins que la pente de droite : c'est ce qui fait le creux. */
    private const val FACE_CENTRE = 6.0f
    /** Les bords remontent vers le cerclage : ils reçoivent moins de lumière que la pente. */
    private const val FACE_RIM = 10.0f

    /** Position du repère : près du bord de la face (la référence le place à 0,77 R). */
    private const val MARKER_DISTANCE = 0.730f
    /** Rayon du repère : une petite tache, plus discrète que la bille d'origine. */
    private const val MARKER_RADIUS = 0.0775f

    /**
     * Luminance du chanfrein selon l'angle (0° = droite, 90° = bas), mesurée tous les 45° :
     * 237 à droite (plus clair que la face), 181 en bas à gauche, 227 en haut.
     */
    private val bevelLum = floatArrayOf(237f, 227f, 200f, 181f, 188f, 204f, 227f, 240f)

    // Couleurs du cadran, volontairement locales : rien de la palette d'origine n'est modifié.
    private const val SHADE = 0xFF4B483F.toInt()
    // Crans : les couleurs de l'interface, plus de gris propre au cadran. À 0xC7D0C9 ils se
    // lisaient comme un voile transparent posé sur la face ; ils reprennent maintenant l'encre
    // des textes secondaires et, une fois parcourus, le vert de l'accent.
    private val TICK_IDLE = T.TICK_IDLE
    private val TICK_DONE = T.TICK_DONE
    private const val CAP = 0xFFDCD9D4.toInt()

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private fun rgb(r: Int, g: Int, b: Int) = floatArrayOf(r.toFloat(), g.toFloat(), b.toFloat())

    private fun mix(a: FloatArray, b: FloatArray, t: Float): FloatArray =
        floatArrayOf(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)

    private fun smooth(edge0: Float, edge1: Float, v: Float): Float {
        val t = ((v - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Ombre portée du bouton sur le fond ET sur les graduations (à dessiner après elles).
     *
     * Principe : ce n'est pas un halo centré sur l'arête — ça, ça lit comme un anneau autour du
     * bouton, pas comme une ombre. On projette **le même disque que le bouton**, décalé vers le
     * bas-gauche (la lumière vient de la droite) et flouté : la forme de l'ombre épouse donc celle
     * du bouton, et elle s'étale surtout **sous** lui. Le disque du bouton est retiré du calcul :
     * un objet ne reçoit pas sa propre ombre, et l'ombre ne doit pas assombrir la face.
     *
     * Le bitmap couvre exactement le disque inscrit dans la vue (`clipRadius`) et son alpha est
     * fenêtré à zéro avant ce bord : sans cela, le clip carré du conteneur trancherait l'ombre et
     * l'on verrait un rectangle (le défaut corrigé plus tôt).
     */
    fun drawShadow(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        clipRadius: Float,
        alpha: Float = 0.66f,
        blurRatio: Float = SHADOW_BLUR,
        offXRatio: Float = SHADOW_OFF_X,
        offYRatio: Float = SHADOW_OFF_Y,
    ) {
        val room = clipRadius - r
        // Pas de place entre le bouton et le bord de la vue : mieux vaut aucune ombre qu'une
        // ombre tranchée par le clip carré.
        if (room < 1f) return
        val side = (clipRadius * 2f).toInt() + 2
        val soft = (alpha * 1000).toInt()
        val blurKey = (blurRatio * 1000).toInt()
        val offKey = ((offXRatio + 1f) * 500).toInt() * 4000 + ((offYRatio + 1f) * 500).toInt()
        val key = side * 4096 + room.toInt().coerceIn(0, 4095) + soft * 131072 + blurKey * 64 + offKey * 2
        val bitmap = shadowCache.getOrPut(key) { buildShadow(side, r, room, alpha, blurRatio, offXRatio, offYRatio) }
        // Le bitmap fait side = 2 × clipRadius + 2 : on le cale sur le même axe que le disque,
        // sinon l'ombre et son trou intérieur sont décalés d'un pixel.
        canvas.drawBitmap(bitmap, cx - side / 2f, cy - side / 2f, shadowPaint)
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowCache = HashMap<Int, Bitmap>()

    /** Décalage de l'ombre : vers la gauche et surtout vers le bas. */
    private const val SHADOW_OFF_X = -0.085f
    private const val SHADOW_OFF_Y = 0.13f
    /** Rayon de flou : c'est lui qui empêche l'ombre de lire comme un trait. */
    private const val SHADOW_BLUR = 0.17f

    private fun buildShadow(
        side: Int,
        r: Float,
        room: Float,
        alpha: Float,
        blurRatio: Float,
        offXRatio: Float,
        offYRatio: Float,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(side * side)
        val center = side / 2f
        val rgb = SHADE and 0x00FFFFFF
        val offX = r * offXRatio
        val offY = r * offYRatio
        val blur = r * blurRatio
        val rim = r * BEVEL_EDGE
        for (y in 0 until side) {
            for (x in 0 until side) {
                val dx = x + 0.5f - center
                val dy = y + 0.5f - center
                val dDial = sqrt(dx * dx + dy * dy)
                // Sous le bouton : sa propre ombre est masquée, et la face reste intacte.
                // Couverture douce sur 3 px : un seuil binaire dessinait le cercle du trou au
                // pixel près, et son escalier se lisait sur toute la couronne d'ombre — fort en
                // bas, plus léger à gauche et en haut.
                val disc = smooth(rim - 1.5f, rim + 1.5f, dDial)
                if (disc <= 0f) continue
                // Distance au disque d'ombre : même rayon, centre décalé.
                val sx = dx - offX
                val sy = dy - offY
                val dShadow = sqrt(sx * sx + sy * sy)
                // Profil du disque flouté : plein au cœur, nul au-delà de rim + blur.
                val body = 1f - smooth(rim - blur, rim + blur, dShadow)
                if (body <= 0f) continue
                // Fenêtre : l'ombre s'éteint avant le bord de la vue (aucune arête droite).
                val window = 1f - smooth(0.75f, 1f, (dDial - rim) / room)
                if (window <= 0f) continue
                val a = (alpha * body * window * disc * 255f).toInt().coerceIn(0, 255)
                if (a > 0) pixels[y * side + x] = (a shl 24) or rgb
            }
        }
        bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
        return bitmap
    }

    /**
     * Couleur de la face en un point, en relief **creux**.
     *
     * Le creux est éclairé depuis la droite (comme le chanfrein) : sa paroi interne **gauche** fait
     * face à la lumière, donc **toute la moitié gauche de la face s'éclaircit** et **toute la moitié
     * droite s'assombrit**. C'est un dégradé linéaire horizontal continu sur tout le disque, et non
     * un effet cantonné au bord. Amplitude volontairement basse (≈ 3 niveaux sur 255 de chaque
     * côté, soit 6 au total) : la face de la référence est plate (223 partout), c'est une touche de
     * relief, pas une mesure.
     */
    private fun faceAt(nx: Float, rho: Float): FloatArray {
        val f = (rho / DOME_EDGE).coerceIn(0f, 1f)
        // Lumière venant de la DROITE. La face est blanche : on ne peut qu'assombrir, donc la
        // zone la plus claire est la pente de droite à mi-rayon, et tout le reste descend.
        val across = (nx / DOME_EDGE).coerceIn(-1f, 1f)      // -1 à gauche, +1 à droite
        val lit = 0.5f + 0.5f * across                        // 0 à gauche, 1 à droite
        val slope = FACE_SLOPE * (1f - lit)                   // la gauche s'en détourne
        val centre = FACE_CENTRE * (1f - across * across)     // le centre reçoit un peu moins
        val rim = FACE_RIM * smooth(0.55f, 1f, f)             // les bords remontent : plus d'ombre
        val k = -(slope + centre + rim)
        return floatArrayOf(face[0] + k, face[1] + k, face[2] + k)
    }

    /** Luminance du chanfrein à l'angle donné (degrés), interpolée entre les 8 mesures. */
    private fun bevelLuminance(angleDeg: Float): Float {
        val a = ((angleDeg % 360f) + 360f) % 360f / 45f
        val i = a.toInt() % 8
        val t = smooth(0f, 1f, a - a.toInt())
        return bevelLum[i] + (bevelLum[(i + 1) % 8] - bevelLum[i]) * t
    }

    /**
     * Décor fixe : une face plane unie, entourée d'un chanfrein mince et net dont la luminance ne
     * dépend que de l'orientation (clair à droite, sombre en bas à gauche), constante sur toute
     * son épaisseur. L'ombre portée est dessinée à part, par-dessus les graduations.
     */
    fun render(cx: Float, cy: Float, r: Float, viewWidth: Int, viewHeight: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(viewWidth * viewHeight)
        val outer = r * BEVEL_EDGE + 2f
        val x0 = (cx - outer).toInt().coerceAtLeast(0)
        val x1 = (cx + outer).toInt().coerceAtMost(viewWidth - 1)
        val y0 = (cy - outer).toInt().coerceAtLeast(0)
        val y1 = (cy + outer).toInt().coerceAtMost(viewHeight - 1)
        for (y in y0..y1) {
            val ny = (y + 0.5f - cy) / r
            for (x in x0..x1) {
                val nx = (x + 0.5f - cx) / r
                val rho = sqrt(nx * nx + ny * ny)
                if (rho > BEVEL_EDGE) continue
                val faceColor = faceAt(nx, rho.coerceAtMost(DOME_EDGE))
                val color: FloatArray = if (rho < DOME_EDGE - 0.004f) {
                    faceColor
                } else {
                    val angle = Math.toDegrees(Math.atan2(ny.toDouble(), nx.toDouble())).toFloat()
                    val l = bevelLuminance(angle)
                    val bevel = floatArrayOf(l, l, l - 2f)
                    // Arête face / chanfrein : une cassure nette, adoucie sur ~1 px seulement.
                    // On part de la couleur LOCALE de la face pour que le creux se prolonge
                    // jusqu'à l'arête sans créer de bande.
                    mix(faceColor, bevel, ((rho - DOME_EDGE) * r / 1.2f + 0.5f).coerceIn(0f, 1f))
                }
                val coverage = ((BEVEL_EDGE - rho) * r + 0.5f).coerceIn(0f, 1f)
                val alpha = (coverage * 255f).toInt().coerceIn(0, 255)
                if (alpha == 0) continue
                pixels[y * viewWidth + x] = (alpha shl 24) or
                    (color[0].toInt().coerceIn(0, 255) shl 16) or
                    (color[1].toInt().coerceIn(0, 255) shl 8) or
                    color[2].toInt().coerceIn(0, 255)
            }
        }
        bitmap.setPixels(pixels, 0, viewWidth, 0, 0, viewWidth, viewHeight)
        return bitmap
    }

    /**
     * Couronne : crans identiques, pastilles arrondies, sur un arc de 270°. Les crans parcourus
     * sont ocre, ceux sous la bille sont plus vifs, les autres restent gris neutre.
     */
    fun drawTicks(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        startAngle: Float,
        sweep: Float,
        count: Int,
        progress: Float,
        lifted: Boolean = false,
        focused: Boolean = true,
    ) {
        // Soulevee : les crans s'allongent vers l'exterieur et s'epaississent, comme une couronne
        // qui se detache du fond. C'est le seul retour possible quand la molette mecanique est
        // tenue : l'ecran ne bouge pas d'un pixel, seuls les crans se dressent.
        // Non selectionnee : la couronne est plus courte, plus fine et prend une teinte pale et
        // chaude. Selectionnee : elle reprend les couleurs vives actuelles et une taille
        // nettement superieure, sans ajouter de cerclage autour du cadran.
        val inner = r * when {
            lifted -> TICK_INNER - 0.022f
            focused -> TICK_INNER - 0.006f
            else -> TICK_INNER + 0.012f
        }
        val outer = r * when {
            lifted -> TICK_OUTER + 0.034f
            focused -> TICK_OUTER + 0.006f
            else -> TICK_OUTER - 0.012f
        }
        val width = r * when {
            lifted -> 0.078f
            focused -> 0.066f
            else -> 0.034f
        }
        val step = sweep / count
        for (i in 0..count) {
            val angle = startAngle + step * i
            val fraction = i.toFloat() / count
            // Plus de cran « repère » coloré en permanence : un cran ne se distingue que s'il est
            // réellement parcouru. Sinon la molette de température gardait un cran orange même à
            // l'arrêt (le repère suivait la température mesurée, pas la consigne).
            // `progress > 0` : sans cette garde, le tout premier cran restait ambre même à zéro
            // (0 <= 0 + une demi-marche), ce qui laissait un trait orange permanent.
            val active = progress > 0f && fraction <= progress + 0.5f / count
            tickPaint.color = when {
                focused && active -> TICK_DONE
                focused -> TICK_IDLE
                active -> T.TICK_DONE_SOFT
                else -> T.TICK_SOFT
            }
            tickPaint.strokeWidth = width.coerceAtLeast(3f)
            val rad = Math.toRadians(angle.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            canvas.drawLine(cx + c * inner, cy + s * inner, cx + c * outer, cy + s * outer, tickPaint)
        }
    }

    /**
     * Le repère de valeur : une **tache sombre au bord fondu**, près du bord de la face, qui orbite
     * avec la valeur. Ni bille en saillie, ni contour : aucune arête ne vient cerner l'élément, il
     * se fond dans la face comme un léger enfoncement.
     *
     * Deux dégradés suffisent à donner le creux : une ombre douce décalée vers le haut-droite (le
     * fond du creux s'assombrit du côté opposé à la lumière) et un très léger éclat en bas à
     * gauche (la paroi interne qui fait face à la lumière). Les deux s'éteignent avant le bord du
     * cercle dessiné, donc aucune transition nette n'apparaît.
     */
    fun drawMarker(canvas: Canvas, cx: Float, cy: Float, r: Float, angleDegrees: Float) {
        val rad = Math.toRadians(angleDegrees.toDouble())
        val x = cx + cos(rad).toFloat() * r * MARKER_DISTANCE
        val y = cy + sin(rad).toFloat() * r * MARKER_DISTANCE
        val radius = r * MARKER_RADIUS
        // Le dessin du repère ne dépend pas de sa position (la lumière est fixe) : on le compose
        // une fois dans un bitmap et on le recopie. On peut donc empiler les couches métalliques
        // sans rien coûter par image.
        val side = (radius * 3.0f).toInt().coerceAtLeast(8)
        val bitmap = markerCache.getOrPut(side) { buildMarker(side) }
        canvas.drawBitmap(bitmap, x - side / 2f, y - side / 2f, markerPaint)
    }

    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val markerCache = HashMap<Int, Bitmap>()

    /**
     * Le repère, en **cuvette métallique**. La référence ne se contente pas d'un dégradé : elle
     * empile des anneaux concentriques, et c'est ça qui fait lire le métal poli —
     * éclat spéculaire, puis ombre, puis liséré clair sur l'arête, puis contour sombre.
     * Le tout est décalé vers le bas-gauche, côté lumière.
     */

    /**
     * Champ de luminance du repère, relevé sur la référence `curseur-metal.png`.
     * 15 rayons × 36 angles, en écarts par rapport à la face.
     *
     * Ce que la mesure révèle, et qu'aucun de mes modèles n'avait deviné :
     *  - un **disque métallique conique** : très clair en bas à droite, très sombre en haut,
     *    les valeurs tournant progressivement autour du centre comme sur du métal tourné ;
     *  - une **gorge sombre** sur tout le tour à r = 1,0 ;
     *  - une **paroi de godet** éclairée en bas à gauche et sombre en haut, qui enfonce la
     *    pièce dans la face ;
     *  - un retour à la teinte du fond vers r = 1,3.
     */
    private val MARKER_RADII = floatArrayOf(0.0f, 0.16f, 0.32f, 0.48f, 0.62f, 0.74f, 0.84f, 0.9f, 0.95f, 1.0f, 1.05f, 1.1f, 1.16f, 1.24f, 1.34f)
    private val MARKER_DELTAS = arrayOf(
            floatArrayOf(-50f, -48f, -44f, -45f, -45f, -45f, -48f, -51f, -52f, -53f, -53f, -53f, -54f, -57f, -57f, -54f, -54f, -52f, -50f, -48f, -44f, -45f, -45f, -45f, -48f, -51f, -52f, -53f, -53f, -53f, -54f, -57f, -57f, -54f, -54f, -52f),
            floatArrayOf(-55f, -36f, -2f, 10f, -2f, -16f, -33f, -47f, -58f, -66f, -69f, -70f, -70f, -67f, -65f, -61f, -54f, -48f, -34f, -7f, -2f, -31f, -44f, -44f, -39f, -42f, -57f, -74f, -87f, -94f, -95f, -93f, -87f, -77f, -65f, -59f),
            floatArrayOf(-57f, -41f, -9f, 12f, 7f, -10f, -25f, -38f, -50f, -63f, -67f, -68f, -65f, -63f, -60f, -54f, -50f, -42f, -25f, 4f, -1f, -30f, -43f, -42f, -39f, -50f, -67f, -83f, -97f, -103f, -105f, -102f, -95f, -80f, -66f, -59f),
            floatArrayOf(-55f, -35f, -3f, 15f, 12f, 0f, -17f, -31f, -41f, -51f, -58f, -63f, -63f, -58f, -52f, -44f, -41f, -33f, -13f, 11f, 4f, -20f, -34f, -37f, -35f, -47f, -66f, -86f, -102f, -113f, -116f, -112f, -103f, -86f, -68f, -58f),
            floatArrayOf(-52f, -29f, 2f, 17f, 15f, 6f, -10f, -21f, -32f, -45f, -55f, -61f, -62f, -56f, -52f, -45f, -40f, -32f, -18f, 11f, 4f, -17f, -23f, -21f, -15f, -29f, -60f, -89f, -107f, -122f, -130f, -127f, -114f, -94f, -71f, -60f),
            floatArrayOf(-48f, -25f, 4f, 17f, 16f, 10f, 1f, -11f, -25f, -37f, -49f, -56f, -50f, -41f, -36f, -31f, -23f, -16f, -7f, 9f, -1f, -27f, -36f, -29f, -15f, -24f, -52f, -83f, -109f, -128f, -138f, -137f, -123f, -101f, -76f, -60f),
            floatArrayOf(-47f, -22f, 5f, 18f, 17f, 11f, 3f, -10f, -23f, -36f, -48f, -56f, -52f, -42f, -35f, -29f, -23f, -16f, -7f, 10f, -1f, -27f, -40f, -32f, -17f, -23f, -51f, -79f, -108f, -134f, -147f, -149f, -131f, -107f, -80f, -61f),
            floatArrayOf(-46f, -22f, 4f, 18f, 16f, 11f, 4f, -10f, -22f, -36f, -48f, -56f, -51f, -42f, -35f, -28f, -22f, -16f, -6f, 10f, -1f, -30f, -42f, -34f, -17f, -21f, -52f, -80f, -107f, -135f, -153f, -158f, -138f, -111f, -82f, -61f),
            floatArrayOf(-46f, -22f, 4f, 16f, 15f, 9f, 3f, -11f, -23f, -35f, -47f, -57f, -51f, -47f, -53f, -52f, -54f, -45f, -30f, -25f, -27f, -38f, -45f, -35f, -18f, -19f, -51f, -80f, -106f, -135f, -156f, -163f, -144f, -116f, -84f, -62f),
            floatArrayOf(-92f, -74f, -56f, -48f, -43f, -43f, -49f, -55f, -53f, -62f, -60f, -70f, -78f, -82f, -99f, -100f, -100f, -87f, -87f, -98f, -104f, -108f, -112f, -112f, -110f, -101f, -110f, -124f, -126f, -138f, -149f, -156f, -146f, -129f, -112f, -95f),
            floatArrayOf(-87f, -83f, -78f, -73f, -65f, -56f, -43f, -28f, -20f, -14f, -11f, -10f, -6f, -2f, -2f, 3f, 1f, 1f, -1f, -8f, -16f, -23f, -45f, -64f, -84f, -105f, -108f, -111f, -108f, -101f, -102f, -103f, -101f, -94f, -92f, -91f),
            floatArrayOf(-65f, -60f, -56f, -49f, -38f, -27f, -16f, -4f, 3f, 10f, 12f, 15f, 16f, 19f, 18f, 18f, 18f, 17f, 15f, 12f, 6f, -5f, -23f, -47f, -69f, -84f, -91f, -89f, -86f, -77f, -71f, -65f, -64f, -66f, -65f, -65f),
            floatArrayOf(-47f, -45f, -40f, -29f, -11f, 0f, 6f, 9f, 10f, 11f, 13f, 16f, 16f, 17f, 18f, 18f, 17f, 17f, 16f, 14f, 7f, -4f, -24f, -46f, -72f, -90f, -100f, -92f, -81f, -66f, -53f, -44f, -42f, -46f, -48f, -47f),
            floatArrayOf(-15f, -11f, -4f, 1f, 5f, 5f, 4f, 2f, 3f, 0f, 0f, 4f, 7f, 9f, 11f, 7f, 5f, 6f, 7f, 11f, 10f, 7f, 2f, 0f, -4f, -16f, -26f, -22f, -22f, -24f, -16f, -12f, -12f, -15f, -17f, -15f),
            floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, -2f, -2f, -2f, -1f, -1f, -1f, 1f, -2f, -3f, -2f, -2f, 1f, 2f, 1f, 1f, 0f, -1f, 0f, 0f, 1f, 2f, 1f, 0f, 0f, 1f, 0f, 0f, 0f),
    )

    private fun buildMarker(side: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(side * side)
        val m = side / 2f
        val rad = side / 3f
        val last = MARKER_RADII.size - 1
        for (y in 0 until side) {
            val dy = y + 0.5f - m
            for (x in 0 until side) {
                val dx = x + 0.5f - m
                val d = sqrt(dx * dx + dy * dy)
                val r = d / rad
                if (r > 1.4f) continue
                // Interpolation bilinéaire dans le champ mesuré : rayon, puis angle.
                var i = 0
                while (i < last - 1 && r > MARKER_RADII[i + 1]) i++
                val span = MARKER_RADII[i + 1] - MARKER_RADII[i]
                val fr = ((r - MARKER_RADII[i]) / span).coerceIn(0f, 1f)
                var angle = Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                if (angle < 0f) angle += 360f
                val bins = MARKER_DELTAS[0].size
                val step = 360f / bins
                val a0 = (angle / step).toInt() % bins
                val a1 = (a0 + 1) % bins
                val fa = angle / step - Math.floor((angle / step).toDouble()).toFloat()
                val lo = MARKER_DELTAS[i][a0] + (MARKER_DELTAS[i][a1] - MARKER_DELTAS[i][a0]) * fa
                val hi = MARKER_DELTAS[i + 1][a0] + (MARKER_DELTAS[i + 1][a1] - MARKER_DELTAS[i + 1][a0]) * fa
                // Tout est dans la table : disque conique, gorge, paroi du godet.
                val delta = lo + (hi - lo) * fr
                val value = (FACE + delta).toInt().coerceIn(0, 255)
                // Le godet s'éteint dans la face au-delà du dernier rayon mesuré.
                val fade = 1f - ((r - 1.30f) / 0.10f).coerceIn(0f, 1f)
                val a = (fade * 255f).toInt().coerceIn(0, 255)
                if (a == 0) continue
                pixels[y * side + x] = (a shl 24) or (value shl 16) or (value shl 8) or (value - 2)
            }
        }
        bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
        return bitmap
    }

    /** Teinte de la face claire du cadran, base du champ mesuré. */
    private const val FACE = 224f

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)
}
