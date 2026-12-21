package app.osprey.media

private const val RIFF_HEADER = 12
private const val CHUNK_HEADER = 8
private const val TYPE_SIZE = 4
private const val SIZE_AT = 4
private const val EXIF_PREFIX_SIZE = 6
private const val TIFF_IFD_FIELD = 4
private const val ENTRY_COUNT_SIZE = 2
private const val ENTRY_SIZE = 12
private const val NEXT_IFD_SIZE = 4
private const val ORIENTATION_TAG = 0x0112
private val EXIF_PREFIX = "Exif\u0000\u0000".toByteArray()

/** Chunks a WebP may keep: the picture, its size and its transparency; the Exif chunk is checked on its own. */
private val PICTURE_CHUNKS = setOf("VP8 ", "VP8L", "VP8X", "ALPH")

/** What a WebP fixture still carries (#62): any chunk beyond the picture, and an Exif chunk with more than a turn. */
internal object WebpScrub {

    fun problems(file: ByteArray): List<String> {
        val signature = file.size >= RIFF_HEADER && String(file, 0, TYPE_SIZE) == "RIFF" &&
            String(file, CHUNK_HEADER, TYPE_SIZE) == "WEBP"
        if (!signature) return listOf("not a readable WebP: no RIFF signature")
        val found = mutableListOf<String>()
        val unexpected = mutableListOf<String>()
        var at = RIFF_HEADER
        while (at < file.size) {
            val size = if (at + CHUNK_HEADER <= file.size) file.u32(at + SIZE_AT, false) else -1
            if (size < 0 || at + CHUNK_HEADER + size > file.size) {
                return found + "not a readable WebP: a chunk is cut short"
            }
            val type = String(file, at, TYPE_SIZE, Charsets.ISO_8859_1)
            val body = at + CHUNK_HEADER
            when (type) {
                in PICTURE_CHUNKS -> Unit
                "EXIF" -> found += exifProblems(file, body, body + size)
                else -> unexpected += type
            }
            at = body + size + size % 2
        }
        if (unexpected.isNotEmpty()) found += "unexpected WebP chunks: ${unexpected.joinToString(", ")}"
        return found
    }

    @Suppress("SwallowedException") // an Exif that cannot be read cannot be checked, which is what is reported
    private fun exifProblems(file: ByteArray, body: Int, end: Int): List<String> = try {
        val tiff = if (file.startsWith(EXIF_PREFIX, body)) body + EXIF_PREFIX_SIZE else body
        val big = file[tiff] != 'I'.code.toByte()
        val ifd = tiff + file.u32(tiff + TIFF_IFD_FIELD, big)
        val entries = file.u16(ifd, big)
        when {
            entries != 1 -> listOf("the Exif holds $entries entries, only the orientation is allowed")
            file.u16(ifd + ENTRY_COUNT_SIZE, big) != ORIENTATION_TAG -> listOf("the Exif has no Orientation entry")
            ifd + ENTRY_COUNT_SIZE + ENTRY_SIZE + NEXT_IFD_SIZE < end -> listOf(
                "the Exif holds data after the orientation entry",
            )
            else -> emptyList()
        }
    } catch (ignored: IndexOutOfBoundsException) {
        listOf("the Exif cannot be read, so it cannot be checked")
    }

    private fun ByteArray.startsWith(prefix: ByteArray, at: Int) =
        at + prefix.size <= size && prefix.indices.all { this[at + it] == prefix[it] }
}
