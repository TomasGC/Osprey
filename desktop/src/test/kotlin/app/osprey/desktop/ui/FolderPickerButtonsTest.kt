package app.osprey.desktop.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.controllers.HeldDispatcher
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.text.Message
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val OUTPUT_TITLE = "Choose the output media folder"
private const val INPUT_TITLE = "Choose a folder with photos and videos"

/**
 * The Settings buttons and the folder they get from the picker, which the test answers: this runs on a headless
 * machine too. The real dialog is driven in `FolderPickerEndToEndTest` (#172).
 */
@OptIn(ExperimentalTestApi::class)
class FolderPickerButtonsTest : TimedTest() {

    private lateinit var root: Path
    private val first get() = root.resolve("first")
    private val second get() = root.resolve("second")
    private val asked = mutableListOf<String>()
    private val startedAt = mutableListOf<Path?>()
    private var answer: Path? = null
    private var whilePickerOpen: () -> Unit = {}

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-picker-buttons")
        listOf(first, second).forEach { Files.createDirectories(it) }
    }

    @After
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    private val jobs = JobQueue(CoroutineScope(HeldDispatcher()))

    private fun ComposeUiTest.openSettings(): AppState {
        val state = AppState(
            DesktopFileSystemRepository(),
            DesktopMediaMetadataReader(),
            FakeSettingsStore(),
            jobs = jobs,
            folderPicker = { title, startAt ->
                asked += title
                startedAt += startAt
                whilePickerOpen()
                answer
            },
        )
        state.settingsState.chooseOutput(first)
        setContent { OspreyApp(state) }
        openFromSidebar(SETTINGS_LABEL)
        return state
    }

    private fun ComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun AppState.inputs() = settingsState.settings.inputs.map { it.folder.reference }

    @Test
    fun `Change asks for the output folder and takes it`() = runComposeUiTest {
        val state = openSettings()
        answer = second

        click("Change")

        assertEquals(listOf(OUTPUT_TITLE), asked)
        assertEquals(second, state.libraryPath)
    }

    @Test
    fun `Add folder asks for an input folder and adds it`() = runComposeUiTest {
        val state = openSettings()
        answer = second

        click("Add folder")

        assertEquals(listOf(INPUT_TITLE), asked)
        assertEquals(listOf(second.toString()), state.inputs())
    }

    @Test
    fun `a cancelled picker changes nothing`() = runComposeUiTest {
        val state = openSettings()

        click("Change")
        click("Add folder")

        assertEquals(2, asked.size)
        assertEquals(first, state.libraryPath)
        assertEquals(emptyList<String>(), state.inputs())
    }

    @Test
    fun `during a job neither button opens the picker`() = runComposeUiTest {
        openSettings()
        jobs.enqueue(Message.Text("Probe")) { JobOutcome("done") }
        waitForIdle()

        click("Change")
        click("Add folder")

        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `a job that starts while the picker is open makes its answer refused`() = runComposeUiTest {
        val state = openSettings()
        answer = second
        whilePickerOpen = { jobs.enqueue(Message.Text("Probe")) { JobOutcome("done") } }

        click("Change")

        assertEquals(listOf(OUTPUT_TITLE), asked)
        assertEquals(first, state.libraryPath)
    }

    @Test
    fun `Change opens at the output folder`() = runComposeUiTest {
        openSettings()

        click("Change")

        assertEquals(listOf(first), startedAt)
    }

    @Test
    fun `Add folder opens at the output folder, then at the last added input`() = runComposeUiTest {
        openSettings()
        answer = second

        click("Add folder")
        click("Add folder")

        assertEquals(listOf(first, second), startedAt)
    }

    @Test
    fun `a start folder that is gone is not asked for`() = runComposeUiTest {
        openSettings()
        answer = second
        click("Add folder")
        answer = null

        Files.delete(second)
        click("Add folder")
        Files.delete(first)
        click("Change")
        click("Add folder")

        assertEquals(listOf(first, first, null, null), startedAt)
    }
}
