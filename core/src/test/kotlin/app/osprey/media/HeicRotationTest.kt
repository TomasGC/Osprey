package app.osprey.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeicRotationTest {

    private val reads = mutableListOf<LongRange>()

    /** Reads [file] the way a platform does: fewer bytes at its end, none past it. */
    private fun turns(file: ByteArray): Int? = HeicRotation.of { offset, length ->
        val from = minOf(offset, file.size.toLong()).toInt()
        val to = minOf(offset + length, file.size.toLong()).toInt()
        reads += from.toLong() until to.toLong()
        file.copyOfRange(from, to)
    }

    private fun int32(value: Long) = ByteArray(4) { (value shr (24 - 8 * it)).toByte() }

    private fun box(declared: Long, type: String, payload: ByteArray = ByteArray(0)) =
        int32(declared) + type.toByteArray(Charsets.ISO_8859_1) + payload

    /** A box whose 64-bit size field says [size]. */
    private fun largeBox(size: Long, type: String, payload: ByteArray = ByteArray(0)) =
        box(1, type, int32(size shr 32) + int32(size) + payload)

    private val ftyp = box(8, "ftyp")

    /** The file of `heic(primaryIrot = 1)` cut at its `meta` box, which is its last. */
    private fun split(): Pair<ByteArray, ByteArray> {
        val file = heic(primaryIrot = 1).bytes
        val meta = String(file, Charsets.ISO_8859_1).indexOf("meta") - 4
        return file.copyOfRange(0, meta) to file.copyOfRange(meta, file.size)
    }

    @Test
    fun `a meta box with a 64-bit size or one running to the end is read`() {
        val (before, meta) = split()
        val payload = meta.copyOfRange(8, meta.size)

        assertEquals(1, turns(before + largeBox(16L + payload.size, "meta", payload)))
        assertEquals(1, turns(before + box(0, "meta", payload)))
    }

    @Test
    fun `a box with a 64-bit size is stepped over`() {
        val (before, meta) = split()

        assertEquals(1, turns(before + largeBox(20, "free", ByteArray(4)) + meta))
    }

    @Test
    fun `a box size that cannot be right is not turned`() {
        val (_, meta) = split()
        val broken = listOf(
            box(0, "mdat"),
            box(4, "mdat"),
            largeBox(-1, "mdat"),
            largeBox(Long.MAX_VALUE, "mdat"),
            box(4, "meta"),
            largeBox(-1, "meta"),
            box(70_000_000, "meta"),
            box(0, "meta", ByteArray(70_000_000)),
        )

        for ((index, bad) in broken.withIndex()) assertNull("case $index", turns(ftyp + bad + meta))
    }

    @Test
    fun `the picture data is never read`() {
        val file = heic(primaryIrot = 2).bytes
        val data = String(file, Charsets.ISO_8859_1).indexOf("mdat") + 4L

        assertEquals(2, turns(file))

        assertTrue(reads.toString(), reads.none { data in it })
    }

    @Test
    fun `a file cut anywhere has no known rotation and never fails`() {
        val file = heic(primaryIrot = 1).bytes

        for (size in 0 until file.size) assertNull("cut at $size", turns(file.copyOf(size)))
    }

    @Test
    fun `the quarter turns are the irot angle of the primary item`() {
        for (angle in 0..3) {
            assertEquals("irot $angle", angle, turns(heic(primaryIrot = angle).bytes))
        }
    }

    @Test
    fun `only the low two bits of the irot byte count`() {
        assertEquals(2, turns(heic(primaryIrot = 6).bytes))
    }

    @Test
    fun `a photo with no irot on its primary item is not turned, whatever its tiles say`() {
        assertEquals(0, turns(heic(primaryIrot = null).bytes))
        assertEquals(0, turns(heic(primaryIrot = null, tileIrot = 3).bytes))
    }

    @Test
    fun `the samples report the angle they were built with`() {
        assertEquals(3, turns(HeicSamples.rotated.bytes))
        assertEquals(0, turns(HeicSamples.plain.bytes))
    }

    @Test
    fun `damaged Exif does not hide the rotation`() {
        assertEquals(1, turns(heic(primaryIrot = 1, quirks = Quirks(exifTiffOffset = 9_999)).bytes))
    }

    @Test
    fun `a file that is not a readable HEIC has no known rotation`() {
        assertNull(turns(ByteArray(40)))
        assertNull(turns(heic(twoPrimaryIrot = true).bytes))
    }
}
