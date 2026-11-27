package app.osprey.desktop.media

import app.osprey.media.PixelBuffer
import java.nio.file.Path

/**
 * The heap a decode needs for each pixel of its picture: its bytes are held about three times over on the way to the
 * pixels. Measured on #87: decodes of 12 to 200 megapixels need between 5 and 10 bytes a pixel.
 */
private const val BYTES_PER_PIXEL = 10L

/** Renders the whole photo at a path as picture bytes (BMP or PNG), or null when it cannot: the seam tests replace. */
fun interface HeicRenderer {
    fun render(path: Path): ByteArray?

    /**
     * [render], telling [sized] how many pixels the picture has, or null when that is not known, before anything large
     * is produced: the caller may wait there until the picture fits in memory.
     */
    fun render(path: Path, sized: (pixels: Long?) -> Unit): ByteArray? {
        sized(null)
        return render(path)
    }
}

/** [path] decoded whole and upright, subsampled to [maxSide] when given; null when it could not be rendered. */
fun decodeHeicPixelBuffer(path: Path, maxSide: Int? = null, renderer: HeicRenderer = FfmpegHeicRenderer): PixelBuffer? =
    decodeWithin(sharedDecodeBudget, path, maxSide, renderer)

/** [decodeHeicPixelBuffer] taking its share of [budget] from the moment the size is known until the pixels are read. */
internal fun decodeWithin(budget: DecodeBudget, path: Path, maxSide: Int?, renderer: HeicRenderer): PixelBuffer? =
    budget.ticket().use { ticket ->
        val bytes = renderer.render(path) { pixels -> ticket.take(pixels?.times(BYTES_PER_PIXEL)) }
        bytes?.let { decodeBytesPixelBuffer(it, maxSide) }
    }
