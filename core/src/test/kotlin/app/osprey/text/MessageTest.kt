package app.osprey.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MessageTest {

    private val english = Texts(
        Language.ENGLISH,
        mapOf(
            "greeting" to "Hello {0}",
            "moved" to "Moved {0} to {1}",
            "nested" to "{0} (stopped)",
            "files.one" to "{0} file in {1}",
            "files.many" to "{0} files in {1}",
        ),
    )
    private val french = Texts(
        Language.FRENCH,
        mapOf("files.one" to "{0} fichier dans {1}", "files.many" to "{0} fichiers dans {1}"),
    )

    @Test
    fun `plain text is shown as it was written`() {
        assertEquals("Run #4 done", english.render(Message.Text("Run #4 done")))
    }

    @Test
    fun `a key is looked up and its values filled in`() {
        assertEquals("Hello Ann", english.render(Message.of("greeting", "Ann")))
    }

    @Test
    fun `a number value is written with the language's digit grouping`() {
        assertEquals("Moved 1,234 to x", english.render(Message.of("moved", 1234, "x")))
        assertEquals("Moved 1,234 to x", english.render(Message.of("moved", 1234L, "x")))
    }

    @Test
    fun `a message value is rendered inside the other`() {
        val inner = Message.of("greeting", "Ann")
        assertEquals("Hello Ann (stopped)", english.render(Message.of("nested", inner)))
    }

    @Test
    fun `a counted message picks the form of its count and gets the count as its first value`() {
        assertEquals("1 file in 2019", english.render(Message.counted("files", 1, "2019")))
        assertEquals("3 files in 2019", english.render(Message.counted("files", 3, "2019")))
    }

    @Test
    fun `a counted message follows the grammar of the language`() {
        assertEquals("0 fichier dans 2019", french.render(Message.counted("files", 0, "2019")))
    }

    @Test
    fun `a size value is written with the language's units and decimal mark`() {
        val texts = Texts.load(Language.ENGLISH)
        assertEquals("1.4 MB", texts.render(Message.Size(1_468_006)))
        assertEquals("1,4 Mo", Texts.load(Language.FRENCH).render(Message.Size(1_468_006)))
    }

    @Test
    fun `a size can be a value of another message`() {
        val texts = Texts(Language.ENGLISH, mapOf("freed" to "Freed {0}", "size.kilobytes" to "{0} KB"))
        assertEquals("Freed 2 KB", texts.render(Message.of("freed", Message.Size(2048))))
    }

    @Test
    fun `a value of another type is refused when the message is built`() {
        val failure = assertThrows(IllegalArgumentException::class.java) { Message.of("greeting", 1.5) }
        assertEquals("A message value is text, a whole number or a message, not Double", failure.message)
    }

    @Test
    fun `two messages with the same key and values are equal`() {
        assertEquals(Message.of("greeting", "Ann"), Message.of("greeting", "Ann"))
        assertEquals(Message.counted("files", 2, "x"), Message.counted("files", 2L, "x"))
    }
}
