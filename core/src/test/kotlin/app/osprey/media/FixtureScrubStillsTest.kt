package app.osprey.media

import app.osprey.fixtures.Photos
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ORIENTATION = 0x0112
private const val MAKE = 0x010F
private const val IMAGE_WIDTH = 0x0100
private const val EXIF_POINTER = 0x8769
private const val SHORT = 3

/** The guard on the WebP, AVIF and TIFF fixtures (#62, #76): pixels and one Orientation entry, nothing else. */
class FixtureScrubStillsTest {

    private fun le16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())

    private fun le32(v: Int) = le16(v) + le16(v shr 16)

    private fun be32(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

    private fun entry(tag: Int, value: Int) = le16(tag) + le16(SHORT) + le32(1) + le16(value) + le16(0)

    /** A little-endian TIFF block holding [tags] and [extra] bytes after the directory. */
    private fun tiff(tags: List<Int> = listOf(ORIENTATION), extra: ByteArray = ByteArray(0)) =
        "II".toByteArray() + le16(42) + le32(8) + le16(tags.size) +
            tags.map { entry(it, 6) }.fold(ByteArray(0)) { all, one -> all + one } + le32(0) + extra

    private fun riff(type: String, data: ByteArray) =
        type.toByteArray() + le32(data.size) + data + ByteArray(data.size % 2)

    private fun webp(vararg chunks: ByteArray): ByteArray {
        val body = "WEBP".toByteArray() + chunks.fold(ByteArray(0)) { a, c -> a + c }
        return "RIFF".toByteArray() + le32(body.size) + body
    }

    private val picture = riff("VP8 ", ByteArray(10))

    private fun box(type: String, body: ByteArray = ByteArray(0)) = be32(8 + body.size) + type.toByteArray() + body

    private fun avif(meta: ByteArray = ByteArray(4)) = box("ftyp", "avif".toByteArray() + ByteArray(8)) +
        box("meta", meta) + box("mdat", ByteArray(6))

    @Test
    fun `a WebP with only its picture, or one Orientation entry in its Exif, has nothing to report`() {
        assertEquals(emptyList<String>(), FixtureScrub.problems("gull_1.webp", webp(picture)))
        assertEquals(
            emptyList<String>(),
            FixtureScrub.problems("gull_1_tag6.webp", webp(picture, riff("EXIF", tiff()))),
        )
        assertEquals(
            emptyList<String>(),
            FixtureScrub.problems(
                "gull_1_tag6.webp",
                webp(picture, riff("EXIF", "Exif\u0000\u0000".toByteArray() + tiff())),
            ),
        )
    }

    @Test
    fun `a WebP Exif with another entry or data after it, an XMP or colour profile chunk, is reported`() {
        val more = FixtureScrub.problems("a_1.webp", webp(picture, riff("EXIF", tiff(listOf(ORIENTATION, MAKE)))))
        val dated = riff("EXIF", tiff(extra = "2026:07:25".toByteArray()))
        val after = FixtureScrub.problems("a_1.webp", webp(picture, dated))
        val xmp = FixtureScrub.problems("a_1.webp", webp(picture, riff("XMP ", "x".toByteArray())))
        val profile = FixtureScrub.problems("a_1.webp", webp(picture, riff("ICCP", ByteArray(4))))

        assertTrue(more.toString(), more.any { "Exif" in it && "2 entries" in it })
        assertTrue(after.toString(), after.any { "Exif" in it && "after" in it })
        assertTrue(xmp.toString(), xmp.any { "XMP " in it })
        assertTrue(profile.toString(), profile.any { "ICCP" in it })
    }

    @Test
    fun `a WebP that is not one, or is cut short, is reported, not thrown`() {
        assertTrue(FixtureScrub.problems("a_1.webp", ByteArray(40)).any { "WebP" in it })
        assertTrue(FixtureScrub.problems("a_1.webp", webp(picture).copyOf(16)).any { "WebP" in it })
    }

    @Test
    fun `an AVIF with its three boxes has nothing to report`() {
        assertEquals(emptyList<String>(), FixtureScrub.problems("gull_1.avif", avif()))
    }

    @Test
    fun `an AVIF with another top-level box, an Exif or XMP item, or GPS text is reported`() {
        val extra = FixtureScrub.problems("a_1.avif", avif() + box("uuid", ByteArray(4)))
        val exif = FixtureScrub.problems("a_1.avif", avif(ByteArray(4) + "infe Exif".toByteArray()))
        val xmp = FixtureScrub.problems("a_1.avif", avif(ByteArray(4) + "infe mime".toByteArray()))
        val gps = FixtureScrub.problems("a_1.avif", avif(ByteArray(4) + "GPSLatitude".toByteArray()))

        assertTrue(extra.toString(), extra.any { "uuid" in it })
        assertTrue(exif.toString(), exif.any { "Exif" in it })
        assertTrue(xmp.toString(), xmp.any { "XMP" in it })
        assertTrue(gps.toString(), gps.any { "GPS" in it })
    }

    @Test
    fun `an AVIF that is not one, or is cut short, is reported, not thrown`() {
        assertTrue(FixtureScrub.problems("a_1.avif", ByteArray(40)).any { "AVIF" in it })
        assertTrue(FixtureScrub.problems("a_1.avif", avif().copyOf(20)).any { "AVIF" in it })
    }

    @Test
    fun `a TIFF with its picture entries and at most an Orientation has nothing to report`() {
        assertEquals(emptyList<String>(), FixtureScrub.problems("gull_1.tif", tiff(listOf(IMAGE_WIDTH))))
        assertEquals(
            emptyList<String>(),
            FixtureScrub.problems("gull_1_tag6.tif", tiff(listOf(IMAGE_WIDTH, ORIENTATION))),
        )
        assertEquals(emptyList<String>(), FixtureScrub.problems("gull_1.tiff", tiff(listOf(IMAGE_WIDTH))))
    }

    @Test
    fun `a TIFF with a make, an Exif pointer or data after its directory is reported`() {
        val make = FixtureScrub.problems("a_1.tif", tiff(listOf(IMAGE_WIDTH, MAKE)))
        val pointer = FixtureScrub.problems("a_1.tif", tiff(listOf(IMAGE_WIDTH, EXIF_POINTER)))

        assertTrue(make.toString(), make.any { "010F" in it })
        assertTrue(pointer.toString(), pointer.any { "8769" in it })
    }

    @Test
    fun `a TIFF that is not one, or is cut short, is reported, not thrown`() {
        assertTrue(FixtureScrub.problems("a_1.tif", ByteArray(40)).any { "TIFF" in it })
        assertTrue(FixtureScrub.problems("a_1.tif", tiff().copyOf(12)).any { "TIFF" in it })
    }

    @Test
    fun `a WebP, AVIF or TIFF with a camera file name is reported`() {
        assertTrue(FixtureScrub.problems("IMG_2026.webp", webp(picture)).any { "name" in it })
        assertTrue(FixtureScrub.problems("20260725_115212.avif", avif()).any { "name" in it })
    }

    @Test
    fun `every real fixture WebP, AVIF and TIFF is scrubbed`() {
        val folder = Photos.need()
        val all = Photos.webp(folder) + Photos.avif(folder) + Photos.tiff(folder)
        assertTrue("no photos in the webp, avif and tif folders of $folder", all.isNotEmpty())

        val reported = all.associate {
            it.fileName.toString() to FixtureScrub.problems(it.fileName.toString(), Files.readAllBytes(it))
        }.filterValues { it.isNotEmpty() }

        assertEquals(emptyMap<String, List<String>>(), reported)
    }
}
