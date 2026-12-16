package app.osprey.media

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

private const val TIFF_HEADER_SIZE = 8
private const val BOX_HEADER_SIZE = 8
private const val ENTRY_SIZE = 12
private const val IFD_OVERHEAD = 6 // the entry count before the entries, the next-IFD offset after them
private const val TAG_DATETIME = 0x0132
private const val TAG_EXIF_IFD = 0x8769
private const val TAG_DATETIME_ORIGINAL = 0x9003
private const val TAG_DATETIME_DIGITIZED = 0x9004
private const val TYPE_ASCII = 2
private const val TYPE_LONG = 4
private const val DATE_SIZE = 20
private const val OUTSIDE_THE_DATA = 5000
private const val ICC_HEADER_SIZE = 128

/**
 * Small photo files built by hand, holding Exif and no picture, for tests of how a capture date is read and of what
 * damage looks like (#209). Every JPEG and HEIC here is synthetic.
 */
object ExifSamples {

    /**
     * A TIFF block: IFD0 with [modified] as DateTime and a pointer to the Exif IFD, which holds [original] as
     * DateTimeOriginal and [digitized] as DateTimeDigitized. A date left null is not written.
     */
    fun tiff(original: String? = null, digitized: String? = null, modified: String? = null): ByteArray {
        val dates = listOfNotNull(
            original?.let { TAG_DATETIME_ORIGINAL to it },
            digitized?.let { TAG_DATETIME_DIGITIZED to it },
        )
        val ifd0Entries = if (modified == null) 1 else 2
        val modifiedAt = TIFF_HEADER_SIZE + IFD_OVERHEAD + ifd0Entries * ENTRY_SIZE
        val exifAt = modifiedAt + if (modified == null) 0 else DATE_SIZE
        val datesAt = exifAt + IFD_OVERHEAD + dates.size * ENTRY_SIZE
        return bytes {
            writeBytes("MM")
            writeShort(42)
            writeInt(TIFF_HEADER_SIZE)
            writeShort(ifd0Entries)
            if (modified != null) entry(TAG_DATETIME, TYPE_ASCII, DATE_SIZE, modifiedAt)
            entry(TAG_EXIF_IFD, TYPE_LONG, 1, exifAt)
            writeInt(0)
            if (modified != null) writeBytes("$modified\u0000")
            writeShort(dates.size)
            dates.forEachIndexed { index, (tag, _) -> entry(tag, TYPE_ASCII, DATE_SIZE, datesAt + index * DATE_SIZE) }
            writeInt(0)
            dates.forEach { (_, date) -> writeBytes("$date\u0000") }
        }
    }

    /** [tiff] whose byte order mark is garbled: nothing in it can be read. */
    fun withGarbledHeader(tiff: ByteArray): ByteArray = tiff.copyOf().also { "XX".toByteArray().copyInto(it) }

    /** [tiff] whose first directory offset points outside the data; a parser may still find it. */
    fun withBadFirstOffset(tiff: ByteArray): ByteArray = tiff.withIntAt(4, OUTSIDE_THE_DATA)

    /** [tiff] whose Exif IFD pointer points outside the data, so the capture dates cannot be reached. */
    fun withUnreachableExifIfd(tiff: ByteArray): ByteArray {
        val entries = tiff[TIFF_HEADER_SIZE + 1].toInt()
        val pointerValueAt = TIFF_HEADER_SIZE + 2 + (entries - 1) * ENTRY_SIZE + 8
        return tiff.withIntAt(pointerValueAt, OUTSIDE_THE_DATA)
    }

    /** A JPEG holding [tiff] as its Exif, or no Exif at all, and no picture. */
    fun jpeg(tiff: ByteArray? = null, vararg segments: ByteArray): ByteArray = bytes {
        writeShort(0xFFD8)
        if (tiff != null) write(segment(0xFFE1, "Exif\u0000\u0000".toByteArray() + tiff))
        segments.forEach { write(it) }
        writeShort(0xFFD9)
    }

    /** A healthy photo with no date inside; [content], after its end marker, tells one photo from another. */
    fun photo(content: String): ByteArray = jpeg() + content.toByteArray()

    /** The content [photo] was given, or the text of a file that is not one. */
    fun contentOf(bytes: ByteArray): String {
        val empty = jpeg()
        val isPhoto = bytes.size >= empty.size && bytes.copyOf(empty.size).contentEquals(empty)
        return String(if (isPhoto) bytes.copyOfRange(empty.size, bytes.size) else bytes)
    }

    /** A colour profile segment with an all-zero header, as some healthy photos carry: the parser reports it. */
    fun brokenColourProfile(): ByteArray =
        segment(0xFFE2, "ICC_PROFILE\u0000".toByteArray() + byteArrayOf(1, 1) + ByteArray(ICC_HEADER_SIZE + 4))

    /** A HEIC whose Exif item holds [tiff], with no picture; [metaLast] puts `meta` after `mdat`, as phones do. */
    fun heic(tiff: ByteArray, metaLast: Boolean = false): ByteArray {
        val exif = bytes {
            writeInt(6)
            writeBytes("Exif\u0000\u0000")
            write(tiff)
        }
        val fileType = box("ftyp", "heic\u0000\u0000\u0000\u0000mif1heic".toByteArray())
        val data = box("mdat", exif)
        val metaSize = if (metaLast) 0 else metaBox(0, exif.size).size
        val meta = metaBox(fileType.size + metaSize + BOX_HEADER_SIZE, exif.size)
        return fileType + if (metaLast) data + meta else meta + data
    }

    private fun metaBox(exifAt: Int, exifSize: Int): ByteArray {
        val handler = fullBox("hdlr", 0, bytes { writeInt(0); writeBytes("pict"); write(ByteArray(13)) })
        val primary = fullBox("pitm", 0, bytes { writeShort(1) })
        val items = fullBox("iinf", 0, bytes { writeShort(2); write(item(1, "hvc1")); write(item(2, "Exif")) })
        val locations = fullBox(
            "iloc",
            0,
            bytes {
                writeShort(0x4400)
                writeShort(1)
                writeShort(2)
                writeShort(0)
                writeShort(1)
                writeInt(exifAt)
                writeInt(exifSize)
            },
        )
        return fullBox("meta", 0, handler + primary + items + locations)
    }

    private fun item(id: Int, type: String) =
        fullBox("infe", 2, bytes { writeShort(id); writeShort(0); writeBytes("$type\u0000") })

    private fun fullBox(type: String, version: Int, body: ByteArray) =
        box(type, byteArrayOf(version.toByte(), 0, 0, 0) + body)

    private fun box(type: String, body: ByteArray) =
        bytes { writeInt(body.size + BOX_HEADER_SIZE); writeBytes(type); write(body) }

    private fun segment(marker: Int, body: ByteArray) =
        bytes { writeShort(marker); writeShort(body.size + 2); write(body) }

    private fun DataOutputStream.entry(tag: Int, type: Int, count: Int, value: Int) {
        writeShort(tag)
        writeShort(type)
        writeInt(count)
        writeInt(value)
    }

    private fun ByteArray.withIntAt(at: Int, value: Int): ByteArray =
        copyOf().also { bytes { writeInt(value) }.copyInto(it, at) }

    private fun bytes(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()
}
