package app.osprey.desktop.media

import app.osprey.actions.splitStemAndSuffix
import java.nio.file.Path
import java.time.Duration

private const val FFMPEG_TIMEOUT_SECONDS = 30L
private val FFMPEG_TIMEOUT: Duration = Duration.ofSeconds(FFMPEG_TIMEOUT_SECONDS)
private const val FRAME_EXTRACTION_OFFSET_SECONDS = "1"
private const val DECODER_THREADS = "4"

/**
 * The ffmpeg call that writes the representative frame of the video at [path] on stdout, as PNG. The decoder gets
 * [DECODER_THREADS] threads: by default ffmpeg starts one per core, each holding frames, which for a 4K video was
 * some 780 MB per decode against some 300 MB with the limit, for the same frame (#87).
 */
fun videoFrameCommand(
    path: Path,
    offsetSeconds: String? = FRAME_EXTRACTION_OFFSET_SECONDS,
    autorotate: Boolean = true,
): List<String> =
    listOf("ffmpeg", "-nostdin", "-threads", DECODER_THREADS) +
        offsetSeconds?.let { listOf("-ss", it) }.orEmpty() +
        listOf("-noautorotate").filter { !autorotate } +
        listOf("-i", path.toString(), "-frames:v", "1", "-f", "image2pipe", "-vcodec", "png", "-")

/**
 * Extracts one representative frame from [path] as PNG bytes via `ffmpeg` (piped, no temp file),
 * matching the POC's `compute_video_phash`: the frame one second in, or the first one of a video that has none
 * there (#87). Both asks share [timeout]. Returns null if `ffmpeg` isn't on PATH, times out,
 * fails, or produces no output — video actions degrade gracefully rather than crashing.
 */
fun extractVideoFramePng(path: Path, timeout: Duration = FFMPEG_TIMEOUT): ByteArray? =
    videoFrame(path, timeout, ::processOutput)

/** [extractVideoFramePng] with the running of ffmpeg given, so that a test sees what is asked. */
internal fun videoFrame(path: Path, timeout: Duration, run: (List<String>, Duration) -> ByteArray?): ByteArray? {
    val deadline = System.nanoTime() + timeout.toNanos()
    return run(videoFrameCommand(path), timeout) ?: run {
        val left = Duration.ofNanos(deadline - System.nanoTime())
        if (left > Duration.ZERO) run(videoFrameCommand(path, offsetSeconds = null), left) else null
    }
}

/**
 * The ffmpeg call for a still picture (#62): no seek, and ffmpeg's own turn only for the types whose turn is certain
 * ([ffmpegTurnedImageExtensions]). Whether ffmpeg turns a WebP by its Exif tag depends on its version, so a WebP comes
 * out as stored and is turned from its tag, as a JPEG is.
 */
internal fun stillFrameCommand(path: Path): List<String> {
    val extension = splitStemAndSuffix(path.fileName.toString()).second.lowercase()
    return videoFrameCommand(path, offsetSeconds = null, autorotate = extension in ffmpegTurnedImageExtensions)
}

/**
 * The picture at [path] as PNG bytes via `ffmpeg`, for a still image that `ImageIO` cannot read (#62). It is asked for
 * once and with no seek: a still has no second to seek to, so [extractVideoFramePng] would run ffmpeg twice.
 */
fun extractStillFramePng(path: Path, timeout: Duration = FFMPEG_TIMEOUT): ByteArray? =
    processOutput(stillFrameCommand(path), timeout)
