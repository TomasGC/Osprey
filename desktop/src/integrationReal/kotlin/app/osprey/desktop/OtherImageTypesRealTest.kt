package app.osprey.desktop

import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.media.ImageSamples
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

private const val UPRIGHT_WIDTH = 4
private const val UPRIGHT_HEIGHT = 8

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
}
