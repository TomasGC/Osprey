package app.osprey.desktop.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.osprey.controllers.ActionTab
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.text.english
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val MANY_QUEUED = 12

/**
 * The sidebar with the job strip under it (#175): History, Settings and the Trash stay on screen and open their screens
 * while jobs are shown, in the window the app opens with and in the tests' window, the sidebar open or collapsed; the
 * actions above them scroll instead.
 */
@OptIn(ExperimentalTestApi::class)
class SidebarReachTest : TimedTest() {

    private lateinit var library: Path
    private val release = CountDownLatch(1)

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-sidebar-reach")
        Files.createDirectories(library.resolve("2021"))
    }

    @After
    fun tearDown() {
        release.countDown()
        library.toFile().deleteRecursively()
    }

    private fun state(): AppState {
        val state = AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
        state.openLibrary(library)
        state.selectedYear = "2021"
        return state
    }

    private fun shown(window: Size, state: AppState, collapsed: Boolean = false, check: ComposeUiTest.() -> Unit) =
        inWindow(window) {
            state.sidebarCollapsed = collapsed
            setContent { OspreyApp(state) }
            waitForIdle()
            check()
        }

    @Test
    fun `the default window keeps History, Settings and Trash reachable with jobs shown`() {
        val state = state().withJobs(release)
        shown(DEFAULT_WINDOW, state) { assertBottomOfSidebarWorks(state) }
    }

    @Test
    fun `the tests' window keeps History, Settings and Trash reachable with jobs shown`() {
        val state = state().withJobs(release)
        shown(TEST_WINDOW, state) { assertBottomOfSidebarWorks(state) }
    }

    @Test
    fun `a collapsed sidebar in the default window keeps History, Settings and Trash reachable with jobs shown`() {
        val state = state().withJobs(release)
        shown(DEFAULT_WINDOW, state, collapsed = true) { assertBottomOfSidebarWorks(state) }
    }

    @Test
    fun `more jobs than the window can list keep History, Settings and Trash reachable`() {
        val state = state().withJobs(release, queued = MANY_QUEUED)
        shown(DEFAULT_WINDOW, state) {
            assertStripWithinItsShare()
            assertBottomOfSidebarWorks(state)
        }
    }

    @Test
    fun `the last action scrolls into view and opens in the default window with jobs shown`() {
        val state = state().withJobs(release, queued = MANY_QUEUED)
        val last = ActionTab.entries.last()
        shown(DEFAULT_WINDOW, state) {
            onNodeWithText(last.title.english()).performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()

            assertEquals(last, state.selectedTab)
        }
    }

    @Test
    fun `a sidebar whose actions do not fit shows a scrollbar`() {
        val state = state().withJobs(release, queued = MANY_QUEUED)
        shown(DEFAULT_WINDOW, state) {
            onNodeWithTag(SIDEBAR_SCROLLBAR_TAG).assertIsDisplayed()
        }
    }

    @Test
    fun `the year picker scrolls back into view after scrolling to the last action`() {
        val state = state().withJobs(release, queued = MANY_QUEUED)
        shown(DEFAULT_WINDOW, state) {
            onNodeWithText(ActionTab.entries.last().title.english()).performScrollTo()
            onNodeWithText("2021").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `a collapsed sidebar without jobs keeps History, Settings and Trash reachable`() {
        val state = state()
        shown(TEST_WINDOW, state, collapsed = true) { assertBottomOfSidebarWorks(state) }
    }

    @Test
    fun `a collapsed sidebar in the smallest window keeps the bottom icons reachable with a full job strip`() {
        val state = state().withJobs(release, queued = MANY_QUEUED)
        shown(MINIMUM_WINDOW, state, collapsed = true) {
            assertStripWithinItsShare()
            assertBottomOfSidebarWorks(state)
        }
    }

    @Test
    fun `without jobs the whole sidebar is on screen in the tests' window`() {
        val state = state()
        shown(TEST_WINDOW, state) {
            onNodeWithText("2021").assertIsDisplayed()
            ActionTab.entries.forEach { onNodeWithText(it.title.english()).assertIsDisplayed() }
            onNodeWithTag(SIDEBAR_SCROLLBAR_TAG).assertDoesNotExist()
            assertBottomOfSidebarWorks(state)
        }
    }
}
