package app.toque.ui

import android.view.View
import android.view.ViewGroup
import app.toque.core.ui.KnobGroup
import java.util.WeakHashMap

/** Réglage continu : la rotation modifie la valeur, l'appui entre/sort de l'édition. */
interface KnobAdjustable {
    fun knobAdjust(delta: Int): Boolean

    /**
     * Nombre maximal de crans de valeur appliqués pour une impulsion de molette.
     * Par défaut 1 : seule la durée du mode manuel demande de grands paliers.
     */
    fun knobStepLimit(): Int = 1

    /**
     * Geste complet d'une rotation. [steps] vaut 1 pour un cran isolé, davantage pour un geste
     * rapide. Retourner true si la cible a appliqué elle-même le geste : le nav ne rejoue alors
     * pas [knobAdjust] en boucle.
     */
    fun knobAdjustBurst(delta: Int, steps: Int): Boolean = false

    /** Pas explicite en minutes pour la molette Durée (1 min fin, 10 min accéléré). */
    fun knobAdjustMinutes(direction: Int, minutes: Int): Boolean = false

    fun knobBeginEdit() {}
    fun knobEndEdit() {}
    /** Focus logique de la molette, indépendant du focus natif Android. */
    fun knobFocus(focused: Boolean) {}
}

/**
 * Liste à navigation interne (grille de recettes). Elle doit rendre `false` à ses limites pour
 * laisser le nav sortir vers la cible précédente ou suivante.
 */
interface KnobSection {
    val view: View
    fun count(): Int
    fun currentIndex(): Int
    fun currentView(): View?
    fun move(delta: Int): Boolean
    fun press(): Boolean
    fun onFocused() {}
    fun onBlurred() {}
}

data class KnobTarget(
    val view: View,
    val id: String,
    val group: KnobGroup,
    val order: Int,
    val adjustable: KnobAdjustable? = null,
    val section: KnobSection? = null,
    val text: Boolean = false,
    val action: (() -> Unit)? = null,
    val ownSelectionRing: Boolean = false,
    val ownFocusVisual: Boolean = false,
    val ringScale: Float = 1f,
) {
    val enabled: Boolean
        get() = view.isShown && view.isEnabled && (section?.count() ?: 1) > 0

    /** Vue réellement entourée par le ring (l'élément courant d'une grille, par exemple). */
    fun ringView(): View = section?.currentView() ?: view

    fun press(): Boolean = when {
        section != null -> section.press()
        action != null -> { action(); true }
        else -> view.performClick()
    }
}

/**
 * Marquage explicite des exceptions. La découverte automatique se limite aux vues cliquables
 * avec écouteur : `isFocusable` seul ne crée jamais une commande.
 */
object Knobs {
    data class Spec(
        val id: String? = null,
        val group: KnobGroup? = null,
        val order: Int? = null,
        val ignore: Boolean = false,
        val notTarget: Boolean = false,
        val adjustable: KnobAdjustable? = null,
        val section: KnobSection? = null,
        val text: Boolean = false,
        val action: (() -> Unit)? = null,
        val skipChildren: Boolean = false,
        val radius: Float? = null,
        /** Contour de focus en ellipse : [ellipse] = hauteur / largeur de la forme (0 = automatique). */
        val elliptical: Boolean = false,
        val ellipse: Float = 0f,
        val ownSelectionRing: Boolean = false,
        val ownFocusVisual: Boolean = false,
        val ringScale: Float = 1f,
    )

    private val specs = WeakHashMap<View, Spec>()
    private val autoIds = WeakHashMap<View, String>()
    private var nextAuto = 0

    fun id(view: View, id: String): View {
        put(view, (specs[view] ?: Spec()).copy(id = id))
        return view
    }

    fun ignore(view: View): View {
        put(view, (specs[view] ?: Spec()).copy(ignore = true, skipChildren = true))
        return view
    }

    /** Ignore la vue elle-même mais laisse parcourir ses enfants. */
    fun notTarget(view: View): View {
        put(view, (specs[view] ?: Spec()).copy(notTarget = true))
        return view
    }

    fun adjustable(view: View, adjust: KnobAdjustable, id: String? = null): View {
        put(view, (specs[view] ?: Spec()).copy(id = id, adjustable = adjust, skipChildren = true))
        return view
    }

    fun section(view: View, section: KnobSection, id: String? = null): View {
        put(view, (specs[view] ?: Spec()).copy(id = id, section = section, skipChildren = true))
        return view
    }

    fun text(view: View, id: String? = null): View {
        put(view, (specs[view] ?: Spec()).copy(id = id, text = true, skipChildren = true))
        return view
    }

    fun action(view: View, action: () -> Unit, id: String? = null): View {
        put(view, (specs[view] ?: Spec()).copy(id = id, action = action, skipChildren = true))
        return view
    }

    fun group(view: View, group: KnobGroup, order: Int? = null): View {
        put(view, (specs[view] ?: Spec()).copy(group = group, order = order))
        return view
    }

    /** Rayon visuel du ring pour les formes qui ne sont pas des cercles. */
    fun rounded(view: View, radius: Float): View {
        put(view, (specs[view] ?: Spec()).copy(radius = radius))
        return view
    }

    /**
     * Contour de focus en ellipse : pour un bouton large et court (Tare), l'anneau suit
     * exactement la forme de la pastille au lieu d'un rectangle arrondi.
     */
    fun elliptical(view: View, ratio: Float = 0f): View {
        put(view, (specs[view] ?: Spec()).copy(elliptical = true, ellipse = ratio))
        return view
    }

    internal fun isElliptical(view: View): Boolean = specs[view]?.elliptical == true

    /** Hauteur / largeur de l'ellipse, ou 0 pour laisser le dessin calculer d'après la vue. */
    internal fun ellipseRatio(view: View): Float = specs[view]?.ellipse ?: 0f

    /** La vue possède déjà son propre anneau de sélection : on ne double pas le focus dessus. */
    fun ownSelectionRing(view: View): View {
        put(view, (specs[view] ?: Spec()).copy(ownSelectionRing = true))
        return view
    }

    /** La vue affiche elle-même le focus (graduations de cadran) : pas d'anneau d'overlay. */
    fun ownFocusVisual(view: View): View {
        put(view, (specs[view] ?: Spec()).copy(ownFocusVisual = true))
        return view
    }

    /** Réduit le ring autour du centre : les boutons ronds le gardent sur le disque visible. */
    fun ringScale(view: View, scale: Float): View {
        put(view, (specs[view] ?: Spec()).copy(ringScale = scale))
        return view
    }

    internal fun radiusOf(view: View): Float? = specs[view]?.radius

    internal fun spec(view: View): Spec? = specs[view]

    internal fun idOf(view: View): String {
        specs[view]?.id?.let { return it }
        if (view.id != View.NO_ID) return "id:" + view.id
        return autoIds.getOrPut(view) { "auto:" + (nextAuto++) }
    }

    private fun put(view: View, spec: Spec) {
        specs[view] = spec
    }

    internal fun scan(view: View, base: KnobGroup, out: MutableList<KnobTarget>, counter: IntArray) {
        val spec = specs[view]
        if (spec?.ignore == true) return
        if (!view.isShown) return
        val section = spec?.section
        val adjustable = spec?.adjustable
        val text = spec?.text == true
        val action = spec?.action
        val clickable = view.isClickable && view.hasOnClickListeners()
        val isTarget = spec?.notTarget != true &&
            (section != null || adjustable != null || text || action != null || clickable) &&
            view.isEnabled &&
            (section == null || section.count() > 0)
        if (isTarget) {
            // Aucun focus natif sur les commandes : sinon Android dessine son propre liseré
            // (souvent d'une autre forme) en plus du ring de l'overlay. Les champs texte,
            // eux, gardent leur focus pour ouvrir le clavier.
            if (!text) view.isFocusable = false
            val order = spec?.order ?: counter[0]
            counter[0]++
            out += KnobTarget(
                view = view,
                id = idOf(view),
                group = spec?.group ?: base,
                order = order,
                adjustable = adjustable,
                section = section,
                text = text,
                action = action,
                ownSelectionRing = spec?.ownSelectionRing == true,
                ownFocusVisual = spec?.ownFocusVisual == true,
                ringScale = spec?.ringScale ?: 1f,
            )
            if (spec?.skipChildren == true) return
        } else if (spec?.order != null) {
            counter[0]++
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) scan(view.getChildAt(i), base, out, counter)
        }
    }
}
