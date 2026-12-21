package app.osprey.android.media

import android.os.Build
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.android.filesystem.AndroidFileHandle
import app.osprey.media.ExifOrientation
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

private const val FIXTURES = "/data/local/tmp/osprey-fixtures"
private const val REQUIRE_ARGUMENT = "requireFixtures"
private const val REQUIRED = "1"
private const val FRAME_SIDE = 256

/**
 * [AndroidOrientationSource] and the app's reader against real WebP, AVIF and TIFF photos on a real device (#62).
 * `gull_1` is a portrait; its `_tag6` and `_tag8` copies are stored sideways under a quarter turn, and show the same
 * portrait once turned. The photos are pushed by hand (or by CI) with `adb push Osprey-fixtures/. $FIXTURES`; without
 * them the tests are skipped, or fail when the run is given `-e requireFixtures 1`. A device decodes what its Android
 * version knows: a WebP always, an AVIF from Android 12 (S), a TIFF never, which the app shows as unavailable.
 */
@RunWith(AndroidJUnit4::class)
class AndroidRealOtherImagesInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val files = mutableListOf<File>()
    private val decodesAvif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @After
    fun tearDown() {
        files.forEach { it.delete() }
    }

    /** The photo [folder]/[name] copied into the app's cache folder, or the test is skipped (failed when required). */
    private fun photo(folder: String, name: String): AndroidFileHandle {
        val source = File("$FIXTURES/$folder", name)
        if (!source.isFile) {
            val reason = "The real photo $name is missing: push Osprey-fixtures/$folder to $FIXTURES/$folder"
            if (InstrumentationRegistry.getArguments().getString(REQUIRE_ARGUMENT) == REQUIRED) fail(reason)
            assumeTrue(reason, false)
        }
        source.copyTo(File(context.cacheDir, name).also { files += it }, overwrite = true)
        return AndroidFileHandle(DocumentFile.fromFile(context.cacheDir).findFile(name) ?: error("no $name"))
    }

    private val orientations get() = AndroidOrientationSource(context)

    @Test
    fun aRealWebpAndTiffReportTheirTag() {
        assertEquals(ExifOrientation.NORMAL, orientations.orientationOf(photo("webp", "gull_1.webp")))
        assertEquals(ExifOrientation.ROTATE_90, orientations.orientationOf(photo("webp", "gull_1_tag6.webp")))
        assertEquals(ExifOrientation.ROTATE_270, orientations.orientationOf(photo("webp", "gull_1_tag8.webp")))
        assertEquals(ExifOrientation.ROTATE_90, orientations.orientationOf(photo("tif", "gull_1_tag6.tif")))
        assertEquals(ExifOrientation.ROTATE_270, orientations.orientationOf(photo("tif", "gull_1_tag8.tif")))
    }

    @Test
    fun aRealAvifReportsItsRotationFromAndroid12() {
        val expected = if (decodesAvif) ExifOrientation.ROTATE_90 else ExifOrientation.NORMAL

        assertEquals(expected, orientations.orientationOf(photo("avif", "gull_1_tag6.avif")))
    }

    @Test
    fun theAppReaderShowsARealWebpUprightWhateverItsTag() {
        val reader = uprightAndroidMediaMetadataReader(context)

        for (name in listOf("gull_1.webp", "gull_1_tag6.webp", "gull_1_tag8.webp")) {
            val frame = reader.decodeFrame(photo("webp", name), FRAME_SIDE)

            assertNotNull(name, frame)
            assertTrue("$name is a portrait: ${frame!!.width}x${frame.height}", frame.height > frame.width)
        }
    }

    @Test
    fun theAppReaderShowsARealAvifUprightWhereTheDeviceDecodesIt() {
        val reader = uprightAndroidMediaMetadataReader(context)

        for (name in listOf("gull_1.avif", "gull_1_tag6.avif", "gull_1_tag8.avif")) {
            val frame = reader.decodeFrame(photo("avif", name), FRAME_SIDE)

            if (decodesAvif) {
                assertNotNull(name, frame)
                assertTrue("$name is a portrait: ${frame!!.width}x${frame.height}", frame.height > frame.width)
            } else {
                assertNull(name, frame)
            }
        }
    }

    @Test
    fun aRealTiffIsNeverDecodedByTheDevice() {
        val reader = uprightAndroidMediaMetadataReader(context)

        assertNull(reader.decodeFrame(photo("tif", "gull_1.tif"), FRAME_SIDE))
    }
}
