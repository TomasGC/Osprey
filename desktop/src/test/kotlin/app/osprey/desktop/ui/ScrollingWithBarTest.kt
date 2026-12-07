package app.osprey.desktop.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.osprey.desktop.testing.TimedTest
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TAG = "scrollbar-under-test"
private const val ROWS = 60
private const val BOX_HEIGHT = 200
private const val WIDTH = 300

/** Below this, a channel-sum difference out of 765 is hard to see: the default style gave 14 on the dark theme. */
private const val MIN_CONTRAST = 60

/** The scrollbar of [ScrollingWithBar] on the app's dark theme (#175). */
@OptIn(ExperimentalTestApi::class)
class ScrollingWithBarTest : TimedTest() {

    @Test
    fun `the scrollbar thumb stands out from the dark background`() = runSkikoComposeUiTest(
        size = Size(WIDTH.toFloat(), BOX_HEIGHT.toFloat()),
        density = Density(1f),
    ) {
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ScrollingWithBar(TAG, modifier = Modifier.height(BOX_HEIGHT.dp)) {
                        repeat(ROWS) { Text("Row $it") }
                    }
                }
            }
        }
        waitForIdle()

        val bar = onNodeWithTag(TAG).getBoundsInRoot()
        val pixels = captureToImage().toPixelMap()
        val x = ((bar.left + bar.right) / 2).value.toInt()
        val thumb = pixels[x, bar.top.value.toInt() + 2]
        val track = pixels[x, bar.bottom.value.toInt() - 2]
        val contrast = ((thumb.red - track.red).let(::abs) + (thumb.green - track.green).let(::abs) +
            (thumb.blue - track.blue).let(::abs)) * 255
        assertTrue("thumb $thumb on track $track: contrast $contrast", contrast >= MIN_CONTRAST)
    }
}
