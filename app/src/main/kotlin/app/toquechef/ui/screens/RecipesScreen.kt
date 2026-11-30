package app.toquechef.ui.screens
import app.toquechef.ui.Knobs
import app.toquechef.ui.KnobSection

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.Prefs
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.RecipeFilter
import app.toquechef.core.recipes.SearchIndex
import app.toquechef.ui.Icon
import app.toquechef.ui.ImageLoader
import app.toquechef.ui.MainActivity
import app.toquechef.ui.Screen
import app.toquechef.ui.Ui
import app.toquechef.ui.design.T
import java.util.concurrent.Executors

/**
 * Catalogue des recettes Lidl : recherche instantanée tolérante (accents, pluriels, fautes de
 * frappe), filtres, et recherche par ingrédients (séparés par des virgules).
 */
class RecipesScreen(a: MainActivity, private val focusSearch: Boolean = false, favorites: Boolean = false) : Screen(a) {
    override val title = if (favorites) tr("Favoris") else tr("Recettes")

    private var filter = RecipeFilter(favoritesOnly = favorites)
    private var query = ""
    private var ingredientMode = false
    private var results: List<SearchIndex.Hit> = emptyList()
    private var generation = 0
    private lateinit var input: EditText
    private lateinit var chips: LinearLayout
    private lateinit var grid: GridView
    private lateinit var count: TextView
    private lateinit var empty: LinearLayout
    private lateinit var emptyText: TextView
    private val adapter = Adapter()
    private lateinit var gridSection: GridSection
    private var unsub: (() -> Unit)? = null
    private val runSearch = Runnable { search() }

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(24), Ui.u(6), Ui.u(24), 0)

        val bar = Ui.horizontal(c)
        val field = Ui.horizontal(c)
        field.setPadding(Ui.u(20), 0, Ui.u(10), 0)
        field.background = Ui.round(Ui.SURFACE, 32f, Ui.STROKE, 1f)
        field.addView(Icon(c, Icon.Kind.SEARCH, Ui.TEXT2), LinearLayout.LayoutParams(Ui.u(26), Ui.u(26)).apply { rightMargin = Ui.u(12) })
        input = EditText(c).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.uf(21f))
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.TEXT3)
            hint = tr("Recette, ingrédient… (ex. : poulet, curry)")
            background = null
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c1: Int, a1: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c1: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString() ?: ""
                    view.removeCallbacks(runSearch)
                    view.postDelayed(runSearch, 120)
                }
            })
            setOnEditorActionListener { _, _, _ -> a.hideKeyboard(); true }
        }
        Knobs.ignore(input)
        field.addView(input, LinearLayout.LayoutParams(0, Ui.MATCH, 1f))
        val clear = Icon(c, Icon.Kind.CLOSE, Ui.TEXT2)
        clear.setPadding(Ui.u(10), Ui.u(10), Ui.u(10), Ui.u(10))
        Ui.focusable(clear, 24f, normal = Ui.SURFACE, pressed = Ui.SURFACE3)
        clear.setOnClickListener { input.setText("") }
        field.addView(clear, LinearLayout.LayoutParams(Ui.u(48), Ui.u(48)))
        // Toute la barre est la cible de recherche ; le X reste une cible séparée à droite.
        field.isClickable = true
        field.setOnClickListener { a.showKeyboardFor(input) }
        Knobs.id(field, "recipes.search")
        Knobs.rounded(field, 32f)
        bar.addView(field, LinearLayout.LayoutParams(0, Ui.u(64), 1f))
        count = Ui.text(c, "", 20f, Ui.TEXT2)
        bar.addView(count, Ui.lp(Ui.WRAP, Ui.WRAP, l = 18))
        root.addView(bar)

        val scroller = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        chips = Ui.horizontal(c)
        scroller.addView(chips)
        root.addView(scroller, Ui.lp(t = 12, b = 12))

        val body = FrameLayout(c)
        gridSection = GridSection()
        grid = GridView(c).apply {
            numColumns = 3
            horizontalSpacing = Ui.u(14)
            verticalSpacing = Ui.u(14)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = android.graphics.drawable.ColorDrawable(0)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(0, 0, 0, Ui.u(20))
            clipToPadding = false
            adapter = this@RecipesScreen.adapter
            setOnItemClickListener { _, _, pos, _ ->
                gridSection.select(pos)
                val hit = results.getOrNull(pos) ?: return@setOnItemClickListener
                val r = a.app.recipes.get(hit.entry.id)
                if (r != null) a.push(RecipeScreen(a, r))
            }
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView?, state: Int) {
                    if (state != AbsListView.OnScrollListener.SCROLL_STATE_IDLE) a.hideKeyboard()
                }
                override fun onScroll(v: AbsListView?, first: Int, visible: Int, total: Int) {}
            })
        }
        Knobs.section(grid, gridSection, "recipes.grid")
        body.addView(grid, Ui.flp())
        empty = Ui.vertical(c, Gravity.CENTER)
        empty.addView(Icon(c, Icon.Kind.BOOK, Ui.TEXT3), LinearLayout.LayoutParams(Ui.u(64), Ui.u(64)))
        emptyText = Ui.text(c, "", 21f, Ui.TEXT2).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.2f) }
        empty.addView(emptyText, Ui.lp(Ui.u(640), Ui.WRAP, t = 16))
        body.addView(empty, Ui.flp())
        root.addView(body, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        return root
    }

    private fun buildChips() {
        chips.removeAllViews()
        fun chip(label: String, selected: Boolean, f: RecipeFilter) {
            chips.addView(Ui.toggleChip(c, label, selected) { filter = f; buildChips(); search() }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        }
        val base = RecipeFilter()
        // Recherche par ingrédients séparée : elle interroge le FTS de la base, pas l'index mémoire.
        chips.addView(
            Ui.toggleChip(c, tr("Par ingrédients"), ingredientMode) {
                ingredientMode = !ingredientMode
                buildChips()
                search()
            },
            Ui.lp(Ui.WRAP, Ui.WRAP, r = 10),
        )
        chip(tr("Toutes"), filter == base, base)
        chip(tr("Favoris"), filter.favoritesOnly, base.copy(favoritesOnly = true))
        chip(tr("30 min max"), filter.maxMinutes == 30, base.copy(maxMinutes = 30))
        for (cat in a.app.recipes.index.categories.take(30)) chip(cat, filter.category == cat, base.copy(category = cat))
        view.post { if (a.current === this@RecipesScreen) a.knobTargetsChanged() }
    }

    private fun search() {
        val gen = ++generation
        val q = query
        val f = filter
        val index = a.app.recipes.index
        searchExec.execute {
            val hits = if (ingredientMode || q.contains(',')) index.withIngredients(q.split(','), f) else index.search(q, f)
            view.post {
                if (gen != generation) return@post
                results = hits
                adapter.notifyDataSetChanged()
                gridSection.clamp()
                refreshEmpty()
                if (a.current === this@RecipesScreen) a.knobTargetsChanged()
            }
        }
    }

    private fun refreshEmpty() {
        val repo = a.app.recipes
        val none = repo.loaded && repo.count == 0
        count.text = if (results.isEmpty()) "" else if (results.size == 1) tr("1 recette") else tr("%d recettes", results.size)
        empty.visibility = if (results.isEmpty() && repo.loaded) View.VISIBLE else View.GONE
        emptyText.text = when {
            none && a.prefs.mode == Prefs.Mode.HARDWARE ->
                tr("Les recettes Lidl apparaîtront après la première synchronisation.\nRéglages › Recettes Lidl › Synchroniser.")
            none -> tr("Les recettes Lidl apparaîtront après la première synchronisation, une fois ToqueChef installé sur le robot.")
            filter.favoritesOnly && query.isBlank() -> tr("Aucun favori pour l'instant.\nTouchez l'étoile d'une recette pour l'ajouter.")
            ingredientMode && query.isBlank() -> tr("Par ingrédients : tapez ce que vous avez, séparé par des virgules (poulet, curry).")
            else -> tr("Aucune recette ne correspond.\nAstuce : séparez plusieurs ingrédients par des virgules.")
        }
    }

    override fun onShow() {
        buildChips()
        search()
        unsub = a.app.recipes.onChange { buildChips(); search() }
        if (focusSearch) view.postDelayed({
            input.requestFocus()
            (c.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 150)
    }

    override fun onHide() {
        unsub?.invoke()
    }


    private companion object {
        /** Un seul fil de recherche partagé par tous les écrans Recettes. */
        val searchExec = Executors.newSingleThreadExecutor()
    }

    /**
     * Section de la grille : un seul arrêt dans le parcours, navigation interne ligne par ligne.
     * Aux limites, [move] rend false : le nav sort vers la cible précédente/suivante.
     */
    private inner class GridSection : KnobSection {
        override val view: View get() = grid
        private var selected = 0

        override fun count(): Int = results.size

        override fun currentIndex(): Int = selected.coerceIn(0, maxOf(0, results.size - 1))

        override fun currentView(): View? {
            if (results.isEmpty()) return null
            val pos = currentIndex()
            val first = grid.firstVisiblePosition
            return grid.getChildAt(pos - first)
        }

        override fun move(delta: Int): Boolean {
            if (results.isEmpty()) return false
            val next = selected.coerceIn(0, results.lastIndex) + delta
            if (next !in results.indices) return false
            selected = next
            grid.setSelection(selected)
            grid.smoothScrollToPosition(selected)
            return true
        }

        override fun press(): Boolean {
            val hit = results.getOrNull(currentIndex()) ?: return false
            val r = a.app.recipes.get(hit.entry.id) ?: return false
            a.push(RecipeScreen(a, r))
            return true
        }

        override fun onFocused() {
            if (results.isEmpty()) return
            selected = selected.coerceIn(0, results.lastIndex)
            grid.setSelection(selected)
            grid.smoothScrollToPosition(selected)
        }

        fun select(pos: Int) {
            if (pos in results.indices) selected = pos
        }

        fun clamp() {
            selected = selected.coerceIn(0, maxOf(0, results.size - 1))
        }
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = results.size
        override fun getItem(position: Int) = results[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder = (convertView?.tag as? Holder) ?: Holder(c)
            holder.bind(results[position].entry)
            return holder.root
        }
    }

    /**
     * Carte du catalogue : la photo occupe toute la carte, le titre et les notes se lisent
     * par-dessus un voile sombre. L'étoile des favoris est une pastille claire, visible même
     * sur une photo claire.
     */
    private inner class Holder(c: Context) {
        val root = FrameLayout(c)
        private val image = ImageView(c)
        private val initials = Ui.text(c, "", 40f, Ui.TEXT3, Ui.THIN)
        private val title = Ui.ellipsize(Ui.text(c, "", 24f, Ui.SURFACE, Ui.MEDIUM), 2)
        private val meta = Ui.ellipsize(Ui.text(c, "", 20f, Ui.SURFACE), 1)
        private val star = FrameLayout(c)

        init {
            root.tag = this
            Knobs.rounded(root, 22f)
            root.layoutParams = AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT, Ui.u(190))
            root.clipToOutline = true
            root.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, Ui.uf(22f))
                }
            }
            image.scaleType = ImageView.ScaleType.CENTER_CROP
            // Les initiales sont posées avant la photo : celle-ci les recouvre dès qu'elle est chargée.
            root.addView(initials, Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = Ui.u(38) })
            root.addView(image, Ui.flp())

            // Le voile ne monte jamais plus haut que le nom : il suit sa hauteur exacte.
            // Cadre, pas un fond : un GradientDrawable rectangle déborde des coins arrondis
            // (d'où les arcs blancs dans les angles).
            val scrim = View(c)
            scrim.background = android.graphics.drawable.GradientDrawable().apply {
                orientation = android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP
                colors = intArrayOf(T.SCRIM_START, T.SCRIM_MID, T.SCRIM_END)
                cornerRadius = Ui.uf(22f)
            }
            root.addView(scrim, Ui.flp(Ui.MATCH, Ui.u(120), Gravity.BOTTOM))

            // Le nom reste seul, collé en bas du poster.
            val text = Ui.vertical(c)
            text.setPadding(Ui.u(14), 0, Ui.u(14), Ui.u(12))
            text.addView(title)
            root.addView(text, Ui.flp(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM))
            text.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
                val h = root.height - top
                if (h > 0) {
                    (scrim.layoutParams as FrameLayout.LayoutParams).height = h
                    scrim.layoutParams = scrim.layoutParams
                }
            }

            // Note + temps en haut à droite, sur une pastille sombre.
            meta.background = Ui.round(T.LABEL_GLASS, 999f)
            meta.setPadding(Ui.u(10), Ui.u(4), Ui.u(10), Ui.u(4))
            root.addView(meta, Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.TOP or Gravity.END).apply {
                setMargins(0, Ui.u(10), Ui.u(10), 0)
            })

            star.background = Ui.round(Ui.SURFACE, 999f)
            star.addView(Icon(c, Icon.Kind.STAR_FILLED, Ui.ACCENT), Ui.flp(Ui.u(24), Ui.u(24), Gravity.CENTER))
            star.visibility = View.GONE
            root.addView(star, Ui.flp(Ui.u(40), Ui.u(40), Gravity.TOP or Gravity.START).apply {
                setMargins(Ui.u(10), Ui.u(10), 0, 0)
            })
        }

        fun bind(e: SearchIndex.Entry) {
            title.text = e.title
            val parts = ArrayList<String>()
            if (e.ratingCount > 0) parts += "★ " + String.format(I18n.locale, "%.1f", e.rating)
            if (e.totalMinutes > 0) parts += "${e.totalMinutes} min"
            if (parts.isEmpty() && e.category.isNotBlank()) parts += e.category
            meta.text = parts.joinToString(" · ")
            star.visibility = if (a.app.recipes.isFavorite(e.id)) View.VISIBLE else View.GONE
            root.background = Ui.gradient(Ui.placeholderColors(e.title), 22f)
            initials.text = Ui.initials(e.title)
            ImageLoader.load(image, a.app.recipes.imageFile(e.image), Ui.u(320), a.app.recipes.fallbackPhoto(e.id))
        }
    }
}
