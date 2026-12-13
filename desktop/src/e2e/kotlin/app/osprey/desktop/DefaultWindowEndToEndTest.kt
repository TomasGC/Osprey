package app.osprey.desktop

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.awaitApplication
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.DEFAULT_WINDOW_SIZE
import app.osprey.desktop.ui.HELD_JOB
import app.osprey.desktop.ui.MINIMUM_WINDOW_SIZE
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.OspreyWindow
import app.osprey.desktop.ui.assertBottomOfSidebarWorks
import app.osprey.desktop.ui.assertStripWithinItsShare
import app.osprey.desktop.ui.inWindow
import app.osprey.desktop.ui.withJobs
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import javax.swing.SwingUtilities
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

private const val QUEUED = 12

/**
 * The window the app opens with, on this machine (#175): a real window at [DEFAULT_WINDOW_SIZE] says how much of it
 * the app really gets once the title bar and borders are taken, and the sidebar and the job strip are checked at that
 * size, with the strip as full as work makes it. It needs a screen, so it is skipped on a headless machine.
 */
@OptIn(ExperimentalTestApi::class)
class DefaultWindowEndToEndTest : TimedTest() {

    private lateinit var library: Path
    private val release = CountDownLatch(1)

    @Before
    fun setUp() {
        assumeFalse("a real window needs a screen", GraphicsEnvironment.isHeadless())
        library = Files.createTempDirectory("osprey-e2e-window")
        Files.createDirectories(library.resolve("2021"))
    }

    @After
    fun tearDown() {
        release.countDown()
        if (::library.isInitialized) library.toFile().deleteRecursively()
    }

    /** The part of a real window of the default size the app draws in, in dp. */
    private fun contentOfDefaultWindow(): Size {
        var content = Size.Zero
        SwingUtilities.invokeAndWait {
            val window = ComposeWindow()
            try {
                val (width, height) = DEFAULT_WINDOW_SIZE
                window.size = Dimension(width.value.toInt(), height.value.toInt())
                window.isVisible = true
                val pane = window.contentPane
                content = Size(pane.width.toFloat(), pane.height.toFloat())
            } finally {
                window.dispose()
            }
        }
        return content
    }

    private fun stateWithJobs(): AppState =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
            .also { it.openLibrary(library) }
            .withJobs(release, queued = QUEUED)

    @Test
    fun `the window the app opens with keeps History, Settings and Trash reachable with a full job strip`() {
        val content = contentOfDefaultWindow()
        val state = stateWithJobs()
        inWindow(content) {
            setContent { OspreyApp(state) }
            waitForIdle()

            assertStripWithinItsShare()
            onNodeWithText(HELD_JOB, substring = true).assertIsDisplayed()
            assertBottomOfSidebarWorks(state)
        }
    }

    @Test
    fun `the app's window cannot be made smaller than its minimum size`() {
        val minimum = Dimension(MINIMUM_WINDOW_SIZE.width.value.toInt(), MINIMUM_WINDOW_SIZE.height.value.toInt())
        val state = AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
        var size = Dimension()

        runBlocking {
            awaitApplication {
                OspreyWindow(state) { window ->
                    window.setSize(minimum.width / 2, minimum.height / 2)
                    size = window.size
                    exitApplication()
                }
            }
        }

        assertEquals(minimum, size)
    }
}
