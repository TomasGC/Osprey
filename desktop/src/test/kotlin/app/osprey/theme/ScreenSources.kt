package app.osprey.theme

import java.io.File

/** The Kotlin sources of both apps' screens, for the tests that keep them free of values the theme owns. */
object ScreenSources {

    private val roots = listOf("app/src/main", "desktop/src/main")

    private fun repositoryRoot(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "theme").isDirectory }

    /** `file:line` of every line of the screens that matches [pattern] and is not [allowed]. */
    fun linesMatching(pattern: Regex, allowed: (String) -> Boolean = { false }): List<String> {
        val root = repositoryRoot()
        return roots.flatMap { dir ->
            File(root, dir).walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
                file.readLines().withIndex()
                    .filter { pattern.containsMatchIn(it.value) && !allowed(it.value) }
                    .map { "${file.relativeTo(root).invariantSeparatorsPath}:${it.index + 1}" }
            }.toList()
        }
    }

    /** The screens' Kotlin files whose text matches [pattern] and lack [required]. */
    fun filesMatchingWithout(pattern: Regex, required: String): List<String> {
        val root = repositoryRoot()
        return roots.flatMap { dir ->
            File(root, dir).walkTopDown().filter { it.extension == "kt" }.filter { file ->
                val text = file.readText()
                pattern.containsMatchIn(text) && required !in text
            }.map { it.relativeTo(root).invariantSeparatorsPath }.toList()
        }
    }
}
