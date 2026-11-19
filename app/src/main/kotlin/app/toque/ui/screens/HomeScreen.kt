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
    private lateinit var favSub: TextView
    private lateinit var settingsSub: TextView
    private lateinit var resumeCard: LinearLayout
    private lateinit var resumeText: TextView
    private var unsub: (() -> Unit)? = null

    override fun build(): View {
        // L'accueil ne montre que les six menus : ni horloge, ni date, ni recherche. Cette page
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
        // Trois cartes et demie visibles : même règle que la barre de programmes.
        val cardWidth = Ui.u(minOf(300f, (Ui.widthUnits - 2 * 26f) / 3.4f))
        val (t1, s1) = menuCard(asset = "recipes", title = tr("Recettes"), sub = "", fullBleed = true) { a.push(RecipesScreen(a)) }
        recipesSub = s1
        strip.addView(t1, cardLp(cardWidth))
        strip.addView(menuCard(asset = "manual", title = tr("Cuisson manuelle"), sub = tr("Temps, chaleur, vitesse"), fullBleed = true) { a.push(ManualScreen(a)) }.first, cardLp(cardWidth))
        strip.addView(menuCard(asset = "programs", title = tr("Programmes"), sub = tr("Pétrir, vapeur, rissoler")) { a.push(ProgramsScreen(a)) }.first, cardLp(cardWidth))
        strip.addView(menuCard(asset = "scale", title = tr("Balance"), sub = tr("Peser au gramme")) { a.push(ScaleScreen(a)) }.first, cardLp(cardWidth))
        val (t5, s5) = menuCard(asset = null, icon = Icon.Kind.STAR, title = tr("Favoris"), sub = "") { a.push(RecipesScreen(a, favorites = true)) }
        favSub = s5
        strip.addView(t5, cardLp(cardWidth))
        val (t6, s6) = menuCard(asset = null, icon = Icon.Kind.SETTINGS, title = tr("Réglages"), sub = "") { a.push(SettingsScreen(a)) }
        settingsSub = s6
        strip.addView(t6, cardLp(cardWidth, last = true))

        val scroller = android.widget.HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(strip, android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.MATCH))
        }
        root.addView(scroller, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        return root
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
        // pour que la bande reste alignée. Aucune photo trouvée ne veut dire « Favoris » ni
        // « Réglages » : mieux vaut l'icône qu'une photo hors sujet.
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
        val favs = repo.index.entries.count { it.favorite }
        favSub.text = if (favs == 0) tr("Aucun favori") else if (favs == 1) tr("1 favori") else tr("%d favoris", favs)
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
