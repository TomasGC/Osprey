package app.osprey.actions.dates

import app.osprey.actions.withSkipped
import app.osprey.media.MediaDateSource
import app.osprey.text.Message

/** The one-line summary of a Dates scan, shown above the log on both platforms. */
fun datesSummary(plan: DatesPlan): Message {
    val fromName = plan.fixes.count { it.source == MediaDateSource.FILENAME }
    val summary = Message.of(
        "summary.dates", plan.fixes.size, plan.fixes.size - fromName, fromName, plan.unfixable.size,
        plan.unreadable.size,
    )
    return summary.withSkipped(plan.missingTool)
}
