package app.osprey.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.osprey.desktop.testing.TimedTest
import org.junit.Test
import org.junit.Assert.assertTrue

/** Every text-on-fill pair of both modes reaches the WCAG AA ratio for text. */
class ThemeContrastTest : TimedTest() {

    private val minimumTextRatio = 4.5
    private val luminanceOffset = 0.05

    private fun ratio(a: Color, b: Color): Double {
        val lighter = maxOf(a.luminance(), b.luminance()).toDouble()
        val darker = minOf(a.luminance(), b.luminance()).toDouble()
        return (lighter + luminanceOffset) / (darker + luminanceOffset)
    }

    private fun pairs(s: ColorScheme, x: OspreyExtraColors): Map<String, Pair<Color, Color>> = mapOf(
        "text on background" to (s.onSurface to s.background),
        "muted text on background" to (s.onSurfaceVariant to s.background),
        "muted text on a card" to (s.onSurfaceVariant to s.surfaceContainer),
        "primary button" to (s.onPrimary to s.primary),
        "accent text on background" to (s.primary to s.background),
        "selected" to (s.onPrimaryContainer to s.primaryContainer),
        "permanent action button" to (s.onError to s.error),
        "reversible action button" to (x.onReversibleAction to x.reversibleAction),
        "success text on a card" to (x.success to s.surfaceContainer),
        "success fill" to (x.onSuccess to x.success),
        "burst badge" to (x.onBurstBadge to x.burstBadge),
        "text on a photo" to (x.onMedia to x.media),
        "muted text on a photo" to (x.mutedOnMedia to x.media),
    )

    private fun assertReadable(name: String, s: ColorScheme, x: OspreyExtraColors) {
        val low = pairs(s, x).filter { (_, p) -> ratio(p.first, p.second) < minimumTextRatio }
        assertTrue("$name: below $minimumTextRatio:1: ${low.keys}", low.isEmpty())
    }

    @Test
    fun `dark mode text is readable`() = assertReadable("dark", OspreyColorSchemes.dark, OspreyExtraColors.dark)

    @Test
    fun `light mode text is readable`() = assertReadable("light", OspreyColorSchemes.light, OspreyExtraColors.light)
}
