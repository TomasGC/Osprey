package app.osprey.actions.visual

import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.jobs.JobControl
import app.osprey.jobs.JobOutcome

private const val UNREADABLE = "could not be read"

/**
 * How a finished scan called [name] ends: its groups, and each file of [plan] that gave no picture recorded as failed
 * (#87), so that the History lists them. [missingTool] is asked only when there are such files: what it answers, a
 * tool the platform cannot find, replaces the reason, since no file is then to blame.
 */
fun JobControl.scanOutcome(name: String, plan: VisualDupePlan, missingTool: () -> String?): JobOutcome {
    val failed = plan.unreadable.size
    val groups = "$name: ${plan.groups.size} groups"
    if (failed == 0) return JobOutcome(groups)
    val missing = missingTool()
    plan.unreadable.forEach { record(FileRecord(it, FileResult.Failed, missing ?: UNREADABLE)) }
    val files = if (failed == 1) "file" else "files"
    val why = missing?.let { " ($it)" }.orEmpty()
    return JobOutcome("$groups, $failed $files $UNREADABLE$why", failures = failed)
}
