package app.osprey.controllers

import app.osprey.filesystem.FileHandle
import app.osprey.history.RetryPlanner
import app.osprey.history.RunOrigin
import app.osprey.history.RunRecord
import app.osprey.jobs.JobControl
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.jobs.appliedSuffix
import app.osprey.jobs.applyOutcome
import app.osprey.jobs.recordNotRead
import app.osprey.jobs.recordRetryGaps
import app.osprey.jobs.retryCounts
import app.osprey.jobs.scopedName
import app.osprey.jobs.underFolder
import app.osprey.text.Message

/**
 * Scan-then-apply bookkeeping shared by the simple actions: queue [scan] as a job, cache its plan, and
 * consume that exact cached plan on [onApply] as another job -- never re-scanning. Only this UI-side bookkeeping
 * is shared; the actions' own planners stay fully separate (what each needs to plan/describe/apply isn't uniform).
 *
 * Both run as jobs of [jobs] under [name], so they show progress, can be stopped and wait their turn. The result
 * is written to [state] by the job itself, so it lands even if the screen it was started from is gone.
 */
class SimpleActionController<Plan>(
    private val name: Message,
    private val jobs: JobQueue,
    private val scan: (FileHandle, JobControl) -> ScanResult<Plan>,
    private val apply: (FileHandle, Plan, JobControl) -> Int,
    private val retry: RetryWiring<Plan>? = null,
) {
    val state = ActionUiState()
    private var cachedPlan: Plan? = null

    /** Drops the scan, as the year or library it was made on is no longer the one selected (#174). */
    fun forget() {
        cachedPlan = null
        state.clear()
    }

    fun onScan(yearDir: FileHandle, scope: String? = null) {
        if (!state.claim()) return
        val label = scopedName(name, scope)
        state.appliedSuffix = Message.Text("")
        jobs.enqueue(Message.of("job.scan", label), onDone = { state.busy = false }, writes = false) { control ->
            val result = scan(yearDir, control)
            if (control.shouldStop()) {
                cachedPlan = null
                state.summary = Message.of("scan.stopped")
                state.lines = emptyList()
                state.applyEnabled = false
                JobOutcome(Message.of("job.scan.stopped", label), stopped = true)
            } else {
                cachedPlan = result.plan
                state.lines = result.lines
                state.summary = result.summary
                state.applyEnabled = result.count > 0
                val notRead = control.underFolder(scope).recordNotRead(result.unreadable, result.missingTool)
                JobOutcome(
                    Message.of("job.scan.summary", label, result.summary),
                    lines = result.lines,
                    failures = notRead,
                )
            }
        }
    }

    fun onApply(yearDir: FileHandle, scope: String? = null) {
        val plan = cachedPlan ?: return
        if (!state.claim()) return
        val label = scopedName(name, scope)
        cachedPlan = null
        state.applyEnabled = false
        jobs.enqueue(
            Message.of("job.apply", label),
            onDone = { state.busy = false },
            origin = retry?.let { RunOrigin(it.kind, it.library(), scope) },
        ) { control ->
            val applied = apply(yearDir, plan, control.underFolder(scope))
            val stopped = control.shouldStop()
            val failed = control.failedFiles
            state.appliedSuffix = appliedSuffix(applied, failed, stopped)
            applyOutcome(label, applied, failed, stopped)
        }
    }

    /**
     * Retries the files [run] failed on (#83), as a run of its own: scans again, keeps the plan's items for those
     * files, applies them, and reports as skipped any failed file the new scan no longer holds, as failed any it
     * cannot read. Nothing happens unless [RetryPlanner.canRetry] says the run can be retried on the library and
     * [scope] selected now.
     */
    fun onRetry(yearDir: FileHandle, run: RunRecord, scope: String? = null) {
        val wiring = retry ?: return
        val filter = wiring.filter
        if (!RetryPlanner.canRetry(run, wiring.library(), scope) || !state.claim()) return
        val label = scopedName(name, scope)
        jobs.enqueue(
            Message.of("job.retry", label),
            onDone = { state.busy = false },
            origin = RetryPlanner.retryOrigin(run),
        ) { control ->
            val placed = control.underFolder(scope)
            val failed = RetryPlanner.failedNames(run)
            val result = scan(yearDir, control)
            val plan = result.plan
            if (control.shouldStop()) return@enqueue JobOutcome(Message.of("job.retry.stopped", label), stopped = true)
            placed.recordRetryGaps(failed, filter.names(plan), result.unreadable, result.missingTool)
            val todo = filter.only(plan, failed)
            val applied = if (filter.names(todo).isEmpty()) 0 else apply(yearDir, todo, placed)
            val stopped = control.shouldStop()
            val failures = placed.failedFiles
            state.appliedSuffix = appliedSuffix(applied, failures, stopped)
            JobOutcome(
                RetryPlanner.retrySummary(run, retryCounts(applied, failures, stopped)),
                stopped = stopped,
                failures = failures,
            )
        }
    }
}
