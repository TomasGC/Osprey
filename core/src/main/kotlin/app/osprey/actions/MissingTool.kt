package app.osprey.actions

/** The videos a scan left out because [tool], which reads their date, cannot be found (#194). */
data class MissingTool(val tool: String, val files: List<String>) {
    /** What the History says of each of [files]. */
    val reason: String get() = "$tool not found"

    /** The end of the scan's one-line summary. */
    val skipped: String get() = "${files.size} ${if (files.size == 1) "video" else "videos"} skipped ($reason)"
}

/** The scan's log lines, one per file left out; none when nothing is missing. */
fun logLinesOf(missing: MissingTool?): List<String> =
    if (missing == null) emptyList() else missing.files.map { "  NO ${missing.tool.uppercase()} $it" }

/** This summary, saying after it what [missing] left out. */
fun String.withSkipped(missing: MissingTool?): String = if (missing == null) this else "$this  ${missing.skipped}"
