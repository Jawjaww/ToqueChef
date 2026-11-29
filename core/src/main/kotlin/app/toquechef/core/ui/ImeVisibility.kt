package app.toquechef.core.ui

/**
 * Décide si le clavier système occupe réellement le bas de la fenêtre.
 *
 * `InputMethodManager.isActive()` ne convient pas : il reste vrai tant qu'un `EditText` a le
 * focus, même sans clavier affiché. On compare donc la hauteur de la fenêtre à la zone visible
 * réelle (`View.getWindowVisibleDisplayFrame`) : un voile de navigation ne prend que quelques
 * pixels, un IME une part importante de l'écran.
 */
object ImeVisibility {
    /** Part minimale de la fenêtre masquée pour considérer qu'un IME est affiché. */
    const val MIN_FRACTION = 0.15f

    fun isShown(windowHeight: Int, visibleBottom: Int, minFraction: Float = MIN_FRACTION): Boolean {
        if (windowHeight <= 0) return false
        val hidden = windowHeight - visibleBottom
        return hidden > windowHeight * minFraction
    }
}
