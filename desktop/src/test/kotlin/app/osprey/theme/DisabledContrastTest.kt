package app.osprey.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TAG = "disabled-under-test"
private const val CANVAS = 240f
private const val MARGIN = 20
private const val DENSITY = 4f
private const val MINIMUM_RATIO = 3.0
private const val LUMINANCE_OFFSET = 0.05

/** A disabled control stays readable at 3:1 (the issue's bar; WCAG exempts disabled controls) in both modes. */
@OptIn(ExperimentalTestApi::class)
class DisabledContrastTest : TimedTest() {

    private fun ratio(a: Color, b: Color): Double {
        val lighter = maxOf(a.luminance(), b.luminance()).toDouble()
        val darker = minOf(a.luminance(), b.luminance()).toDouble()
        return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
    }

    /** The disabled control as drawn: its fill, and the pixel of its label that differs most from that fill. */
    private fun measure(dark: Boolean, button: @Composable (Modifier) -> Unit): Double {
        var result = 0.0
        runSkikoComposeUiTest(size = Size(CANVAS * DENSITY, CANVAS * DENSITY), density = Density(DENSITY)) {
            setContent {
                OspreyTheme(dark = dark) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().padding(MARGIN.dp), contentAlignment = Alignment.TopStart) {
                            button(Modifier.testTag(TAG))
                        }
                    }
                }
            }
            waitForIdle()
            val bounds = onNodeWithTag(TAG).getBoundsInRoot()
            val pixels = captureToImage().toPixelMap()
            val left = (bounds.left.value * DENSITY).toInt()
            val right = (bounds.right.value * DENSITY).toInt()
            val top = (bounds.top.value * DENSITY).toInt()
            val bottom = (bounds.bottom.value * DENSITY).toInt()
            val fill = pixels[left + 2 * DENSITY.toInt(), top + 2 * DENSITY.toInt()]
            result = (top until bottom).maxOf { y ->
                (left until right).maxOf { x -> ratio(pixels[x, y], fill) }
            }
        }
        return result
    }

    private fun assertReadable(name: String, button: @Composable (Modifier) -> Unit) {
        for (dark in listOf(true, false)) {
            val ratio = measure(dark, button)
            assertTrue("$name, dark=$dark: disabled label is $ratio:1", ratio >= MINIMUM_RATIO)
        }
    }

    @Test
    fun `a disabled filled button is readable`() = assertReadable("filled") { m ->
        OspreyButton(onClick = {}, enabled = false, modifier = m) { Text("Apply") }
    }

    @Test
    fun `a disabled outlined button is readable`() = assertReadable("outlined") { m ->
        OspreyOutlinedButton(onClick = {}, enabled = false, modifier = m) { Text("Apply") }
    }

    @Test
    fun `a disabled text button is readable`() = assertReadable("text") { m ->
        OspreyTextButton(onClick = {}, enabled = false, modifier = m) { Text("Apply") }
    }

    @Test
    fun `a disabled icon button is readable`() = assertReadable("icon button") { m ->
        OspreyIconButton(onClick = {}, enabled = false, modifier = m) {
            Icon(OspreyIcons.trash, contentDescription = null)
        }
    }

    @Test
    fun `a disabled check box is readable`() = assertReadable("check box") { m ->
        OspreyCheckbox(checked = false, onCheckedChange = {}, enabled = false, modifier = m)
    }

    @Test
    fun `a disabled switch is readable`() = assertReadable("switch") { m ->
        OspreySwitch(checked = true, onCheckedChange = {}, enabled = false, modifier = m)
    }
}
