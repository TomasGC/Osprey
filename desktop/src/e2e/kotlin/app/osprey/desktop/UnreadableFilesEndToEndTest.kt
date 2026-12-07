package app.osprey.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.openFromSidebar
import app.osprey.history.openHistory
import app.osprey.jobs.JobState
import app.osprey.navigation.HISTORY_LABEL
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WAIT_SECONDS = 60L

/** A file Visual Dupes cannot read is told to the person: in the real app, and in a process without `ffmpeg` (#87). */
@OptIn(ExperimentalTestApi::class)
class UnreadableFilesEndToEndTest : TimedTest() {

    private lateinit var root: Path
    private val library get() = root.resolve("library")
    private val historyDir get() = root.resolve("history").toFile()

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-unreadable-e2e")
        Files.createDirectories(library.resolve("2021"))
    }

    @After
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    private fun file(name: String) = Files.writeString(library.resolve("2021").resolve(name), "not media")

    @Test
    fun `a damaged photo is named on the run page of the History`() = runComposeUiTest {
        file("broken.jpg")
        val state = AppState(
            DesktopFileSystemRepository(),
            uprightDesktopMediaMetadataReader(),
            FakeSettingsStore(),
            history = openHistory(historyDir),
        )
        state.openLibrary(library)
        state.selectedTab = ActionTab.VISUAL
        setContent { OspreyApp(state) }

        onNodeWithText("Scan").performClick()
        runBlocking {
            withTimeout(TimeUnit.SECONDS.toMillis(WAIT_SECONDS)) {
                state.jobs.entries.first { all -> all.isNotEmpty() && all.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()
        onNodeWithText("Visual Dupes 2021 scan: 0 groups, 1 file could not be read").assertIsDisplayed()
        openFromSidebar(HISTORY_LABEL)
        waitForIdle()
        onNode(hasText("Visual Dupes 2021 scan") and hasClickAction()).performClick()
        waitForIdle()

        onNodeWithText("2021/broken.jpg: FAILED: could not be read").assertIsDisplayed()
    }

    @Test
    fun `without ffmpeg the scan says so, in its summary and for each file`() {
        file("photo.heic")
        val nothing = Files.createDirectory(root.resolve("empty path"))
        val command = appCommand("app.osprey.desktop.ScanInChildKt", library.toString(), historyDir.path)
        val child = ProcessBuilder(command).inheritIO().apply { environment()["PATH"] = nothing.toString() }.start()

        assertTrue("the child did not end", child.waitFor(WAIT_SECONDS, TimeUnit.SECONDS))
        assertEquals(0, child.exitValue())

        val run = openHistory(historyDir).runs().single()
        assertEquals(
            "Visual Dupes 2021 scan: 0 groups, 1 file could not be read (ffmpeg or ffprobe not found)",
            run.summary,
        )
        assertEquals(listOf("ffmpeg or ffprobe not found"), run.files.map { it.message })
    }
}
