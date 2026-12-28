package app.osprey.controllers

import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.PlanFilter
import app.osprey.history.RunState
import app.osprey.jobs.JobControl
import app.osprey.text.Message
import app.osprey.text.assertEquals
import app.osprey.text.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LIBRARY = "D:/Photos"
private val BY_NAME = PlanFilter<List<String>>(names = { it }, only = { plan, names -> plan.filter { it in names } })

/** What the History keeps of the files a scan could not read (#192). */
class UnreadableScanControllerTest {

    private val history = InMemoryJobHistoryStore()
    private val jobs = immediateJobQueue(history)
    private var planned = listOf("a.jpg")
    private var unreadable = listOf("b.jpg")
    private var stopDuringScan = false

    private val controller = SimpleActionController(
        name = Message.Text("Test"),
        jobs = jobs,
        scan = { _, _ ->
            if (stopDuringScan) jobs.entries.value.single().let { jobs.stop(it.id) }
            ScanResult(planned, Message.Text("count=${planned.size}"), emptyList(), planned.size, unreadable)
        },
        apply = { _, plan, control -> applyPlan(plan, control) },
        retry = RetryWiring("dedupe", { LIBRARY }, BY_NAME),
    )

    private fun applyPlan(plan: List<String>, control: JobControl): Int {
        plan.forEach { control.record(FileRecord(it, FileResult.Failed, "locked")) }
        return 0
    }

    private fun run(action: String) = history.runs().single { it.action.english() == action }

    @Test
    fun `a scan records each unreadable file as failed under its year`() {
        controller.onScan(FakeHandle, "2021")

        val run = run("Test 2021 scan")
        assertEquals(RunState.Failed, run.state)
        assertEquals(listOf(FileRecord("2021/b.jpg", FileResult.Failed, "could not be read")), run.files)
        assertTrue("the readable files can still be applied", controller.state.applyEnabled)
    }

    @Test
    fun `with every file unreadable apply stays off`() {
        planned = emptyList()

        controller.onScan(FakeHandle, "2021")

        assertEquals(RunState.Failed, run("Test 2021 scan").state)
        assertFalse(controller.state.applyEnabled)
    }

    @Test
    fun `a stopped scan records nothing`() {
        stopDuringScan = true

        controller.onScan(FakeHandle, "2021")

        assertEquals(emptyList<FileRecord>(), run("Test 2021 scan").files)
    }

    @Test
    fun `a file that is still unreadable on retry is recorded as such, not as gone`() {
        unreadable = emptyList()
        planned = listOf("b.jpg")
        controller.onScan(FakeHandle, "2021")
        controller.onApply(FakeHandle, "2021")
        val failed = run("Test 2021 apply")
        planned = emptyList()
        unreadable = listOf("b.jpg", "c.jpg")

        controller.onRetry(FakeHandle, failed, "2021")

        val retry = run("Test 2021 retry")
        assertEquals(listOf(FileRecord("2021/b.jpg", FileResult.Failed, "could not be read")), retry.files)
        assertEquals(RunState.Failed, retry.state)
    }
}
