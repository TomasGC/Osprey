package app.osprey.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFilesTest {

    private val placeholder = Regex("""\{\d+}""")

    private fun placeholdersOf(text: String): Set<String> = placeholder.findAll(text).map { it.value }.toSet()

    private val english = Texts.load(Language.ENGLISH).entries

    private companion object {
        const val ONE = ".one"
        const val MANY = ".many"
    }

    @Test
    fun `every language has a text file`() {
        Language.entries.forEach { assertTrue("${it.tag} has no entries", Texts.load(it).entries.isNotEmpty()) }
    }

    @Test
    fun `every language has exactly the keys of English`() {
        Language.entries.forEach { language ->
            val keys = Texts.load(language).entries.keys
            assertEquals("${language.tag} lacks keys", emptySet<String>(), english.keys - keys)
            assertEquals("${language.tag} has extra keys", emptySet<String>(), keys - english.keys)
        }
    }

    @Test
    fun `every placeholder of English is in the other languages and none is added`() {
        Language.entries.forEach { language ->
            Texts.load(language).entries.forEach { (key, text) ->
                assertEquals("${language.tag}: $key", placeholdersOf(english.getValue(key)), placeholdersOf(text))
            }
        }
    }

    @Test
    fun `a count has both its one and its many form`() {
        Language.entries.forEach { language ->
            val keys = Texts.load(language).entries.keys
            keys.filter { it.endsWith(ONE) }.forEach { assertHas(language, keys, twin(it, ONE, MANY)) }
            keys.filter { it.endsWith(MANY) }.forEach { assertHas(language, keys, twin(it, MANY, ONE)) }
        }
    }

    private fun assertHas(language: Language, keys: Set<String>, key: String) =
        assertTrue("${language.tag} lacks $key", key in keys)

    private fun twin(key: String, from: String, to: String) = key.removeSuffix(from) + to

    @Test
    fun `no text is blank`() {
        Language.entries.forEach { language ->
            val texts = Texts.load(language).entries
            texts.forEach { (key, text) -> assertTrue("${language.tag}: $key", text.isNotBlank()) }
        }
    }

    @Test
    fun `accented French is read as UTF-8`() {
        assertEquals("Français", Texts.load(Language.FRENCH).get("language.name"))
        assertEquals("English", Texts.load(Language.ENGLISH).get("language.name"))
    }
}
