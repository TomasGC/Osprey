package app.osprey.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TextsTest {

    private val english = Texts(
        Language.ENGLISH,
        mapOf(
            "plain" to "Hello",
            "pair" to "{0} of {1}",
            "apostrophe" to "can't open {0}",
            "files.one" to "{0} file",
            "files.many" to "{0} files",
        ),
    )

    private val french = Texts(
        Language.FRENCH,
        mapOf("files.one" to "{0} fichier", "files.many" to "{0} fichiers"),
    )

    @Test
    fun `a text without values is returned as written`() {
        assertEquals("Hello", english.get("plain"))
    }

    @Test
    fun `values fill the numbered placeholders`() {
        assertEquals("3 of 7", english.get("pair", 3, 7))
    }

    @Test
    fun `a value that looks like a placeholder is not filled again`() {
        assertEquals("{1} of b", english.get("pair", "{1}", "b"))
    }

    @Test
    fun `an apostrophe is kept`() {
        assertEquals("can't open a.jpg", english.get("apostrophe", "a.jpg"))
    }

    @Test
    fun `a missing key fails loudly and names the key and the language`() {
        val failure = assertThrows(IllegalStateException::class.java) { english.get("nope") }
        assertEquals("No text for key \"nope\" in en", failure.message)
    }

    @Test
    fun `a count of one uses the one form`() {
        assertEquals("1 file", english.count("files", 1))
    }

    @Test
    fun `English uses the many form for zero`() {
        assertEquals("0 files", english.count("files", 0))
    }

    @Test
    fun `French uses the one form for zero`() {
        assertEquals("0 fichier", french.count("files", 0))
        assertEquals("2 fichiers", french.count("files", 2))
    }

    @Test
    fun `a count is written with the language's own digit grouping`() {
        assertEquals("1,234 files", english.count("files", 1234))
        assertEquals("1\u202f234 fichiers", french.count("files", 1234))
    }

    @Test
    fun `a count can carry more values after the number`() {
        val texts = Texts(
            Language.ENGLISH,
            mapOf("moved.one" to "{0} file moved to {1}", "moved.many" to "{0} files moved to {1}"),
        )
        assertEquals("2 files moved to Trash", texts.count("moved", 2, "Trash"))
    }

    @Test
    fun `a missing text file fails loudly and names the file`() {
        val failure = assertThrows(IllegalStateException::class.java) { Texts.read("/texts/xx.properties") }
        assertEquals("No text file /texts/xx.properties", failure.message)
    }
}
