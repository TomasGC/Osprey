package app.osprey.theme

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** A symbol that stands for an action is an icon from the theme, not a character of the font. */
class NoGlyphIconsOutsideThemeTest : TimedTest() {

    // The menu, history, settings, trash, close, info, play, check and rotate symbols, as text or emoji.
    private val glyphs = Regex("""Text\("[^"]*[☰🕘⚙🗑✕ⓘ▶✓↺↻]""")

    @Test
    fun `no screen draws an icon as a character`() {
        val found = ScreenSources.linesMatching(glyphs)
        assertTrue("glyph icons outside the theme:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
