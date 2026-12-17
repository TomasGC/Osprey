package app.osprey.android.media

import android.os.Build
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.android.filesystem.AndroidFileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.ExifOrientation
import app.osprey.media.ImageSamples
import app.osprey.media.MediaDateSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDateTime

private const val WIDTH = 8
private const val HEIGHT = 4

/**
 * What this device does with a WebP, an AVIF and a TIFF photo (#62): the capture date and the orientation it reads, and
 * whether its decoder opens the picture. The files are whole pictures of 8 by 4 pixels from [ImageSamples], written to
 * the app's cache folder, not through a storage grant: the readers only need a document they can open.
 */
@RunWith(AndroidJUnit4::class)
class AndroidOtherImageTypesInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val reader = AndroidMediaMetadataReader(context)
    private val orientations = AndroidOrientationSource(context)
    private lateinit var folder: File

    @Before
    fun setUp() {
        folder = File(context.cacheDir, "other-image-types").apply { deleteRecursively() }
        check(folder.mkdirs()) { "could not create $folder" }
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun handle(name: String, bytes: ByteArray): AndroidFileHandle {
        val file = File(folder, name).apply { writeBytes(bytes) }
        return AndroidFileHandle(DocumentFile.fromFile(file))
    }

    private val samples: Map<String, ByteArray> by lazy {
        mapOf(
            "photo.webp" to ImageSamples.webp(),
            "photo.avif" to ImageSamples.avif(),
            "photo.tiff" to ImageSamples.tiff(),
        )
    }

    @Test
    fun theCaptureDateOfEachTypeIsReadFromItsExif() {
        samples.forEach { (name, bytes) ->
            val date = (reader.readCaptureDate(handle(name, bytes)) as CaptureRead.Read).date

            assertNotNull(name, date)
            assertEquals(name, MediaDateSource.EXIF, date!!.source)
            assertEquals(name, LocalDateTime.of(2019, 7, 4, 10, 11, 12), date.dateTime)
        }
    }

    @Test
    fun theOrientationOfAWebpIsReadFromItsExif() {
        assertEquals(ExifOrientation.ROTATE_90, orientations.orientationOf(handle("photo.webp", ImageSamples.webp())))
    }

    @Test
    fun theOrientationOfATiffIsReadFromItsExif() {
        assertEquals(ExifOrientation.ROTATE_90, orientations.orientationOf(handle("photo.tiff", ImageSamples.tiff())))
    }

    // Before Android 12 the platform reads no turn from an AVIF and decodes none: there is no picture to turn.
    @Test
    fun theOrientationOfAnAvifIsReadFromAndroid12On() {
        val fromAndroid12 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val expected = if (fromAndroid12) ExifOrientation.ROTATE_90 else ExifOrientation.NORMAL

        assertEquals(expected, orientations.orientationOf(handle("photo.avif", ImageSamples.avif())))
    }

    @Test
    fun aWebpIsDecodedByThePlatform() {
        val frame = reader.decodeFrame(handle("photo.webp", ImageSamples.webp()))

        assertNotNull(frame)
        assertEquals(WIDTH, frame!!.width)
        assertEquals(HEIGHT, frame.height)
    }

    // The decoder leaves the picture as stored (8 by 4): Osprey turns it, once, from the orientation it reads.
    @Test
    fun anAvifIsDecodedFromAndroid12OnAndNotBefore() {
        val frame = reader.decodeFrame(handle("photo.avif", ImageSamples.avif()))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            assertNotNull(frame)
            assertEquals(WIDTH, frame!!.width)
            assertEquals(HEIGHT, frame.height)
        } else {
            assertNull(frame)
        }
    }

    @Test
    fun aTiffIsNotDecodedByThePlatform() {
        assertNull(reader.decodeFrame(handle("photo.tiff", ImageSamples.tiff())))
    }
}
