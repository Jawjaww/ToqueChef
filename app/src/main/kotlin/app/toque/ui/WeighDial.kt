package app.toque.ui
import app.toque.ui.Knobs

import android.content.Context
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.toque.core.i18n.tr
import app.toque.ui.design.DesignAssets
import app.toque.ui.design.T

/**
 * Médaillon de pesée : cercle blanc à anneau vert, posé à droite de la carte d'étape.
 *
 * La pesée sort de la carte pour lui laisser de la place ; le libellé, la valeur live et la
 * tare restent à portée de main, sans barre linéaire.
 */
class WeighDial(c: Context) : FrameLayout(c) {
    var onTare: (() -> Unit)? = null

    private val photo = ImageView(c).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        visibility = View.GONE
        // Le bol est une photo : on la découpe en cercle pour rester dans le médaillon.
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        clipToOutline = true
    }
    private val arrow = Ui.arrowInto(c)
    private val tare = Ui.button(c, tr("Tare"), Ui.Style.PRIMARY, Icon.Kind.SCALE, height = 44, textSize = 20f) {
        onTare?.invoke()
    }.apply {
        Knobs.id(this, "weigh.tare")
        // Le bouton est arrondi par son fond, mais sa vue reste un rectangle : on borne sa
        // largeur au contenu pour que le contour de focus reste collé à la pastille.
        layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, Ui.u(44))
        // Même forme que le fond : rectangle dont les bouts sont deux demi-cercles.
        Knobs.pill(this)
        background = Ui.round(T.BLOOM_DEEP, 999f, T.BLOOM_BORDER, 1f)
        // Pas d'ombre portée : le bouton Tare doit rester à plat dans le médaillon.
        elevation = 0f
    }

    init {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(T.CARD_GLASS)
            setStroke(Ui.u(4), T.ACCENT)
        }
        elevation = Ui.uf(6f)
        ObjectAnimator.ofFloat(arrow, "translationY", 0f, Ui.u(7).toFloat()).apply {
            duration = 620
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            start()
        }
        val content = Ui.vertical(c, Gravity.CENTER)
        // La flèche est AU-DESSUS du bol : elle tombe dedans.
        content.addView(arrow, Ui.lp(Ui.u(32), Ui.u(32)))
        // La photo du bol est carrée et assez grande pour que la flèche tombe dans
        // l'ouverture, puis la Tare reste sous le bol, sans le recouvrir.
        content.addView(photo, Ui.lp(Ui.u(200), Ui.u(200), t = 0))
        content.addView(tare, Ui.lp(Ui.WRAP, Ui.u(44), t = 6))
        addView(content, LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
            leftMargin = Ui.u(40)
            rightMargin = Ui.u(40)
        })
    }

    /** Photo de l'outil qui reçoit la pesée (bol, panier, pétrin…). */
    fun setTool(asset: String?) {
        // Le bol debout fourni remplace le bol vu de dessus dans le médaillon : sa photo
        // carrée laisse la place à la flèche d'ingrédient au-dessus de l'ouverture.
        val real = if (asset == "accessories/mixing_bowl_256.webp") {
            "accessories/mixing_bowl.webp"
        } else {
            asset
        }
        val bitmap = real?.let { DesignAssets.bitmap(context, it) }
        photo.visibility = if (bitmap != null) View.VISIBLE else View.GONE
        if (bitmap != null) photo.setImageBitmap(bitmap)
    }

    /** La quantité mesurée est affichée sur la carte, plus dans le médaillon. */
    fun update(grams: Int, target: Int, hasSample: Boolean) = Unit
}
