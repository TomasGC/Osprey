package app.osprey.actions.dates

import app.osprey.actions.withSkipped
import app.osprey.media.MediaDateSource

/** The one-line summary of a Dates scan, shown above the log on both platforms. */
fun datesSummary(plan: DatesPlan): String {
    val fromName = plan.fixes.count { it.source == MediaDateSource.FILENAME }
    val summary = "count=${plan.fixes.size}  fixed_meta=${plan.fixes.size - fromName}  fixed_filename=$fromName  " +
        "unfixable=${plan.unfixable.size}  unreadable=${plan.unreadable.size}"
    return summary.withSkipped(plan.missingTool)
}
