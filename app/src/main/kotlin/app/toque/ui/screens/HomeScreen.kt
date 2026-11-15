package app.toque.ui.screens

import android.view.Gravity
import android.view.View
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
    override val title = "Toque"
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var greeting: TextView
    private lateinit var recipesSub: TextView
    private lateinit var favSub: TextView
    private lateinit var settingsSub: TextView
    private lateinit var resumeCard: LinearLayout
    private lateinit var resumeText: TextView
    private var unsub: (() -> Unit)? = null
    private val tick = object : Runnable {
        override fun run() {
            refreshClock()
            view.postDelayed(this, 10_000)
        }
    }

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)
        root.setPadding(Ui.u(28), Ui.u(10), Ui.u(24), Ui.u(24))

        val left = Ui.vertical(c)
        greeting = Ui.text(c, "", 24f, Ui.TEXT2, Ui.LIGHT)
        left.addView(greeting, Ui.lp(t = 8))
        clock = Ui.text(c, "", 132f, Ui.TEXT, Ui.THIN)
        left.addView(clock, Ui.lp(t = 2))
        date = Ui.text(c, "", 22f, Ui.TEXT2, Ui.LIGHT)
        left.addView(date, Ui.lp(t = 2))

        val search = Ui.horizontal(c)
        search.setPadding(Ui.u(24), 0, Ui.u(24), 0)
        Ui.focusable(search, 36f, normal = Ui.SURFACE, pressed = Ui.SURFACE3)
        search.addView(Icon(c, Icon.Kind.SEARCH, Ui.TEXT2), LinearLayout.LayoutParams(Ui.u(28), Ui.u(28)).apply { rightMargin = Ui.u(14) })
        search.addView(Ui.text(c, tr("Rechercher une recette…"), 21f, Ui.TEXT3))
        search.isClickable = true
        search.setOnClickListener { a.push(RecipesScreen(a, focusSearch = true)) }
        left.addView(search, Ui.lp(Ui.MATCH, Ui.u(72), t = 34))

        resumeCard = Ui.horizontal(c)
        resumeCard.setPadding(Ui.u(22), Ui.u(16), Ui.u(18), Ui.u(16))
        Ui.focusable(resumeCard, 24f, normal = Ui.ACCENT_DIM, pressed = Ui.SURFACE3)
        resumeCard.addView(Icon(c, Icon.Kind.PLAY, Ui.ACCENT), LinearLayout.LayoutParams(Ui.u(26), Ui.u(26)).apply { rightMargin = Ui.u(14) })
        resumeText = Ui.ellipsize(Ui.text(c, "", 19f, Ui.TEXT, Ui.MEDIUM), 2)
        resumeCard.addView(resumeText, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        resumeCard.isClickable = true
        resumeCard.setOnClickListener {
            val r = a.app.recipes.get(a.prefs.guidedRecipe)
            if (r != null) a.push(CookScreen(a, r, a.prefs.guidedStep)) else { a.prefs.guidedRecipe = ""; refresh() }
        }
        left.addView(resumeCard, Ui.lp(Ui.MATCH, Ui.WRAP, t = 16))
        root.addView(left, LinearLayout.LayoutParams(0, Ui.MATCH, 0.42f).apply { rightMargin = Ui.u(28) })

        // Menus en carrousel horizontal : on fait glisser la bande pour parcourir les six
        // entrées. Une image détourée par carte occupe la moitié haute, le texte suit.
        val strip = Ui.horizontal(c)
        strip.setPadding(0, 0, Ui.u(4), 0)

        val cardWidth = Ui.u(214)
        val (t1, s1) = menuCard("recipes", tr("Recettes"), "") { a.push(RecipesScreen(a)) }
        recipesSub = s1
        strip.addView(t1, cardLp(cardWidth))
        strip.addView(menuCard("manual", tr("Cuisson\nmanuelle"), tr("Temps, chaleur, vitesse")) { a.push(ManualScreen(a)) }.first, cardLp(cardWidth))
        strip.addView(menuCard("programs", tr("Programmes"), tr("Pétrir, vapeur, rissoler")) { a.push(ProgramsScreen(a)) }.first, cardLp(cardWidth))
        strip.addView(menuCard("scale", tr("Balance"), tr("Peser au gramme")) { a.push(ScaleScreen(a)) }.first, cardLp(cardWidth))
        val (t5, s5) = menuCard("favorites", tr("Favoris"), "") { a.push(RecipesScreen(a, favorites = true)) }
        favSub = s5
        strip.addView(t5, cardLp(cardWidth))
        val (t6, s6) = menuCard("settings", tr("Réglages"), "") { a.push(SettingsScreen(a)) }
        settingsSub = s6
        strip.addView(t6, cardLp(cardWidth, last = true))

        val scroller = android.widget.HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false
            // Le défilement doit rester franc au doigt : on ne laisse pas la vue avaler le geste.
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(strip, android.widget.FrameLayout.LayoutParams(Ui.WRAP, Ui.MATCH))
        }
        // Hauteur bornée : une carte de la hauteur de l'écran laissait un grand vide entre
        // l'image et son titre. Ajustée sur l'image, la carte se lit d'un seul regard.
        root.addView(
            scroller,
            LinearLayout.LayoutParams(0, Ui.u(402), 0.58f).apply { gravity = Gravity.CENTER_VERTICAL },
        )
        return root
    }

    private fun cardLp(width: Int, last: Boolean = false) = LinearLayout.LayoutParams(width, Ui.MATCH).apply {
        if (!last) rightMargin = Ui.u(14)
    }

    /** Une carte du carrousel : image détourée, titre, sous-titre. */
    private fun menuCard(asset: String, title: String, sub: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val card = Ui.vertical(c)
        card.setPadding(Ui.u(12), Ui.u(12), Ui.u(12), Ui.u(14))
        Ui.focusable(card, 26f, normal = Ui.SURFACE, pressed = Ui.SURFACE3)

        val photo = android.widget.ImageView(c)
        photo.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        photo.setImageBitmap(DesignAssets.bitmap(c, "menus/$asset.webp"))
        card.addView(photo, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))

        card.addView(Ui.text(c, title, 21f, Ui.TEXT, Ui.MEDIUM).apply { setLineSpacing(0f, 1.02f) }, Ui.lp(t = 8))
        val s = Ui.ellipsize(Ui.text(c, sub, 15f, Ui.TEXT2), 2)
        card.addView(s, Ui.lp(t = 3))
        card.isClickable = true
        card.setOnClickListener { onClick() }
        return card to s
    }

    private fun refreshClock() {
        clock.text = MainActivity.now()
        date.text = SimpleDateFormat(tr("EEEE d MMMM"), I18n.locale).format(Date()).replaceFirstChar { it.uppercaseChar() }
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        greeting.text = when (h) {
            in 5..11 -> tr("Bonjour")
            in 12..17 -> tr("Bon après-midi")
            else -> tr("Bonsoir")
        }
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
        if (title != null) resumeText.text = tr("Reprendre « %s » — étape %d", title, a.prefs.guidedStep + 1)
    }

    override fun onShow() {
        refreshClock()
        refresh()
        unsub = a.app.recipes.onChange { refresh() }
        view.removeCallbacks(tick)
        view.postDelayed(tick, 10_000)
    }

    override fun onHide() {
        unsub?.invoke()
        view.removeCallbacks(tick)
    }

    override fun onSnapshot(s: Snapshot) {
        if (a.prefs.mode == Prefs.Mode.DEMO) settingsSub.text = a.prefs.mode.label
    }
}
