package app.osprey.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.openFromSidebar
import app.osprey.history.openHistory
import app.osprey.jobs.JobState
import app.osprey.media.ExifSamples
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.settings.InputMode
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WAIT_SECONDS = 60L
private const val VIDEO = "VID_20200101_120000.mp4"
private const val PHOTO = "IMG_20190101_120000.jpg"
private const val SUMMARY = "count=1  copy=0  move=1  refile=0  already_in_output=0  duplicates=0  " +
    "undated=0  unreadable=0  unreachable=0  1 video skipped (ffprobe not found)"

/** Reorg in the real app on a machine without `ffprobe`, which is injected as absent (#194). */
@OptIn(ExperimentalTestApi::class)
class MissingFfprobeEndToEndTest : TimedTest() {

    private lateinit var root: Path
    private val library get() = root.resolve("library")
    private val camera get() = root.resolve("Camera")

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-no-ffprobe-e2e")
        Files.createDirectories(library)
        Files.createDirectories(camera)
        listOf(VIDEO, PHOTO).forEach { Files.write(camera.resolve(it), ExifSamples.photo(it)) }
    }

    @After
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun `the video is said skipped, stays where it is and is in the History`() = runComposeUiTest {
        val reader = DesktopMediaMetadataReader(starts = { false }, runProbe = { _, _ -> null })
        val state = AppState(
            DesktopFileSystemRepository(),
            reader,
            FakeSettingsStore(),
            history = openHistory(root.resolve("history").toFile()),
        )
        state.settingsState.chooseOutput(library)
        state.settingsState.addInput(camera)
        state.settingsState.setInputMode(folderSetting(camera).reference, InputMode.MOVE)
        setContent { OspreyApp(state) }
        fun awaitJobs(count: Int) {
            runBlocking {
                withTimeout(TimeUnit.SECONDS.toMillis(WAIT_SECONDS)) {
                    state.jobs.entries.first { all ->
                        all.size == count && all.all { it.state is JobState.Finished }
                    }
                }
            }
            waitForIdle()
        }

        onNodeWithText("Scan").performClick()
        awaitJobs(1)
        onNodeWithText(SUMMARY).assertIsDisplayed()
        onNodeWithText("NO FFPROBE Camera/$VIDEO", substring = true).assertIsDisplayed()

        onNodeWithText("Apply").performClick()
        awaitJobs(2)
        assertTrue("the video stays in its input", Files.exists(camera.resolve(VIDEO)))
        assertTrue("the photo is moved", Files.exists(library.resolve("2019").resolve(PHOTO)))

        openFromSidebar(HISTORY_LABEL)
        waitForIdle()
        onNode(hasText("Reorg scan") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithText("Camera/$VIDEO: FAILED: ffprobe not found").assertIsDisplayed()
    }
}
