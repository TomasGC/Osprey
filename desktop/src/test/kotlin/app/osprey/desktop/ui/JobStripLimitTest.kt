package app.osprey.desktop.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.jobs.FINISHED_KEPT
import app.osprey.jobs.JOB_STRIP_MAX_SHARE
import app.osprey.jobs.JOB_STRIP_TAG
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobState
import app.osprey.text.Message
import app.osprey.text.english
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val QUEUED = 20
private const val HOLD_MS = 10_000L

/**
 * The job strip's height limit (#175): past [JOB_STRIP_MAX_SHARE] of the window it scrolls, so the screen above it and
 * the sidebar keep their room, and every job can still be scrolled to and stopped.
 */
@OptIn(ExperimentalTestApi::class)
class JobStripLimitTest : TimedTest() {

    private lateinit var library: Path
    private val release = CountDownLatch(1)

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-strip-limit")
        Files.createDirectories(library.resolve("2021"))
    }

    @After
    fun tearDown() {
        release.countDown()
        library.toFile().deleteRecursively()
    }

    private fun state(queued: Int, finished: Int = 0): AppState =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
            .also { it.openLibrary(library) }
            .withJobs(release, finished, queued)

    @Test
    fun `a strip with more jobs than its share stays within it and leaves the screen above on view`() {
        val state = state(QUEUED)
        inWindow(DEFAULT_WINDOW) {
            setContent { OspreyApp(state) }
            waitForIdle()

            assertStripWithinItsShare()
            onNodeWithText("Scan").assertIsDisplayed()
            onNodeWithText(HELD_JOB, substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun `the last job of a long strip scrolls into view and can be stopped`() {
        val state = state(QUEUED)
        val last = "Queued ${QUEUED - 1}"
        inWindow(DEFAULT_WINDOW) {
            setContent { OspreyApp(state) }
            waitForIdle()

            onNode(hasText(last, substring = true)).performScrollTo().assertIsDisplayed()
            onAllNodesWithText("Stop").onLast().assertIsDisplayed().performClick()
            waitForIdle()

            assertEquals(QUEUED, state.jobs.entries.value.size)
            assertTrue(state.jobs.entries.value.none { it.name.english() == last })
        }
    }

    @Test
    fun `a job running behind finished ones is scrolled into view with its Stop`() {
        val state = state(queued = 2, finished = FINISHED_KEPT)
        inWindow(DEFAULT_WINDOW) {
            setContent { OspreyApp(state) }
            waitForIdle()

            onNodeWithText(HELD_JOB, substring = true).assertIsDisplayed()
            onAllNodesWithText("Stop").onFirst().assertIsDisplayed()
        }
    }

    @Test
    fun `the next job is scrolled into view when it starts`() {
        val next = CountDownLatch(1)
        val state = state(queued = 0, finished = FINISHED_KEPT)
        state.jobs.enqueue(Message.Text("Next")) {
            next.await(HOLD_MS, TimeUnit.MILLISECONDS)
            JobOutcome("next")
        }
        inWindow(DEFAULT_WINDOW) {
            setContent { OspreyApp(state) }
            waitForIdle()

            release.countDown()
            state.jobs.awaitEntries { entries ->
                entries.any { it.name.english() == "Next" && it.state is JobState.Running }
            }
            waitForIdle()

            onNodeWithText("Next", substring = true).assertIsDisplayed()
            next.countDown()
        }
    }

    @Test
    fun `a strip taller than its share shows a scrollbar`() {
        val state = state(QUEUED)
        inWindow(DEFAULT_WINDOW) {
            setContent { OspreyApp(state) }
            waitForIdle()

            onNodeWithTag(JOB_STRIP_SCROLLBAR_TAG).assertIsDisplayed()
        }
    }

    @Test
    fun `a short strip takes only the height of its rows`() {
        val state = state(queued = 0)
        inWindow(TEST_WINDOW) {
            setContent { OspreyApp(state) }
            waitForIdle()

            val window = onRoot().getBoundsInRoot().let { it.bottom - it.top }
            val strip = onNodeWithTag(JOB_STRIP_TAG).getBoundsInRoot().let { it.bottom - it.top }
            assertTrue("strip $strip of a $window window", strip < window * JOB_STRIP_MAX_SHARE / 2)
            onNodeWithTag(JOB_STRIP_SCROLLBAR_TAG).assertDoesNotExist()
        }
    }
}
