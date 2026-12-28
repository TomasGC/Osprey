package app.osprey.actions.visual

import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.jobs.COULD_NOT_BE_READ
import app.osprey.jobs.JobControl
import app.osprey.jobs.JobOutcome
import app.osprey.text.Message

/**
 * How a finished scan called [name] ends: its groups, and each file of [plan] that gave no picture recorded as failed
 * (#87), so that the History lists them. [missingTool] is asked only when there are such files: what it answers, a
 * tool the platform cannot find, replaces the reason, since no file is then to blame.
 */
fun JobControl.scanOutcome(name: Message, plan: VisualDupePlan, missingTool: () -> String?): JobOutcome {
    val failed = plan.unreadable.size
    if (failed == 0) return JobOutcome(Message.of("scan.groups", name, plan.groups.size))
    val missing = missingTool()?.let { Message.of("tool.notFound", it) }
    plan.unreadable.forEach { record(FileRecord(it, FileResult.Failed, missing ?: COULD_NOT_BE_READ)) }
    val why = if (missing == null) "" else Message.of("scan.why", missing)
    return JobOutcome(
        Message.counted("scan.unread", failed.toLong(), name, plan.groups.size, why),
        failures = failed,
    )
}
