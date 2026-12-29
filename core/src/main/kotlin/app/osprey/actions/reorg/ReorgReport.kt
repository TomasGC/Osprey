package app.osprey.actions.reorg

import app.osprey.actions.withSkipped
import app.osprey.text.Message

/** The one-line summary of a scan, shown above the log on both platforms. */
fun reorgSummary(plan: ReorgPlan): Message {
    val summary = Message.of(
        "summary.reorg", plan.items.size, plan.items.count { it.operation == ReorgOperation.COPY },
        plan.items.count { it.operation == ReorgOperation.MOVE },
        plan.items.count { it.operation == ReorgOperation.REFILE }, plan.alreadyInOutput.size, plan.duplicates.size,
        plan.undated.size, plan.unreadable.size, plan.unreachable.size,
    )
    return summary.withSkipped(plan.missingTool)
}

/** What a run did, then one line per file it could not finish (each of those still has its source). */
fun reorgResultLines(result: ReorgResult): List<Message> {
    val head = Message.of(
        "result.reorg", result.copied, result.moved, result.refiled, result.trashed, result.failures.size,
    )
    val stopped = if (result.cancelled) listOf(Message.of("result.stopped.scan")) else emptyList()
    return listOf(head) + stopped + result.failures.map { Message.of("result.reorg.failed", it.label, it.reason) }
}
