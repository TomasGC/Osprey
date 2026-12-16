package app.osprey.desktop.media

import app.osprey.media.CaptureRead
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.media.utcToLocal
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import org.json.JSONObject

private const val FFPROBE_TIMEOUT_SECONDS = 30L
private val FFPROBE_TIMEOUT: Duration = Duration.ofSeconds(FFPROBE_TIMEOUT_SECONDS)

/**
 * Asks `ffprobe` for the container `creation_time` of the video at [path] and converts it from UTC to this machine's
 * local time (the POC's `video_datetime` read the UTC clock value as local time). A video with no such tag, or an
 * unparseable one, was read and holds no date. The reading failed when `ffprobe` cannot be started, times out or
 * refuses the file (#194).
 */
fun probeVideoCreationTime(
    path: Path,
    timeout: Duration = FFPROBE_TIMEOUT,
    run: (command: List<String>, timeout: Duration) -> ByteArray? = ::processOutput,
): CaptureRead {
    val command = listOf("ffprobe", "-v", "quiet", "-print_format", "json", "-show_format", path.toString())
    val json = run(command, timeout) ?: return CaptureRead.Failed
    return CaptureRead.Read(creationTime(json.toString(Charsets.UTF_8)))
}

private fun creationTime(json: String): MediaDate? {
    val raw = JSONObject(json)
        .optJSONObject("format")
        ?.optJSONObject("tags")
        ?.optString("creation_time")
        ?.takeIf { it.isNotEmpty() }
        ?: return null
    return try {
        MediaDate(utcToLocal(LocalDateTime.parse(raw.removeSuffix("Z"))), MediaDateSource.VIDEO_METADATA)
    } catch (e: DateTimeParseException) {
        null
    }
}
