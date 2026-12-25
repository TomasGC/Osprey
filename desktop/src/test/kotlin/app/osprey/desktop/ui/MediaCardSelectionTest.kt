package app.osprey.desktop.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.filesystem.FileHandle
import app.osprey.viewer.ViewTurns
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Test

private const val SELECT = "Select"

/** A photo's selection is told to a screen reader by name and state, not only by the green mark (#217). */
@OptIn(ExperimentalTestApi::class)
class MediaCardSelectionTest : TimedTest() {

    private val reader = object : MediaMetadataReader {
        override fun rotationUnreadable(entry: FileHandle) = false

        override fun readCaptureDate(entry: FileHandle): CaptureRead = CaptureRead.Read(null)

        override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer? = null
    }

    private fun stateOf(checked: Boolean): String? {
        var state: String? = null
        runComposeUiTest {
            setContent {
                MediaCard(
                    reader, ViewTurns(), PathHandle(Path.of("a.jpg")), "a.jpg", sizeBytes = 1_000L, checked = checked,
                    onToggle = {}, onOpen = {},
                )
            }
            val toggle = onNodeWithContentDescription(SELECT).assert(hasClickAction())
            state = toggle.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        }
        return state
    }

    @Test
    fun `an unselected photo says so`() = assertEquals("Not selected", stateOf(checked = false))

    @Test
    fun `a selected photo says so`() = assertEquals("Selected", stateOf(checked = true))
}
