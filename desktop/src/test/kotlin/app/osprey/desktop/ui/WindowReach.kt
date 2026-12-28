package app.osprey.desktop.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import app.osprey.desktop.AppState
import app.osprey.jobs.FINISHED_KEPT
import app.osprey.jobs.JOB_STRIP_MAX_SHARE
import app.osprey.jobs.JOB_STRIP_TAG
import app.osprey.jobs.JobEntry
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.text.Message
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

private const val WAIT_MS = 10_000L

/** The sidebar's own menu button, always whole at its top: what a whole button is compared with. */

/** The window the tests have run in since #11. */
val TEST_WINDOW = Size(1024f, 768f)

/** The window the app opens with ([DEFAULT_WINDOW_SIZE]), title bar included, so a little more than it really shows. */
val DEFAULT_WINDOW = Size(DEFAULT_WINDOW_SIZE.width.value, DEFAULT_WINDOW_SIZE.height.value)

/** The smallest window a person can make ([MINIMUM_WINDOW_SIZE]). */
val MINIMUM_WINDOW = Size(MINIMUM_WINDOW_SIZE.width.value, MINIMUM_WINDOW_SIZE.height.value)

/** Runs [test] in a window of [window] pixels at one pixel per dp, so a size reads the same in dp and in pixels. */
@OptIn(ExperimentalTestApi::class)
fun inWindow(window: Size, test: ComposeUiTest.() -> Unit) =
    runSkikoComposeUiTest(size = window, density = Density(1f)) { test() }

/** Waits until the queue's entries match [ready]. */
fun JobQueue.awaitEntries(ready: (List<JobEntry>) -> Boolean) = runBlocking {
    withTimeout(WAIT_MS) { entries.first(ready) }
}

/** The name of the job [withJobs] holds running. */
const val HELD_JOB = "Held"

/**
 * [finished] jobs over, then [HELD_JOB] running until [release] (or [WAIT_MS]), then [queued] waiting behind it: the
 * strip as tall as work makes it. Returns once the queue shows exactly that.
 */
fun AppState.withJobs(release: CountDownLatch, finished: Int = FINISHED_KEPT, queued: Int = 0): AppState {
    repeat(finished) { jobs.enqueue(Message.Text("Finished $it"), writes = false) { JobOutcome("done") } }
    jobs.enqueue(Message.Text(HELD_JOB)) {
        release.await(WAIT_MS, TimeUnit.MILLISECONDS)
        JobOutcome("held")
    }
    repeat(queued) { jobs.enqueue(Message.Text("Queued $it"), writes = false) { JobOutcome("done") } }
    jobs.awaitEntries { entries ->
        entries.count { it.state is JobState.Finished } == finished && entries.any { it.state is JobState.Running }
    }
    return this
}

/**
 * Clicks History, Settings or the Trash in the sidebar by the name a screen reader hears ([HISTORY_LABEL],
 * [SETTINGS_LABEL], [TRASH_LABEL]): the icons carry no text of their own (#175).
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.openFromSidebar(label: String) {
    onNodeWithContentDescription(label).performClick()
    waitForIdle()
}

/** The height on screen of the menu button, or of the sidebar button a screen reader hears as [name]. */
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.heightOf(name: String): Float {
    return onNodeWithContentDescription(name).getBoundsInRoot().let { (it.bottom - it.top).value }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.clickShown(label: String) {
    onNodeWithContentDescription(label).assertIsDisplayed()
    assertEquals("$label is whole", heightOf(MENU_LABEL), heightOf(label), 0f)
    openFromSidebar(label)
}

/** History, the Trash and Settings, at the bottom of the sidebar, are on screen and open their own screen (#175). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertBottomOfSidebarWorks(state: AppState) {
    clickShown(HISTORY_LABEL)
    assertTrue("the History opens", state.showsHistory)
    clickShown(TRASH_LABEL)
    assertTrue("the Trash opens", state.showsTrash)
    clickShown(SETTINGS_LABEL)
    assertTrue("Settings opens", state.settingsState.showing)
}

/** The job strip takes at most [JOB_STRIP_MAX_SHARE] of the window's height (#175). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertStripWithinItsShare() {
    val window = onRoot().getBoundsInRoot().let { it.bottom - it.top }
    val strip = onNodeWithTag(JOB_STRIP_TAG).getBoundsInRoot().let { it.bottom - it.top }
    assertTrue("strip $strip of a $window window", strip <= window * JOB_STRIP_MAX_SHARE)
}
