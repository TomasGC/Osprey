package app.osprey.theme

import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** A screen that makes something clickable also shows where keyboard focus is on it, through the theme's ring. */
class ClickablesShowFocusTest : TimedTest() {

    @Test
    fun `every screen with a clickable imports the focus ring`() {
        val found = ScreenSources.filesMatchingWithout(
            Regex("""^import androidx\.compose\.foundation\.(clickable|combinedClickable)$""", RegexOption.MULTILINE),
            required = "import app.osprey.theme.focusRing",
        )
        assertTrue("clickables without a focus ring:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
