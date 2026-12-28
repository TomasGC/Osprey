package app.osprey.actions.dates

import app.osprey.actions.withSkipped
import app.osprey.media.MediaDateSource
import app.osprey.text.Message

/** The one-line summary of a Dates scan, shown above the log on both platforms. */
fun datesSummary(plan: DatesPlan): Message {
    val fromName = plan.fixes.count { it.source == MediaDateSource.FILENAME }
    val summary = "count=${plan.fixes.size}  fixed_meta=${plan.fixes.size - fromName}  fixed_filename=$fromName  " +
        "unfixable=${plan.unfixable.size}  unreadable=${plan.unreadable.size}"
    return Message.Text(summary).withSkipped(plan.missingTool)
}
