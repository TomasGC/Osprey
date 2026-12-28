package app.osprey.history

import app.osprey.text.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageJsonTest {

    private val cases = listOf(
        Message.Text("Trash: 1 deleted") to """"Trash: 1 deleted"""",
        Message.Text("") to """""""",
        Message.of("job.stopped") to """{"key":"job.stopped"}""",
        Message.of("job.failed", "Reorg", 3) to """{"key":"job.failed","args":["Reorg",3]}""",
        Message.counted("files", 2, "2019") to """{"key":"files","count":2,"args":["2019"]}""",
        Message.Size(1536) to """{"bytes":1536}""",
        Message.of("freed", Message.Size(2048)) to """{"key":"freed","args":[{"bytes":2048}]}""",
        Message.of("stopped", Message.of("deleted", 4)) to
            """{"key":"stopped","args":[{"key":"deleted","args":[4]}]}""",
    )

    @Test
    fun `every message has its exact text`() {
        cases.forEach { (message, text) -> assertEquals(text, Json.write(MessageJson.encode(message))) }
    }

    @Test
    fun `every message reads back as it was written`() {
        cases.forEach { (message, text) -> assertEquals(message, MessageJson.decode(Json.read(text))) }
    }

    @Test
    fun `a saved sentence from before messages existed reads as plain text`() {
        assertEquals(Message.Text("Reorg: 12 done, 1 failed"), MessageJson.decode("Reorg: 12 done, 1 failed"))
    }

    @Test
    fun `a value that is not a message reads as none`() {
        assertNull(MessageJson.decode(null))
        assertNull(MessageJson.decode(5L))
        assertNull(MessageJson.decode(listOf("a")))
        assertNull(MessageJson.decode(mapOf("count" to 2L)))
        assertNull(MessageJson.decode(mapOf("key" to 7L)))
    }

    @Test
    fun `a message with a value of an unknown kind reads as none`() {
        assertNull(MessageJson.decode(mapOf("key" to "k", "args" to listOf(true))))
        assertNull(MessageJson.decode(mapOf("key" to "k", "args" to "not a list")))
        assertNull(MessageJson.decode(mapOf("key" to "k", "count" to "two")))
    }
}
