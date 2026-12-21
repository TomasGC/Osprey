package app.osprey.desktop.media

import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.media.CaptureRead
import app.osprey.media.ExifSamples
import app.osprey.media.ImageSamples
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.media.utcToLocal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    private fun stillReader(still: (Path, Int?) -> ByteArray?) = DesktopMediaMetadataReader(stillFrame = still)

    @Test
    fun `a WebP or an AVIF frame comes from ffmpeg, not from ImageIO`() {
        val stills = mutableListOf<String>()
        val ffmpegReader = stillReader { path, _ -> png(6, 4).also { stills += path.fileName.toString() } }

        for (name in listOf("a.webp", "b.AVIF")) {
            val frame = ffmpegReader.decodeFrame(file(name), maxSide = null)

            assertEquals(name, 6, frame!!.width)
            assertEquals(name, 4, frame.height)
        }
        assertEquals(listOf("a.webp", "b.AVIF"), stills)
    }

    @Test
    fun `ffmpeg is asked for the size the frame is wanted at, so that a large photo is never decoded whole`() {
        val asked = mutableListOf<Int?>()
        val ffmpegReader = stillReader { _, maxSide -> png(6, 4).also { asked += maxSide } }

        ffmpegReader.decodeFrame(file("a.webp"), maxSide = 128)
        ffmpegReader.decodeFrame(file("b.avif"), maxSide = null)

        assertEquals(listOf<Int?>(128, null), asked)
    }

    @Test
    fun `a WebP or an AVIF that ffmpeg cannot decode has no frame`() {
        val ffmpegReader = stillReader { _, _ -> null }

        assertNull(ffmpegReader.decodeFrame(file("a.webp"), maxSide = 128))
        assertNull(ffmpegReader.decodeFrame(file("a.avif"), maxSide = null))
    }

    @Test
    fun `a TIFF is decoded by ImageIO and never reaches ffmpeg`() {
        val ioReader = stillReader { _, _ -> error("not for a TIFF") }

        val frame = ioReader.decodeFrame(PathHandle(Files.write(tempDir.resolve("a.tif"), ImageSamples.tiff())), null)

        assertNotNull(frame)
    }

    @Test
    fun `the capture date of a WebP, an AVIF and a TIFF is read from its Exif`() {
        val expected = MediaDate(LocalDateTime.of(2019, 7, 4, 10, 11, 12), MediaDateSource.EXIF)
        val samples = mapOf(
            "a.webp" to ImageSamples.webp(),
            "a.avif" to ImageSamples.avif(),
            "a.tiff" to ImageSamples.tiff(),
            "a.TIF" to ImageSamples.tiff(),
        )

        for ((name, bytes) in samples) {
            val photo = PathHandle(Files.write(tempDir.resolve(name), bytes))

            assertEquals(name, CaptureRead.Read(expected), reader.readCaptureDate(photo))
        }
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
