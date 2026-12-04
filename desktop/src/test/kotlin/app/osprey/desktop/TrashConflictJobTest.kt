package app.osprey.desktop

import app.osprey.actions.trash.ConflictChoice
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RetryPlanner
import app.osprey.history.RunRecorder
import app.osprey.history.RunState
import app.osprey.jobs.JobProgress
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import java.nio.file.Files
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Runs nothing until told to, so a test can look at a job that is still waiting. */
private class HeldDispatcher : CoroutineDispatcher() {

    private val held = ArrayDeque<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        held.addLast(block)
    }

    fun runAll() {
        while (held.isNotEmpty()) held.removeFirst().run()
    }
}

/** "Do this for all" on restore conflicts runs as a job (#167), here on the real file system. */
class TrashConflictJobTest : TimedTest() {

    private val folder = Files.createTempDirectory("osprey-trash-conflict-job")
    private val root = PathHandle(folder)

    private fun conflicting(name: String) {
        Files.writeString(Files.createDirectories(folder.resolve("2019")).resolve(name), "library")
        Files.writeString(Files.createDirectories(folder.resolve("Trash/2019/Dedupe")).resolve(name), "trash")
    }

    private fun removeFromTrash(name: String) = Files.delete(folder.resolve("Trash/2019/Dedupe/$name"))

    @Before
    fun setUp() {
        watched = FaultyFileSystemRepository(DesktopFileSystemRepository())
    }

    @After
    fun tearDown() {
        folder.toFile().deleteRecursively()
    }

    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private var library = "first"
    private var changed = 0
    private lateinit var watched: FaultyFileSystemRepository
    private lateinit var controller: TrashController

    /** Two files in the Trash whose names the library holds, restored up to the question. */
    private fun askAboutTwoFiles() {
        controller = TrashController(watched, jobs, { library }) { changed++ }
        listOf("a.jpg", "b.jpg").forEach(::conflicting)
        controller.refresh(root)
        controller.toggleTab()
        controller.restore(root)
        dispatcher.runAll()
        assertEquals(2, controller.conflicts.size)
        changed = 0
    }

    private fun run() = history.runs().single { it.action == "Trash restore conflicts" }

    private fun lastJob() = jobs.entries.value.last()

    @Test
    fun `settling every conflict waits its turn as a job and moves nothing at the click`() {
        askAboutTwoFiles()
        var moves = 0
        watched.failMove = {
            moves++
            null
        }

        controller.resolveAll(root, ConflictChoice.BOTH)

        assertEquals(0, moves)
        assertEquals("Trash restore conflicts", lastJob().name)
        assertEquals(JobState.Queued, lastJob().state)
        assertTrue(lastJob().writes)
        assertTrue(controller.state.busy)
        assertTrue(controller.conflicts.isEmpty())
        dispatcher.runAll()
        assertEquals(2, moves)
        assertFalse(controller.state.busy)
        assertEquals(1, changed)
        assertTrue(controller.contents.entries.isEmpty())
    }

    @Test
    fun `the job reports each file as it comes`() {
        askAboutTwoFiles()
        val seen = mutableListOf<JobProgress>()
        watched.failMove = {
            seen += (lastJob().state as JobState.Running).progress!!
            null
        }

        controller.resolveAll(root, ConflictChoice.BOTH)
        dispatcher.runAll()

        assertEquals(listOf(0 to 2, 1 to 2), seen.map { it.done to it.total })
        assertEquals(
            setOf("Trash/2019/Dedupe/a.jpg", "Trash/2019/Dedupe/b.jpg"),
            seen.map { it.current }.toSet(),
        )
    }

    @Test
    fun `a stop ends the job between two files and the History says what was settled`() {
        askAboutTwoFiles()
        watched.failMove = {
            jobs.stop(lastJob().id)
            null
        }

        controller.resolveAll(root, ConflictChoice.BOTH)
        dispatcher.runAll()

        assertEquals(RunState.Stopped, run().state)
        assertEquals("Trash: 1 settled, 0 failed (stopped)", run().summary)
        assertEquals(listOf(FileResult.Done), run().files.map { it.result })
        assertEquals(1, controller.contents.entries.size)
        assertTrue(controller.report.any { "1 not handled, still in the Trash" in it })
        assertTrue(controller.conflicts.isEmpty())
        assertFalse(controller.state.busy)
    }

    @Test
    fun `a job stopped while it waits moves nothing and frees the screen`() {
        askAboutTwoFiles()
        var moves = 0
        watched.failMove = {
            moves++
            null
        }
        controller.resolveAll(root, ConflictChoice.BOTH)

        jobs.stop(lastJob().id)
        dispatcher.runAll()

        assertEquals(0, moves)
        assertFalse(controller.state.busy)
        assertEquals(RunState.Stopped, run().state)
    }

    @Test
    fun `keeping every library copy is recorded as skipped files`() {
        askAboutTwoFiles()

        controller.resolveAll(root, ConflictChoice.LIBRARY_COPY)
        dispatcher.runAll()

        assertEquals(RunState.Done, run().state)
        assertEquals(listOf(FileResult.Skipped, FileResult.Skipped), run().files.map { it.result })
        assertEquals(2, controller.contents.entries.size)
    }

    @Test
    fun `a run with a failed file ends Failed and is not offered a retry`() {
        askAboutTwoFiles()
        removeFromTrash("a.jpg")

        controller.resolveAll(root, ConflictChoice.BOTH)
        dispatcher.runAll()

        assertEquals(RunState.Failed, run().state)
        assertEquals("Trash: 1 settled, 1 failed", run().summary)
        assertEquals("first", run().origin?.library)
        assertFalse(RetryPlanner.canRetry(run(), "first", null))
    }

    @Test
    fun `conflicts of one library are not asked about while another is selected`() {
        askAboutTwoFiles()

        library = "second"
        controller.resolveAll(root, ConflictChoice.BOTH)
        dispatcher.runAll()

        assertTrue(controller.conflicts.isEmpty())
        assertTrue(history.runs().none { it.action == "Trash restore conflicts" })
        library = "first"
        assertEquals(2, controller.conflicts.size)
    }

    @Test
    fun `no conflict is asked about while a Trash job runs`() {
        askAboutTwoFiles()

        controller.state.busy = true

        assertTrue(controller.conflicts.isEmpty())
        controller.state.busy = false
        assertEquals(2, controller.conflicts.size)
    }

    @Test
    fun `a library file removed since the question fails Keep Trash copy for that file only`() {
        askAboutTwoFiles()
        Files.delete(folder.resolve("2019/a.jpg"))

        controller.resolveAll(root, ConflictChoice.TRASH_COPY)
        dispatcher.runAll()

        assertEquals(RunState.Failed, run().state)
        assertEquals("Trash: 1 settled, 1 failed", run().summary)
        assertTrue(Files.exists(folder.resolve("Trash/2019/Dedupe/a.jpg")))
        assertEquals("trash", Files.readString(folder.resolve("2019/b.jpg")))
    }
}
