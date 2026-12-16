package app.osprey.actions

import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.failureReason
import app.osprey.media.CaptureRead
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.media.MediaMetadataReader
import java.time.LocalDateTime
import java.time.ZoneId

// Enough to reach the Exif of a JPEG, and little enough to read for every file that gave no date from inside.
private const val READ_PROBE_BYTES = 65_536

/** What a scan learns about the date of one file (#192). */
sealed interface DateResolution {
    /** The capture datetime, for a dated file only. */
    val dateTime: LocalDateTime? get() = null

    data class Dated(val date: MediaDate) : DateResolution {
        override val dateTime: LocalDateTime get() = date.dateTime
    }

    /** The file was read, and neither its content nor its name gives a date. */
    data object Undated : DateResolution

    /** The file cannot be read, so whether it holds a date is unknown: nothing is planned for it. */
    data object Unreadable : DateResolution

    /** [tool], which reads the date of this file, cannot be found: nothing is planned for it (#194). */
    data class ToolMissing(val tool: String) : DateResolution
}

/**
 * [resolveMediaDate], telling apart a file with no date from a file whose date is unknown. A file whose date could
 * not be read, or that cannot be read at all, is unreadable; one whose date needs a tool that cannot be found waits
 * for it (#194). Its name is not used in either case. A platform reader may answer "no date" to a file it cannot read
 * (#192), so when no date came from inside, the start of the file is read. A read that fails further into the file is
 * not seen.
 */
fun resolveDate(
    fs: FileSystemRepository,
    entry: FileHandle,
    name: String,
    reader: MediaMetadataReader,
    zone: ZoneId = ZoneId.systemDefault(),
): DateResolution = when (val read = reader.readCaptureDate(entry)) {
    CaptureRead.Failed -> DateResolution.Unreadable
    is CaptureRead.ToolMissing ->
        if (cannotBeRead(fs, entry)) DateResolution.Unreadable else DateResolution.ToolMissing(read.tool)
    is CaptureRead.Read -> resolutionOf(fs, entry, resolveMediaDate(read.date, name, zone))
}

private fun resolutionOf(fs: FileSystemRepository, entry: FileHandle, date: MediaDate?): DateResolution {
    val fromInside = date != null && date.source != MediaDateSource.FILENAME
    return when {
        !fromInside && cannotBeRead(fs, entry) -> DateResolution.Unreadable
        date == null -> DateResolution.Undated
        else -> DateResolution.Dated(date)
    }
}

private fun cannotBeRead(fs: FileSystemRepository, entry: FileHandle): Boolean =
    failureReason { fs.readRange(entry, 0, READ_PROBE_BYTES) } != null
