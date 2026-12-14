package app.osprey.jobs

import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.RetryPlanner

/** What the History says of a file a scan could not read. */
const val COULD_NOT_BE_READ = "could not be read"

/** Records each of [names], files a scan could not read, as failed, in name order (#192). */
fun JobControl.recordUnreadable(names: Collection<String>) =
    names.sorted().forEach { record(FileRecord(it, FileResult.Failed, COULD_NOT_BE_READ)) }

/**
 * Records the files of [failed], those a run failed on, that its retry cannot take up: one still in [unreadable] as
 * failed again, one no longer in [planned] as skipped (#83, #192).
 */
fun JobControl.recordRetryGaps(failed: Set<String>, planned: Collection<String>, unreadable: Collection<String>) {
    val stillUnreadable = failed.intersect(unreadable.toSet())
    RetryPlanner.missingRecords(failed - stillUnreadable, planned).forEach(::record)
    recordUnreadable(stillUnreadable)
}
