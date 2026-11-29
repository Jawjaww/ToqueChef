package app.toquechef.core

import app.toquechef.core.ui.ImeVisibility
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La visibilité du clavier ne doit pas confondre un IME avec les petits insets du système. */
class ImeVisibilityTest {
    @Test fun nothingCoversTheWindow() {
        assertFalse(ImeVisibility.isShown(600, 600))
    }

    @Test fun keyboardCoversTheBottom() {
        // Le clavier du robot occupe environ 346 px des 600.
        assertTrue(ImeVisibility.isShown(600, 254))
    }

    @Test fun navigationInsetIsNotAKeyboard() {
        assertFalse(ImeVisibility.isShown(600, 552))
    }

    @Test fun noWindowYet() {
        assertFalse(ImeVisibility.isShown(0, 0))
    }

    @Test fun phoneKeyboard() {
        assertTrue(ImeVisibility.isShown(2400, 1450))
    }

    @Test fun customFraction() {
        assertTrue(ImeVisibility.isShown(600, 500, 0.10f))
        assertFalse(ImeVisibility.isShown(600, 500, 0.20f))
    }
}
