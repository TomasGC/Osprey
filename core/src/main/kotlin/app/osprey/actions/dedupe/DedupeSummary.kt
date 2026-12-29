package app.osprey.actions.dedupe

import app.osprey.text.Message

/** The one-line summary of a Dedupe scan, shown above the log on both platforms. */
fun dedupeSummary(plan: DedupePlan): Message = Message.of("summary.dedupe", plan.moves.size, plan.unreadable.size)
