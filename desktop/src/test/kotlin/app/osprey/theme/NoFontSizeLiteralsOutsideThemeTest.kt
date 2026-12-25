package app.osprey.theme

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** A screen reads its text sizes from the theme's type scale, not from a number of its own. */
class NoFontSizeLiteralsOutsideThemeTest : TimedTest() {

    private val literal = Regex("""fontSize\s*=\s*[0-9.]+\.sp""")

    @Test
    fun `no screen sizes its text with a number`() {
        val found = ScreenSources.linesMatching(literal)
        assertTrue("text sizes outside the theme:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
