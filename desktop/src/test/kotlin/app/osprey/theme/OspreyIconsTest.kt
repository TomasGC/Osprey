package app.osprey.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CANVAS = 48
private const val MIN_INK_PIXELS = 20

/** Every icon draws something inside its box: a path left outside the viewport, or none, draws nothing. */
@OptIn(ExperimentalTestApi::class)
class OspreyIconsTest : TimedTest() {

    private val all = mapOf(
        "menu" to OspreyIcons.menu,
        "history" to OspreyIcons.history,
        "settings" to OspreyIcons.settings,
        "trash" to OspreyIcons.trash,
        "close" to OspreyIcons.close,
        "info" to OspreyIcons.info,
        "play" to OspreyIcons.play,
        "check" to OspreyIcons.check,
        "rotateLeft" to OspreyIcons.rotateLeft,
        "rotateRight" to OspreyIcons.rotateRight,
    )

    @Test
    fun `every icon draws ink inside its box`() {
        val blank = all.filter { (_, icon) ->
            var ink = 0
            runSkikoComposeUiTest(size = Size(CANVAS.toFloat(), CANVAS.toFloat()), density = Density(1f)) {
                setContent {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(CANVAS.dp), tint = Color.Black)
                    }
                }
                waitForIdle()
                val pixels = captureToImage().toPixelMap()
                ink = (0 until CANVAS).sumOf { x -> (0 until CANVAS).count { y -> pixels[x, y].red < 0.5f } }
            }
            ink < MIN_INK_PIXELS
        }
        assertTrue("icons that draw nothing: ${blank.keys}", blank.isEmpty())
    }
}
