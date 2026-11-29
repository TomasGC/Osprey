package app.osprey.desktop

import app.osprey.desktop.media.HeicOutput
import app.osprey.desktop.media.decodeBytesPixelBuffer
import app.osprey.desktop.media.decodeHeicPixelBuffer
import app.osprey.desktop.media.heicRenderCommand
import app.osprey.desktop.media.runFfmpeg
import app.osprey.desktop.testing.TimedTest
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

/**
 * A picture deeper than 8 bits through the app's whole HEIC decode (#87), with the real `ffprobe` and `ffmpeg`: it must
 * give the pixels its PNG holds, as it did before 8-bit pictures started to come out as BMP. The picture is a generated
 * one-frame HEVC clip under a `.heic` name, which `ffmpeg` reads by its content.
 */
class DeepPictureRealTest : TimedTest() {

    private lateinit var folder: Path

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("osprey-deep-picture")
    }

    @After
    fun tearDown() {
        folder.toFile().deleteRecursively()
    }

    private fun picture(pixelFormat: String): Path {
        val file = folder.resolve("$pixelFormat.heic")
        val command = listOf(
            "ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "testsrc2=s=640x480:d=1", "-frames:v", "1",
            "-pix_fmt", pixelFormat, "-c:v", "libx265", "-x265-params", "log-level=none", "-f", "mp4", file.toString(),
        )
        assertEquals(0, ProcessBuilder(command).inheritIO().start().waitFor())
        return file
    }

    @Test
    fun `a 10 and a 12-bit picture decode to the pixels of their PNG`() {
        for (format in listOf("yuv420p10le", "yuv420p12le")) {
            val photo = picture(format)
            val png = decodeBytesPixelBuffer(checkNotNull(runFfmpeg(heicRenderCommand(photo, HeicOutput.PNG))))

            val decoded = decodeHeicPixelBuffer(photo)

            assertNotNull(format, decoded)
            assertEquals(format, png, decoded)
        }
    }
}
