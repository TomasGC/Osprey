package app.osprey.text

import java.text.NumberFormat
import java.util.Properties

private const val RESOURCE_FOLDER = "/texts/"
private const val RESOURCE_EXTENSION = ".properties"
private const val ONE_SUFFIX = ".one"
private const val MANY_SUFFIX = ".many"
private val PLACEHOLDER = Regex("""\{(\d+)}""")

/**
 * Every text of one [language], read from its file. A text has numbered placeholders (`{0}`, `{1}`) that
 * [get] fills in one pass, so a value is never read as a placeholder. A count has two keys, `name.one` and
 * `name.many`, and [count] picks the form the language's grammar asks for.
 */
class Texts(val language: Language, val entries: Map<String, String>) {

    /** The text under [key] with [values] in its placeholders; a missing key is a bug, so it fails. */
    fun get(key: String, vararg values: Any): String {
        val text = checkNotNull(entries[key]) { "No text for key \"$key\" in ${language.tag}" }
        return PLACEHOLDER.replace(text) { values[it.groupValues[1].toInt()].toString() }
    }

    /** The text of the count [key] for [n], written with the language's own digit grouping as `{0}`. */
    fun count(key: String, n: Long, vararg values: Any): String {
        val form = if (language.isOne(n)) ONE_SUFFIX else MANY_SUFFIX
        return get(key + form, NumberFormat.getIntegerInstance(language.locale).format(n), *values)
    }

    fun count(key: String, n: Int, vararg values: Any): String = count(key, n.toLong(), *values)

    companion object {
        /** The bundled text file of [language], read as UTF-8 whatever the platform's default charset is. */
        fun load(language: Language): Texts =
            Texts(language, read(RESOURCE_FOLDER + language.tag + RESOURCE_EXTENSION))

        internal fun read(path: String): Map<String, String> {
            val stream = checkNotNull(Texts::class.java.getResourceAsStream(path)) { "No text file $path" }
            val properties = Properties()
            stream.reader(Charsets.UTF_8).use { properties.load(it) }
            return properties.stringPropertyNames().associateWith { properties.getProperty(it) }
        }
    }
}
