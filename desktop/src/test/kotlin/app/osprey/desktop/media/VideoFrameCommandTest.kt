package app.osprey.desktop.media

import app.osprey.desktop.testing.TimedTest
import java.nio.file.Path
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFrameCommandTest : TimedTest() {

    private val video = Path.of("my videos", "MOV 1.mp4")
    private val command = videoFrameCommand(video)

    @Test
    fun `the command reads one frame a second in and writes it as PNG on stdout`() {
        assertEquals("ffmpeg", command.first())
        assertEquals("1", command[command.indexOf("-ss") + 1])
        assertEquals(video.toString(), command[command.indexOf("-i") + 1])
        assertEquals("1", command[command.indexOf("-frames:v") + 1])
        assertEquals("png", command[command.indexOf("-vcodec") + 1])
        assertTrue("-nostdin" in command)
        assertEquals("-", command.last())
    }

    @Test
    fun `without an offset the command takes the first frame`() {
        val first = videoFrameCommand(video, offsetSeconds = null)

        assertEquals(command - setOf("-ss"), first.toMutableList().apply { add(indexOf("-i"), "1") })
        assertEquals(false, "-ss" in first)
    }

    @Test
    fun `a still can be asked without ffmpeg turning it by its own tag`() {
        val still = videoFrameCommand(video, offsetSeconds = null, autorotate = false)

        assertEquals(still.indexOf("-i") - 1, still.indexOf("-noautorotate"))
        assertEquals(false, "-noautorotate" in command)
    }

    @Test
    fun `a WebP is decoded without ffmpeg's turn, an AVIF with it`() {
        assertTrue("-noautorotate" in stillFrameCommand(Path.of("a.webp"), null))
        assertTrue("-noautorotate" in stillFrameCommand(Path.of("A.WEBP"), null))
        assertEquals(false, "-noautorotate" in stillFrameCommand(Path.of("a.avif"), null))
        assertEquals(false, "-ss" in stillFrameCommand(Path.of("a.avif"), null))
    }

    @Test
    fun `a still asked at a size is shrunk by ffmpeg, to fit it and never enlarged`() {
        val sized = stillFrameCommand(Path.of("a.webp"), maxSide = 128)

        assertEquals(
            "scale='min(128,iw)':'min(128,ih)':force_original_aspect_ratio=decrease",
            sized[sized.indexOf("-vf") + 1],
        )
        assertTrue(sized.indexOf("-vf") > sized.indexOf("-i"))
    }

    @Test
    fun `a still asked whole is not scaled`() {
        assertEquals(false, "-vf" in stillFrameCommand(Path.of("a.webp"), maxSide = null))
        assertEquals(false, "-vf" in command)
    }

    /** What [videoFrame] runs, answering [answers] in turn. */
    private fun asked(vararg answers: ByteArray?, timeout: Duration = Duration.ofSeconds(30)):
        Pair<ByteArray?, List<Pair<List<String>, Duration>>> {
        val calls = mutableListOf<Pair<List<String>, Duration>>()
        val frame = videoFrame(video, timeout) { asked, left ->
            calls.add(asked to left)
            answers.getOrNull(calls.size - 1)
        }
        return frame to calls
    }

    @Test
    fun `a video with a frame at one second is asked once`() {
        val frame = byteArrayOf(1)

        val (result, calls) = asked(frame)

        assertSame(frame, result)
        assertEquals(listOf(command), calls.map { it.first })
    }

    @Test
    fun `a video with no frame there is asked for its first one, in the time that is left`() {
        val frame = byteArrayOf(2)

        val (result, calls) = asked(null, frame)

        assertSame(frame, result)
        assertEquals(listOf(command, videoFrameCommand(video, null)), calls.map { it.first })
        assertTrue("${calls[1].second}", calls[1].second <= calls[0].second && calls[1].second > Duration.ZERO)
    }

    @Test
    fun `a video with no frame at all has none`() {
        val (result, calls) = asked(null, null)

        assertNull(result)
        assertEquals(2, calls.size)
    }

    @Test
    fun `nothing more is asked once the time is used up`() {
        val (result, calls) = asked(null, byteArrayOf(3), timeout = Duration.ZERO)

        assertNull(result)
        assertEquals(1, calls.size)
    }

    @Test
    fun `the decoder gets four threads at most, said before the input it applies to`() {
        val threads = command.indexOf("-threads")

        assertTrue("$command", threads in 0 until command.indexOf("-i"))
        assertEquals("4", command[threads + 1])
    }
}
