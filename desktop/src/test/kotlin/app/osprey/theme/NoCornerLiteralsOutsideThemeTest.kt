package app.osprey.theme

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** A screen takes its corners from the theme's shapes, not from a radius of its own. */
class NoCornerLiteralsOutsideThemeTest : TimedTest() {

    @Test
    fun `no screen rounds a corner with a number`() {
        val found = ScreenSources.linesMatching(Regex("""RoundedCornerShape\("""))
        assertTrue("corner radii outside the theme:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
