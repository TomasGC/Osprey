package app.osprey.desktop.media

import app.osprey.actions.heicExtensions
import app.osprey.actions.imageExtensions
import app.osprey.actions.splitStemAndSuffix
import app.osprey.actions.videoExtensions
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.filesystem.FileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.media.readPhotoCaptureDate
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

private const val TOOL_TIMEOUT_SECONDS = 10L
private val TOOL_TIMEOUT: Duration = Duration.ofSeconds(TOOL_TIMEOUT_SECONDS)
private const val PROBE_TOOL = "ffprobe"
private val TOOLS = listOf("ffmpeg", PROBE_TOOL)

/** True when [tool] can be started and says its version. */
private fun toolStarts(tool: String): Boolean = processOutput(listOf(tool, "-version"), TOOL_TIMEOUT) != null

/**
 * Real [MediaMetadataReader] for plain Windows/Unix paths: EXIF via [readPhotoCaptureDate], video-container metadata
 * and frame extraction by shelling to `ffprobe`/`ffmpeg` ([probeVideoCreationTime], [extractVideoFramePng]) — the
 * same two binaries on PATH the POC already required, bundling them is explicitly out of scope (#10). A HEIC photo is
 * decoded by `ffmpeg` too ([decodeHeicPixelBuffer]): `ImageIO` has no reader for it, nor for a WebP or an AVIF
 * ([ffmpegImageExtensions], #62).
 */
class DesktopMediaMetadataReader(
    private val heicRenderer: HeicRenderer = FfmpegHeicRenderer,
    private val starts: (tool: String) -> Boolean = ::toolStarts,
    private val runProbe: (command: List<String>, timeout: Duration) -> ByteArray? = ::processOutput,
    private val stillFrame: (path: Path, maxSide: Int?) -> ByteArray? = ::extractStillFramePng,
) : MediaMetadataReader {

    override fun missingTool(): String? = "ffmpeg or ffprobe not found".takeUnless { TOOLS.all(starts) }

    override fun readCaptureDate(entry: FileHandle): CaptureRead {
        val path = entry.path()
        return when (extensionOf(path)) {
            in imageExtensions -> readPhotoCaptureDate { Files.newInputStream(path) }
            in videoExtensions -> readVideoDate(path)
            else -> CaptureRead.Read(null)
        }
    }

    // ffprobe is looked for only once a reading has failed, so that a scan never pays for it otherwise.
    private fun readVideoDate(path: Path): CaptureRead {
        val read = probeVideoCreationTime(path, run = runProbe)
        return if (read == CaptureRead.Failed && !starts(PROBE_TOOL)) CaptureRead.ToolMissing(PROBE_TOOL) else read
    }

    override fun rotationUnreadable(entry: FileHandle): Boolean {
        val path = entry.path()
        return extensionOf(path) in heicExtensions && heicQuarterTurns(path) == null
    }

    override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer? {
        val path = entry.path()
        return when (extensionOf(path)) {
            in heicExtensions -> decodeHeicPixelBuffer(path, maxSide, heicRenderer)
            in ffmpegImageExtensions -> stillFrame(path, maxSide)?.let { decodeBytesPixelBuffer(it, maxSide) }
            in imageExtensions -> decodeImagePixelBuffer(path, maxSide)
            in videoExtensions -> extractVideoFramePng(path)?.let { decodeBytesPixelBuffer(it, maxSide) }
            else -> null
        }
    }

    private fun extensionOf(path: Path): String = splitStemAndSuffix(path.fileName.toString()).second.lowercase()

    private fun FileHandle.path(): Path = (this as PathHandle).path
}
