package app.osprey.history

import app.osprey.text.Message

private val MISSING_REASON = Message.of("retry.missing")

/** What a retry of the failed files of a run needs (#83): when it is offered, and the pieces of the new run. */
object RetryPlanner {

    /** The kinds of run that can be retried: the `kind` of their [RunOrigin]. */
    val kinds: List<String> = listOf(
        "flatten", "rename", "dedupe", "dates", "standardize", "reorg", "trash-delete", "trash-restore", "visual-dupes",
    )

    /** The paths [run] recorded as failed: a skipped or a done file is not retried. */
    fun failedPaths(run: RunRecord): Set<String> =
        run.files.filter { it.result == FileResult.Failed }.map { it.path }.toSet()

    /**
     * The size each failed file had when [run] failed on it, by name as [failedNames] gives it: a file the run left
     * no size for (a run recorded before sizes were kept) is not in it (#181).
     */
    fun failedSizes(run: RunRecord): Map<String, Long> {
        val prefix = scopePrefix(run)
        return run.files.filter { it.result == FileResult.Failed }
            .mapNotNull { file -> file.before?.let { file.path.removePrefix(prefix) to it.size } }
            .toMap()
    }

    private fun scopePrefix(run: RunRecord): String = run.origin?.scope?.let { "$it/" }.orEmpty()

    /** What the button on the page of [run] says: how many failed files it would retry. */
    fun retryLabel(run: RunRecord): Message = Message.of("retry.label", failedPaths(run).size)

    /** The names [run] failed on, as a plan records them: [failedPaths] without the scope folder in front. */
    fun failedNames(run: RunRecord): Set<String> {
        val prefix = scopePrefix(run)
        return failedPaths(run).map { it.removePrefix(prefix) }.toSet()
    }

    /**
     * True when the page of [run] offers Retry failed: it ended as Failed (not stopped, interrupted or still going),
     * kept some failed files, knows where it came from, is of a kind that can be retried, and ran on the [library] and
     * [scope] that are selected now.
     */
    fun canRetry(run: RunRecord, library: String, scope: String?): Boolean {
        val origin = run.origin
        return origin != null &&
            origin.kind in kinds &&
            run.state == RunState.Failed &&
            failedPaths(run).isNotEmpty() &&
            origin.library == library &&
            origin.scope == scope
    }

    /** The origin of the run that retries [run]: the same kind, library and scope, pointing back at [run]. */
    fun retryOrigin(run: RunRecord): RunOrigin? = run.origin?.copy(retryOf = run.id)

    /** The summary of the retry of [run], saying which run it retries. */
    fun retrySummary(run: RunRecord, summary: Message): Message = Message.of("retry.summary", run.id.toString(),
        summary)

    /**
     * The records for the [failed] paths that the rebuilt plan no longer holds: the file moved, changed or is gone
     * since the first run, so the retry reports it as skipped instead of failing. In path order.
     */
    fun missingRecords(failed: Set<String>, planned: Collection<String>): List<FileRecord> =
        failed.filterNot { it in planned }.sorted().map { FileRecord(it, FileResult.Skipped, MISSING_REASON) }
}
