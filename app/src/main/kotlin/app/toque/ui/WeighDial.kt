package app.toque.ui
import app.toque.ui.Knobs

import android.content.Context
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import app.toque.core.i18n.tr
import app.toque.ui.design.DesignAssets
import app.toque.ui.design.Pills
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
    }
    private val arrow = Ui.arrowInto(c)
    private var tareOnly = false
    private val content = Ui.vertical(c, Gravity.CENTER)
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
        // La flèche est AU-DESSUS du bol : elle tombe dedans.
        // Flèche un peu plus longue vers le haut, et bol plus grand.
        content.addView(arrow, Ui.lp(Ui.u(34), Ui.u(52)))
        content.addView(photo, Ui.lp(Ui.u(200), Ui.u(200), t = 2))
        content.addView(tare, Ui.lp(Ui.WRAP, Ui.u(44), t = 10))
        addView(content, LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER).apply {
            leftMargin = Ui.u(40)
            rightMargin = Ui.u(40)
        })
    }

    /** Photo de l'outil qui reçoit la pesée (bol, panier, pétrin…). */
    fun setTool(asset: String?) {
        if (tareOnly) return
        // Le bol 512 remplace le 256 (vu de dessus) dans le médaillon : plus de
        // définition pour l'afficher plus grand.
        val real = if (asset == "accessories/mixing_bowl_256.webp") {
            "accessories/mixing_bowl_512.webp"
        } else {
            asset
        }
        val bitmap = real?.let { DesignAssets.bitmap(context, it) }
        photo.visibility = if (bitmap != null) View.VISIBLE else View.GONE
        if (bitmap != null) photo.setImageBitmap(bitmap)
    }

    /**
     * Médaillon réduit à la seule Tare : le bol est déjà dans le fond de l'écran,
     * et la flèche d'ingrédient est dessinée dans ce fond. Le bouton reste en bas.
     */
    fun tareOnly() {
        tareOnly = true
        photo.visibility = View.GONE
        arrow.visibility = View.GONE
        background = null
        elevation = 0f
        tare.background = Pills.accentPill()
        val lp = content.layoutParams as LayoutParams
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        content.layoutParams = lp
        // Juste sous la flèche gravée dans l'inox, et centrée sur l'axe du bol.
        content.setPadding(0, 0, 0, Ui.u(58))
        content.translationX = -Ui.u(12).toFloat()
        // Remonter la Tare juste sous la flèche gravée dans l'inox.
        content.translationY = Ui.u(23).toFloat()
        // Le frame est vide : le décaler ne déplace que le bouton Tare, sans le rogner.
        translationY = Ui.u(18).toFloat()
    }

    /**
     * Réglage de la page Balance : bol 30 % plus grand, flèche plus longue, et pas de
     * contour vert autour du médaillon.
     */
    fun balanceMode() {
        // Fond blanc sans liseré vert.
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(T.CARD_GLASS)
        }
        elevation = 0f
        val contentLp = content.layoutParams as LayoutParams
        contentLp.leftMargin = Ui.u(20)
        contentLp.rightMargin = Ui.u(20)
        content.layoutParams = contentLp
        arrow.layoutParams = LinearLayout.LayoutParams(Ui.u(34), Ui.u(60))
        photo.layoutParams = LinearLayout.LayoutParams(Ui.u(260), Ui.u(260)).apply { topMargin = Ui.u(2) }
        tare.layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, Ui.u(44)).apply { topMargin = Ui.u(10) }
    }

    /** Vue du bouton Tare, pour l'aligner sur un autre bouton de l'écran. */
    fun tareView(): View = tare

    /** Masque la flèche du médaillon quand la flèche d'ingrédient est dans le décor. */
    fun showArrow(show: Boolean) {
        arrow.visibility = if (show) View.VISIBLE else View.INVISIBLE
    }

    /** La quantité mesurée est affichée sur la carte, plus dans le médaillon. */
    fun update(grams: Int, target: Int, hasSample: Boolean) = Unit
}
