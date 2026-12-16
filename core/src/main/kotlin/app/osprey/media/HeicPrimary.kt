package app.osprey.media

private const val FLAGS_SIZE = 3
private const val WIDE_ASSOCIATIONS = 1
private const val PROPERTY_INDEX_16 = 0x7FFF
private const val PROPERTY_INDEX_8 = 0x7F

/** The primary item of a HEIC and its properties: all a rotation needs, and part of what a turn needs. */
internal object HeicPrimary {

    /** Where the `irot` value of the primary item of [meta] is, reading nothing outside that box. */
    fun irotAt(file: ByteArray, meta: HeicBox): Int? =
        irotIn(properties(file, meta, childrenOf(file, meta)))?.payloadAt

    fun childrenOf(file: ByteArray, meta: HeicBox): List<HeicBox> =
        boxesIn(file, meta.payloadAt + HEIC_FULL_BOX_HEADER, meta.end)

    private fun List<HeicBox>.named(type: String): HeicBox =
        firstOrNull { it.type == type } ?: refuseHeic(HeicTurn.DAMAGED)

    fun properties(file: ByteArray, meta: HeicBox, children: List<HeicBox>): Found =
        propertiesOf(file, meta, children.named("iprp"), primaryItem(file, children.named("pitm")))

    fun irotIn(found: Found): HeicBox? {
        val irots = found.chosen.filter { it.type == "irot" }
        if (irots.size > 1) refuseHeic(HeicTurn.DAMAGED)
        val irot = irots.firstOrNull()
        if (irot != null && irot.end == irot.payloadAt) refuseHeic(HeicTurn.DAMAGED)
        return irot
    }

    private fun primaryItem(file: ByteArray, pitm: HeicBox): Long {
        val cursor = Cursor(file, pitm.payloadAt, pitm.end)
        val version = cursor.u8()
        cursor.skip(FLAGS_SIZE)
        return if (version == 0) cursor.u16().toLong() else cursor.u32()
    }

    class Found(val chosen: List<HeicBox>, val properties: HeicProperties?)

    /** The property boxes of the primary item; an association to a property that is not there is damage. */
    private fun propertiesOf(file: ByteArray, meta: HeicBox, iprp: HeicBox, primary: Long): Found {
        val inside = boxesIn(file, iprp.payloadAt, iprp.end)
        val ipco = inside.firstOrNull { it.type == "ipco" } ?: refuseHeic(HeicTurn.DAMAGED)
        val properties = boxesIn(file, ipco.payloadAt, ipco.end)
        val entries = inside.filter { it.type == "ipma" }.map { it to associationsOf(file, it, primary) }
        val chosen = entries.flatMap { it.second?.indexes.orEmpty() }
            .map { properties.getOrNull(it - 1) ?: refuseHeic(HeicTurn.DAMAGED) }
        val first = entries.firstOrNull { it.second != null }
        val insertion = first?.let { (ipma, entry) ->
            HeicProperties(meta, iprp, ipco, ipma, entry!!, properties.size)
        }
        return Found(chosen, insertion)
    }

    private fun associationsOf(file: ByteArray, ipma: HeicBox, primary: Long): HeicAssociations? {
        val cursor = Cursor(file, ipma.payloadAt, ipma.end)
        val version = cursor.u8()
        val wide = cursor.unsigned(FLAGS_SIZE).toInt() and WIDE_ASSOCIATIONS == WIDE_ASSOCIATIONS
        var found: HeicAssociations? = null
        repeat(cursor.u32().toInt()) {
            val item = if (version == 0) cursor.u16().toLong() else cursor.u32()
            val countAt = cursor.at
            val indexes = List(cursor.u8()) {
                if (wide) cursor.u16() and PROPERTY_INDEX_16 else cursor.u8() and PROPERTY_INDEX_8
            }
            if (item == primary) found = HeicAssociations(indexes, countAt, cursor.at, wide)
        }
        return found
    }
}
