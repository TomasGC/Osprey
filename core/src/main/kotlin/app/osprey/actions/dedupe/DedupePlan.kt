package app.osprey.actions.dedupe

/**
 * The result of [DedupePlanner.plan]: nothing has moved yet.
 *
 * @property unreadable Names of files that could not be read to be compared; nothing is planned for them (#195).
 */
data class DedupePlan(val moves: List<DedupeMove>, val unreadable: List<String> = emptyList())
