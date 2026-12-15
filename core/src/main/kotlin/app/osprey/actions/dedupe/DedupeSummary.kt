package app.osprey.actions.dedupe

/** The one-line summary of a Dedupe scan, shown above the log on both platforms. */
fun dedupeSummary(plan: DedupePlan): String = "count=${plan.moves.size}  unreadable=${plan.unreadable.size}"
