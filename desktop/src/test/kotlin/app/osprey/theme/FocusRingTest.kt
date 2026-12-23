package app.osprey.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.osprey.desktop.testing.TimedTest
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TAG = "button-under-test"
private const val CANVAS = 200f
private const val MARGIN = 20
private const val SCAN = 16

/** Below this, a channel-sum difference out of 765 is hard to see. */
private const val MIN_CONTRAST = 150

/** Every button of the app shows where keyboard focus is, in both modes: without it Tab leads nowhere visible. */
@OptIn(ExperimentalTestApi::class)
class FocusRingTest : TimedTest() {

    private fun difference(a: Color, b: Color) =
        (abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)) * 255

    /**
     * The pixels of the row through the middle of the control, from [SCAN] before its left edge to [SCAN] after it: a
     * ring sits on the edge of the touch area, which Material makes larger than the control for small ones.
     */
    private fun SkikoComposeUiTest.edge(
        dark: Boolean,
        focused: Boolean,
        button: @Composable (Modifier) -> Unit,
    ): List<Color> {
        setContent {
            OspreyTheme(dark = dark) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().padding(MARGIN.dp), contentAlignment = Alignment.TopStart) {
                        button(Modifier.testTag(TAG))
                    }
                }
            }
        }
        waitForIdle()
        if (focused) {
            onNodeWithTag(TAG).requestFocus()
            waitForIdle()
        }
        val bounds = onNodeWithTag(TAG).getBoundsInRoot()
        val middle = ((bounds.top + bounds.bottom) / 2).value.toInt()
        val pixels = captureToImage().toPixelMap()
        return (-SCAN..SCAN).map { pixels[bounds.left.value.toInt() + it, middle] }
    }

    private fun assertRingShows(name: String, button: @Composable (Modifier) -> Unit) {
        for (dark in listOf(true, false)) {
            var plain = emptyList<Color>()
            var ringed = emptyList<Color>()
            runSkikoComposeUiTest(size = Size(CANVAS, CANVAS), density = Density(1f)) {
                plain = edge(dark, focused = false, button)
            }
            runSkikoComposeUiTest(size = Size(CANVAS, CANVAS), density = Density(1f)) {
                ringed = edge(dark, focused = true, button)
            }
            val message = "$name, dark=$dark: no pixel changed enough, $plain unfocused, $ringed focused"
            assertTrue(message, plain.zip(ringed).maxOf { (a, b) -> difference(a, b) } >= MIN_CONTRAST)
        }
    }

    @Test
    fun `a focused filled button shows a ring`() = assertRingShows("filled") { m ->
        OspreyButton(onClick = {}, modifier = m) { Text("Scan") }
    }

    @Test
    fun `a focused outlined button shows a ring`() = assertRingShows("outlined") { m ->
        OspreyOutlinedButton(onClick = {}, modifier = m) { Text("Scan") }
    }

    @Test
    fun `a focused text button shows a ring`() = assertRingShows("text") { m ->
        OspreyTextButton(onClick = {}, modifier = m) { Text("Scan") }
    }

    @Test
    fun `a focused icon button shows a ring`() = assertRingShows("icon") { m ->
        OspreyIconButton(onClick = {}, modifier = m) { Text("x") }
    }

    @Test
    fun `a focused check box shows a ring`() = assertRingShows("check box") { m ->
        OspreyCheckbox(checked = false, onCheckedChange = {}, modifier = m)
    }

    @Test
    fun `a focused switch shows a ring`() = assertRingShows("switch") { m ->
        OspreySwitch(checked = false, onCheckedChange = {}, modifier = m)
    }
}
