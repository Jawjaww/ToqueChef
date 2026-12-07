package app.toquechef.core.recipes

import app.toquechef.core.i18n.tr

/**
 * Lecture du texte des étapes : mot d'attaque, contexte, outil nommé, pesée.
 *
 * Extrait de CookScreen (qui n'en fait que de l'affichage) : ces fonctions sont de la
 * logique pure, testable sans écran — d'où leur place dans `core`.
 */

/** Un outil nommé dans la consigne, avec sa photo et la façon de le présenter. */
data class ToolHint(val asset: String, val label: String, val intoBowl: Boolean)

/** Titre court de la carte : le premier mot de la consigne, en capitales. */
fun stepHeadline(step: Step, machine: StepMachine?, index: Int): String {
    val source = step.text.ifBlank { machine?.summary ?: "" }.trim()
    val first = source.split(Regex("\\s+")).firstOrNull().orEmpty().trim('.', ',', ':', '!', '?', '…')
    val clean = first.replace(Regex("[^\\p{L}\\p{N}-]"), "")
    return if (clean.isEmpty()) tr("ÉTAPE %d", index + 1) else clean.uppercase()
}

/**
 * Contexte de l'étape : la suite de la consigne, avec le premier « dans le/la/les/l' »
 * transformé en séparateur « · outil » — UNIQUEMENT quand la suite est un nom court
 * (« Panier de cuisson »). Une phrase complète (« Bol mixeur. Effeuiller les autres… »)
 * n'est pas un outil : elle reste dans le texte, sinon le panneau d'outil se garnissait
 * d'un paragraphe entier et débordait sur la carte.
 */
fun stepSubtitle(step: Step, machine: StepMachine?): String {
    val source = step.text.ifBlank { machine?.summary ?: "" }.trim()
    val words = source.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.size <= 1) return source
    val body = words.drop(1).joinToString(" ").trim()
    val match = Regex(" dans (?:le|la|les|l['’])\\s*").find(body)
    if (match != null) {
        val head = body.substring(0, match.range.first).trimEnd('.', ' ')
        val tail = body.substring(match.range.last + 1).trim()
        if (head.isNotEmpty() && isToolLabel(tail)) {
            val pretty = tail.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            return "$head · $pretty"
        }
    }
    val rest = body.trimEnd('.', ' ')
    if (rest.isEmpty()) return machine?.summary ?: source
    return rest
}

/** Un nom d'outil tient en peu de mots et ne contient aucune phrase coupée par un point. */
fun isToolLabel(tail: String): Boolean {
    val t = tail.trim()
    if (t.isEmpty() || t.contains('.')) return false
    return t.split(Regex("\\s+")).size <= 4
}

/** Outil de l'étape : celui nommé en fin de consigne, ou la lame pour un Turbo. */
fun accessoryOf(step: Step, machine: StepMachine?): ToolHint? {
    // Un pas Turbo n'a pas de panneau d'outil : la lame est dans la pastille d'impulsion.
    if (machine?.program == StepProgram.TURBO) return null
    val sub = stepSubtitle(step, machine)
    val cut = sub.lastIndexOf(" · ")
    if (cut < 0) return null
    val tail = sub.substring(cut + 3)
    val asset = AccessoryArt.assetFor(tail) ?: return null
    return ToolHint(asset, tail, AccessoryArt.isKnead(tail))
}

/** Retire de la consigne le « · outil » que la photo remplace, pour ne pas le répéter. */
fun contextWithoutTool(step: Step, machine: StepMachine?, tool: ToolHint?): String {
    val sub = stepSubtitle(step, machine)
    if (tool == null) return sub
    val cut = sub.lastIndexOf(" · ")
    return if (cut >= 0) sub.substring(0, cut).trimEnd() else sub
}

/** « 0 g / 330 g » : poids mesuré / cible, ou seulement le mesuré sans cible. */
fun weighText(grams: Int, target: Int, hasSample: Boolean): String {
    val measured = if (hasSample) "$grams g" else "— g"
    return if (target > 0) "$measured / $target g" else measured
}