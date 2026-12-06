package app.toquechef.ui

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import app.toquechef.core.ui.KnobEntry
import app.toquechef.core.ui.KnobGroup
import app.toquechef.core.ui.KnobModel
import app.toquechef.core.ui.KnobPress

/**
 * Navigation à la molette d'une fenêtre : contenu, chrome et barre machine, ou overlay.
 *
 * Le modèle [KnobModel] porte l'ordre, l'index et l'édition ; cette classe le relie aux vues.
 * Deux états sont volontairement séparés :
 *  - [ringVisible] : l'indicateur est-il affiché ? (indicateur d'usage de la molette)
 *  - la cible courante du modèle : elle est conservée même quand le ring est masqué.
 */
class KnobNav(
    private val a: MainActivity,
    private val ring: KnobFocusOverlay,
) {
    private var model = KnobModel()
    private var targets: List<KnobTarget> = emptyList()
    private var roots: List<Pair<View, KnobGroup>> = emptyList()
    private var initialGroup = KnobGroup.CONTENT
    private var focusedId: String? = null
    private var focusedAdjustable: KnobAdjustable? = null
    var ringVisible: Boolean = false
        private set

    var keyboardVisible: Boolean = false
        private set

    var epoch: Int = 0
        private set

    val currentId: String? get() = model.currentId

    /** Le cadran courant est en édition (la molette ajuste la valeur). */
    val isEditing: Boolean get() = model.isEditing
    val editing: Boolean get() = model.isEditing

    fun attach(roots: List<Pair<View, KnobGroup>>, initialId: String?, showRing: Boolean, group: KnobGroup = KnobGroup.CONTENT) {
        this.roots = roots
        this.initialGroup = group
        epoch++
        // Nouvel écran : on repart de la première cible du contenu, pas de la position
        // laissée par l'écran précédent. Un id sauvegardé, lui, est restauré.
        if (initialId == null) model = KnobModel()
        rebuild(initialId)
        ringVisible = showRing
        if (showRing) {
            focusCurrent()
        } else {
            notifyFocus()
            ring.hide()
        }
        updateRing()
    }

    fun detach(): String? {
        val id = model.currentId
        focusedAdjustable?.knobFocus(false)
        focusedAdjustable = null
        focusedId = null
        ring.hide()
        epoch++
        return id
    }

    fun currentTarget(): KnobTarget? {
        val id = model.currentId ?: return null
        return targets.firstOrNull { it.id == id }
    }

    private fun rebuild(keepId: String?) {
        val counter = intArrayOf(0)
        val list = ArrayList<KnobTarget>()
        for ((view, group) in roots) {
            Knobs.scan(view, group, list, counter)
        }
        targets = list
        model.setEntries(
            list.map {
                KnobEntry(
                    id = it.id,
                    group = it.group,
                    order = it.order,
                    enabled = it.enabled,
                    adjustable = it.adjustable != null,
                )
            },
            keepId = keepId,
            initialGroup = initialGroup,
        )
    }

    /** Changement réel de la liste ou de la visibilité des commandes. */
    fun onTargetsChanged() {
        val oldEditing = currentTarget().takeIf { model.isEditing }
        val keep = model.currentId
        rebuild(keep)
        if (oldEditing != null && !model.isEditing) oldEditing.adjustable?.knobEndEdit()
        if (ringVisible && !keyboardVisible) {
            focusCurrent()
        } else {
            notifyFocus()
            updateRing()
        }
    }

    /** Mise à jour de valeurs : ne touche ni à l'index, ni à l'édition, ni au ring. */
    fun onValuesChanged() {
        val current = currentTarget()
        if (current == null) {
            if (targets.isNotEmpty()) onTargetsChanged()
            return
        }
        if (!current.enabled) {
            onTargetsChanged()
            return
        }
        if (ringVisible) updateRing()
    }

    /** Défilement, clavier, redimensionnement : le ring suit, l'index ne bouge pas. */
    fun onLayoutChanged() {
        if (ringVisible) updateRing()
    }

    fun onRotate(delta: Int, steps: Int = 1): Boolean {
        if (keyboardVisible || delta == 0) return false
        if (!ringVisible) ringVisible = true
        // Chaque cran est une activité : il reporte l'impulsion d'inactivité du contour.
        ring.onKnobActivity()
        if (model.isEditing) {
            val target = currentTarget() ?: return false
            if (target.adjustable?.knobAdjustBurst(delta, steps) == true) {
                updateRing()
                return true
            }
            // Le décodeur peut proposer plusieurs crans ; chaque cadran décide de son plafond.
            val limit = target.adjustable?.knobStepLimit() ?: 1
            val count = steps.coerceIn(1, limit)
            repeat(count) { target.adjustable?.knobAdjust(delta) }
            updateRing()
            return true
        }
        // Une section gère d'abord sa navigation interne. À ses limites elle rend false :
        // le parcours continue alors vers la cible suivante/précédente.
        val section = currentTarget()?.section
        if (section != null && section.move(delta)) {
            focusCurrent()
            updateRing()
            return true
        }
        val moved = model.move(delta)
        focusCurrent()
        updateRing()
        return moved || model.currentId != null
    }

    /** L'appui, quand le ring est masqué, ne fait que le révéler. */
    fun onPress(): Boolean {
        if (keyboardVisible) return false
        // Un appui compte comme une activité : l'impulsion d'inactivité repart à zéro.
        ring.onKnobActivity()
        if (!ringVisible) {
            ringVisible = true
            focusCurrent()
            updateRing()
            return true
        }
        val target = currentTarget() ?: return false
        return when (model.press()) {
            KnobPress.EDIT_START -> {
                target.adjustable?.knobBeginEdit()
                ring.setEditing(true)
                updateRing()
                true
            }
            KnobPress.EDIT_END -> {
                target.adjustable?.knobEndEdit()
                ring.setEditing(false)
                updateRing()
                true
            }
            KnobPress.ACTION -> {
                if (target.text) {
                    openText(target)
                } else {
                    target.press()
                }
                true
            }
            KnobPress.NONE -> false
        }
    }

    /** Une interaction tactile masque le ring, termine l'édition et conserve la cible. */
    fun onTouchDown() {
        ringVisible = false
        ring.hide()
        if (model.isEditing) {
            currentTarget()?.adjustable?.knobEndEdit()
            model.clearEditing()
            ring.setEditing(false)
        }
    }

    /**
     * Après un tap, le prochain cran repart de la commande réellement touchée.
     *
     * Pour une cible réglable (un cadran), le tap l'arme aussi pour l'édition : sans ça le
     * premier cran de la molette physique naviguerait vers une autre cible au lieu d'ajuster
     * celle que le doigt a sélectionnée — le curseur tactile semblerait alors avoir disparu.
     */
    fun onTouchAt(rawX: Float, rawY: Float) {
        val r = Rect()
        for (target in targets.asReversed()) {
            val view = target.ringView()
            if (!view.isShown) continue
            if (!view.getGlobalVisibleRect(r)) continue
            if (!r.contains(rawX.toInt(), rawY.toInt())) continue
            model.focus(target.id)
            if (model.beginEditing()) {
                target.adjustable?.knobBeginEdit()
                ring.setEditing(true)
            }
            notifyFocus()
            return
        }
    }

    /**
     * Le clavier système est visible : ToqueChef se met en retrait. On ne ferme jamais le clavier
     * et on ne réaffiche pas le ring à sa fermeture.
     */
    fun setKeyboardVisible(visible: Boolean) {
        if (keyboardVisible == visible) return
        keyboardVisible = visible
        if (visible) {
            ringVisible = false
            ring.hide()
            if (model.isEditing) {
                currentTarget()?.adjustable?.knobEndEdit()
                model.clearEditing()
                ring.setEditing(false)
            }
        } else {
            ringVisible = false
            ring.hide()
        }
    }

    fun focus(id: String?): Boolean {
        if (id == null) return false
        if (!model.focus(id)) return false
        if (ringVisible) focusCurrent() else notifyFocus()
        updateRing()
        return true
    }

    fun restoreFocus(id: String?, showRing: Boolean) {
        ringVisible = showRing
        if (id != null) model.focus(id)
        if (showRing) focusCurrent() else {
            notifyFocus()
            updateRing()
        }
    }

    private fun openText(target: KnobTarget) {
        ringVisible = false
        ring.hide()
        (target.view as? EditText)?.let { a.showKeyboardFor(it) }
    }

    private fun focusCurrent() {
        val target = currentTarget() ?: return
        // Le ring de l'overlay est la source de vérité visuelle. On ne demande pas le focus
        // natif : Android dessinerait son propre highlight, ce qui produirait deux curseurs.
        notifyFocus()
        target.section?.onFocused()
        ensureVisible(target)
        updateRing()
    }

    /** Le focus logique est distinct du focus natif et doit suivre aussi les taps. */
    private fun notifyFocus() {
        val target = currentTarget()
        val id = target?.id
        val adjustable = target?.adjustable
        if (id == focusedId && adjustable === focusedAdjustable) return
        focusedAdjustable?.knobFocus(false)
        focusedId = id
        focusedAdjustable = adjustable
        adjustable?.knobFocus(true)
    }

    private fun ensureVisible(target: KnobTarget) {
        val view = target.view
        if (view.width <= 0 || view.height <= 0) return
        // Une marge autour de la cible : dans un carrousel horizontal, la dernière carte ne doit
        // jamais venir coller le bord de l'écran quand elle reçoit le focus.
        val margin = Ui.u(20)
        view.requestRectangleOnScreen(Rect(-margin, -margin, view.width + margin, view.height + margin), true)
    }

    private fun updateRing() {
        if (!ringVisible || keyboardVisible) {
            ring.hide()
            return
        }
        val target = currentTarget()
        if (target == null || !target.enabled) {
            ring.hide()
            return
        }
        if (target.ownSelectionRing && target.view.isSelected) {
            // La carte sélectionnée a déjà son propre liseré, plus lisible que deux contours.
            ring.hide()
            return
        }
        if (target.ownFocusVisual) {
            // Le cadran affiche le focus par ses graduations : aucun anneau autour.
            ring.hide()
            return
        }
        val view = target.ringView()
        if (!view.isShown || view.width <= 0 || view.height <= 0) {
            ring.hide()
            return
        }
        ring.show(view, model.isEditing, target.ringScale)
    }

}
