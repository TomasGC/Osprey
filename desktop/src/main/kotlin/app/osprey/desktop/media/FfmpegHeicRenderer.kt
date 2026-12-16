package app.osprey.desktop.media

import app.osprey.filesystem.ChannelRange
import app.osprey.media.HeicRotation
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Duration

private const val RENDER_TIMEOUT_SECONDS = 60L
private val RENDER_TIMEOUT: Duration = Duration.ofSeconds(RENDER_TIMEOUT_SECONDS)

/** The ffmpeg call that renders the first image of [path] on stdout, in the format of [output]. */
fun heicRenderCommand(path: Path, output: HeicOutput): List<String> =
    listOf("ffmpeg", "-nostdin", "-v", "error", "-i", path.toString(), "-frames:v", "1", "-f", "image2pipe") +
        output.arguments + "-"

/**
 * The ffprobe call that lists, as JSON, the streams of [path] and their groups: a phone HEIC keeps its tile grid in a
 * group, and each stream says how deep its pixels are.
 */
internal fun heicProbeCommand(path: Path): List<String> =
    listOf("ffprobe", "-v", "error", "-show_stream_groups", "-show_streams", "-of", "json", path.toString())

fun runFfmpeg(command: List<String>): ByteArray? = processOutput(command, RENDER_TIMEOUT)

fun probeHeicGroups(path: Path): String? = runFfmpeg(heicProbeCommand(path))?.toString(Charsets.UTF_8)

/** The `irot` of the photo at [path], null when it cannot be read. */
@Suppress("SwallowedException") // a photo that cannot be read is shown as stored, and the preview says so
internal fun heicQuarterTurns(path: Path): Int? = try {
    FileChannel.open(path, StandardOpenOption.READ).use { channel ->
        HeicRotation.of { offset, length ->
            ChannelRange.read(channel.size(), offset, length) { buffer, at -> channel.read(buffer, at) }
        }
    }
} catch (e: IOException) {
    null
}

/**
 * Real [HeicRenderer]: `ffmpeg` and `ffprobe` on PATH, the same binaries video frames already need. A phone HEIC is
 * a grid of tiles, which an ffmpeg before 8.1 decodes as its first tile only: [GridHeicRenderer] composes it. Null when
 * a binary is missing, fails, produces nothing or runs past the timeout.
 */
object FfmpegHeicRenderer : HeicRenderer by GridHeicRenderer(
    ::probeHeicGroups,
    ::runFfmpeg,
    { heicQuarterTurns(it) ?: 0 },
)
