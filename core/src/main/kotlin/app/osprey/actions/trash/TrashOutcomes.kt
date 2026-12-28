package app.osprey.actions.trash

import app.osprey.jobs.JobOutcome
import app.osprey.jobs.withStoppedNote
import app.osprey.text.Message

/** What a Trash delete says about itself once over (#41, #83). */
fun clearOutcome(result: TrashClearResult): JobOutcome = JobOutcome(
    summary = withStoppedNote(Message.of("trash.outcome.deleted", result.deleted, result.failures.size),
        result.cancelled),
    lines = clearResultLines(result),
    failures = result.failures.size,
    stopped = result.cancelled,
)

/** What a Trash restore says about itself once over; [conflicts] are the names still waiting for a decision. */
fun restoreOutcome(result: TrashRestoreResult, conflicts: Int): JobOutcome = JobOutcome(
    summary = withStoppedNote(Message.of("trash.outcome.restored", result.restored, result.failures.size),
        result.cancelled),
    lines = restoreResultLines(result, conflicts),
    failures = result.failures.size,
    stopped = result.cancelled,
)

/** What settling conflicts says about itself once over (#167). */
fun resolveOutcome(result: TrashResolveResult): JobOutcome = JobOutcome(
    summary = withStoppedNote(Message.of("trash.outcome.settled", result.settled, result.failures.size),
        result.cancelled),
    lines = resolveResultLines(result),
    failures = result.failures.size,
    stopped = result.cancelled,
)
