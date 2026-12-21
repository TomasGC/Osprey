package app.osprey.desktop

import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.fixtures.Photos
import app.osprey.media.ImageSamples
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val UPRIGHT_WIDTH = 4
private const val UPRIGHT_HEIGHT = 8
private const val PHOTO_UPRIGHT_WIDTH = 480
private const val PHOTO_UPRIGHT_HEIGHT = 640
private const val SMALL_SIDE = 160

/**
 * A WebP, an AVIF and a TIFF read by the real `ffmpeg` and `ImageIO` (#62). Each picture is 8 by 4 pixels with a
 * quarter turn in its Exif or rotation property, so a picture turned once is 4 by 8: a type turned twice or never would
 * show 8 by 4.
 */
class OtherImageTypesRealTest : TimedTest() {

    private lateinit var folder: Path

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("osprey-other-image-types")
    }

    @After
    fun tearDown() {
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `each type is decoded and turned upright exactly once`() {
        val samples = mapOf(
            "photo.webp" to ImageSamples.webp(),
            "photo.avif" to ImageSamples.avif(),
            "photo.tiff" to ImageSamples.tiff(),
            "photo.tif" to ImageSamples.tiff(),
        )
        val reader = uprightDesktopMediaMetadataReader()

        for ((name, bytes) in samples) {
            val frame = reader.decodeFrame(PathHandle(Files.write(folder.resolve(name), bytes)), maxSide = null)

            assertNotNull(name, frame)
            assertEquals(name, UPRIGHT_WIDTH, frame!!.width)
            assertEquals(name, UPRIGHT_HEIGHT, frame.height)
        }
    }

    private fun realPhotos() = Photos.need().let { Photos.webp(it) + Photos.avif(it) + Photos.tiff(it) }

    @Test
    fun `a real photo of each type shows upright, whether it is stored upright or sideways under a tag`() {
        val photos = realPhotos().filter { it.fileName.toString().startsWith("gull_1") }
        assertTrue("no WebP, AVIF or TIFF fixtures", photos.isNotEmpty())
        val reader = uprightDesktopMediaMetadataReader()

        for (photo in photos) {
            val frame = reader.decodeFrame(PathHandle(photo), maxSide = null)

            assertNotNull(photo.fileName.toString(), frame)
            assertEquals(photo.fileName.toString(), PHOTO_UPRIGHT_WIDTH, frame!!.width)
            assertEquals(photo.fileName.toString(), PHOTO_UPRIGHT_HEIGHT, frame.height)
        }
    }

    @Test
    fun `a real photo is decoded at the size asked, never above it and in proportion`() {
        val reader = uprightDesktopMediaMetadataReader()
        val narrow = SMALL_SIDE * PHOTO_UPRIGHT_WIDTH / PHOTO_UPRIGHT_HEIGHT

        for (photo in realPhotos().filter { it.fileName.toString().startsWith("gull_1_tag6") }) {
            val frame = reader.decodeFrame(PathHandle(photo), maxSide = SMALL_SIDE)

            assertNotNull(photo.fileName.toString(), frame)
            assertEquals(photo.fileName.toString(), SMALL_SIDE, maxOf(frame!!.width, frame.height))
            assertEquals(photo.fileName.toString(), narrow, minOf(frame.width, frame.height))
        }
    }
}
