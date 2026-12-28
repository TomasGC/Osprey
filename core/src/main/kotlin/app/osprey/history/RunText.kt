package app.osprey.history

import app.osprey.text.Texts
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private const val RESULT_SEPARATOR = ", "
private const val PART_SEPARATOR = ", "

/** One line under a run's name: what it is doing, or how it ended. */
fun runSubtitle(run: RunRecord, texts: Texts): String = when (run.state) {
    RunState.Queued -> texts.get("job.queued")
    RunState.Running -> texts.get("job.working")
    RunState.Interrupted -> texts.get("run.interrupted")
    RunState.Done, RunState.Failed, RunState.Stopped -> texts.render(run.summary)
}

/** How long the run took, or null until it has both started and ended. */
fun runDurationText(run: RunRecord, texts: Texts): String? {
    val start = run.startedAt ?: return null
    val end = run.endedAt ?: return null
    return texts.formats.duration(Duration.between(start, end).seconds)
}

/** When the run began, in [zone]: its start, or the moment it was queued while it has not started. */
fun runWhenText(run: RunRecord, zone: ZoneId, texts: Texts): String =
    texts.formats.dateTimeSeconds(run.startedAt ?: run.queuedAt, zone)

/** `3 files: 2 done, 1 failed`, or that no file was recorded. */
fun runCounts(run: RunRecord, texts: Texts): String {
    if (run.files.isEmpty()) return texts.get("run.noFiles")
    val results = listOf(
        FileResult.Done to "run.result.done",
        FileResult.Failed to "run.result.failed",
        FileResult.Skipped to "run.result.skipped",
    ).map { (result, key) -> run.files.count { it.result == result } to key }
        .filter { it.first > 0 }
        .joinToString(RESULT_SEPARATOR) { texts.get(it.second, it.first) }
    return texts.count("run.files", run.files.size.toLong(), results)
}

/** One line for a file of a run: its path, then how it went. */
fun fileLine(record: FileRecord, texts: Texts): String {
    val verdict = when (record.result) {
        FileResult.Done -> null
        FileResult.Failed -> texts.get("file.failed")
        FileResult.Skipped -> texts.get("file.skipped")
    }
    val message = texts.render(record.message).takeIf { it.isNotBlank() }
    val text = listOfNotNull(verdict, message).joinToString(": ")
    return if (text.isEmpty()) record.path else "${record.path}: $text"
}

/** The `before:` and `after:` lines of a file that was changed, with dates in [zone]; none when it has neither. */
fun fileChangeLines(record: FileRecord, zone: ZoneId, texts: Texts): List<String> = listOfNotNull(
    record.before?.let { texts.get("file.before", stateText(it, zone, texts)) },
    record.after?.let { texts.get("file.after", stateText(it, zone, texts)) },
)

private fun stateText(state: FileState, zone: ZoneId, texts: Texts): String = listOfNotNull(
    state.name,
    texts.formats.size(state.size),
    state.created?.let { texts.get("file.created", dateText(it, zone, texts)) },
    state.modified?.let { texts.get("file.modified", dateText(it, zone, texts)) },
    state.hash?.let { texts.get("file.hash", it) },
).joinToString(PART_SEPARATOR)

private fun dateText(at: Instant, zone: ZoneId, texts: Texts): String = texts.formats.dateTimeSeconds(at, zone)
