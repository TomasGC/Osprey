package app.osprey.media

import app.osprey.filesystem.FileHandle
import java.util.Collections

/**
 * In-memory [MediaMetadataReader]: returns whatever was pre-registered for a given [FileHandle]
 * via
 * [setCaptureDateTime]/[setCaptureRead]/[setFrame], no date or frame otherwise — for `:core` planners whose tests need
 * EXIF/video-metadata/pixel results without decoding anything for real.
 */
class FakeMediaMetadataReader : MediaMetadataReader {

    private val reads = mutableMapOf<FileHandle, CaptureRead>()
    private val frames = mutableMapOf<FileHandle, PixelBuffer>()

    /** The `maxSide` of every [decodeFrame] call, in call order. A scan calls from several threads at once. */
    val requestedMaxSides: MutableList<Int?> = Collections.synchronizedList(mutableListOf())

    /** The region and sample size of every [decodeRegion] call, in call order. */
    val requestedRegions: MutableList<Pair<PhotoRegion, Int>> = Collections.synchronizedList(mutableListOf())

    fun setCaptureDateTime(entry: FileHandle, date: MediaDate) {
        reads[entry] = CaptureRead.Read(date)
    }

    fun setCaptureRead(entry: FileHandle, read: CaptureRead) {
        reads[entry] = read
    }

    fun setFrame(entry: FileHandle, frame: PixelBuffer) {
        frames[entry] = frame
    }

    override fun readCaptureDate(entry: FileHandle): CaptureRead =
        reads[entry] ?: CaptureRead.Read(null)

    override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer? {
        requestedMaxSides += maxSide
        return frames[entry]
    }

    override fun imageSize(entry: FileHandle): PhotoSize? = frames[entry]?.let { PhotoSize(it.width, it.height) }

    override fun decodeRegion(entry: FileHandle, region: PhotoRegion, sampleSize: Int): PixelBuffer? {
        requestedRegions += region to sampleSize
        return frames[entry]?.cropped(region)
    }
}
