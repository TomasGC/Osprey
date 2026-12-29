package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.FINISHED_KEPT
import app.osprey.jobs.JOB_STRIP_MAX_SHARE
import app.osprey.jobs.JOB_STRIP_TAG
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import app.osprey.text.Message
import app.osprey.text.english
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT_MS = 10_000L
private const val QUEUED = 20

/**
 * The job strip in the real app shell over the core fakes (#175): never taller than its share of the screen, so the
 * screen above it stays on view; it scrolls, every job can be reached and stopped, and a job that starts running is
 * scrolled into view. The drawer's History, Settings and Trash open their screens with the strip full.
 */
@RunWith(AndroidJUnit4::class)
class JobStripInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val release = CountDownLatch(1)
    private val next = CountDownLatch(1)
    private val fs = FakeFileSystemRepository()
    private val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private val state = AndroidAppState(fs, FakeMediaMetadataReader(), settings, jobs, { null }, {},
        systemLanguage = Language.ENGLISH)

    @After
    fun tearDown() {
        release.countDown()
        next.countDown()
    }

    /** Five finished jobs, one held running, then [queued] waiting, and the app shown. */
    private fun show(queued: Int, then: (() -> Unit)? = null) {
        fs.addFolder(fs.root, "2021")
        state.openLibrary(fs.root)
        repeat(FINISHED_KEPT) { jobs.enqueue(Message.Text("Finished $it"), writes = false) { JobOutcome("done") } }
        jobs.enqueue(Message.Text("Held")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("held")
        }
        then?.invoke()
        repeat(queued) { jobs.enqueue(Message.Text("Queued $it"), writes = false) { JobOutcome("done") } }
        composeRule.waitUntil(WAIT_MS) {
            jobs.entries.value.any { it.name.english() == "Held" && it.state is JobState.Running }
        }
        composeRule.setContent { OspreyApp(state) }
        composeRule.waitForIdle()
    }

    private fun height(bounds: DpRect) = bounds.bottom - bounds.top

    @Test
    fun aStripWithMoreJobsThanItsShareStaysWithinItAndLeavesTheScreenAboveOnView() {
        show(QUEUED)

        val screen = height(composeRule.onRoot().getBoundsInRoot())
        val strip = height(composeRule.onNodeWithTag(JOB_STRIP_TAG).getBoundsInRoot())
        assertTrue("strip $strip of a $screen screen", strip <= screen * JOB_STRIP_MAX_SHARE)
        composeRule.onNodeWithText("Scan").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(MENU_LABEL).assertIsDisplayed()
    }

    @Test
    fun aJobRunningBehindFinishedOnesIsScrolledIntoViewWithItsStop() {
        show(QUEUED)

        composeRule.onNodeWithText("Held", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Stop").onFirst().assertIsDisplayed()
    }

    @Test
    fun theNextJobIsScrolledIntoViewWhenItStarts() {
        show(queued = 0) {
            jobs.enqueue(Message.Text("Next")) {
                next.await(WAIT_MS, TimeUnit.MILLISECONDS)
                JobOutcome("next")
            }
        }

        release.countDown()
        composeRule.waitUntil(WAIT_MS) {
            jobs.entries.value.any { it.name.english() == "Next" && it.state is JobState.Running }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Next", substring = true).assertIsDisplayed()
    }

    @Test
    fun theLastJobOfALongStripScrollsIntoViewAndCanBeStopped() {
        show(QUEUED)
        val last = "Queued ${QUEUED - 1}"

        composeRule.onNode(hasText(last, substring = true)).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Stop").onLast().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertTrue(jobs.entries.value.none { it.name.english() == last })
        assertEquals(FINISHED_KEPT + 1 + QUEUED - 1, jobs.entries.value.size)
    }

    @Test
    fun withAFullStripTheDrawerStillOpensHistorySettingsAndTrash() {
        show(QUEUED)
        val screens = listOf(
            HISTORY_LABEL to { state.showsHistory },
            TRASH_LABEL to { state.showsTrash },
            SETTINGS_LABEL to { state.settingsState.showing },
        )

        screens.forEach { (label, isOpen) ->
            composeRule.onNodeWithContentDescription(MENU_LABEL).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription(label).performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            assertTrue("$label opens its screen", isOpen())
        }
    }
}
