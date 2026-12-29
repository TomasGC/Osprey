package app.osprey.text

import java.util.Locale

/**
 * A language the apps are written in. Each has one text file in `:core`, a fixed [locale] for dates and numbers
 * (never the machine's), and the range of counts its grammar writes in the singular form.
 */
enum class Language(
    val tag: String,
    val locale: Locale,
    private val singular: LongRange,
) {
    ENGLISH("en", Locale.ENGLISH, 1L..1L),
    FRENCH("fr", Locale.FRANCE, 0L..1L),
    ;

    /** True when a count of [n] is written with the singular form: one in English, zero and one in French. */
    fun isOne(n: Long): Boolean = n in singular

    companion object {
        /** The language saved under [tag]; anything unknown, or nothing, gives none. */
        fun fromTag(tag: String?): Language? = entries.firstOrNull { it.tag == tag }

        /** The language of the system [locale] when the apps have it, else English. */
        fun fromSystem(locale: Locale): Language = fromTag(locale.language) ?: ENGLISH
    }
}
