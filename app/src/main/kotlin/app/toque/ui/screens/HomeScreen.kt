package app.toque.ui.screens

import android.graphics.Outline
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.Prefs
import app.toque.core.i18n.I18n
import app.toque.core.i18n.tr
import app.toque.core.machine.Snapshot
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.DesignAssets
import java.text.SimpleDateFormat
import java.util.Date

class HomeScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Accueil")
    private lateinit var recipesSub: TextView
    private lateinit var settingsSub: TextView
    private lateinit var resumeCard: LinearLayout
    private lateinit var resumeText: TextView
    private var unsub: (() -> Unit)? = null
    // Cartes du carrousel, dans l'ordre : la molette physique passe de l'une à l'autre.
    private val menuCards = ArrayList<LinearLayout>()
    private var selected = 0
    private lateinit var scroller: android.widget.HorizontalScrollView

    /** Une carte de l'accueil : visuel, textes et destination. */
    private class Entry(
        val asset: String?,
        val icon: Icon.Kind?,
        val title: String,
        val sub: String,
        val bleed: Boolean,
        val open: () -> Unit,
    )

    override fun build(): View {
        // L'accueil ne montre que les cinq menus : ni horloge, ni date, ni recherche. Cette page
        // sert à choisir où aller, rien d'autre — une horloge y prenait un tiers de la largeur
        // pour une information que la barre du haut affiche déjà.
        val root = Ui.vertical(c)
        // Pas de padding horizontal ici : le defilement doit atteindre le bord de l'ecran,
        // sinon une carte a moitie visible est coupee par la marge et laisse une bande blanche.
        root.setPadding(0, Ui.u(24), 0, Ui.u(24))

        // Une seule ligne : le lien vers la recette en cours et l'option d'annulation.
        // Les marges latérales la détachent des cartes du carrousel, qui restent pleine largeur.
        resumeCard = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        resumeCard.setPadding(Ui.u(18), Ui.u(10), Ui.u(10), Ui.u(10))
        Ui.focusable(resumeCard, 20f, normal = Ui.WASH_BRAND, pressed = Ui.SURFACE3)
        resumeCard.addView(
            Icon(c, Icon.Kind.PLAY, Ui.ACCENT),
            LinearLayout.LayoutParams(Ui.u(24), Ui.u(24)).apply { rightMargin = Ui.u(12) },
        )
        resumeText = Ui.ellipsize(Ui.text(c, "", 20f, Ui.TEXT, Ui.MEDIUM), 1)
        resumeCard.addView(resumeText, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        resumeCard.addView(
            Ui.button(c, tr("Annuler"), Ui.Style.GHOST, Icon.Kind.CLOSE, height = 40, textSize = 20f) {
                confirmCancelRecipe(a) { refresh() }
            },
            Ui.lp(Ui.WRAP, Ui.WRAP, l = 8),
        )
        resumeCard.isClickable = true
        resumeCard.setOnClickListener { openGuided() }
        resumeCard.visibility = View.GONE
        root.addView(resumeCard, Ui.lp(Ui.MATCH, Ui.WRAP, l = 24, r = 24, b = 12))

        // Menus en carrousel horizontal, toute la largeur disponible.
        val strip = Ui.horizontal(c)
        // La marge vit dans la bande : premiere carte en retrait, mais coupure au bord ecran.
        strip.setPadding(Ui.u(26), 0, Ui.u(20), 0)
        // Même largeur de carte que la barre de programmes : l'accueil est le menu principal,
        // il ne doit pas être plus petit que l'écran qu'il dessert. Deux cartes et demie visibles.
        val cardWidth = Ui.u(minOf(352f, (Ui.widthUnits - 2 * 26f) / 2.6f))
        val entries = listOf(
            Entry("recipes", null, tr("Recettes"), "", true) { a.push(RecipesScreen(a)) },
            Entry("programs", null, tr("Programmes"), tr("Pétrir, vapeur, rissoler"), true) { a.push(ProgramsScreen(a)) },
            Entry("manual", null, tr("Cuisson manuelle"), tr("Temps, chaleur, vitesse"), true) { a.push(ManualScreen(a)) },
            Entry("scale", null, tr("Balance"), tr("Peser au gramme"), true) { a.push(ScaleScreen(a)) },
            Entry(null, Icon.Kind.SETTINGS, tr("Réglages"), "", false) { a.push(SettingsScreen(a)) },
        )
        for ((i, e) in entries.withIndex()) {
            val (card, sub) = menuCard(e.asset, e.icon, e.title, e.sub, e.bleed) { e.open() }
            menuCards += card
            card.setOnFocusChangeListener { _, focused -> if (focused) selected = i }
            strip.addView(card, cardLp(cardWidth, last = i == entries.lastIndex))
            when {
                e.asset == "recipes" -> recipesSub = sub
                e.asset == null -> settingsSub = sub
            }
        }

        scroller = android.widget.HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(strip, android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.MATCH))
        }
        root.addView(scroller, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        return root
    }

    /**
     * Molette physique : une rotation passe à la carte suivante ou précédente, l'appui ouvre
     * la carte sélectionnée. La carte choisie est toujours ramenée dans la vue.
     */
    override fun onKnob(delta: Int): Boolean {
        if (menuCards.isEmpty()) return false
        // Si aucune carte n'a encore le focus, la première rotation doit poser le curseur sur
        // la première carte (ou la dernière, en tournant à gauche), pas sauter la première.
        val focused = menuCards.indexOfFirst { it.isFocused }
        selected = if (focused >= 0) {
            (focused + delta).coerceIn(0, menuCards.lastIndex)
        } else if (delta > 0) {
            0
        } else {
            menuCards.lastIndex
        }
        val card = menuCards[selected]
        card.requestFocus()
        scroller.smoothScrollTo(card.left - Ui.u(26), 0)
        return true
    }

    override fun onKnobPress(): Boolean {
        val card = menuCards.getOrNull(selected) ?: return false
        card.performClick()
        return true
    }

    private fun cardLp(width: Int, last: Boolean = false) = LinearLayout.LayoutParams(width, Ui.MATCH).apply {
        if (!last) rightMargin = Ui.u(14)
    }

    /** Une carte du carrousel : image détourée, titre, sous-titre. */
    private fun menuCard(
        asset: String? = null,
        icon: Icon.Kind? = null,
        title: String,
        sub: String,
        fullBleed: Boolean = false,
        onClick: () -> Unit,
    ): Pair<LinearLayout, TextView> {
        val card = Ui.vertical(c)
        // Photo au bord (modèle des programmes) : aucune marge intérieure, la carte rogne
        // elle-même ses coins. Les visuels détourés gardent, eux, leur marge de respiration.
        val inset = if (fullBleed) 0 else 12
        card.setPadding(Ui.u(inset), Ui.u(inset), Ui.u(inset), Ui.u(14))
        Ui.focusable(card, 26f, normal = app.toque.ui.design.T.CARD_WHITE, pressed = Ui.SURFACE3)

        // La photo couvre toute la carte : le liseré de focus doit donc être peint en
        // avant-plan, sinon elle le recouvre sur toute sa hauteur (même règle que les programmes).
        if (fullBleed) {
            card.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, Ui.uf(26f))
                }
            }
            card.clipToOutline = true
            card.foreground = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    Ui.round(app.toque.ui.design.T.CLEAR, 26f, Ui.BRAND, 3.2f),
                )
                addState(intArrayOf(), Ui.round(app.toque.ui.design.T.CLEAR, 26f))
            }
        }

        // Photo détourée quand elle existe ; sinon une grande icône, cadrée dans la même zone
        // pour que la bande reste alignée. Aucune photo trouvée ne veut dire « Réglages » :
        // mieux vaut l'icône qu'une photo hors sujet.
        if (asset != null) {
            val photo = android.widget.ImageView(c)
            // Une scène pleine (sans transparence) remplit la carte ; un détourage reste entier.
            photo.scaleType = if (fullBleed) {
                android.widget.ImageView.ScaleType.CENTER_CROP
            } else {
                android.widget.ImageView.ScaleType.FIT_CENTER
            }
            photo.setImageBitmap(DesignAssets.bitmap(c, "menus/$asset.webp"))
            card.addView(photo, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        } else if (icon != null) {
            val holder = android.widget.FrameLayout(c)
            holder.addView(Icon(c, icon, Ui.ACCENT), Ui.flp(Ui.u(132), Ui.u(132), Gravity.CENTER))
            card.addView(holder, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        }

        val titleView = Ui.text(c, title, 21f, Ui.TEXT, Ui.MEDIUM).apply { setLineSpacing(0f, 1.02f) }
        val s = Ui.ellipsize(Ui.text(c, sub, 20f, Ui.TEXT2), 2)
        if (fullBleed) {
            // La marge du texte remplace celle de la carte, partie avec la photo.
            titleView.setPadding(Ui.u(14), 0, Ui.u(14), 0)
            s.setPadding(Ui.u(14), 0, Ui.u(14), 0)
        }
        card.addView(titleView, Ui.lp(t = 8))
        card.addView(s, Ui.lp(t = 3))
        card.isClickable = true
        card.setOnClickListener { onClick() }
        return card to s
    }

    private fun openGuided() {
        val r = a.app.recipes.get(a.prefs.guidedRecipe)
        if (r != null) a.push(CookScreen(a, r, a.prefs.guidedStep)) else { GuidedProgress.reset(a.prefs); refresh() }
    }

    private fun refresh() {
        val repo = a.app.recipes
        val n = repo.count
        recipesSub.text = when {
            !repo.loaded -> tr("Chargement…")
            n == 0 -> tr("Aucune recette Lidl pour l'instant")
            else -> tr("%d recettes Lidl", n)
        }
        settingsSub.text = a.prefs.mode.label
        val guided = a.prefs.guidedRecipe
        val title = if (guided.isEmpty()) null else repo.index.entries.firstOrNull { it.id == guided }?.title
        resumeCard.visibility = if (title != null) View.VISIBLE else View.GONE
        if (title != null) {
            val total = a.app.recipes.get(guided)?.steps?.size ?: 0
            val made = GuidedProgress.done(a.prefs).size
            val step = a.prefs.guidedStep + 1
            resumeText.text = if (total > 0) {
                tr("Recette en cours · %s · étape %d · %d/%d faites", title, step, made, total)
            } else {
                tr("Recette en cours · %s · étape %d", title, step)
            }
        }
    }

    override fun onShow() {
        refresh()
        unsub = a.app.recipes.onChange { refresh() }
    }

    override fun onHide() {
        unsub?.invoke()
    }

    override fun onSnapshot(s: Snapshot) {
        if (a.prefs.mode == Prefs.Mode.DEMO) settingsSub.text = a.prefs.mode.label
    }
}
