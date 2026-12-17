package app.osprey.android.media

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.android.filesystem.AndroidFileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.ExifSamples
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import java.io.File
import java.time.LocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

private const val TAKEN = "2015:03:04 05:06:07"

// The start of an MP4 whose index is missing: the box that names the file type, and nothing else.
private val MP4_WITHOUT_INDEX = byteArrayOf(0, 0, 0, 16) + "ftypisom".toByteArray() + ByteArray(4)

/**
 * A damaged photo or video fails, a healthy one without a date has none (#209), with the device's own parsers. The
 * files are synthetic, written in the app's cache folder. Healthy videos are in [AndroidRealVideoInstrumentedTest].
 */
@RunWith(AndroidJUnit4::class)
class AndroidDamagedMediaInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val reader = AndroidMediaMetadataReader(context)
    private val files = mutableListOf<File>()
    private val exif = ExifSamples.tiff(original = TAKEN, modified = "2023:08:09 10:11:12")
    private val dated =
        CaptureRead.Read(MediaDate(LocalDateTime.of(2015, 3, 4, 5, 6, 7), MediaDateSource.EXIF))

    @After
    fun tearDown() {
        files.forEach { it.delete() }
    }

    private fun read(name: String, bytes: ByteArray): CaptureRead {
        File(context.cacheDir, name).also { files += it }.writeBytes(bytes)
        val doc = DocumentFile.fromFile(context.cacheDir).findFile(name) ?: error("no $name")
        return reader.readCaptureDate(AndroidFileHandle(doc))
    }

    @Test
    fun aHealthyPhotoIsDatedOrHasNoDate() {
        assertEquals(dated, read("dated.jpg", ExifSamples.jpeg(exif)))
        assertEquals(dated, read("dated.heic", ExifSamples.heic(exif)))
        // Phones write the Exif item after the picture data (#212): the stream is read once, front to back.
        assertEquals(dated, read("last.heic", ExifSamples.heic(exif, metaLast = true)))
        assertEquals(CaptureRead.Read(null), read("plain.jpg", ExifSamples.jpeg()))
    }

    @Test
    fun aCaptureDateThatIsNotADateHasNoDate() {
        val unset = ExifSamples.tiff(original = "0000:00:00 00:00:00", modified = "2023:08:09 10:11:12")

        assertEquals(CaptureRead.Read(null), read("unset.jpg", ExifSamples.jpeg(unset)))
    }

    @Test
    fun aDamagedPhotoFails() {
        val damaged = mapOf(
            "text.jpg" to "not media".toByteArray(),
            "cut.jpg" to ExifSamples.jpeg(exif).copyOf(30),
            "garbled.jpg" to ExifSamples.jpeg(ExifSamples.withGarbledHeader(exif)),
            "unreachable.jpg" to ExifSamples.jpeg(ExifSamples.withUnreachableExifIfd(exif)),
        )

        damaged.forEach { (name, bytes) -> assertEquals(name, CaptureRead.Failed, read(name, bytes)) }
    }

    @Test
    fun aVideoThatIsRefusedOrHasNoPictureTrackFails() {
        val damaged = mapOf(
            "text.mp4" to "not media".toByteArray(),
            "empty.mp4" to ByteArray(0),
            "cut.mp4" to MP4_WITHOUT_INDEX,
        )

        damaged.forEach { (name, bytes) -> assertEquals(name, CaptureRead.Failed, read(name, bytes)) }
    }

    @Test
    fun aRefusedAviHasNoDateAsSomeHealthyOnesAreRefused() {
        assertEquals(CaptureRead.Read(null), read("old_camera.avi", "not media".toByteArray()))
    }
}
