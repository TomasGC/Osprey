package app.osprey.jobs

import app.osprey.text.Message

/** `3 of 10: a.jpg`: the file a job is starting, counted from one. */
fun progressText(progress: JobProgress): Message =
    Message.of("job.progress", progress.done + 1, progress.total, progress.current)

/** The job's name, with how many jobs are [waiting] behind it. */
fun jobTitle(entry: JobEntry, waiting: Int): Message =
    if (waiting == 0) entry.name else Message.of("job.title.waiting", entry.name, waiting)

/** One line saying what [state] is doing now, for a notification or a banner. */
fun jobBody(state: JobState): Message = when (state) {
    JobState.Queued -> Message.of("job.queued")
    is JobState.Running -> runningBody(state)
    is JobState.Finished -> state.outcome.summary
}

private fun runningBody(state: JobState.Running): Message = when {
    state.stopping -> Message.of("job.stopping")
    state.progress == null -> Message.of("job.working")
    else -> progressText(state.progress)
}

/** [summary] as it should read once the job is over: a job that was asked to stop says so. */
fun withStoppedNote(summary: Message, stopped: Boolean): Message =
    if (stopped) Message.of("job.stoppedNote", summary) else summary

/** [name] followed by the [scope] the action runs on (a year, say), or [name] alone when there is none. */
fun scopedName(name: Message, scope: String?): Message =
    if (scope.isNullOrBlank()) name else Message.of("job.scoped", name, scope)

/** What an apply says about itself once over: [applied] done, [failed] failed, and a note if it was [stopped]. */
fun applyOutcome(name: Message, applied: Int, failed: Int, stopped: Boolean): JobOutcome {
    val counts = if (failed > 0) {
        Message.of("job.apply.doneFailed", name, applied, failed)
    } else {
        Message.of("job.apply.done", name, applied)
    }
    return JobOutcome(withStoppedNote(counts, stopped), stopped = stopped, failures = failed)
}

/** What a retry says about itself once over (#83): [applied] done, [failed] failed, and a note if it was [stopped]. */
fun retryCounts(applied: Int, failed: Int, stopped: Boolean): Message {
    val counts = if (failed > 0) Message.of("job.retry.doneFailed", applied, failed) else Message.of("job.retry.done",
        applied)
    return withStoppedNote(counts, stopped)
}

/** The text after an action's summary on its screen once an apply is over. */
fun appliedSuffix(applied: Int, failed: Int, stopped: Boolean): Message = Message.of(
    "job.applied.suffix",
    applied,
    if (failed > 0) Message.of("job.applied.failed", failed) else "",
    if (stopped) Message.of("job.applied.stopped") else "",
)
