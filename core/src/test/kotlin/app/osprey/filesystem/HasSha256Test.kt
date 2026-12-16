package app.osprey.filesystem

import java.io.ByteArrayInputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HasSha256Test {

    private val hash = sha256Hex(ByteArrayInputStream(byteArrayOf(1, 2, 3)))

    @Test
    fun `bytes have the hash of the same content`() {
        assertTrue(byteArrayOf(1, 2, 3).hasSha256(hash))
    }

    @Test
    fun `other bytes do not, one byte or one length apart`() {
        assertFalse(byteArrayOf(1, 2, 4).hasSha256(hash))
        assertFalse(byteArrayOf(1, 2).hasSha256(hash))
    }
}
