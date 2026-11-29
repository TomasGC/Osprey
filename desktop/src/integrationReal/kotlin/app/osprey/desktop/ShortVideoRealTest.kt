package app.osprey.desktop

import app.osprey.desktop.media.extractVideoFramePng
import app.osprey.desktop.media.runFfmpeg
import app.osprey.desktop.media.videoFrameCommand
import app.osprey.desktop.testing.TimedTest
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

/** Clips around the second the frame is taken at, generated and read by the real `ffmpeg` (#87). */
class ShortVideoRealTest : TimedTest() {

    private lateinit var folder: Path

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("osprey-short-video")
    }

    @After
    fun tearDown() {
        folder.toFile().deleteRecursively()
    }

    private fun clip(seconds: String): Path {
        val file = folder.resolve("clip $seconds.mp4")
        val command = listOf(
            "ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "testsrc2=s=160x120:r=30:d=$seconds",
            "-pix_fmt", "yuv420p", file.toString(),
        )
        assertEquals(0, ProcessBuilder(command).inheritIO().start().waitFor())
        return file
    }

    @Test
    fun `a clip of a second or less still gives a frame, its first`() {
        for (seconds in listOf("0.5", "1.0")) {
            val video = clip(seconds)

            val frame = extractVideoFramePng(video)

            assertNotNull("$seconds s", frame)
            assertArrayEquals("$seconds s", runFfmpeg(videoFrameCommand(video, null)), frame)
        }
    }

    @Test
    fun `a longer clip still gives the frame at one second`() {
        val video = clip("1.5")

        assertArrayEquals(runFfmpeg(videoFrameCommand(video)), extractVideoFramePng(video))
    }
}
