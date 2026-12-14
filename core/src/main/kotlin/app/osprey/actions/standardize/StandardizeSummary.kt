package app.osprey.actions.standardize

/** The one-line summary of a Standardize scan, shown above the log on both platforms. */
fun standardizeSummary(plan: StandardizePlan): String =
    "count=${plan.renames.size}  unfixable=${plan.unfixable.size}  unreadable=${plan.unreadable.size}"
