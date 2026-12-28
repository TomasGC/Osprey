package app.osprey.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.controllers.ActionTab
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.openFromSidebar
import app.osprey.filesystem.FileHandle
import app.osprey.history.openHistory
import app.osprey.jobs.JobState
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.text.english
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
private const val GONE = "gone_20210503_100000.jpg"
private const val DAMAGED_NAMED_BY_DATE = "IMG_20210504_100000.jpg"

/**
 * A file a scan cannot read is told to the person: in the real app, for Visual Dupes and Dates (#87, #192), and in a
 * process without `ffmpeg` (#87).
 */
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
    fun `a photo removed during a Dates scan is named as unreadable`() = runComposeUiTest {
        val gone = file(GONE)
        val real = uprightDesktopMediaMetadataReader()
        // What another app does: the photo leaves between the listing and the reading of its date.
        val reader = object : MediaMetadataReader by real {
            override fun readCaptureDate(entry: FileHandle): CaptureRead {
                Files.deleteIfExists(gone)
                return real.readCaptureDate(entry)
            }
        }
        val state =
            AppState(DesktopFileSystemRepository(), reader, FakeSettingsStore(), history = openHistory(historyDir))
        state.openLibrary(library)
        state.selectedTab = ActionTab.DATES
        setContent { OspreyApp(state) }

        onNodeWithText("Scan").performClick()
        runBlocking {
            withTimeout(TimeUnit.SECONDS.toMillis(WAIT_SECONDS)) {
                state.jobs.entries.first { all -> all.isNotEmpty() && all.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()
        onNodeWithText("count=0  fixed_meta=0  fixed_filename=0  unfixable=0  unreadable=1").assertIsDisplayed()
        onNodeWithText("UNREADABLE $GONE", substring = true).assertIsDisplayed()
        openFromSidebar(HISTORY_LABEL)
        waitForIdle()
        onNode(hasText("Dates 2021 scan") and hasClickAction()).performClick()
        waitForIdle()

        onNodeWithText("2021/$GONE: FAILED: could not be read").assertIsDisplayed()
    }

    @Test
    fun `a damaged photo is listed by a Dates scan and not dated from its name`() = runComposeUiTest {
        file(DAMAGED_NAMED_BY_DATE)
        val state = AppState(
            DesktopFileSystemRepository(),
            uprightDesktopMediaMetadataReader(),
            FakeSettingsStore(),
            history = openHistory(historyDir),
        )
        state.openLibrary(library)
        state.selectedTab = ActionTab.DATES
        setContent { OspreyApp(state) }

        onNodeWithText("Scan").performClick()
        runBlocking {
            withTimeout(TimeUnit.SECONDS.toMillis(WAIT_SECONDS)) {
                state.jobs.entries.first { all -> all.isNotEmpty() && all.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()

        onNodeWithText("count=0  fixed_meta=0  fixed_filename=0  unfixable=0  unreadable=1").assertIsDisplayed()
        onNodeWithText("UNREADABLE $DAMAGED_NAMED_BY_DATE", substring = true).assertIsDisplayed()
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
            run.summary.english(),
        )
        assertEquals(listOf("ffmpeg or ffprobe not found"), run.files.map { it.message.english() })
    }
}
