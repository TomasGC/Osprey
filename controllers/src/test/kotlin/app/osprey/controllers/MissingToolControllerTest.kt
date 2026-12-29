package app.osprey.controllers

import app.osprey.actions.MissingTool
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
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LIBRARY = "D:/Photos"
private val BY_NAME = PlanFilter<List<String>>(names = { it }, only = { plan, names -> plan.filter { it in names } })

/** What the History keeps of the videos a scan left out for want of a tool (#194). */
class MissingToolControllerTest {

    private val history = InMemoryJobHistoryStore()
    private val jobs = immediateJobQueue(history)
    private var planned = listOf("a.jpg")
    private var missing: MissingTool? = MissingTool("ffprobe", listOf("b.mp4"))

    private val controller = SimpleActionController(
        name = Message.Text("Test"),
        jobs = jobs,
        scan = { _, _ ->
            ScanResult(planned, Message.Text("count=${planned.size}"), emptyList(), planned.size, missingTool = missing)
        },
        apply = { _, plan, control -> applyPlan(plan, control) },
        retry = RetryWiring("dedupe", { LIBRARY }, BY_NAME),
    )

    private fun applyPlan(plan: List<String>, control: JobControl): Int {
        plan.forEach { control.record(FileRecord(it, FileResult.Failed, "locked")) }
        return 0
    }

    private fun run(action: String) = history.runs().single { it.action.english() == action }

    private val skipped = FileRecord("2021/b.mp4", FileResult.Failed, "ffprobe not found")

    @Test
    fun `a scan records each video left out as failed, with the tool as the reason`() {
        controller.onScan(FakeHandle, "2021")

        val run = run("Test 2021 scan")
        assertEquals(RunState.Failed, run.state)
        assertEquals(listOf(skipped), run.files)
        assertTrue("the other files can still be applied", controller.state.applyEnabled)
    }

    @Test
    fun `a video still waiting for the tool on retry is recorded as such, not as gone`() {
        missing = null
        planned = listOf("b.mp4")
        controller.onScan(FakeHandle, "2021")
        controller.onApply(FakeHandle, "2021")
        val failed = run("Test 2021 apply")
        planned = emptyList()
        missing = MissingTool("ffprobe", listOf("b.mp4", "c.mp4"))

        controller.onRetry(FakeHandle, failed, "2021")

        assertEquals(listOf(skipped), run("Test 2021 retry").files)
    }
}
