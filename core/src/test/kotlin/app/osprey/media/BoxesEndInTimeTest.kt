package app.osprey.media

import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Test

/** Whether a stream of boxes ends where its last box says it does (#62). */
class BoxesEndInTimeTest {

    private fun be32(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

    private fun box(type: String, size: Int = 8) = be32(size) + type.toByteArray() + ByteArray(size - 8)

    private fun ends(bytes: ByteArray) = boxesEndInTime(ByteArrayInputStream(bytes))

    @Test
    fun `boxes that fill the stream exactly end in time, and so does an empty stream`() {
        assertEquals(true, ends(box("ftyp", 20) + box("meta", 30) + box("mdat")))
        assertEquals(true, ends(ByteArray(0)))
    }

    @Test
    fun `a last box that runs past the end, or a header cut short, does not`() {
        assertEquals(false, ends(box("ftyp", 20) + box("mdat", 40).copyOf(30)))
        assertEquals(false, ends(box("ftyp", 20) + byteArrayOf(0, 0, 0)))
    }

    @Test
    fun `a box with a 64-bit size is followed to its end, and one that reaches the end of the file stops the walk`() {
        val large = be32(1) + "mdat".toByteArray() + byteArrayOf(0, 0, 0, 0, 0, 0, 0, 24) + ByteArray(8)
        val toEnd = be32(0) + "mdat".toByteArray() + ByteArray(100)

        assertEquals(true, ends(box("ftyp", 20) + large))
        assertEquals(false, ends(box("ftyp", 20) + large.copyOf(30)))
        assertEquals(true, ends(box("ftyp", 20) + toEnd))
        assertEquals(false, ends(box("ftyp", 20) + be32(1) + "mdat".toByteArray() + byteArrayOf(0, 0)))
    }

    @Test
    fun `a box smaller than its own header is damage, not an endless loop`() {
        assertEquals(false, ends(box("ftyp", 20) + be32(4) + "free".toByteArray()))
    }

    @Test
    fun `a stream that skips less than asked is still walked to its end`() {
        val bytes = box("ftyp", 20) + box("mdat", 50)
        val stingy = object : InputStream() {
            private val inner = ByteArrayInputStream(bytes)
            override fun read(): Int = inner.read()
            override fun skip(n: Long): Long = inner.skip(minOf(n, 3))
        }

        assertEquals(true, boxesEndInTime(stingy))
    }

    @Test
    fun `a stream that cannot skip and ends early does not`() {
        val none = object : InputStream() {
            private val inner = ByteArrayInputStream(box("ftyp", 20).copyOf(12))
            override fun read(): Int = inner.read()
            override fun skip(n: Long): Long = 0
        }

        assertEquals(false, boxesEndInTime(none))
    }
}
