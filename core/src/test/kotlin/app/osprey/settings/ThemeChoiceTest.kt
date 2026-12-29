package app.osprey.settings

import app.osprey.text.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeChoiceTest {

    @Test
    fun `system follows the device`() {
        assertTrue(ThemeChoice.SYSTEM.isDark(systemIsDark = true))
        assertFalse(ThemeChoice.SYSTEM.isDark(systemIsDark = false))
    }

    @Test
    fun `light and dark ignore the device`() {
        assertFalse(ThemeChoice.LIGHT.isDark(systemIsDark = true))
        assertTrue(ThemeChoice.DARK.isDark(systemIsDark = false))
    }

    @Test
    fun `the choices are named for the screen in the order shown`() {
        assertEquals(listOf("System", "Light", "Dark"), ThemeChoice.entries.map { it.title.english() })
    }

    @Test
    fun `a saved name is read back, and anything else is the system`() {
        ThemeChoice.entries.forEach { assertEquals(it, ThemeChoice.fromName(it.name)) }
        assertEquals(ThemeChoice.SYSTEM, ThemeChoice.fromName("sepia"))
        assertEquals(ThemeChoice.SYSTEM, ThemeChoice.fromName(null))
    }
}
