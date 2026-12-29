package app.osprey.jobs

import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.JobHistoryStore
import app.osprey.history.RunOrigin
import app.osprey.history.RunRecord
import app.osprey.history.RunRecorder
import app.osprey.history.RunState
import app.osprey.text.Message
import app.osprey.text.assertEquals
import app.osprey.text.english
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WAIT_MS = 5_000L
private val T0: Instant = Instant.parse("2026-11-02T10:00:00Z")

class JobQueueHistoryTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val history = InMemoryJobHistoryStore()
    private var tick = 0L
    private val queue = JobQueue(scope, RunRecorder(history) { T0.plusSeconds(tick++) })

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun await(handle: JobHandle): JobOutcome = runBlocking { withTimeout(WAIT_MS) { handle.await() } }

    private fun only(): RunRecord = history.runs().single()

    @Test
    fun `a job is recorded queued, started and ended with its summary`() {
        await(queue.enqueue(Message.Text("Reorg")) { JobOutcome("Reorg: 1 done") })

        val run = only()
        assertEquals("Reorg", run.action)
        assertEquals(RunState.Done, run.state)
        assertEquals("Reorg: 1 done", run.summary)
        assertEquals(T0, run.queuedAt)
        assertEquals(T0.plusSeconds(1), run.startedAt)
        assertEquals(T0.plusSeconds(2), run.endedAt)
    }

    @Test
    fun `a job queued with an origin is recorded with it`() {
        val origin = RunOrigin("standardize", "D:/Photos", "2021")

        await(queue.enqueue(Message.Text("Standardize apply"), origin = origin) { JobOutcome("done") })

        assertEquals(origin, only().origin)
    }

    @Test
    fun `a job queued without an origin is recorded with none`() {
        await(queue.enqueue(Message.Text("Reorg")) { JobOutcome("done") })

        assertNull(only().origin)
    }

    @Test
    fun `the run ends in the history before the job shows as finished`() {
        lateinit var watched: JobQueue
        var shownAtEnd: JobState? = null
        val watching = object : JobHistoryStore by history {
            override fun finish(id: Long, state: RunState, summary: Message, at: Instant) {
                shownAtEnd = watched.entries.value.single().state
                history.finish(id, state, summary, at)
            }
        }
        watched = JobQueue(scope, RunRecorder(watching) { T0 })

        await(watched.enqueue(Message.Text("Reorg")) { JobOutcome("Reorg: done") })

        assertTrue(shownAtEnd is JobState.Running)
    }

    @Test
    fun `a job with failed files is a failed run`() {
        await(queue.enqueue(Message.Text("Dates")) { JobOutcome("Dates: 1 done, 1 failed", failures = 1) })

        assertEquals(RunState.Failed, only().state)
    }

    @Test
    fun `a stopped job is a stopped run`() {
        await(queue.enqueue(Message.Text("Dates")) { JobOutcome("Dates: stopped", stopped = true) })

        assertEquals(RunState.Stopped, only().state)
    }

    @Test
    fun `a job that throws is a failed run with its message`() {
        await(queue.enqueue(Message.Text("Rename")) { error("boom") })

        val run = only()
        assertEquals(RunState.Failed, run.state)
        assertEquals("Rename failed: boom", run.summary)
    }

    @Test
    fun `a job that throws does not stop the next one, and each has its own run in the order they were queued`() {
        val failing = queue.enqueue(Message.Text("Rename")) { error("boom") }
        val next = queue.enqueue(Message.Text("Flatten")) { JobOutcome("Flatten done") }

        await(failing)
        await(next)

        assertEquals(
            listOf("Rename" to RunState.Failed, "Flatten" to RunState.Done),
            history.runs().sortedBy { it.id }.map { it.action.english() to it.state },
        )
    }

    @Test
    fun `a job removed before it started is a stopped run that never started`() {
        val gate = CountDownLatch(1)
        val first = queue.enqueue(Message.Text("Long")) {
            gate.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("Long: done")
        }
        val second = queue.enqueue(Message.Text("Waiting")) { JobOutcome("never") }

        second.stop()
        gate.countDown()
        await(second)
        await(first)

        val run = history.runs().first { it.action.english() == "Waiting" }
        assertEquals(RunState.Stopped, run.state)
        assertEquals("Waiting: stopped before it started", run.summary.english())
        assertNull(run.startedAt)
        assertNotNull(run.endedAt)
    }

    @Test
    fun `the files a job records are kept in order`() {
        val a = FileRecord("a.jpg", FileResult.Done)
        val b = FileRecord("b.jpg", FileResult.Failed, "locked")

        await(
            queue.enqueue(Message.Text("Rename")) { control ->
                control.record(a)
                control.record(b)
                JobOutcome("Rename: 1")
            },
        )

        assertEquals(listOf(a, b), only().files)
    }

    @Test
    fun `the lines of the outcome become the log of the run`() {
        val lines = listOf(Message.Text("SET a"), Message.Text("SET b"))
        await(queue.enqueue(Message.Text("Dates scan")) { JobOutcome("Dates scan: 2", lines = lines) })

        assertEquals(listOf(Message.Text("SET a"), Message.Text("SET b")), only().log)
    }

    @Test
    fun `a history that cannot write never ends the queue`() {
        val broken = object : JobHistoryStore by InMemoryJobHistoryStore() {
            override fun begin(action: Message, at: Instant, origin: RunOrigin?): Long = error("disk full")

            override fun start(id: Long, at: Instant) = error("disk full")

            override fun appendFile(id: Long, record: FileRecord) = error("disk full")

            override fun finish(id: Long, state: RunState, summary: Message, at: Instant) = error("disk full")
        }
        val brokenQueue = JobQueue(scope, RunRecorder(broken))

        val outcome = await(
            brokenQueue.enqueue(Message.Text("Reorg")) { control ->
                control.record(FileRecord("a", FileResult.Done))
                JobOutcome("Reorg: 1 done")
            },
        )

        assertEquals("Reorg: 1 done", outcome.summary)
        assertEquals("Next: ok", await(brokenQueue.enqueue(Message.Text("Next")) { JobOutcome("Next: ok") }).summary)
    }

    @Test
    fun `a history failing only on a later write still lets the job end`() {
        val failing = object : JobHistoryStore by InMemoryJobHistoryStore() {
            override fun appendLog(id: Long, line: Message) = error("disk full")
        }
        val failingQueue = JobQueue(scope, RunRecorder(failing))

        val lines = listOf(Message.Text("x"))
        val outcome = await(failingQueue.enqueue(Message.Text("Scan")) { JobOutcome("Scan: 1", lines = lines) })

        assertEquals("Scan: 1", outcome.summary)
        assertEquals(RunState.Done, failing.runs().single().state)
    }

    @Test
    fun `a job sees how many of the files it recorded failed`() {
        var seen = -1
        await(
            queue.enqueue(Message.Text("Rename")) { control ->
                control.record(FileRecord("a", FileResult.Done))
                control.record(FileRecord("b", FileResult.Failed, "locked"))
                seen = control.failedFiles
                JobOutcome("Rename: 1 done, 1 failed", failures = seen)
            },
        )

        assertEquals(1, seen)
    }
}
