package app.osprey.desktop.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobState
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.SETTINGS_LOCKED_MESSAGE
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
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 10_000L

/** The Settings screen and the Trash, clicked through the whole app, around a change of output folder (#172). */
@OptIn(ExperimentalTestApi::class)
class SettingsLockUiTest : TimedTest() {

    private lateinit var root: Path
    private val release = CountDownLatch(1)

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-settings-lock-ui")
    }

    @After
    fun tearDown() {
        release.countDown()
        root.toFile().deleteRecursively()
    }

    private fun library(name: String): Path {
        val library = root.resolve(name)
        val trash = Files.createDirectories(library.resolve("Trash/2021/Dedupe"))
        Files.writeString(trash.resolve("a.jpg"), name)
        return library
    }

    private fun launch(output: Path) =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore()).also {
            it.settingsState.chooseOutput(output)
            it.settingsState.addInput(Files.createDirectories(root.resolve("input")))
        }

    private fun ComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.settingsControls() = listOf(
        onNodeWithText("Change"),
        onNodeWithText("Add folder"),
        onNodeWithContentDescription("Remove folder"),
        onNode(isToggleable()),
    )

    @Test
    fun `no setting can be changed while a job runs, and all can once it is over`() = runComposeUiTest {
        val state = launch(library("a"))
        setContent { OspreyApp(state) }
        openFromSidebar(SETTINGS_LABEL)
        settingsControls().forEach { it.assertIsEnabled() }
        onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertDoesNotExist()

        state.jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        waitForIdle()

        onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertExists()
        settingsControls().forEach { it.assertIsNotEnabled() }

        release.countDown()
        runBlocking {
            withTimeout(WAIT_MS) {
                state.jobs.entries.first { entries -> entries.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()

        onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertDoesNotExist()
        settingsControls().forEach { it.assertIsEnabled() }
    }

    @Test
    fun `a file ticked in one library is not ticked in the next`() = runComposeUiTest {
        val state = launch(library("a"))
        val other = library("b")
        setContent { OspreyApp(state) }
        openFromSidebar(TRASH_LABEL)
        click("Select all in this tab")
        onNodeWithText("1 selected").assertExists()

        openFromSidebar(SETTINGS_LABEL)
        state.settingsState.chooseOutput(other)
        waitForIdle()
        openFromSidebar(TRASH_LABEL)

        onNodeWithText("Nothing selected").assertExists()
        onNodeWithText("Delete").assertIsNotEnabled()
    }
}
