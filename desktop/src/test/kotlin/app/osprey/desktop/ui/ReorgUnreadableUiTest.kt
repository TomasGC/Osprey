package app.osprey.desktop.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.history.openHistory
import app.osprey.jobs.JobState
import app.osprey.navigation.HISTORY_LABEL
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 10_000L
private const val LOCKED = "IMG_20180101_000000.jpg"
private const val SUMMARY = "count=0  copy=0  move=0  refile=0  already_in_output=0  duplicates=0  " +
    "undated=0  unreadable=1  unreachable=0"

/** The Reorg pane and the run page of a scan that could not read a file (#192). */
@OptIn(ExperimentalTestApi::class)
class ReorgUnreadableUiTest : TimedTest() {

    private lateinit var root: Path

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-reorg-unreadable-ui")
        Files.createDirectories(root.resolve("library"))
        Files.writeString(Files.createDirectory(root.resolve("Camera")).resolve(LOCKED), "locked")
    }

    @After
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun `an unreadable file is in the log, the count and the History, and Apply stays off`() = runComposeUiTest {
        val fs = FaultyFileSystemRepository(DesktopFileSystemRepository()).apply {
            failRead = { if ((it as PathHandle).path.fileName.toString() == LOCKED) IOException("gone") else null }
        }
        val state = AppState(
            fs,
            DesktopMediaMetadataReader(),
            FakeSettingsStore(),
            history = openHistory(root.resolve("history").toFile()),
        )
        state.settingsState.chooseOutput(root.resolve("library"))
        state.settingsState.addInput(root.resolve("Camera"))
        setContent { OspreyApp(state) }

        onNodeWithText("Scan").performClick()
        runBlocking {
            withTimeout(WAIT_MS) {
                state.jobs.entries.first { all -> all.isNotEmpty() && all.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()

        onNodeWithText(SUMMARY).assertIsDisplayed()
        onNodeWithText("UNREADABLE Camera/$LOCKED", substring = true).assertIsDisplayed()
        onNodeWithText("Apply").assertIsNotEnabled()
        openFromSidebar(HISTORY_LABEL)
        waitForIdle()
        onNode(hasText("Reorg scan") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithText("Camera/$LOCKED: FAILED: could not be read").assertIsDisplayed()
    }
}
