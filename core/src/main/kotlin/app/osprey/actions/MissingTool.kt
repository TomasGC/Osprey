package app.osprey.actions

import app.osprey.text.Message

/** The videos a scan left out because [tool], which reads their date, cannot be found (#194). */
data class MissingTool(val tool: String, val files: List<String>) {
    /** What the History says of each of [files]. */
    val reason: Message get() = Message.of("tool.notFound", tool)

    /** The end of the scan's one-line summary. */
    val skipped: Message get() = Message.counted("tool.skippedVideos", files.size.toLong(), reason)
}

/** The scan's log lines, one per file left out; none when nothing is missing. */
fun logLinesOf(missing: MissingTool?): List<Message> =
    if (missing == null) emptyList() else missing.files.map { Message.of("line.noTool", missing.tool.uppercase(), it) }

/** This summary, saying after it what [missing] left out. */
fun Message.withSkipped(missing: MissingTool?): Message =
    if (missing == null) this else Message.of("summary.withSkipped", this, missing.skipped)
