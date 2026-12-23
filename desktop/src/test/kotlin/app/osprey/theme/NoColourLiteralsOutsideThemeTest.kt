package app.osprey.theme

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** A screen reads its colours from the theme: a hex colour literal belongs in the theme folder only. */
class NoColourLiteralsOutsideThemeTest : TimedTest() {

    private val literal = Regex("""Color\(\s*0x[0-9A-Fa-f_]+""")

    @Test
    fun `no screen writes a colour of its own`() {
        val found = ScreenSources.linesMatching(literal)
        assertTrue("colour literals outside the theme:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
