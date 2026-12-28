package app.osprey.desktop.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobState
import app.osprey.settings.YEAR_LOCKED_MESSAGE
import app.osprey.text.Message
import app.osprey.text.english
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 10_000L

/** The year picker and the Flatten pane, clicked through the whole app: a scan belongs to its year (#174). */
@OptIn(ExperimentalTestApi::class)
class StaleScanUiTest : TimedTest() {

    private lateinit var library: Path
    private lateinit var nested: Path
    private val release = CountDownLatch(1)

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-stale-scan-ui")
        Files.createDirectories(library.resolve("2020"))
        nested = Files.writeString(Files.createDirectories(library.resolve("2019/trip")).resolve("IMG_1.jpg"), "x")
    }

    @After
    fun tearDown() {
        release.countDown()
        library.toFile().deleteRecursively()
    }

    private fun launch() =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore()).also {
            it.settingsState.chooseOutput(library)
        }

    private fun ComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    /** Opens the year menu showing [current] and picks [year] in it. */
    private fun ComposeUiTest.pickYear(current: String, year: String) {
        click(current)
        onAllNodesWithText(year).onFirst().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.scanFlattenOn2019() {
        click("Flatten")
        pickYear("2020", "2019")
        click("Scan")
        waitUntil("the scan shows its count", WAIT_MS) {
            onAllNodesWithText("count=1").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `picking another year empties the pane and greys Apply`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }
        scanFlattenOn2019()
        onNodeWithText("Apply").assertIsEnabled()

        pickYear("2019", "2020")

        onNodeWithText("count=1").assertDoesNotExist()
        onNodeWithText("Apply").assertIsNotEnabled()
        assertTrue("the file did not move", Files.exists(nested))
    }

    @Test
    fun `the buttons under the year picker do not move when a job starts or ends`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }
        val free = onNodeWithText("Dedupe").fetchSemanticsNode().positionInRoot

        state.jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        waitForIdle()
        onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertExists()
        val locked = onNodeWithText("Dedupe").fetchSemanticsNode().positionInRoot

        assertEquals(free, locked)
    }

    @Test
    fun `the year cannot be picked while a job runs, and the picker says why`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }
        onNodeWithText("2020").assertIsEnabled()
        onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertDoesNotExist()

        state.jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        waitForIdle()

        onNodeWithText("2020").assertIsNotEnabled()
        onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertExists()

        release.countDown()
        runBlocking {
            withTimeout(WAIT_MS) {
                state.jobs.entries.first { entries -> entries.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()

        onNodeWithText("2020").assertIsEnabled()
        onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertDoesNotExist()
    }
}
