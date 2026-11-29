package app.toquechef.ui

import app.toquechef.core.machine.Accessory

/**
 * Pipeline unique de l'impulsion Turbo : le mode manuel et la pastille guidée passent tous les deux
 * par ici.
 *
 * La limite de durée n'est pas ici : elle vit dans `Safety.Limits.MAX_MS_TURBO_PRESS` et le
 * `MachineController` coupe l'appui. Quand cette coupure arrive (`TURBO_END`, `turboActive` false),
 * [onEnded] remet le bouton au repos **même si le doigt est encore posé**.
 */
class TurboPress(private val a: MainActivity, private val onVisual: (Boolean) -> Unit) {
    private var accessory = Accessory.BLADE

    var pressed = false
        private set

    /** Impulsion acceptée, pas encore comptée : elle compte une fois, à la fin. */
    private var pulse = false

    /** Début d'appui : démarre l'impulsion et enfonce le bouton. */
    fun press(acc: Accessory) {
        if (pressed) return
        accessory = acc
        pressed = true
        // Le verdict de la machine arrive en asynchrone : le pulse est armé dès l'appui, sinon
        // un appui bref (down+up avant la réponse) ne comptait jamais.
        pulse = true
        onVisual(true)
        a.machine.turboDown(acc) { verdict ->
            if (!verdict.ok) {
                pressed = false
                pulse = false
                onVisual(false)
                a.refusal(verdict)
            } else {
                pulse = true
            }
        }
    }

    /** Relâchement : arrête l'impulsion. Retourne vrai si l'appui était encore actif. */
    fun release(): Boolean {
        if (pressed) a.machine.turboUp()
        val counted = pulse
        pulse = false
        pressed = false
        onVisual(false)
        return counted
    }

    /** Fin côté machine (20 s) : le visuel revient au repos sans attendre le relâchement. */
    fun onEnded() {
        if (!pressed) return
        pressed = false
        onVisual(false)
    }

    fun accessory(): Accessory = accessory
}
