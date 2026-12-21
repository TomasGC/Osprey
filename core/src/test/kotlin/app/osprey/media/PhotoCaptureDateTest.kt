package app.osprey.media

import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

private const val TAKEN = "2015:03:04 05:06:07"
private const val SAVED = "2016:05:06 07:08:09"
private const val EDITED = "2023:08:09 10:11:12"
private const val UNSET = "0000:00:00 00:00:00"
private val TAKEN_AT = LocalDateTime.of(2015, 3, 4, 5, 6, 7)
private val SAVED_AT = LocalDateTime.of(2016, 5, 6, 7, 8, 9)
private val EDITED_AT = LocalDateTime.of(2023, 8, 9, 10, 11, 12)
private val ZONE = ZoneId.of("Asia/Kolkata")

/** What the date read from inside a photo gives, and what counts as damage (#209). */
class PhotoCaptureDateTest {

    private fun read(bytes: ByteArray): CaptureRead = readPhotoCaptureDate(ZONE) { ByteArrayInputStream(bytes) }

    private fun dated(at: LocalDateTime) = CaptureRead.Read(MediaDate(at, MediaDateSource.EXIF))

    private val noDate = CaptureRead.Read(null)

    private val complete = ExifSamples.tiff(original = TAKEN, digitized = SAVED, modified = EDITED)

    @Test
    fun `the original date is read first`() {
        assertEquals(dated(TAKEN_AT), read(ExifSamples.jpeg(complete)))
    }

    @Test
    fun `then the digitized date, then the date of the last edit`() {
        assertEquals(dated(SAVED_AT), read(ExifSamples.jpeg(ExifSamples.tiff(digitized = SAVED, modified = EDITED))))
        assertEquals(dated(EDITED_AT), read(ExifSamples.jpeg(ExifSamples.tiff(modified = EDITED))))
    }

    @Test
    fun `a HEIC is read like a JPEG`() {
        assertEquals(dated(TAKEN_AT), read(ExifSamples.heic(complete)))
        assertEquals(dated(TAKEN_AT), read(ExifSamples.heic(complete, metaLast = true)))
    }

    @Test
    fun `a WebP, an AVIF and a TIFF are read like a JPEG`() {
        val taken = dated(LocalDateTime.of(2019, 7, 4, 10, 11, 12))

        assertEquals(taken, read(ImageSamples.webp()))
        assertEquals(taken, read(ImageSamples.avif()))
        assertEquals(taken, read(ImageSamples.tiff()))
    }

    @Test
    fun `a WebP that ends too soon fails instead of holding no date`() {
        listOf(12, 30, 60, 100).forEach { length ->
            assertEquals("$length bytes", CaptureRead.Failed, read(ImageSamples.webp().copyOf(length)))
        }
    }

    @Test
    fun `an AVIF that ends too soon without its date fails, whatever box it ends in`() {
        val whole = ImageSamples.avif()
        listOf(60, 150, 250).forEach { length ->
            assertEquals("$length bytes", CaptureRead.Failed, read(whole.copyOf(length)))
        }
    }

    @Test
    fun `a whole AVIF without a date that cannot be opened a second time fails`() {
        val bytes = ImageSamples.avif().copyOf(150)
        listOf<() -> java.io.InputStream?>({ null }, { throw IOException("gone") }).forEach { second ->
            var opened = 0
            val read = readPhotoCaptureDate(ZONE) { if (opened++ == 0) ByteArrayInputStream(bytes) else second() }

            assertEquals(CaptureRead.Failed, read)
        }
    }

    @Test
    fun `an AVIF that ends too soon but holds its date still gives it`() {
        val whole = ImageSamples.avif()

        assertEquals(dated(LocalDateTime.of(2019, 7, 4, 10, 11, 12)), read(whole.copyOf(whole.size - 1)))
    }

    @Test
    fun `a TIFF whose directories are cut fails`() {
        assertEquals(CaptureRead.Failed, read(ImageSamples.tiff().copyOf(120)))
    }

    @Test
    fun `a capture date that is not a date is not replaced by the date of the last edit`() {
        listOf(UNSET, "xxxx:xx:xx xx:xx:xx").forEach { unreadable ->
            assertEquals(noDate, read(ExifSamples.jpeg(ExifSamples.tiff(original = unreadable, modified = EDITED))))
            assertEquals(noDate, read(ExifSamples.jpeg(ExifSamples.tiff(digitized = unreadable, modified = EDITED))))
        }
    }

    @Test
    fun `a capture date that is not a date gives way to the other capture date`() {
        assertEquals(dated(SAVED_AT), read(ExifSamples.jpeg(ExifSamples.tiff(UNSET, SAVED, EDITED))))
    }

    @Test
    fun `a healthy photo without a date has none`() {
        assertEquals(noDate, read(ExifSamples.jpeg()))
        assertEquals(noDate, read(ExifSamples.jpeg(ExifSamples.tiff())))
    }

    @Test
    fun `an error outside the Exif is not damage`() {
        assertEquals(noDate, read(ExifSamples.jpeg(null, ExifSamples.brokenColourProfile())))
    }

    @Test
    fun `a file the parser refuses or that ends too soon fails`() {
        val broken = listOf(
            "not media".toByteArray(),
            ByteArray(0),
            ByteArray(4096),
            ExifSamples.jpeg(complete).copyOf(30),
        )

        broken.forEach { assertEquals(CaptureRead.Failed, read(it)) }
    }

    @Test
    fun `Exif that cannot be read fails`() {
        assertEquals(CaptureRead.Failed, read(ExifSamples.jpeg(ExifSamples.withGarbledHeader(complete))))
    }

    @Test
    fun `an unreachable capture date fails instead of giving the date of the last edit`() {
        assertEquals(CaptureRead.Failed, read(ExifSamples.jpeg(ExifSamples.withUnreachableExifIfd(complete))))
    }

    @Test
    fun `a capture date the parser recovers is used`() {
        assertEquals(dated(TAKEN_AT), read(ExifSamples.jpeg(ExifSamples.withBadFirstOffset(complete))))
    }

    @Test
    fun `a file that cannot be opened fails`() {
        assertEquals(CaptureRead.Failed, readPhotoCaptureDate(ZONE) { null })
        assertEquals(CaptureRead.Failed, readPhotoCaptureDate(ZONE) { throw IOException("gone") })
        assertEquals(CaptureRead.Failed, readPhotoCaptureDate { throw IllegalArgumentException("no such document") })
    }
}
