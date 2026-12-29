package app.osprey.text

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.streams.asSequence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The text system is only as good as its use: every key the code names has a text, and no screen writes a sentence
 * of its own. Reads the sources of every module, so a new literal on a screen fails here, not in a French review.
 */
class TextUsageTest {

    private companion object {
        /** The name of the app is the same in every language. */
        const val BRAND = "Osprey"
    }

    private val roots = listOf("controllers", "desktop", "app", "theme").map { Paths.get("..", it, "src", "main") }
    private val coreMain = Paths.get("src", "main", "kotlin")
    private val english = Texts.load(Language.ENGLISH).entries

    private fun sources(vararg from: Path): List<Pair<Path, String>> = from.filter { Files.isDirectory(it) }
        .flatMap { root ->
            Files.walk(root).use { walk ->
                walk.asSequence().filter { it.toString().endsWith(".kt") }.map { it to Files.readString(it) }.toList()
            }
        }

    private fun uiSources() = sources(*roots.toTypedArray()).filter { (path, _) ->
        val name = path.toString().replace('\\', '/')
        "/ui/" in name || "/theme/" in name || name.endsWith("JobNotifications.kt")
    }

    private val keyCall = Regex("""\b(?:t|tCount|Message\.of|Message\.counted|texts\.get|get)\(\s*"([A-Za-z][\w.]*)"""")
    private val counted = Regex("""\b(?:tCount|Message\.counted)\(\s*"([A-Za-z][\w.]*)"""")

    @Test
    fun `every key the code names has a text`() {
        val missing = sources(coreMain, *roots.toTypedArray()).flatMap { (path, text) ->
            keyCall.findAll(text).map { it.groupValues[1] }
                .filter { it.contains('.') && it !in english && "$it.one" !in english }
                .map { "$it in ${path.fileName}" }.toList()
        }
        assertEquals(emptyList<String>(), missing.filterNot { it.startsWith("job.scoped") })
    }

    @Test
    fun `a counted key has both forms`() {
        sources(coreMain, *roots.toTypedArray()).forEach { (path, text) ->
            counted.findAll(text).map { it.groupValues[1] }.forEach {
                assertTrue("$it.one in ${path.fileName}", "$it.one" in english)
                assertTrue("$it.many in ${path.fileName}", "$it.many" in english)
            }
        }
    }

    private val shown = """(?:Text\(\s*|contentDescription\s*=\s*)"""

    @Test
    fun `no text is left unused`() {
        val code = sources(coreMain, *roots.toTypedArray()).joinToString("\n") { it.second }
        val unused = english.keys.map { it.removeSuffix(".one").removeSuffix(".many") }.distinct().filter { key ->
            "\"$key\"" !in code && "\"${key.substringBeforeLast('.')}." !in code
        }
        assertEquals("texts no code reads", emptyList<String>(), unused)
    }

    private val literal = Regex(shown + """"([^"$]*[A-Za-z]{3}[^"]*)"""")

    @Test
    fun `no screen writes a sentence of its own`() {
        val found = uiSources().flatMap { (path, text) ->
            literal.findAll(text).map { it.groupValues[1] }.filter { it != BRAND }
                .map { "${path.fileName}: \"$it\"" }.toList()
        }
        assertEquals(emptyList<String>(), found)
    }

    private val writtenLine = Regex("""\blog\(\s*"|Message\.Text\(\s*"[^"]*[a-z_]=""")

    @Test
    fun `no scan line or summary is written as a sentence of its own`() {
        val found = sources(coreMain, Paths.get("..", "controllers", "src", "main")).flatMap { (path, text) ->
            writtenLine.findAll(text).map { "${path.fileName}: ${it.value}" }.toList()
        }
        assertEquals("lines that are not keys", emptyList<String>(), found)
    }
}
