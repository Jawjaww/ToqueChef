package app.toquechef.core.ui

/**
 * Modèle pur de la navigation à la molette.
 *
 * Le modèle ne connaît ni Android ni les vues : il ne gère que l'ordre logique des commandes,
 * la cible courante et les deux états NAVIGATION / ÉDITION. L'état de visibilité du ring est
 * volontairement absent : masquer l'indicateur ne doit jamais réinitialiser le parcours.
 */
enum class KnobGroup {
    CHROME,
    CONTENT,
    MACHINE,
}

data class KnobEntry(
    val id: String,
    val group: KnobGroup = KnobGroup.CONTENT,
    val order: Int = 0,
    val enabled: Boolean = true,
    val adjustable: Boolean = false,
)

enum class KnobPress {
    /** Une commande simple a été activée. */
    ACTION,
    /** La cible courante est un réglage : on entre en édition. */
    EDIT_START,
    /** On était en édition : on en sort, sans activer la cible. */
    EDIT_END,
    /** Aucune cible disponible. */
    NONE,
}

class KnobModel {
    private var entries: List<KnobEntry> = emptyList()
    private var index: Int = -1
    private var editing: String? = null

    val current: KnobEntry?
        get() = entries.getOrNull(index)

    val currentId: String?
        get() = current?.id

    val isEditing: Boolean
        get() = editing != null && current?.id == editing

    /** Remplace la liste en conservant la cible et l'édition quand elles existent encore. */
    fun setEntries(list: List<KnobEntry>, keepId: String? = currentId, initialGroup: KnobGroup = KnobGroup.CONTENT) {
        val previousIndex = index
        entries = list.sortedWith(compareBy<KnobEntry> { it.group.ordinal }.thenBy { it.order })
        val enabled = entries.filter { it.enabled }
        if (enabled.isEmpty()) {
            index = -1
            editing = null
            return
        }
        val previous = keepId?.let { id -> entries.indexOfFirst { it.id == id && it.enabled } } ?: -1
        index = if (previous >= 0) {
            previous
        } else if (previousIndex < 0) {
            firstInGroup(initialGroup).takeIf { it >= 0 } ?: entries.indexOfFirst { it.enabled }
        } else {
            // La cible a disparu ou est désactivée : on prend la suivante dans l'ordre courant,
            // en revenant au début si nécessaire.
            val start = previousIndex.coerceAtLeast(0)
            entries.indices.firstOrNull { it >= start && entries[it].enabled }
                ?: firstInGroup(initialGroup).takeIf { it >= 0 }
                ?: entries.indexOfFirst { it.enabled }
        }
        if (editing != null && entries.getOrNull(index)?.let { it.id == editing && it.enabled && it.adjustable } != true) {
            editing = null
        }
    }

    private fun firstInGroup(group: KnobGroup): Int {
        val wanted = entries.filter { it.enabled && it.group == group }
        val first = wanted.firstOrNull() ?: return -1
        return entries.indexOf(first)
    }

    /** Force la cible par identifiant ; retourne false si elle n'existe pas ou est désactivée. */
    fun focus(id: String): Boolean {
        val at = entries.indexOfFirst { it.id == id && it.enabled }
        if (at < 0) return false
        if (editing != null && editing != id) editing = null
        index = at
        return true
    }

    /**
     * Avance ou recule d'une cible active. En édition, la rotation n'est pas une navigation :
     * elle est traitée par [adjust].
     */
    fun move(delta: Int): Boolean {
        if (isEditing) return false
        val enabled = entries.indices.filter { entries[it].enabled }
        if (enabled.isEmpty()) {
            index = -1
            editing = null
            return false
        }
        val at = enabled.indexOf(index)
        val next = when {
            at < 0 -> if (delta >= 0) 0 else enabled.size - 1
            delta == 0 -> at
            else -> ((at + delta) % enabled.size + enabled.size) % enabled.size
        }
        index = enabled[next]
        return true
    }

    fun press(): KnobPress {
        val target = current ?: return KnobPress.NONE
        if (editing != null) {
            editing = null
            return KnobPress.EDIT_END
        }
        if (!target.enabled) return KnobPress.NONE
        if (target.adjustable) {
            editing = target.id
            return KnobPress.EDIT_START
        }
        return KnobPress.ACTION
    }

    /** Ajuste la cible en édition uniquement. */
    fun adjust(delta: Int): Boolean {
        if (!isEditing) return false
        if (delta == 0) return false
        return entries.getOrNull(index)?.enabled == true
    }

    /**
     * Démarre l'édition sur la cible courante si elle est réglable.
     *
     * Utilisé quand un doigt pose le curseur sur un cadran : la molette physique doit alors
     * ajuster cette cible, pas naviguer depuis elle. Retourne false si aucune cible réglable
     * n'est courante.
     */
    fun beginEditing(): Boolean {
        val target = current ?: return false
        if (!target.enabled || !target.adjustable) return false
        editing = target.id
        return true
    }

    fun clearEditing() {
        editing = null
    }
}
