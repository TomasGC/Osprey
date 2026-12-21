package app.osprey.media

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.Directory
import com.drew.metadata.ErrorDirectory
import com.drew.metadata.Metadata
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifSubIFDDirectory
import com.drew.metadata.heif.HeifDirectory
import com.drew.metadata.webp.WebpDirectory
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * The capture date in the Exif of the photo that [open] gives, the same way on every platform: DateTimeOriginal, then
 * DateTimeDigitized, then the DateTime of the last edit, as the POC's `exif_datetime`. The date of the last edit is
 * only for a photo that holds no capture date: one whose capture date is not a date has none (#212).
 *
 * The reading fails (#209) when the photo cannot be opened, when the parser refuses it or it ends too soon, and when
 * the parser reports damaged Exif (or a WebP that ends too soon) and no capture date came out of it: the date of the
 * last edit is not used then. An error elsewhere in the file (a colour profile, which healthy photos have) is not
 * damage.
 */
fun readPhotoCaptureDate(zone: ZoneId = ZoneId.systemDefault(), open: () -> InputStream?): CaptureRead {
    // The parser throws runtime exceptions of many kinds on malformed content, and so do the storage providers that
    // open a file: whatever it is, this one file is not read and the scan goes on.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    val metadata = try {
        open()?.use(ImageMetadataReader::readMetadata)
    } catch (e: Exception) {
        null
    }
    return if (metadata == null) CaptureRead.Failed else captureDateOf(metadata, zone) { endsTooSoon(open) }
}

private fun captureDateOf(metadata: Metadata, zone: ZoneId, avifEndsTooSoon: () -> Boolean): CaptureRead {
    val exif = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory::class.java)
    val taken = exif.dateOf(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL, zone)
        ?: exif.dateOf(ExifSubIFDDirectory.TAG_DATETIME_DIGITIZED, zone)
    if (taken == null && metadata.isDamaged(avifEndsTooSoon)) return CaptureRead.Failed
    val date = taken ?: if (exif.hasCaptureDate()) null else metadata.lastEdit(zone)
    return CaptureRead.Read(date?.let { MediaDate(it, MediaDateSource.EXIF) })
}

private fun Metadata.lastEdit(zone: ZoneId): LocalDateTime? =
    getFirstDirectoryOfType(ExifIFD0Directory::class.java).dateOf(ExifIFD0Directory.TAG_DATETIME, zone)

// A capture date the photo holds but that is no date (an unset clock writes 0000:00:00) is not a missing one.
private fun Directory?.hasCaptureDate(): Boolean = this != null &&
    (containsTag(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL) || containsTag(ExifSubIFDDirectory.TAG_DATETIME_DIGITIZED))

private fun Directory?.dateOf(tag: Int, zone: ZoneId): LocalDateTime? {
    val date = this?.getDate(tag, null, TimeZone.getTimeZone(zone)) ?: return null
    return LocalDateTime.ofInstant(date.toInstant(), zone)
}

private fun Metadata.isDamaged(avifEndsTooSoon: () -> Boolean): Boolean =
    directories.any { it.isDamaged() } || isAvif() && avifEndsTooSoon()

private const val AVIF_BRAND = "avif"

private fun Metadata.isAvif(): Boolean =
    getFirstDirectoryOfType(HeifDirectory::class.java)?.getString(HeifDirectory.TAG_MAJOR_BRAND) == AVIF_BRAND

// The photo is opened a second time, only for an AVIF without a date: its boxes are walked to see that it is whole.
@Suppress("TooGenericExceptionCaught", "SwallowedException")
private fun endsTooSoon(open: () -> InputStream?): Boolean = try {
    open()?.use { !boxesEndInTime(it) } ?: true
} catch (e: Exception) {
    true
}

// A TIFF block the parser cannot start on is reported in a directory of its own, not in an Exif one, and a WebP that
// ends too soon in its own (#62). An AVIF's parser reports no error for a cut file, so its boxes are walked instead.
private fun Directory.isDamaged(): Boolean =
    (this is ExifDirectoryBase || this is ErrorDirectory || this is WebpDirectory) && hasErrors()
