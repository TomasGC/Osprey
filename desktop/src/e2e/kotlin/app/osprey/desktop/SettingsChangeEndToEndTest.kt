package app.osprey.desktop

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.openFromSidebar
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
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 10_000L

/** The real app on a real settings file, around a change of output folder and a restart (#172). */
@OptIn(ExperimentalTestApi::class)
class SettingsChangeEndToEndTest : TimedTest() {

    private lateinit var root: Path
    private val first get() = root.resolve("first")
    private val second get() = root.resolve("second")
    private val release = CountDownLatch(1)

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-e2e-settings")
        listOf(first, second).forEach { library ->
            val trash = Files.createDirectories(library.resolve("Trash/2021/Dedupe"))
            Files.writeString(trash.resolve("${library.fileName}.jpg"), "x")
        }
        val config = JSONObject().put("output_path", first.toString()).put("input_folders", JSONArray())
        Files.writeString(root.resolve("config.json"), config.toString())
        System.setProperty("osprey.config.path", root.resolve("config.json").toString())
    }

    @After
    fun tearDown() {
        release.countDown()
        System.clearProperty("osprey.config.path")
        root.toFile().deleteRecursively()
    }

    private fun savedOutput() = DesktopSettingsStore().load().output?.reference

    private fun ComposeUiTest.launch(): AppState {
        val state = desktopAppState()
        state.start()
        setContent { OspreyApp(state) }
        return state
    }

    private fun ComposeUiTest.assertTrashShows(name: String) = waitUntil(timeoutMillis = WAIT_MS) {
        onAllNodesWithText(name, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `a new output folder is shown by the Trash, saved, and opened by the next launch`() = runComposeUiTest {
        val state = launch()
        openFromSidebar(TRASH_LABEL)
        assertTrashShows("first.jpg")
        openFromSidebar(SETTINGS_LABEL)

        state.settingsState.chooseOutput(second)
        openFromSidebar(TRASH_LABEL)

        assertTrashShows("second.jpg")
        onNodeWithText("first.jpg", substring = true).assertDoesNotExist()
        assertEquals(second.toString(), savedOutput())
        assertEquals(second, desktopAppState().also { it.start() }.libraryPath)
    }

    @Test
    fun `during a job the saved settings stay, and the next launch opens the same folder`() = runComposeUiTest {
        val state = launch()
        openFromSidebar(SETTINGS_LABEL)
        state.jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        waitForIdle()
        onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertExists()

        state.settingsState.chooseOutput(second)

        assertEquals(first.toString(), savedOutput())
        assertEquals(first, desktopAppState().also { it.start() }.libraryPath)
        release.countDown()
        runBlocking {
            withTimeout(WAIT_MS) {
                state.jobs.entries.first { entries -> entries.all { it.state is JobState.Finished } }
            }
        }
    }
}
