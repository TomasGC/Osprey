package app.osprey.actions.reorg

import app.osprey.actions.withSkipped
import app.osprey.text.Message

private const val STOPPED_LINE = "  STOPPED before the end, as asked; run Scan again to continue"

/** The one-line summary of a scan, shown above the log on both platforms. */
fun reorgSummary(plan: ReorgPlan): Message {
    val perOperation = ReorgOperation.entries.joinToString("  ") { operation ->
        "${operation.name.lowercase()}=${plan.items.count { it.operation == operation }}"
    }
    val summary = "count=${plan.items.size}  $perOperation  already_in_output=${plan.alreadyInOutput.size}  " +
        "duplicates=${plan.duplicates.size}  undated=${plan.undated.size}  unreadable=${plan.unreadable.size}  " +
        "unreachable=${plan.unreachable.size}"
    return Message.Text(summary).withSkipped(plan.missingTool)
}

/** What a run did, then one line per file it could not finish (each of those still has its source). */
fun reorgResultLines(result: ReorgResult): List<String> {
    val head = "  APPLIED copied=${result.copied} moved=${result.moved} refiled=${result.refiled} " +
        "trashed=${result.trashed} failed=${result.failures.size}"
    val stopped = if (result.cancelled) listOf(STOPPED_LINE) else emptyList()
    return listOf(head) + stopped + result.failures.map { "  FAILED ${it.label}: ${it.reason} (source kept)" }
}
