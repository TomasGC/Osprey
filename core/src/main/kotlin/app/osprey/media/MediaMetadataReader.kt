package app.osprey.media

import app.osprey.filesystem.FileHandle

/**
 * Platform-specific media decoding: EXIF/video-container metadata and pixel decoding. `:core` reads the Exif of a
 * stream ([readPhotoCaptureDate]); opening a file, video containers and pixels are the platform's.
 */
interface MediaMetadataReader {

    /**
     * The capture datetime recorded in [entry]'s own content: EXIF for an image, container creation time for a video.
     * [CaptureRead.Read] holds no date if [entry] is neither, has no such metadata, or it's unparseable. A platform
     * that can tell says when the reading failed or a tool is missing (#194). Never falls back to the filename, see
     * [MediaDateSource].
     */
    fun readCaptureDate(entry: FileHandle): CaptureRead

    /**
     * Decodes [entry] into a [PixelBuffer]: an image, or one representative frame for a video.
     * Returns null if [entry] is neither, or decoding fails.
     *
     * [maxSide] null decodes at full resolution. Otherwise the longest side of the result is at
     * least [maxSide] when the source is that large (never upscaled), and at most about twice
     * it: platforms subsample in whole steps rather than resizing exactly.
     */
    fun decodeFrame(entry: FileHandle, maxSide: Int? = null): PixelBuffer?

    /** What this reader needs to decode and cannot find, said in a few words (#87); null when nothing is missing. */
    fun missingTool(): String? = null

    /** Whether how to turn the photo at [entry] upright could not be read, so it may be shown sideways (#206). */
    fun rotationUnreadable(entry: FileHandle): Boolean = false

    /**
     * The size in pixels of the image at [entry], read without decoding it; null when it is not an image or the size
     * is unreadable. A platform reader gives the stored size, [UprightMediaMetadataReader] the upright one (#60).
     */
    fun imageSize(entry: FileHandle): PhotoSize? = null

    /**
     * Decodes only [region] of the image at [entry], subsampled by the power of two [sampleSize] (1 = every pixel), so
     * a large photo is never held whole (#60). The region lies within [imageSize] and is in the pixels that reader
     * answers in: stored for a platform reader, upright for [UprightMediaMetadataReader]. Null when the image cannot be
     * read this way (a video, a format the decoder refuses); the caller then keeps its smaller picture.
     */
    fun decodeRegion(entry: FileHandle, region: PhotoRegion, sampleSize: Int): PixelBuffer? = null
}
