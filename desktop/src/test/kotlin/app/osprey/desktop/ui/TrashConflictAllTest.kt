package app.osprey.desktop.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.history.RunState
import app.osprey.history.openHistory
import app.osprey.jobs.JobState
import app.osprey.navigation.TRASH_LABEL
import app.osprey.text.english
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 10_000L

/** "Do this for the 2 conflicts", ticked and clicked through the whole app, runs as a job in the History (#167). */
@OptIn(ExperimentalTestApi::class)
class TrashConflictAllTest : TimedTest() {

    private lateinit var root: Path
    private val library get() = root.resolve("library")
    private val year get() = library.resolve("2021")

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-trash-all")
        Files.createDirectories(year)
        Files.createDirectories(library.resolve("Trash/2021/Dedupe"))
        listOf("a.jpg", "b.jpg").forEach {
            Files.writeString(year.resolve(it), "library")
            Files.writeString(library.resolve("Trash/2021/Dedupe/$it"), "trashed")
        }
    }

    @After
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    private fun launch() = AppState(
        DesktopFileSystemRepository(),
        DesktopMediaMetadataReader(),
        FakeSettingsStore(),
        history = openHistory(root.resolve("history").toFile()),
    ).also { it.openLibrary(library) }

    private fun ComposeUiTest.click(state: AppState, text: String) {
        onNodeWithText(text).performClick()
        waitForJobs(state)
    }

    private fun ComposeUiTest.waitForJobs(state: AppState) {
        waitForIdle()
        runBlocking {
            withTimeout(WAIT_MS) {
                state.jobs.entries.first { entries -> entries.all { it.state is JobState.Finished } }
            }
        }
        waitForIdle()
    }

    @Test
    fun `settling every conflict from the dialog is a job with a run in the History`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }
        openFromSidebar(TRASH_LABEL)
        waitForJobs(state)
        click(state, "Select all in this tab")
        click(state, "Restore")

        onNode(isToggleable() and hasAnyAncestor(isDialog())).performClick()
        click(state, "Keep both")

        val run = state.history.runs().single { it.action.english() == "Trash restore conflicts" }
        assertEquals(RunState.Done, run.state)
        assertEquals("Trash: 2 settled, 0 failed", run.summary.english())
        assertEquals(
            setOf("restored as a__dup1.jpg", "restored as b__dup1.jpg"),
            run.files.map { it.message.english() }.toSet(),
        )
        assertEquals(4, year.toFile().list()!!.size)
        onNodeWithText("SETTLED 2, failed 0", substring = true).assertExists()
    }
}
