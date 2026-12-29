package app.osprey.jobs

import app.osprey.actions.MissingTool
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.RetryPlanner
import app.osprey.text.Message

/** What the History says of a file a scan could not read. */
val COULD_NOT_BE_READ: Message = Message.of("file.couldNotBeRead")

/**
 * Records what a scan could not date as failed: [unreadable], the files it could not read (#192), then the videos of
 * [missing], left out for want of a tool (#194), each in name order. Returns how many there are.
 */
fun JobControl.recordNotRead(unreadable: Collection<String>, missing: MissingTool? = null): Int {
    recordFailed(unreadable, COULD_NOT_BE_READ)
    if (missing != null) recordFailed(missing.files, missing.reason)
    return unreadable.size + missing?.files.orEmpty().size
}

private fun JobControl.recordFailed(names: Collection<String>, reason: Message) =
    names.sorted().forEach { record(FileRecord(it, FileResult.Failed, reason)) }

/**
 * Records the files of [failed], those a run failed on, that its retry cannot take up: one still in [unreadable] or
 * [missing] as failed again, one no longer in [planned] as skipped (#83, #192, #194). Returns how many failed again.
 */
fun JobControl.recordRetryGaps(
    failed: Set<String>,
    planned: Collection<String>,
    unreadable: Collection<String>,
    missing: MissingTool? = null,
): Int {
    val stillUnreadable = failed.intersect(unreadable.toSet())
    val stillWaiting = failed.intersect(missing?.files.orEmpty().toSet())
    RetryPlanner.missingRecords(failed - stillUnreadable - stillWaiting, planned).forEach(::record)
    return recordNotRead(stillUnreadable, missing?.copy(files = stillWaiting.toList()))
}
