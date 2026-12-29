package app.osprey.actions.trash

import app.osprey.text.Message

/** The question asked before [entries] are deleted for good: scope, count, size, and that it is final. */
fun clearConfirmation(entries: Collection<TrashEntry>): Message =
    Message.counted(
        "trash.confirm",
        entries.size.toLong(),
        Message.Size(entries.sumOf { it.sizeBytes }),
        scopeOf(entries),
    )

private fun scopeOf(entries: Collection<TrashEntry>): Message {
    val years = entries.map { it.year }.distinct()
    return when {
        years.size > 1 -> Message.of("trash.scope.years", years.size)
        years.isEmpty() -> Message.of("trash.scope.all")
        entries.map { it.action }.distinct().size == 1 ->
            Message.of("trash.scope.action", years.single(), entries.first().action.folderName)
        else -> Message.of("trash.scope.year", years.single())
    }
}
