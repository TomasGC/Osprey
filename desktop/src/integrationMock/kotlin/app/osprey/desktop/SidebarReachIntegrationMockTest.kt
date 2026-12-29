package app.osprey.desktop

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.osprey.controllers.ActionTab
import app.osprey.controllers.HeldDispatcher
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.DEFAULT_WINDOW
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.assertBottomOfSidebarWorks
import app.osprey.desktop.ui.assertStripWithinItsShare
import app.osprey.desktop.ui.inWindow
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.FINISHED_KEPT
import app.osprey.jobs.FINISHED_KEPT
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.text.english
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test


/**
 * The job strip and the sidebar with the jobs the app really queues (#175): every action's scan and a Trash restore,
 * asked for through the real controllers on real folders, over a queue that runs nothing until told to. Whatever the
 * strip holds, History, Settings and the Trash stay reachable in the window the app opens with.
 */
@OptIn(ExperimentalTestApi::class)
class SidebarReachIntegrationMockTest : TimedTest() {

    private val temp = Files.createTempDirectory("osprey-sidebar-reach-mock")
    private val library = temp.resolve("library")
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val state =
        AppState(DesktopFileSystemRepository(), FakeMediaMetadataReader(), FakeSettingsStore(), history, jobs)

    @Before
    fun setUp() {
        Files.writeString(Files.createDirectories(library.resolve("2019/sub")).resolve("IMG_001.jpg"), "photo")
        state.settingsState.chooseOutput(library)
        state.selectedYear = "2019"
    }

    @After
    fun tearDown() {
        temp.toFile().deleteRecursively()
    }

    private var binned = 0

    /** Every scan the sidebar's actions start, and a Trash restore of a file put in the Trash for it: one job each. */
    private fun askForEveryJob(): Int {
        val bin = Files.createDirectories(library.resolve("Trash/2019/Dedupe"))
        Files.writeString(bin.resolve("IMG_10${binned++}.jpg"), "bin")
        val year = PathHandle(library.resolve("2019"))
        val root = PathHandle(library)
        val asks = listOf(
            { state.flatten.onScan(year) },
            { state.rename.onScan(year) },
            { state.dedupe.onScan(year) },
            { state.dates.onScan(year) },
            { state.standardize.onScan(year) },
            { state.visual.onScan(year) },
            { state.reorg.onScan(root) },
            {
                state.trash.refresh(root)
                state.trash.toggleTab()
                state.trash.restore(root)
            },
        )
        asks.forEach { it() }
        return asks.size
    }

    private fun ComposeUiTest.showApp() {
        setContent { OspreyApp(state) }
        waitForIdle()
    }

    @Test
    fun `with every kind of job waiting behind finished ones, History, Settings and Trash stay reachable`() =
        inWindow(DEFAULT_WINDOW) {
            askForEveryJob()
            dispatcher.runAll()
            val waiting = askForEveryJob()
            assertEquals(FINISHED_KEPT + waiting, jobs.entries.value.size)

            showApp()

            assertStripWithinItsShare()
            assertBottomOfSidebarWorks(state)
        }

    @Test
    fun `once the waiting jobs are over the strip still leaves History, Settings and Trash reachable`() =
        inWindow(DEFAULT_WINDOW) {
            askForEveryJob()
            showApp()

            dispatcher.runAll()
            waitForIdle()

            assertEquals(FINISHED_KEPT, jobs.entries.value.count { it.state is JobState.Finished })
            assertStripWithinItsShare()
            assertBottomOfSidebarWorks(state)
        }

    @Test
    fun `the last action is reached by scrolling past a full strip and its scan is queued`() =
        inWindow(DEFAULT_WINDOW) {
            askForEveryJob()
            dispatcher.runAll()
            showApp()
            val last = ActionTab.entries.last()

            onNodeWithText(last.title.english()).performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText("Scan").assertIsDisplayed().performClick()
            waitForIdle()

            assertEquals(last, state.selectedTab)
            assertEquals(FINISHED_KEPT + 1, jobs.entries.value.size)
            assertEquals(JobState.Queued, jobs.entries.value.last().state)
        }
}
