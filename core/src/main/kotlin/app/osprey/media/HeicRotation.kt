package app.osprey.media

private const val BOX_HEADER = 8
private const val LARGE_BOX_HEADER = 16
private const val LARGE_SIZE_MARKER = 1L
private const val TO_END_OF_FILE = 0L
private const val INT_BITS = 32

// A photo's `meta` box is a few KB; the limit keeps a damaged size from asking for the memory of a video.
private const val MAX_META_BYTES = 64 * 1024 * 1024

/** What a decoder has to turn a HEIC by to show it upright (#76). */
object HeicRotation {

    /**
     * The `irot` of the primary item in anticlockwise quarter turns (0 to 3), 0 when the file has none, null when it
     * cannot be read. [read] gives up to `length` bytes from `offset`, fewer at the end of the file; only the box
     * headers and the `meta` box are asked for, never the picture data.
     */
    @Suppress("SwallowedException") // a file that cannot be read is shown as stored
    fun of(read: (offset: Long, length: Int) -> ByteArray): Int? = try {
        val meta = metaBox(read)
        val box = boxesIn(meta, 0, meta.size).first()
        HeicPrimary.irotAt(meta, box)?.let { meta.u8(it) and IROT_ANGLE_MASK } ?: 0
    } catch (ignored: HeicRefusal) {
        null
    }

    /** The bytes of the top-level `meta` box, found by walking the box headers of a file that starts with `ftyp`. */
    private fun metaBox(read: (Long, Int) -> ByteArray): ByteArray {
        var offset = 0L
        while (true) {
            var header = read(offset, BOX_HEADER)
            if (isLarge(header)) header += read(offset + BOX_HEADER, LARGE_BOX_HEADER - BOX_HEADER)
            val cursor = Cursor(header, 0, header.size)
            val declared = cursor.u32()
            val type = cursor.text()
            if (offset == 0L && type != "ftyp") refuseHeic(HeicTurn.NOT_A_HEIC)
            val size = if (declared == LARGE_SIZE_MARKER) (cursor.u32() shl INT_BITS) or cursor.u32() else declared
            if (type == "meta") return whole(read, offset, size)
            // Also refuses a box that runs to the end of the file: nothing can follow it.
            if (size < cursor.at || size > Long.MAX_VALUE - offset) refuseHeic(HeicTurn.DAMAGED)
            offset += size
        }
    }

    // Asked before the second half of a long header is read: a short one must not reach into the box's content.
    private fun isLarge(header: ByteArray): Boolean =
        header.size == BOX_HEADER && header.u32(0, true).toLong() == LARGE_SIZE_MARKER

    private fun whole(read: (Long, Int) -> ByteArray, offset: Long, size: Long): ByteArray {
        if (size == TO_END_OF_FILE) {
            val rest = read(offset, MAX_META_BYTES + 1)
            if (rest.size > MAX_META_BYTES) refuseHeic(HeicTurn.DAMAGED)
            return rest
        }
        if (size !in BOX_HEADER..MAX_META_BYTES) refuseHeic(HeicTurn.DAMAGED)
        val box = read(offset, size.toInt())
        if (box.size < size) refuseHeic(HeicTurn.DAMAGED)
        return box
    }
}
