package app.toque.ui.screens

import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.toque.core.i18n.tr
import app.toque.core.machine.DoughKind
import app.toque.core.machine.EggDoneness
import app.toque.core.machine.EggPilot
import app.toque.core.machine.EggSize
import app.toque.core.machine.Ferment
import app.toque.core.machine.KneadPilot
import app.toque.core.machine.RicePilot
import app.toque.core.machine.RiceVariety
import app.toque.core.machine.SauteFood
import app.toque.core.machine.SauteLoad
import app.toque.core.machine.SautePilot
import app.toque.core.machine.Snapshot
import app.toque.core.machine.SteamFood
import app.toque.core.machine.SteamLoad
import app.toque.core.machine.SteamPilot
import app.toque.core.machine.StirMode
import app.toque.ui.Icon
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.design.DesignAssets
import app.toque.ui.design.T

/** Ce que l'utilisateur a déjà choisi, transporté d'écran en écran. */
data class Choice(
    val eggSize: EggSize = EggSize.MEDIUM,
    val eggDone: EggDoneness = EggDoneness.SOFT,
    val variety: RiceVariety = RiceVariety.JASMINE,
    val grams: Int = 300,
)

/**
 * Un programme se personnalise **une question par page**, jamais dans une page fourre-tout.
 *
 * Chaque page porte un fil d'Ariane discret (le nom du programme), une question en grand, puis ses
 * tuiles ; le bouton rond de la photo avance d'une page, et la dernière page lance le guide. Un
 * bouton « Précédent » revient en arrière sans quitter le programme.
 */
class ProgrammeScreen(
    a: MainActivity,
    private val prog: Programme,
    private val step: Int = 0,
    private val choice: Choice = Choice(),
) : Screen(a) {

    override val title = prog.title

    private var grams = choice.grams
    private var variety = choice.variety
    private var eggSize = choice.eggSize
    private var eggDone = choice.eggDone
    private var doughKind = DoughKind.PIZZA
    private var freshYeast = true
    private var waterG = 300
    private var steamFood = SteamFood.MEAT
    private var steamLoad = SteamLoad.LAYER
    private var sauteFood = SauteFood.MINCED_MEAT
    private var sauteLoad = SauteLoad.SMALL
    private var sauteStir = StirMode.PULSES
    private var sauteAromatics = false

    /** Page courante du questionnement. */
    private var page = 0
    private lateinit var pageHost: LinearLayout
    private var peopleLabel: TextView? = null
    private var eggTimeLabel: TextView? = null
    private var aromaticsLabel: TextView? = null
    private var aromaticsIcon: Icon? = null
    private var action: View? = null
    private lateinit var backPill: View
    private val sizeTiles = ArrayList<FrameLayout>()
    private val doneTiles = ArrayList<FrameLayout>()
    private val riceTiles = ArrayList<FrameLayout>()
    private val doughTiles = ArrayList<FrameLayout>()
    private val steamTiles = ArrayList<FrameLayout>()
    private val steamLoadTiles = ArrayList<FrameLayout>()
    private val sauteTiles = ArrayList<FrameLayout>()
    private val sauteLoadTiles = ArrayList<FrameLayout>()
    private val sauteStirTiles = ArrayList<FrameLayout>()

    private val pageCount: Int
        get() = when (prog) {
            Programme.SAUTE -> 4
            Programme.STEAM, Programme.EGGS, Programme.RICE -> 2
            Programme.KNEAD -> 1
        }

    override fun build(): View {
        val root = FrameLayout(c)
        val content = Ui.horizontal(c, Gravity.TOP)
        // Aucune marge à droite, en haut ni en bas : la photo prend tout l'espace qui reste.
        content.setPadding(Ui.u(24), 0, 0, 0)

        val panel = Ui.vertical(c)
        panel.setPadding(0, Ui.u(16), Ui.u(20), Ui.u(16))
        pageHost = Ui.vertical(c)
        panel.addView(pageHost, Ui.lp(Ui.MATCH, Ui.WRAP))
        panel.addView(Ui.spacer(c, weight = 1f), LinearLayout.LayoutParams(1, 0, 1f))
        content.addView(panel, LinearLayout.LayoutParams(0, Ui.MATCH, 0.52f))

        content.addView(photoPanel(), LinearLayout.LayoutParams(0, Ui.MATCH, 0.48f))
        root.addView(content, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        // Retour : tout à gauche de l'écran, pas sur la photo.
        backPill = Ui.chevronPill(c, 72, flip = true, description = tr("Précédent")) {
            if (page > 0) {
                page--
                renderPage()
            }
        }
        root.addView(backPill, FrameLayout.LayoutParams(Ui.u(72), Ui.u(72), Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = Ui.u(20); bottomMargin = Ui.u(20)
        })
        renderPage()
        return root
    }

    // ------------------------------------------------------------------ pages

    private fun pageTitle(): String = when (prog) {
        Programme.KNEAD -> tr("Type de pâte")
        Programme.EGGS -> if (page == 0) tr("Calibre des œufs") else tr("Cuisson voulue")
        Programme.RICE -> if (page == 0) tr("Variété de riz") else tr("Personnes")
        Programme.STEAM -> if (page == 0) tr("Ce que vous cuisez") else tr("Quantité")
        Programme.SAUTE -> when (page) {
            0 -> tr("Ce que vous faites rissoler")
            1 -> tr("Quantité")
            2 -> tr("Brassage")
            else -> tr("Faire revenir oignon ou ail ?")
        }
    }

    private fun renderPage() {
        clearTiles()
        pageHost.removeAllViews()
        // Fil d'Ariane : le programme, discret. La question de la page, elle, est en grand.
        pageHost.addView(
            Ui.text(c, prog.title.uppercase(), 20f, Ui.TEXT3, Ui.MEDIUM).apply { letterSpacing = 0.08f },
        )
        pageHost.addView(
            Ui.text(c, pageTitle(), 30f, Ui.TEXT, Ui.MEDIUM).apply { setLineSpacing(0f, 1.05f) },
            Ui.lp(Ui.MATCH, Ui.WRAP, t = 8),
        )
        when (prog) {
            Programme.KNEAD -> kneadPage()
            Programme.EGGS -> eggPage()
            Programme.RICE -> ricePage()
            Programme.STEAM -> steamPage()
            Programme.SAUTE -> sautePage()
        }
        backPill.visibility = if (page > 0) View.VISIBLE else View.GONE
        refresh()
    }

    private fun clearTiles() {
        sizeTiles.clear(); doneTiles.clear(); riceTiles.clear(); doughTiles.clear()
        steamTiles.clear(); steamLoadTiles.clear()
        sauteTiles.clear(); sauteLoadTiles.clear(); sauteStirTiles.clear()
        peopleLabel = null; eggTimeLabel = null; aromaticsLabel = null; aromaticsIcon = null
    }

    /** Pétrir : une seule question, quatre pâtes. */
    private fun kneadPage() {
        grid(DoughKind.values().map { k ->
            card(k.short, iconFor(k), photoFor(k)) { doughKind = k; refresh() }.also { doughTiles += it }
        })
    }

    private fun eggPage() {
        if (page == 0) {
            grid(EggSize.values().map { size ->
                card(size.label, Icon.Kind.EGG, photoFor(size)) { eggSize = size; refresh() }.also { sizeTiles += it }
            })
        } else {
            grid(EggDoneness.values().map { done ->
                val icon = when (done) {
                    EggDoneness.SOFT -> Icon.Kind.EGG_COQUE
                    EggDoneness.MEDIUM -> Icon.Kind.EGG_MOLLET
                    else -> Icon.Kind.EGG
                }
                card(done.label, icon, photoFor(done)) { eggDone = done; refresh() }.also { doneTiles += it }
            })
        }
    }

    private fun ricePage() {
        if (page == 0) {
            grid(RiceVariety.values().map { v ->
                card(v.label, Icon.Kind.POT, photoFor(v)) { variety = v; refresh() }.also { riceTiles += it }
            })
            return
        }
        val peopleRow = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        pageHost.addView(peopleRow, Ui.lp(Ui.MATCH, Ui.WRAP, t = 22))
        peopleRow.addView(
            Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.MINUS, height = 76) {
                a.prefs.people = a.prefs.people - 1
                refresh()
            },
            Ui.lp(Ui.u(80), Ui.WRAP),
        )
        peopleLabel = Ui.text(c, "", 56f, Ui.TEXT, Ui.LIGHT).apply { gravity = Gravity.CENTER }
        peopleRow.addView(peopleLabel, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        peopleRow.addView(
            Ui.button(c, "", Ui.Style.SECONDARY, Icon.Kind.PLUS, height = 76) {
                a.prefs.people = a.prefs.people + 1
                refresh()
            },
            Ui.lp(Ui.u(80), Ui.WRAP),
        )
    }

    private fun steamPage() {
        if (page == 0) {
            grid(SteamFood.values().map { f ->
                card(f.short, Icon.Kind.STEAM, photoFor(f)) { steamFood = f; refresh() }.also { steamTiles += it }
            })
        } else {
            grid(SteamLoad.values().map { l ->
                card(l.short, Icon.Kind.POT, null) { steamLoad = l; refresh() }.also { steamLoadTiles += it }
            })
        }
    }

    private fun sautePage() {
        if (page == 3) {
            val info = Ui.text(
                c,
                tr("Une pré-cuisson de 4 minutes fait revenir l'oignon ou l'ail avant d'ajouter le reste."),
                20f, Ui.TEXT2,
            ).apply { setLineSpacing(0f, 1.1f) }
            pageHost.addView(info, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))
            val toggle = Ui.button(c, tr("Faire revenir oignon ou ail"), Ui.Style.SECONDARY, Icon.Kind.CHEF_HAT, height = 60, textSize = 20f) {
                sauteAromatics = !sauteAromatics
                refresh()
            }
            aromaticsIcon = toggle.getChildAt(0) as? Icon
            aromaticsLabel = toggle.getChildAt(1) as? TextView
            pageHost.addView(toggle, Ui.lp(Ui.MATCH, Ui.WRAP, t = 18))
            return
        }
        val labels = mapOf(
            StirMode.OFF to tr("Sans"),
            StirMode.PULSES to tr("Impulsions"),
            StirMode.SLOW to tr("Continu"),
        )
        when (page) {
            0 -> grid(SauteFood.values().map { f ->
                card(f.short, Icon.Kind.FLAME, photoFor(f)) { sauteFood = f; refresh() }.also { sauteTiles += it }
            })
            1 -> grid(SauteLoad.values().map { l ->
                card(l.short, Icon.Kind.POT, null) { sauteLoad = l; refresh() }.also { sauteLoadTiles += it }
            })
            else -> grid(StirMode.values().map { mode ->
                card(labels.getValue(mode), Icon.Kind.SYNC, null) { sauteStir = mode; refresh() }.also { sauteStirTiles += it }
            })
        }
    }

    /** Deux cartes par rangée : plus larges qu'un carré, on voit davantage la photo. */
    private fun grid(cards: List<FrameLayout>) {
        for ((index, pair) in cards.chunked(2).withIndex()) {
            val line = Ui.horizontal(c)
            pageHost.addView(line, Ui.lp(Ui.MATCH, Ui.WRAP, t = if (index == 0) 22 else 12))
            for ((j, view) in pair.withIndex()) {
                line.addView(view, LinearLayout.LayoutParams(0, Ui.u(150), 1f).apply {
                    if (j < pair.size - 1) rightMargin = Ui.u(12)
                })
            }
            // Rangée incomplète : une case vide garde l'alignement.
            if (pair.size == 1) line.addView(View(c), LinearLayout.LayoutParams(0, Ui.u(150), 1f))
        }
    }

    // ------------------------------------------------------------------ photo + action

    private fun photoPanel(): FrameLayout {
        val frame = FrameLayout(c)
        val image = ImageView(c)
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        image.setImageBitmap(DesignAssets.bitmap(c, prog.photo))
        frame.addView(image, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        val next = Ui.chevronPill(c, 72, flip = false, description = tr("Continuer")) {
            if (page < pageCount - 1) {
                page++
                renderPage()
            } else {
                launch()
            }
        }
        action = next
        frame.addView(next, FrameLayout.LayoutParams(Ui.u(72), Ui.u(72), Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = Ui.u(20); bottomMargin = Ui.u(20)
        })
        return frame
    }

    private fun launch() {
        when (prog) {
            Programme.RICE -> a.push(ProgrammeRunScreen(a, prog, RicePilot.guided(variety, a.prefs.people)))
            Programme.EGGS -> a.push(ProgrammeRunScreen(a, prog, EggPilot.recipe(eggSize, eggDone)))
            Programme.KNEAD -> a.push(ProgrammeRunScreen(a, prog, KneadPilot.guided(doughKind, waterG, Ferment.SHORT, freshYeast)))
            Programme.STEAM -> a.push(ProgrammeRunScreen(a, prog, SteamPilot.recipe(steamFood, steamLoad)))
            Programme.SAUTE -> a.push(ProgrammeRunScreen(a, prog, SautePilot.recipe(sauteFood, sauteLoad, sauteStir, sauteAromatics)))
        }
    }

    // ------------------------------------------------------------------ outils

    private fun refresh() {
        peopleLabel?.text = a.prefs.people.toString()
        paint(sizeTiles, eggSize.ordinal)
        paint(doneTiles, eggDone.ordinal)
        paint(riceTiles, variety.ordinal)
        paint(doughTiles, doughKind.ordinal)
        paint(steamTiles, steamFood.ordinal)
        paint(steamLoadTiles, steamLoad.ordinal)
        paint(sauteTiles, sauteFood.ordinal)
        paint(sauteLoadTiles, sauteLoad.ordinal)
        paint(sauteStirTiles, sauteStir.ordinal)
        eggTimeLabel?.text = Ui.duration(EggPilot.plan(eggSize, eggDone).seconds)
        aromaticsIcon?.set(if (sauteAromatics) Icon.Kind.CHECK else Icon.Kind.CHEF_HAT)
        aromaticsLabel?.text = if (sauteAromatics) tr("Oignon ou ail : oui") else tr("Faire revenir oignon ou ail")
    }

    /** La carte choisie se marque d'un liseré vert, dessiné au-dessus de la photo. */
    private fun paint(tiles: List<FrameLayout>, selected: Int) {
        for ((i, box) in tiles.withIndex()) {
            val on = i == selected
            box.background = Ui.round(T.CARD_WHITE, T.Radius.CARD)
            // Le contour passe en avant-plan : sinon la photo, qui touche les bords, le recouvre.
            box.foreground = Ui.round(
                T.CLEAR, T.Radius.CARD,
                strokeColor = if (on) T.ACCENT else T.STROKE,
                strokeWidth = if (on) 3.5f else 1f,
            )
        }
    }

    /** La carte de choix : photo pleine, nom dans un encart clair posé dessus. */
    private fun card(
        label: String,
        icon: Icon.Kind,
        photo: String?,
        onPick: () -> Unit,
    ): FrameLayout {
        val box = FrameLayout(c)
        box.clipToOutline = true
        val bitmap = photo?.let { DesignAssets.bitmap(c, it) }
        if (bitmap != null) {
            val image = ImageView(c)
            image.scaleType = ImageView.ScaleType.CENTER_CROP
            image.setImageBitmap(bitmap)
            box.addView(image, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
            // Étiquette translucide ajustée au texte : elle laisse voir la photo et reste lisible.
            val strip = FrameLayout(c)
            strip.background = Ui.round(T.LABEL_SCRIM, 999f)
            strip.addView(
                Ui.text(c, label, 22f, T.SURFACE, Ui.MEDIUM).apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = Ui.u(150)
                },
                FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply {
                    leftMargin = Ui.u(14); rightMargin = Ui.u(14)
                    topMargin = Ui.u(6); bottomMargin = Ui.u(6)
                },
            )
            box.addView(strip, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM or Gravity.START).apply {
                leftMargin = Ui.u(10); bottomMargin = Ui.u(10)
            })
        } else {
            box.addView(
                Icon(c, icon, T.ACCENT),
                FrameLayout.LayoutParams(Ui.u(54), Ui.u(54), Gravity.CENTER),
            )
            box.addView(
                Ui.text(c, label, 22f, T.TEXT, Ui.MEDIUM).apply { gravity = Gravity.CENTER; maxLines = 2 },
                FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM).apply {
                    leftMargin = Ui.u(10); rightMargin = Ui.u(10); bottomMargin = Ui.u(14)
                },
            )
        }
        box.isClickable = true
        box.setOnClickListener { onPick() }
        return box
    }

    private fun iconFor(k: DoughKind) = when (k) {
        DoughKind.PIZZA -> Icon.Kind.PIZZA
        DoughKind.NAPOLETANA -> Icon.Kind.NAPOLI
        else -> Icon.Kind.KNEAD
    }

    /** Miniatures de plats, quand le fichier existe dans `assets/foods/`. */
    private fun photoFor(k: DoughKind): String? = when (k) {
        DoughKind.PIZZA -> "foods/pizza.webp"
        DoughKind.NAPOLETANA -> "foods/napoli.webp"
        DoughKind.BREAD -> "foods/pain.webp"
        DoughKind.LIQUID -> "foods/battue.webp"
    }

    private fun photoFor(f: SteamFood): String? = when (f) {
        SteamFood.VEGETABLES -> "foods/legumes.webp"
        SteamFood.FISH -> "foods/poisson.webp"
        SteamFood.MEAT -> "foods/viande.webp"
    }

    private fun photoFor(f: SauteFood): String? = when (f) {
        SauteFood.VEGETABLES -> "foods/legumes.webp"
        SauteFood.MINCED_MEAT -> "foods/viande-hachee.webp"
        SauteFood.ONIONS -> "foods/oignons.webp"
    }

    private fun photoFor(size: EggSize): String? = when (size) {
        EggSize.SMALL -> "foods/oeuf-petit.webp"
        EggSize.MEDIUM -> "foods/oeuf-moyen.webp"
        EggSize.LARGE -> "foods/oeuf-gros.webp"
    }

    private fun photoFor(d: EggDoneness): String? = when (d) {
        EggDoneness.SOFT -> "foods/oeuf-coque.webp"
        EggDoneness.MEDIUM -> "foods/oeuf-mollet.webp"
        EggDoneness.HARD -> "foods/oeuf-dur.webp"
    }

    private fun photoFor(v: RiceVariety): String? = when (v) {
        RiceVariety.JASMINE -> "foods/riz-jasmin.webp"
        RiceVariety.BASMATI -> "foods/riz-basmati.webp"
        RiceVariety.LONG_GRAIN -> "foods/riz-long.webp"
        RiceVariety.SUSHI -> "foods/riz-sushi.webp"
    }

    override fun onSnapshot(s: Snapshot) {
        action?.let { Ui.setButtonEnabled(it, !s.busy) }
    }

    override fun onKnob(delta: Int): Boolean {
        when (prog) {
            Programme.RICE -> if (page == 0) {
                variety = RiceVariety.values()[(variety.ordinal + delta).coerceIn(0, RiceVariety.values().size - 1)]
                refresh()
            } else {
                grams = (grams + delta * RicePilot.STEP_GRAMS).coerceIn(RicePilot.MIN_GRAMS, RicePilot.MAX_GRAMS)
                refresh()
            }
            Programme.EGGS -> if (page == 0) {
                eggSize = EggSize.values()[(eggSize.ordinal + delta).coerceIn(0, EggSize.values().size - 1)]
                refresh()
            } else {
                eggDone = EggDoneness.values()[(eggDone.ordinal + delta).coerceIn(0, EggDoneness.values().size - 1)]
                refresh()
            }
            Programme.KNEAD -> {
                val kinds = DoughKind.values()
                doughKind = kinds[(doughKind.ordinal + delta).coerceIn(0, kinds.size - 1)]
                refresh()
            }
            Programme.STEAM -> if (page == 0) {
                steamFood = SteamFood.values()[(steamFood.ordinal + delta).coerceIn(0, SteamFood.values().size - 1)]
                refresh()
            } else {
                steamLoad = SteamLoad.values()[(steamLoad.ordinal + delta).coerceIn(0, SteamLoad.values().size - 1)]
                refresh()
            }
            Programme.SAUTE -> when (page) {
                0 -> sauteFood = SauteFood.values()[(sauteFood.ordinal + delta).coerceIn(0, SauteFood.values().size - 1)]
                1 -> sauteLoad = SauteLoad.values()[(sauteLoad.ordinal + delta).coerceIn(0, SauteLoad.values().size - 1)]
                2 -> sauteStir = StirMode.values()[(sauteStir.ordinal + delta).coerceIn(0, StirMode.values().size - 1)]
                else -> Unit
            }
        }
        refresh()
        return true
    }

    override fun onKnobPress(): Boolean {
        if (a.snapshot.busy) return true
        if (page < pageCount - 1) {
            page++
            renderPage()
        } else {
            action?.performClick()
        }
        return true
    }
}
