package app.toquechef.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toquechef.core.i18n.I18n
import app.toquechef.core.i18n.tr
import app.toquechef.core.recipes.McOnline
import app.toquechef.core.recipes.Portions
import app.toquechef.core.recipes.Recipe
import app.toquechef.core.recipes.RecipeAdjustments
import app.toquechef.core.recipes.Step
import app.toquechef.core.recipes.adjusted
import app.toquechef.core.robot.RecipeCompat
import app.toquechef.recipes.Reviews
import app.toquechef.ui.Icon
import app.toquechef.ui.ImageLoader
import app.toquechef.ui.MainActivity
import app.toquechef.ui.ChromeStyle
import app.toquechef.ui.Screen
import app.toquechef.ui.Ui
import app.toquechef.ui.design.CookingCard
import app.toquechef.ui.design.T

/**
 * Fiche recette : la photo porte le titre et les métadonnées, la colonne de gauche garde les
 * actions et les ingrédients. Les étapes et les avis vivent dans des modales : la page reste
 * une vue d'ensemble, jamais une page fourre-tout.
 */
class RecipeScreen(a: MainActivity, private val recipe: Recipe) : Screen(a) {
    override val title = recipe.title
    private lateinit var favIcon: Icon
    private var bgView: View? = null

    /** La fiche recette est un contexte de recette, comme l'écran de cuisson. */
    override val chrome: ChromeStyle get() = ChromeStyle.Context(recipe.title, "")

    // Modale des avis : reconstruite à chaque ouverture. La génération ignore les réponses
    // d'une modale déjà fermée.
    private var reviewsBox: LinearLayout? = null
    private var reviewsState: TextView? = null
    private var reviewsMore: View? = null
    private var reviewsLoading = false
    private var reviewsGeneration = 0
    private var shownReviews = 0
    private lateinit var primaryLabelView: TextView
    private lateinit var restartRow: View

    override fun build(): View {
        val root = FrameLayout(c)

        // Carte blanche à gauche : les entrées de la fiche, puis le vert tout en bas.
        val card = CookingCard(c)
        if (recipe.ingredients.isNotEmpty()) {
            card.addView(
                Ui.button(c, tr("Ingrédients"), Ui.Style.SECONDARY, Icon.Kind.POT, height = 56, textSize = 20f) {
                    showIngredients()
                },
                Ui.lp(Ui.MATCH, Ui.WRAP),
            )
        }
        if (recipe.steps.isNotEmpty()) {
            card.addView(
                Ui.button(c, tr("Étapes"), Ui.Style.SECONDARY, Icon.Kind.BOOK, height = 56, textSize = 20f) {
                    showSteps()
                },
                Ui.lp(Ui.MATCH, Ui.WRAP, t = 10),
            )
        }

        // Ce qui se fait à côté du robot est annoncé **avant** de commencer : on ne découvre pas
        // au milieu d'une recette qu'il faut un four.
        val gear = RecipeCompat.gear(recipe)
        if (gear.isNotEmpty()) {
            val box = Ui.horizontal(c, Gravity.TOP)
            box.addView(
                Icon(c, Icon.Kind.WRENCH, Ui.WARN),
                LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)).apply { topMargin = Ui.u(3); rightMargin = Ui.u(10) },
            )
            val column = Ui.vertical(c)
            column.addView(
                Ui.ellipsize(Ui.text(c, tr("Hors du robot : %s", gear.joinToString(", ") { it.label }), 20f, Ui.TEXT, Ui.MEDIUM), 2)
                    .apply { setLineSpacing(0f, 1.1f) },
            )
            val count = RecipeCompat.externalSteps(recipe)
            column.addView(
                Ui.text(
                    c,
                    if (count == 1) tr("1 étape à faire à la main.") else tr("%d étapes à faire à la main.", count),
                    18f, Ui.TEXT2,
                ),
                Ui.lp(t = 2),
            )
            box.addView(column, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
            card.addView(box, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))
        }

        // Les avis ne sont plus répétés dans la carte : ils vivent déjà en bas à droite, sur la
        // photo. Le texte de signature y reste cliquable pour ouvrir la liste des avis.
        // Progression guidée : deux actions discrètes, au-dessus du vert.
        val progressActions = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        progressActions.addView(
            Ui.button(c, tr("Recommencer"), Ui.Style.GHOST, Icon.Kind.REVERSE, height = 44, textSize = 20f) {
                a.confirm(
                    tr("Recommencer la recette ?"),
                    tr("Les étapes déjà faites seront oubliées."),
                    tr("Recommencer"),
                    danger = true,
                ) {
                    GuidedProgress.reset(a.prefs)
                    GuidedProgress.start(a.prefs, recipe.id, 0)
                    a.push(CookScreen(a, recipe, 0))
                }
            },
            LinearLayout.LayoutParams(0, Ui.WRAP, 1f),
        )
        val cancelButton = Ui.button(c, tr("Annuler"), Ui.Style.GHOST, Icon.Kind.CLOSE, height = 44, textSize = 20f) {
            confirmCancelRecipe(a) { refreshProgressUi() }
        }
        cancelButton.contentDescription = tr("Annuler la recette")
        progressActions.addView(cancelButton, Ui.lp(Ui.WRAP, Ui.WRAP, l = 8))
        restartRow = progressActions
        progressActions.visibility = if (GuidedProgress.isActive(a.prefs, recipe.id)) View.VISIBLE else View.GONE
        card.addView(progressActions, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))

        val primary = Ui.button(c, primaryLabel(), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 66, textSize = 22f) {
            startCooking()
        }
        primaryLabelView = primary.getChildAt(1) as TextView
        card.addView(primary, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))

        // La carte prend la hauteur de son contenu, comme les cartes des programmes.
        root.addView(card, FrameLayout.LayoutParams(Ui.u(440), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL).apply {
            leftMargin = Ui.u(24)
            // Centrée sur l'écran, pas sur la zone sous la barre haute.
            bottomMargin = Ui.u(35)
        })

        // Métadonnées et auteur en bas à droite, sur un voile de lisibilité.
        root.addView(infoOverlay(), Ui.flp())

        // Favori en haut à droite, au-dessus de la photo.
        val star = FrameLayout(c)
        Ui.focusable(star, 999f, normal = T.LABEL_GLASS, pressed = Ui.SURFACE3)
        favIcon = Icon(c, Icon.Kind.STAR, Ui.SURFACE)
        star.addView(favIcon, Ui.flp(Ui.u(28), Ui.u(28), Gravity.CENTER))
        star.contentDescription = tr("Favori")
        star.setOnClickListener { toggleFavorite() }
        root.addView(star, Ui.flp(Ui.u(52), Ui.u(52), Gravity.TOP or Gravity.END).apply {
            setMargins(0, Ui.u(16), Ui.u(16), 0)
        })

        refreshFavorite()
        return root
    }

    /** Photo plein écran de la recette, derrière le chrome et la carte. */
    override fun background(): View? {
        val v = bgView ?: FrameLayout(c).apply {
            background = Ui.gradient(Ui.placeholderColors(recipe.title), 0f)
            addView(
                Ui.text(c, Ui.initials(recipe.title), 80f, Ui.TEXT3, Ui.THIN),
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
            )
            val image = ImageView(c)
            image.scaleType = ImageView.ScaleType.CENTER_CROP
            addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            ImageLoader.load(image, a.app.recipes.imageFile(recipe.image), Ui.u(560), a.app.recipes.fallbackPhoto(recipe.id))
        }.also { bgView = it }
        return v
    }

    /**
     * Voile du bas : badge d'origine, pastilles durée/personnes/difficulté, puis signature. Toutes
     * ces lignes commencent au **même bord** — les pastilles étaient alignées à droite et la
     * signature à gauche, d'où ce décalage.
     */
    private fun infoOverlay(): View {
        val overlay = FrameLayout(c)
        // Voile bas court : il ne doit pas remonter sur la carte ni sur « Cuisiner ».
        val scrim = View(c)
        scrim.background = Ui.bottomScrim()
        overlay.addView(scrim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, Ui.u(170), Gravity.BOTTOM))

        val info = Ui.vertical(c)
        info.setPadding(Ui.u(24), Ui.u(18), Ui.u(24), Ui.u(20))

        val meta = Ui.horizontal(c, Gravity.START)
        // Origine de la fiche : un badge discret sur la photo, pas un pavé explicatif. Sur sa
        // propre ligne pour que les pastilles durée/personnes/difficulté tiennent sur une seule.
        val originLabel = when (recipe.origin) {
            app.toquechef.core.recipes.RecipeOrigin.MC3_ADAPTED -> tr("Adaptée du MC3")
            app.toquechef.core.recipes.RecipeOrigin.MC05 -> tr("D'origine MC0.5")
            else -> null
        }
        if (originLabel != null) {
            val badge = Ui.horizontal(c, Gravity.START)
            badge.addView(Ui.chip(c, originLabel, Icon.Kind.SYNC, Ui.ACCENT, T.LABEL_GLASS, 20f))
            info.addView(badge, Ui.lp(Ui.MATCH, Ui.WRAP, b = 6))
        }
        if (recipe.totalMinutes > 0) {
            meta.addView(
                Ui.chip(c, "${recipe.totalMinutes} min", Icon.Kind.CLOCK, Ui.SURFACE, T.LABEL_GLASS, 20f),
                Ui.lp(Ui.WRAP, Ui.WRAP, r = 8),
            )
        }
        if (recipe.servings > 0) {
            meta.addView(servingsChip(), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        }
        meta.addView(
            Ui.chip(c, when (recipe.difficulty) { 1 -> tr("Facile"); 2 -> tr("Moyen"); else -> tr("Difficile") },
                Icon.Kind.STAR, Ui.SURFACE, T.LABEL_GLASS, 20f),
        )
        info.addView(meta)

        // Signature, puis les avis. La ligne des avis prend la couleur de l'action et une flèche :
        // sans ça, rien ne disait qu'on pouvait la toucher.
        val apiId = McOnline.apiIdOf(recipe.id)
        if (recipe.author.isNotBlank()) {
            val line = Ui.ellipsize(Ui.text(c, tr("Par %s", authorName(recipe.author)), 20f, Ui.SURFACE), 1)
            if (apiId != null) {
                line.isClickable = true
                line.isFocusable = true
                line.setOnClickListener { showReviews(apiId) }
            }
            info.addView(line, Ui.lp(t = 2))
        }
        if (recipe.ratingCount > 0) {
            val label = "★ " + tr("%s/5 · %d notes", rating(recipe.rating), recipe.ratingCount) +
                if (apiId != null) "  ›" else ""
            val line = Ui.ellipsize(
                Ui.text(c, label, 20f, if (apiId != null) T.BLOOM else Ui.SURFACE, if (apiId != null) Ui.MEDIUM else Ui.REGULAR),
                1,
            )
            if (apiId != null) {
                line.isClickable = true
                line.isFocusable = true
                line.contentDescription = tr("Avis")
                line.setOnClickListener { showReviews(apiId) }
            }
            info.addView(line, Ui.lp(t = 2))
        }

        overlay.addView(
            info,
            FrameLayout.LayoutParams(Ui.u(500), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = Ui.u(24)
                bottomMargin = Ui.u(24)
            },
        )
        return overlay
    }

    // ------------------------------------------------------------------ modales

    private fun closeControl(): View {
        val box = FrameLayout(c)
        Ui.focusable(box, 999f, normal = Ui.SURFACE2, pressed = Ui.SURFACE3)
        box.addView(Icon(c, Icon.Kind.CLOSE, Ui.TEXT2), Ui.flp(Ui.u(22), Ui.u(22), Gravity.CENTER))
        box.contentDescription = tr("Fermer")
        box.setOnClickListener { a.closeOverlay() }
        return box
    }

    private fun modalCard(): LinearLayout {
        val card = Ui.card(c, 28f, Ui.SURFACE)
        card.background = Ui.round(Ui.SURFACE, 28f, Ui.STROKE, 1f)
        card.setPadding(Ui.u(28), Ui.u(22), Ui.u(28), Ui.u(20))
        return card
    }

    private fun modalHeader(label: String): LinearLayout {
        val head = Ui.horizontal(c)
        head.addView(Ui.text(c, label, 26f, Ui.TEXT, Ui.MEDIUM), Ui.lp(0, Ui.WRAP, 1f))
        head.addView(closeControl(), LinearLayout.LayoutParams(Ui.u(44), Ui.u(44)))
        return head
    }

    private fun showIngredients() {
        if (recipe.ingredients.isEmpty()) return
        val r = shown()
        val card = modalCard()
        card.addView(modalHeader(tr("Ingrédients")))
        if (recipe.servings > 0) card.addView(servingsControl(recipe.servings), Ui.lp(t = 4, b = 6))

        val list = Ui.vertical(c)
        for (g in r.ingredients) {
            if (g.title.isNotBlank()) {
                list.addView(Ui.text(c, g.title, 20f, Ui.ACCENT, Ui.MEDIUM), Ui.lp(t = 12, b = 2))
            }
            for (i in g.items) {
                val row = Ui.horizontal(c, Gravity.TOP)
                row.addView(Ui.text(c, "•", 20f, Ui.TEXT3), Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
                val cell = Ui.vertical(c)
                cell.addView(Ui.text(c, i.display, 20f, Ui.TEXT).apply { setLineSpacing(0f, 1.1f) })
                // La quantité de la recette reste lisible à côté de celle qu'on a écrite.
                if (i.originalQty.isNotBlank()) {
                    cell.addView(
                        Ui.text(c, tr("recette : %s", listOf(i.originalQty, i.unit).filter { it.isNotBlank() }.joinToString(" ")), 18f, Ui.TEXT3),
                        Ui.lp(t = 1),
                    )
                }
                row.addView(cell, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
                list.addView(row, Ui.lp(t = 8))
            }
        }
        card.addView(Ui.scrollBar(c, list), LinearLayout.LayoutParams(Ui.MATCH, 0, 1f).apply { topMargin = Ui.u(8) })

        card.addView(
            Ui.button(c, primaryLabel(), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 64, textSize = 22f) {
                a.closeOverlay()
                startCooking()
            },
            Ui.lp(Ui.MATCH, Ui.WRAP, t = 14),
        )
        a.showOverlay(card, width = 840, height = 500)
    }

    private fun showSteps() {
        if (recipe.steps.isEmpty()) return
        val r = shown()
        val card = modalCard()
        card.addView(modalHeader(tr("Étapes · %d", r.steps.size)))

        val list = Ui.vertical(c)
        for ((i, s) in r.steps.withIndex()) {
            list.addView(stepRow(i, s), Ui.lp(t = 12))
            if (i < r.steps.size - 1) list.addView(Ui.divider(c), Ui.lp(t = 12))
        }
        card.addView(Ui.scrollBar(c, list), LinearLayout.LayoutParams(Ui.MATCH, 0, 1f).apply { topMargin = Ui.u(12) })

        card.addView(
            Ui.button(c, primaryLabel(), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 64, textSize = 22f) {
                a.closeOverlay()
                startCooking()
            },
            Ui.lp(Ui.MATCH, Ui.WRAP, t = 14),
        )
        a.showOverlay(card, width = 840, height = 500)
    }

    private fun showReviews(apiId: Long) {
        val generation = ++reviewsGeneration
        reviewsLoading = false
        shownReviews = 0
        reviewsMore = null

        val card = modalCard()
        card.addView(modalHeader(tr("Avis")))

        val state = Ui.text(c, tr("Chargement des avis…"), 20f, Ui.TEXT3).apply { setLineSpacing(0f, 1.15f) }
        val box = Ui.vertical(c)
        box.addView(state, Ui.lp(t = 12))
        reviewsBox = box
        reviewsState = state
        card.addView(Ui.scrollBar(c, box), LinearLayout.LayoutParams(Ui.MATCH, 0, 1f).apply { topMargin = Ui.u(6) })

        a.showOverlay(card, width = 840, height = 500)
        loadReviews(apiId, 1, generation)
        // Filet de sécurité : un DNS qui ne répond pas peut bloquer plus que le délai HTTP.
        // La modale ne doit pas rester indéfiniment sur « Chargement… ».
        view.postDelayed({
            if (generation == reviewsGeneration && reviewsLoading) {
                reviewsState?.text = tr("Avis indisponibles (pas de connexion ?)")
            }
        }, 16_000)
    }

    private fun loadReviews(apiId: Long, page: Int, generation: Int) {
        if (reviewsLoading) return
        reviewsLoading = true
        Thread {
            val result = try {
                a.app.reviews.load(apiId, page)
            } catch (e: Exception) {
                null
            }
            reviewsBox?.post {
                if (generation != reviewsGeneration) return@post
                reviewsLoading = false
                val state = reviewsState ?: return@post
                val box = reviewsBox ?: return@post
                if (result == null) {
                    state.visibility = View.VISIBLE
                    state.text = tr("Avis indisponibles (pas de connexion ?)")
                    return@post
                }
                if (page == 1 && result.reviews.isEmpty()) {
                    state.visibility = View.VISIBLE
                    // Le site compte les notes et les commentaires séparément : une recette peut
                    // avoir douze notes et aucun commentaire écrit. Le dire, plutôt que laisser
                    // croire qu'on n'a rien pu récupérer.
                    state.text = if (recipe.ratingCount > 0)
                        tr("%d notes, mais aucun commentaire écrit.", recipe.ratingCount)
                    else tr("Pas encore de commentaire sur cette recette.")
                    return@post
                }
                state.visibility = View.GONE
                for (r in result.reviews) box.addView(reviewRow(r), Ui.lp(t = 14))
                shownReviews += result.reviews.size
                reviewsMore?.let { box.removeView(it) }
                reviewsMore = null
                if (result.page < result.totalPages) {
                    val more = Ui.button(
                        c,
                        tr("Voir plus d'avis (%d sur %d)", shownReviews, result.total),
                        Ui.Style.GHOST,
                        height = 50,
                        textSize = 20f,
                    ) {
                        reviewsMore?.let { box.removeView(it) }
                        reviewsMore = null
                        loadReviews(apiId, result.page + 1, generation)
                    }
                    reviewsMore = more
                    box.addView(more, Ui.lp(Ui.WRAP, Ui.WRAP, t = 12))
                }
            }
        }.start()
    }

    private fun reviewRow(r: McOnline.Review): View {
        val box = Ui.vertical(c)
        box.background = Ui.round(Ui.SURFACE2, 16f)
        box.setPadding(Ui.u(16), Ui.u(12), Ui.u(16), Ui.u(12))
        val head = Ui.horizontal(c)
        head.addView(Ui.text(c, "★".repeat(r.rating) + "☆".repeat(5 - r.rating), 20f, Ui.ACCENT), Ui.lp(Ui.WRAP, Ui.WRAP, r = 12))
        val who = r.author.ifBlank { tr("Anonyme") }
        head.addView(Ui.ellipsize(Ui.text(c, who, 20f, Ui.TEXT3)), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        box.addView(head)
        if (r.message.isNotBlank()) {
            box.addView(Ui.text(c, r.message, 20f, Ui.TEXT).apply { setLineSpacing(0f, 1.12f) }, Ui.lp(t = 6))
        }
        if (r.reply.isNotBlank()) {
            box.addView(
                Ui.text(c, tr("Réponse de Monsieur Cuisine : %s", r.reply), 20f, Ui.TEXT2).apply { setLineSpacing(0f, 1.1f) },
                Ui.lp(t = 8),
            )
        }
        return box
    }

    // ------------------------------------------------------------------ outils

    override fun onShow() {
        refreshProgressUi()
    }

    private fun refreshProgressUi() {
        if (!::primaryLabelView.isInitialized) return
        primaryLabelView.text = primaryLabel()
        restartRow.visibility = if (GuidedProgress.isActive(a.prefs, recipe.id)) View.VISIBLE else View.GONE
    }

    private fun hasProgress(): Boolean =
        GuidedProgress.isActive(a.prefs, recipe.id) &&
            (a.prefs.guidedStep > 0 || GuidedProgress.done(a.prefs).isNotEmpty() || GuidedProgress.skipped(a.prefs).isNotEmpty())

    private fun primaryLabel(): String =
        if (hasProgress()) tr("Reprendre · étape %d", a.prefs.guidedStep + 1) else tr("Cuisiner")

    private fun startCooking() {
        // La cuisson part de la recette telle que l'utilisateur la veut : quantités corrigées et
        // nombre de personnes choisi suivent dans les étapes et les pesées.
        val shown = shown()
        val active = a.prefs.guidedRecipe
        if (active.isNotEmpty() && active != recipe.id) {
            val other = a.app.recipes.get(active)?.title ?: active
            a.confirm(
                tr("Une autre recette est en cours"),
                tr("La progression de « %s » sera perdue. Continuer ?", other),
                tr("Commencer"),
            ) {
                GuidedProgress.reset(a.prefs)
                GuidedProgress.start(a.prefs, recipe.id, 0)
                a.push(CookScreen(a, shown, 0))
            }
            return
        }
        if (GuidedProgress.isActive(a.prefs, recipe.id)) {
            a.push(CookScreen(a, shown, a.prefs.guidedStep))
        } else {
            GuidedProgress.start(a.prefs, recipe.id, 0)
            a.push(CookScreen(a, shown, 0))
        }
    }

    // ------------------------------------------------------------------ quantités et personnes

    /** Adaptations de l'utilisateur, relues à chaque affichage (une synchro ne les efface pas). */
    private fun adjustments(): RecipeAdjustments = a.app.recipes.adjustmentsOf(recipe.id)

    /** La recette telle que l'utilisateur la veut : ses corrections, puis son nombre de personnes. */
    private fun shown(): Recipe = recipe.adjusted(adjustments())

    /** Personnes retenues : celles de l'utilisateur, sinon celles de la recette. */
    private fun people(): Int {
        val base = recipe.servings
        if (base <= 0) return 0
        val wanted = adjustments().servings
        return if (wanted in Portions.range(base)) wanted else base
    }

    private fun setServings(value: Int) {
        val base = recipe.servings
        if (base <= 0) return
        val next = value.coerceIn(Portions.range(base))
        a.app.recipes.setAdjustments(recipe.id, adjustments().withServings(next, base))
        a.closeOverlay()
        showIngredients()
    }

    /** « Personnes  − 4 + » ; « recette : 4 » rappelle le nombre d'origine. */
    private fun servingsControl(base: Int): View {
        val range = Portions.range(base)
        val current = people()
        val row = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        row.addView(Ui.text(c, tr("Personnes"), 20f, Ui.TEXT2, Ui.MEDIUM), Ui.lp(Ui.WRAP, Ui.WRAP, r = 14))
        val minus = Ui.button(c, "−", Ui.Style.SECONDARY, height = 52, textSize = 26f) { setServings(current - 1) }
        val plus = Ui.button(c, "+", Ui.Style.SECONDARY, height = 52, textSize = 26f) { setServings(current + 1) }
        Ui.setButtonEnabled(minus, current > range.first)
        Ui.setButtonEnabled(plus, current < range.last)
        row.addView(minus, LinearLayout.LayoutParams(Ui.u(64), Ui.u(52)))
        row.addView(
            Ui.text(c, "$current", 24f, Ui.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(Ui.u(60), Ui.WRAP),
        )
        row.addView(plus, LinearLayout.LayoutParams(Ui.u(64), Ui.u(52)))
        if (current != base) {
            row.addView(Ui.text(c, tr("recette : %d", base), 18f, Ui.TEXT3), Ui.lp(Ui.WRAP, Ui.WRAP, l = 14))
        }
        return row
    }

    /** La pastille « personnes » de la photo : elle ouvre les ingrédients, où le nombre se change. */
    private fun servingsChip(): View {
        val chip = Ui.chip(c, tr("%d pers.", people()), Icon.Kind.POT, Ui.SURFACE, T.LABEL_GLASS, 20f)
        chip.isClickable = true
        chip.isFocusable = true
        chip.contentDescription = tr("Personnes et ingrédients")
        chip.setOnClickListener { showIngredients() }
        return chip
    }

    private fun rating(v: Double): String = String.format(I18n.locale, "%.1f", v)

    private fun authorName(name: String): String =
        if (name.equals("Monsieur Cuisine Official", ignoreCase = true)) tr("Monsieur Cuisine (recette officielle)") else name

    private fun stepRow(i: Int, s: Step): View {
        val row = Ui.horizontal(c, Gravity.TOP)
        val num = Ui.text(c, "${i + 1}", 20f, Ui.ACCENT, Ui.MEDIUM).apply { gravity = Gravity.CENTER }
        num.background = Ui.round(Ui.ACCENT_DIM, 18f)
        row.addView(num, LinearLayout.LayoutParams(Ui.u(36), Ui.u(36)).apply { rightMargin = Ui.u(14) })
        val col = Ui.vertical(c)
        if (s.text.isNotBlank()) col.addView(Ui.text(c, s.text, 21f, Ui.TEXT).apply { setLineSpacing(0f, 1.15f) })
        val chips = Ui.horizontal(c)
        s.weigh?.let { chips.addView(Ui.chip(c, tr("Peser %d g", it.grams), Icon.Kind.SCALE, Ui.TEXT2, size = 20f), Ui.lp(Ui.WRAP, Ui.WRAP, r = 8)) }
        s.machine?.let { m ->
            val ok = m.valid
            chips.addView(Ui.chip(c, m.summary, if (ok) Icon.Kind.POT else Icon.Kind.WARNING,
                if (ok) Ui.BRAND else Ui.WARN, if (ok) Ui.WASH_BRAND else Ui.WARN_WASH, 20f))
        }
        if (chips.childCount > 0) col.addView(chips, Ui.lp(t = 8))
        row.addView(col, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        return row
    }

    private fun toggleFavorite() {
        val now = !a.app.recipes.isFavorite(recipe.id)
        a.app.recipes.setFavorite(recipe.id, now)
        refreshFavorite()
        a.toast(if (now) tr("Ajoutée aux favoris") else tr("Retirée des favoris"))
    }

    private fun refreshFavorite() {
        val f = a.app.recipes.isFavorite(recipe.id)
        favIcon.set(if (f) Icon.Kind.STAR_FILLED else Icon.Kind.STAR)
        favIcon.color = if (f) Ui.ACCENT else Ui.SURFACE
    }

}
