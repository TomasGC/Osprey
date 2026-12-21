package app.osprey.media

private val ALLOWED = setOf("ftyp", "meta", "mdat")
private const val FULL_BOX_FIELDS = 4

/**
 * What an AVIF fixture still carries (#62): three top-level boxes, as a HEIC, no Exif or XMP item (its turn is the
 * container's rotation property, not an Exif entry) and none of the metadata text a HEIC is scanned for.
 */
internal object AvifScrub {

    fun problems(file: ByteArray, leaks: (String) -> List<String>): List<String> {
        val boxes = try {
            boxesIn(file, 0, file.size)
        } catch (refusal: HeicRefusal) {
            return listOf("not a readable AVIF: ${refusal.reason}")
        }
        if (boxes.firstOrNull()?.type != "ftyp") return listOf("not a readable AVIF: no ftyp box")
        val found = mutableListOf<String>()
        val unexpected = boxes.map { it.type }.filter { it !in ALLOWED }
        if (unexpected.isNotEmpty()) found += "unexpected top-level boxes: ${unexpected.joinToString(", ")}"
        val meta = boxes.firstOrNull { it.type == "meta" } ?: return found + "not a readable AVIF: no meta box"
        val from = meta.payloadAt + FULL_BOX_FIELDS
        val text = String(file, from, meta.end - from, Charsets.ISO_8859_1)
        if ("Exif" in text) found += "an Exif item in the metadata"
        if ("mime" in text) found += "an XMP item (mime) in the metadata"
        return found + leaks(text)
    }
}
