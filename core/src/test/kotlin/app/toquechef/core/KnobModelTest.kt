package app.toquechef.core

import app.toquechef.core.ui.KnobEntry
import app.toquechef.core.ui.KnobGroup
import app.toquechef.core.ui.KnobModel
import app.toquechef.core.ui.KnobPress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnobModelTest {

    private fun entry(
        id: String,
        group: KnobGroup = KnobGroup.CONTENT,
        order: Int = 0,
        enabled: Boolean = true,
        adjustable: Boolean = false,
    ) = KnobEntry(id = id, group = group, order = order, enabled = enabled, adjustable = adjustable)

    private fun model(vararg items: KnobEntry) = KnobModel().apply { setEntries(items.toList()) }

    @Test fun startsOnTheFirstContentEntry() {
        val m = model(
            entry("back", KnobGroup.CHROME),
            entry("home", KnobGroup.CONTENT),
            entry("settings", KnobGroup.CONTENT, order = 1),
        )
        assertEquals("home", m.currentId)
    }

    @Test fun movesForwardAndBackwardThenWraps() {
        val m = model(entry("a"), entry("b"), entry("c"))
        assertEquals("a", m.currentId)
        assertTrue(m.move(1)); assertEquals("b", m.currentId)
        assertTrue(m.move(1)); assertEquals("c", m.currentId)
        assertTrue(m.move(1)); assertEquals("a", m.currentId)
        assertTrue(m.move(-1)); assertEquals("c", m.currentId)
    }

    @Test fun skipsDisabledEntries() {
        val m = model(entry("a"), entry("b", enabled = false), entry("c"))
        assertEquals("a", m.currentId)
        assertTrue(m.move(1)); assertEquals("c", m.currentId)
        assertTrue(m.move(1)); assertEquals("a", m.currentId)
    }

    @Test fun movingOnAnEmptyModelDoesNothing() {
        val m = KnobModel()
        m.setEntries(emptyList())
        assertFalse(m.move(1)); assertEquals(null, m.currentId)
        assertEquals(KnobPress.NONE, m.press())
        assertFalse(m.adjust(1))
    }

    @Test fun enterEditAdjustAndExitWithoutAction() {
        val m = model(entry("time", adjustable = true), entry("start"))
        assertEquals(KnobPress.EDIT_START, m.press())
        assertTrue(m.isEditing)
        assertFalse("la rotation ne navigue pas en édition", m.move(1))
        assertEquals("time", m.currentId)
        assertTrue(m.adjust(1))
        assertEquals(KnobPress.EDIT_END, m.press())
        assertFalse(m.isEditing)
        assertEquals("time", m.currentId)
        assertEquals("l'appui de sortie n'active pas start", "time", m.currentId)
    }

    @Test fun simpleActionIsNotATwoPressSetting() {
        val m = model(entry("start"))
        assertEquals(KnobPress.ACTION, m.press())
        assertFalse(m.isEditing)
        assertFalse(m.adjust(1))
    }

    @Test fun adjustIsIgnoredOutsideEdit() {
        val m = model(entry("time", adjustable = true))
        assertFalse(m.adjust(1))
    }

    @Test fun keepIdPreservesTheFocusedEntryWhenTheListIsRefreshed() {
        val m = model(entry("a"), entry("b"), entry("c"))
        m.move(1)
        m.setEntries(listOf(entry("a"), entry("b"), entry("c")))
        assertEquals("b", m.currentId)
    }

    @Test fun removedCurrentEntryFallsBackToFirstContentEntry() {
        val m = model(entry("a"), entry("b"), entry("c"))
        m.move(2)
        assertEquals("c", m.currentId)
        m.setEntries(listOf(entry("a"), entry("b")))
        assertEquals("a", m.currentId)
    }

    @Test fun disablingTheCurrentEntryMovesToTheNextEnabledEntry() {
        val m = model(entry("a"), entry("b", adjustable = true), entry("c"))
        m.move(1)
        m.press()
        assertTrue(m.isEditing)
        m.setEntries(listOf(entry("a"), entry("b", enabled = false, adjustable = true), entry("c")))
        assertEquals("c", m.currentId)
        assertFalse("une édition dont la cible disparaît est terminée", m.isEditing)
    }

    @Test fun focusByIdRestoresAFocusAfterAReturn() {
        val m = model(entry("a"), entry("b"))
        assertTrue(m.focus("b"))
        assertEquals("b", m.currentId)
        assertFalse(m.focus("missing"))
        assertEquals("b", m.currentId)
    }

    @Test fun orderIsStableByGroupThenOrder() {
        val m = KnobModel()
        m.setEntries(
            listOf(
                entry("content2", KnobGroup.CONTENT, order = 2),
                entry("machine", KnobGroup.MACHINE),
                entry("content1", KnobGroup.CONTENT, order = 1),
                entry("chrome", KnobGroup.CHROME),
            ),
        )
        assertEquals("content1", m.currentId)
        m.move(1); assertEquals("content2", m.currentId)
        m.move(1); assertEquals("machine", m.currentId)
        m.move(1); assertEquals("chrome", m.currentId)
    }

    @Test fun editingTargetRemainsSelectedWhenValuesAreRefreshed() {
        val m = model(entry("speed", adjustable = true), entry("start"))
        m.press()
        assertTrue(m.adjust(1))
        m.setEntries(
            listOf(
                entry("speed", adjustable = true),
                entry("start"),
            ),
        )
        assertEquals("speed", m.currentId)
        assertTrue(m.isEditing)
    }
}
