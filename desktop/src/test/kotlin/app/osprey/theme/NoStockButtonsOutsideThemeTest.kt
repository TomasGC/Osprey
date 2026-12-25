package app.osprey.theme

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Material's buttons are pills and its icon button, check box and switch show focus with a faint tint. The app's are
 * the theme's, so no screen imports Material's own.
 */
class NoStockButtonsOutsideThemeTest : TimedTest() {

    private val controls = "Button|OutlinedButton|TextButton|IconButton|Checkbox|Switch"
    private val stock = Regex("""^import androidx\.compose\.material3\.($controls)$""")

    @Test
    fun `no screen uses a stock control`() {
        val found = ScreenSources.linesMatching(stock)
        assertTrue("stock controls outside the theme:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
