package app.osprey.actions

/** Gathers, file by file, what a scan leaves out because a tool cannot be found. */
internal class MissingToolCollector {
    private var tool: String? = null
    private val files = mutableListOf<String>()

    fun add(missing: String, name: String) {
        tool = missing
        files += name
    }

    /** What was gathered, or null when nothing was, so that nothing is said of a tool. */
    fun result(): MissingTool? = tool?.let { MissingTool(it, files.toList()) }
}
