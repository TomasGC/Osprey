package app.osprey.theme

import androidx.compose.ui.graphics.Color
import app.osprey.desktop.testing.TimedTest
import org.junit.Test
import org.junit.Assert.assertEquals

/** The colour table of the wiki page UI Design is the contract: one row per role, a value per mode. */
class ThemeDesignValuesTest : TimedTest() {

    private fun hex(rgb: Long) = Color(0xFF000000 or rgb)

    @Test
    fun `the dark scheme has the designed colours`() {
        val s = OspreyColorSchemes.dark
        assertEquals(
            listOf(
                0x0D1516L, 0x141E1FL, 0x1D292BL, 0xE2E8E9L, 0x9EB0B3L, 0x5AD2E2L, 0x00262BL, 0x17494FL, 0xBAF0F7L,
                0xFFB4ABL, 0x561E19L, 0x2A3A3CL, 0x3F5255L,
            ).map(::hex),
            listOf(
                s.background, s.surface, s.surfaceContainer, s.onSurface, s.onSurfaceVariant, s.primary, s.onPrimary,
                s.primaryContainer, s.onPrimaryContainer, s.error, s.onError, s.outlineVariant, s.outline,
            ),
        )
    }

    @Test
    fun `the light scheme has the designed colours`() {
        val s = OspreyColorSchemes.light
        assertEquals(
            listOf(
                0xF4FAFBL, 0xEBF3F4L, 0xFFFFFFL, 0x121A1CL, 0x516467L, 0x036B78L, 0xFFFFFFL, 0xCEEEF3L, 0x02272CL,
                0xBA1A1AL, 0xFFFFFFL, 0xD3E1E3L, 0x9BB2B5L,
            ).map(::hex),
            listOf(
                s.background, s.surface, s.surfaceContainer, s.onSurface, s.onSurfaceVariant, s.primary, s.onPrimary,
                s.primaryContainer, s.onPrimaryContainer, s.error, s.onError, s.outlineVariant, s.outline,
            ),
        )
    }

    @Test
    fun `the colours Material has no role for are designed per mode`() {
        val dark = OspreyExtraColors.dark
        val light = OspreyExtraColors.light
        assertEquals(
            listOf(0xFFB870L, 0x3A1F00L, 0x7FDC9AL, 0x048B9AL).map(::hex),
            listOf(dark.reversibleAction, dark.onReversibleAction, dark.success, dark.brand),
        )
        assertEquals(
            listOf(0x9A4A00L, 0xFFFFFFL, 0x1B6B3AL, 0x048B9AL).map(::hex),
            listOf(light.reversibleAction, light.onReversibleAction, light.success, light.brand),
        )
    }
}
