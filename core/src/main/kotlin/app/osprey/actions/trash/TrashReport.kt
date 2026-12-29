package app.osprey.actions.trash

import app.osprey.text.Message

/** What a clear did, then one line per file it could not delete (each is still in the Trash). */
fun clearResultLines(result: TrashClearResult): List<Message> {
    val head = Message.of("result.deleted", result.deleted, result.failures.size, result.prunedFolders)
    return listOf(head) + stoppedLine(result.cancelled) + failureLines(result.failures)
}

/** What a restore did ([conflicts] still wait for a decision), then one line per file it could not move. */
fun restoreResultLines(result: TrashRestoreResult, conflicts: Int): List<Message> {
    val head = Message.of(
        "result.restored", result.restored, result.failures.size, conflicts, result.prunedFolders,
    )
    return listOf(head) + stoppedLine(result.cancelled) + failureLines(result.failures)
}

/** What settling conflicts did, then one line per file it could not settle. */
fun resolveResultLines(result: TrashResolveResult): List<Message> {
    val head = Message.of("result.settled", result.settled, result.failures.size, result.prunedFolders)
    val stopped =
        if (result.cancelled) listOf(Message.of("result.stopped.notHandled", result.notHandled)) else emptyList()
    return listOf(head) + stopped + failureLines(result.failures)
}

private fun stoppedLine(cancelled: Boolean): List<Message> =
    if (cancelled) listOf(Message.of("result.stopped")) else emptyList()

private fun failureLines(failures: List<TrashFailure>): List<Message> =
    failures.map { Message.of("result.trash.failed", it.label, it.reason) }
