package app.osprey.desktop.media

import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.media.CaptureRead
import app.osprey.media.ExifSamples
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.media.utcToLocal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import javax.imageio.ImageIO

class DesktopMediaMetadataReaderTest : TimedTest() {

    private lateinit var tempDir: Path
    private val reader = DesktopMediaMetadataReader()

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("osprey-reader-test")
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    private fun file(name: String) = PathHandle(Files.write(tempDir.resolve(name), byteArrayOf(1, 2, 3)))

    @Test
    fun `a file that is neither an image nor a video has no capture date`() {
        assertEquals(CaptureRead.Read(null), reader.readCaptureDate(file("notes.txt")))
    }

    @Test
    fun `a file that is neither an image nor a video has no frame`() {
        assertNull(reader.decodeFrame(file("notes.txt"), maxSide = null))
        assertNull(reader.decodeFrame(file("README"), maxSide = 128))
    }

    private fun png(width: Int, height: Int): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    @Test
    fun `a HEIC frame comes from the renderer, not from ImageIO`() {
        val heicReader = DesktopMediaMetadataReader(HeicRenderer { png(6, 4) })

        val frame = heicReader.decodeFrame(file("IMG_0001.HEIC"), maxSide = null)

        assertEquals(6, frame!!.width)
        assertEquals(4, frame.height)
    }

    @Test
    fun `a HEIC that cannot be rendered has no frame`() {
        val heicReader = DesktopMediaMetadataReader(HeicRenderer { null })

        assertNull(heicReader.decodeFrame(file("IMG_0001.heic"), maxSide = 512))
    }

    @Test
    fun `an image that is not a HEIC never reaches the renderer`() {
        val heicReader = DesktopMediaMetadataReader(HeicRenderer { error("not for a JPEG") })

        assertNull(heicReader.decodeFrame(file("broken.jpg"), maxSide = null))
    }

    @Test
    fun `an image that cannot be read has a failed reading and no frame`() {
        val broken = file("broken.JPG")

        assertEquals(CaptureRead.Failed, reader.readCaptureDate(broken))
        assertNull(reader.decodeFrame(broken, maxSide = null))
    }

    @Test
    fun `a HEIF frame comes from the renderer too`() {
        val heifReader = DesktopMediaMetadataReader(HeicRenderer { png(6, 4) })

        val frame = heifReader.decodeFrame(file("IMG_0001.HEIF"), maxSide = null)

        assertEquals(6, frame!!.width)
        assertEquals(4, frame.height)
    }

    @Test
    fun `no tool is missing when every one of them starts`() {
        val asked = mutableListOf<String>()

        assertNull(DesktopMediaMetadataReader(starts = { asked.add(it) }).missingTool())
        assertEquals(listOf("ffmpeg", "ffprobe"), asked)
    }

    @Test
    fun `either tool that cannot be started is said missing`() {
        for (absent in listOf("ffmpeg", "ffprobe")) {
            val reader = DesktopMediaMetadataReader(starts = { it != absent })

            assertEquals(absent, "ffmpeg or ffprobe not found", reader.missingTool())
        }
    }

    private fun probing(output: String?, ffprobeStarts: Boolean = true) = DesktopMediaMetadataReader(
        starts = { ffprobeStarts },
        runProbe = { _, _ -> output?.toByteArray() },
    )

    @Test
    fun `a video without ffprobe says which tool is missing`() {
        val reader = probing(null, ffprobeStarts = false)

        assertEquals(CaptureRead.ToolMissing("ffprobe"), reader.readCaptureDate(file("a.mp4")))
    }

    @Test
    fun `a video that ffprobe cannot read has a failed reading`() {
        assertEquals(CaptureRead.Failed, probing(null).readCaptureDate(file("a.mp4")))
    }

    @Test
    fun `the creation time ffprobe answers is the date, in local time`() {
        val json = """{"format":{"tags":{"creation_time":"2019-06-15T10:00:00.000000Z"}}}"""
        val expected = MediaDate(utcToLocal(LocalDateTime.of(2019, 6, 15, 10, 0)), MediaDateSource.VIDEO_METADATA)

        assertEquals(CaptureRead.Read(expected), probing(json).readCaptureDate(file("a.mp4")))
    }

    @Test
    fun `a video with no creation time was read and holds no date`() {
        assertEquals(CaptureRead.Read(null), probing("""{"format":{}}""").readCaptureDate(file("a.mp4")))
    }

    @Test
    fun `a photo never waits for ffprobe`() {
        val reader = probing(null, ffprobeStarts = false)

        val photo = PathHandle(Files.write(tempDir.resolve("a.jpg"), ExifSamples.jpeg()))

        assertEquals(CaptureRead.Read(null), reader.readCaptureDate(photo))
    }
}
