package app.osprey.media

import java.io.InputStream

private const val BOX_HEADER = 8
private const val LARGE_HEADER = 16
private const val TYPE_AT = 4
private const val LARGE_SIZE_MARKER = 1L
private const val TO_END_OF_FILE_MARKER = 0L
private const val UNSIGNED_INT = 0xFFFFFFFFL

/**
 * Whether the boxes of [stream] (an ISO base media file, as an AVIF) end where the last one says: each box is skipped
 * by its declared size, and a box or a header the stream cannot supply is a file that ends too soon (#62). The parser
 * reports nothing for an AVIF cut short, so this is how a damaged one is told from a healthy one without a date.
 */
internal fun boxesEndInTime(stream: InputStream): Boolean {
    while (true) {
        when (skipBox(stream)) {
            Step.LAST -> return true
            Step.CUT -> return false
            Step.MORE -> Unit
        }
    }
}

private enum class Step { MORE, LAST, CUT }

private fun skipBox(stream: InputStream): Step {
    val header = stream.readNBytes(BOX_HEADER)
    val size = if (header.size == BOX_HEADER) header.u32(0, true).toLong() and UNSIGNED_INT else null
    return when {
        header.isEmpty() || size == TO_END_OF_FILE_MARKER -> Step.LAST
        size == null -> Step.CUT
        size == LARGE_SIZE_MARKER -> skipLarge(stream)
        else -> skipRest(stream, size, BOX_HEADER)
    }
}

private fun skipLarge(stream: InputStream): Step {
    val large = stream.readNBytes(LARGE_HEADER - BOX_HEADER)
    if (large.size < LARGE_HEADER - BOX_HEADER) return Step.CUT
    val size = (large.u32(0, true).toLong() and UNSIGNED_INT shl Int.SIZE_BITS) or
        (large.u32(TYPE_AT, true).toLong() and UNSIGNED_INT)
    return skipRest(stream, size, LARGE_HEADER)
}

private fun skipRest(stream: InputStream, size: Long, header: Int): Step =
    if (size >= header && stream.skipFully(size - header)) Step.MORE else Step.CUT

private fun InputStream.skipFully(count: Long): Boolean {
    var left = count
    while (left > 0) {
        val skipped = skip(left)
        if (skipped > 0) {
            left -= skipped
        } else if (read() == -1) {
            return false
        } else {
            left--
        }
    }
    return true
}
