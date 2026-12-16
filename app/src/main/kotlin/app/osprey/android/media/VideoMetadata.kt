package app.osprey.android.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.osprey.media.CaptureRead
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import java.text.ParseException
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

// Android's own documented format for MediaMetadataRetriever.METADATA_KEY_DATE.
private val VIDEO_DATE_FORMAT = SimpleDateFormat("yyyyMMdd'T'HHmmss.SSS'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}

/**
 * Video-container creation time for [uri], via [MediaMetadataRetriever] -- no ffmpeg/ffprobe
 * dependency needed on Android (unlike desktop's [app.osprey.desktop.media.probeVideoCreationTime]):
 * the platform's own media framework already reads a video's container metadata directly off a
 * SAF `Uri`. The container time is UTC; it is returned as this device's local time. A video with no
 * such metadata, or an unparseable one, was read and holds no date. The reading failed when the
 * framework refuses [uri] or finds no picture track in it (#209).
 */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
fun probeVideoCreationTime(context: Context, uri: Uri): CaptureRead {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        if (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == null) {
            CaptureRead.Failed
        } else {
            CaptureRead.Read(creationTime(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)))
        }
    } catch (e: Exception) {
        CaptureRead.Failed
    } finally {
        retriever.release()
    }
}

private fun creationTime(raw: String?): MediaDate? {
    val date = try {
        raw?.let(VIDEO_DATE_FORMAT::parse)
    } catch (e: ParseException) {
        null
    }
    return date?.let {
        MediaDate(LocalDateTime.ofInstant(it.toInstant(), ZoneId.systemDefault()), MediaDateSource.VIDEO_METADATA)
    }
}

/**
 * One representative frame of the video at [uri], for perceptual hashing -- the same role
 * desktop's `ffmpeg`-piped frame plays, via the platform's own decoder instead.
 */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
fun extractVideoFrameBitmap(context: Context, uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (e: Exception) {
        null
    } finally {
        retriever.release()
    }
}
