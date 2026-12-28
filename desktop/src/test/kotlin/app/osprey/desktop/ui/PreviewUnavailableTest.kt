package app.osprey.desktop.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.filesystem.FileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.text.ENGLISH
import app.osprey.viewer.ViewTurns
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Test

private const val WAIT_MS = 5_000L
private val ONE_PIXEL = PixelBuffer(1, 1, intArrayOf(0xFF336699.toInt()))

@OptIn(ExperimentalTestApi::class)
class PreviewUnavailableTest : TimedTest() {

    private val decodes = AtomicInteger()
    private val rotationAsks = AtomicInteger()

    private fun readerReturning(frame: PixelBuffer?, unreadable: Boolean = false) = object :
        MediaMetadataReader {
        override fun rotationUnreadable(entry: FileHandle): Boolean {
            rotationAsks.incrementAndGet()
            return unreadable
        }

        override fun readCaptureDate(entry: FileHandle): CaptureRead = CaptureRead.Read(null)

        override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer? {
            decodes.incrementAndGet()
            return frame
        }
    }

    private fun handle(name: String) = PathHandle(Path.of(name))

    private fun ComposeUiTest.card(name: String, frame: PixelBuffer?) {
        setContent {
            MediaCard(
                readerReturning(frame), ViewTurns(), handle(name), name, sizeBytes = 1_000L, checked = false,
                onToggle = {}, onOpen = {},
            )
        }
    }

    private fun ComposeUiTest.preview(frame: PixelBuffer?, unreadable: Boolean = false) {
        setContent {
            MediaPreview(
                readerReturning(frame, unreadable), ViewTurns(), handle("IMG_0001.heic"), "IMG_0001.heic",
                checked = false, checkLabel = "Keep", onCheckedChange = {}, onClose = {},
            )
        }
    }

    private fun ComposeUiTest.waitForDecode() {
        waitUntil(timeoutMillis = WAIT_MS) { decodes.get() >= 1 }
        waitForIdle()
    }

    private fun ComposeUiTest.waitForPlaceholder() = waitUntil(timeoutMillis = WAIT_MS) {
        onAllNodesWithText(ENGLISH.get("preview.unavailable")).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `a card whose WebP, AVIF or TIFF cannot be decoded says so`() {
        for (name in listOf("a.webp", "a.AVIF", "a.tif", "a.tiff")) {
            runComposeUiTest {
                card(name, frame = null)

                waitForPlaceholder()
                onNodeWithText(ENGLISH.get("preview.unavailable")).assertExists()
            }
        }
    }

    @Test
    fun `a card whose photo cannot be decoded says so`() = runComposeUiTest {
        card("IMG_0001.heic", frame = null)

        waitForPlaceholder()
        onNodeWithText(ENGLISH.get("preview.unavailable")).assertExists()
    }

    @Test
    fun `a card whose photo decodes shows no placeholder`() = runComposeUiTest {
        card("IMG_0001.heic", frame = ONE_PIXEL)

        waitForDecode()
        onNodeWithText(ENGLISH.get("preview.unavailable")).assertDoesNotExist()
    }

    @Test
    fun `a video whose frame cannot be read keeps its play button and shows no placeholder`() = runComposeUiTest {
        card("clip.mp4", frame = null)

        waitForDecode()
        onNodeWithText(ENGLISH.get("preview.unavailable")).assertDoesNotExist()
        onNodeWithContentDescription("Play").assertExists()
    }

    @Test
    fun `a preview whose photo cannot be decoded says so`() = runComposeUiTest {
        preview(frame = null)

        waitForPlaceholder()
        onNodeWithText(ENGLISH.get("preview.unavailable")).assertExists()
    }

    @Test
    fun `a preview says when the rotation could not be read`() = runComposeUiTest {
        preview(frame = ONE_PIXEL, unreadable = true)

        waitUntil(timeoutMillis = WAIT_MS) {
            onAllNodesWithText(ENGLISH.get("preview.rotationUnread")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `a preview whose rotation was read says nothing about it`() = runComposeUiTest {
        preview(frame = ONE_PIXEL)

        waitForDecode()
        onNodeWithText(ENGLISH.get("preview.rotationUnread")).assertDoesNotExist()
    }

    @Test
    fun `a preview with no picture to show says nothing about its rotation`() = runComposeUiTest {
        preview(frame = null, unreadable = true)

        waitForPlaceholder()
        onNodeWithText(ENGLISH.get("preview.rotationUnread")).assertDoesNotExist()
        assertEquals(0, rotationAsks.get())
    }

    @Test
    fun `a preview whose photo decodes shows no placeholder`() = runComposeUiTest {
        preview(frame = ONE_PIXEL)

        waitForDecode()
        onNodeWithText(ENGLISH.get("preview.unavailable")).assertDoesNotExist()
    }
}
