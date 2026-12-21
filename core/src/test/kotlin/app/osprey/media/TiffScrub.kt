package app.osprey.media

private const val HEADER_SIZE = 8
private const val IFD_FIELD = 4
private const val MAGIC = 42
private const val ENTRY_COUNT_SIZE = 2
private const val ENTRY_SIZE = 12

/** Entries that describe the picture itself, plus the Orientation: the only ones a TIFF fixture may have. */
private val ALLOWED = setOf(
    0x0100, 0x0101, 0x0102, 0x0103, 0x0106, 0x0111, 0x0112, 0x0115, 0x0116, 0x0117, 0x011C, 0x0140, 0x013D, 0x0152,
    0x0153,
)

/** What a TIFF fixture still carries (#62): one directory of picture entries and an optional Orientation. */
internal object TiffScrub {

    @Suppress("SwallowedException") // a TIFF that cannot be read cannot be checked, which is what is reported
    fun problems(file: ByteArray): List<String> {
        val signature = file.size >= HEADER_SIZE && (file[0] == 'I'.code.toByte() || file[0] == 'M'.code.toByte())
        if (!signature) return listOf("not a readable TIFF: no byte order mark")
        val big = file[0] == 'M'.code.toByte()
        return try {
            if (file.u16(2, big) != MAGIC) return listOf("not a readable TIFF: no magic number")
            val ifd = file.u32(IFD_FIELD, big)
            val entries = file.u16(ifd, big)
            val tags = (0 until entries).map { file.u16(ifd + ENTRY_COUNT_SIZE + it * ENTRY_SIZE, big) }
            val unexpected = tags.filter { it !in ALLOWED }.map { "%04X".format(it) }
            val found = mutableListOf<String>()
            if (unexpected.isNotEmpty()) found += "unexpected TIFF entries: ${unexpected.joinToString(", ")}"
            if (file.u32(ifd + ENTRY_COUNT_SIZE + entries * ENTRY_SIZE, big) != 0) {
                found += "a second TIFF directory follows the first"
            }
            found
        } catch (ignored: IndexOutOfBoundsException) {
            listOf("not a readable TIFF: a directory runs past the end")
        }
    }
}
