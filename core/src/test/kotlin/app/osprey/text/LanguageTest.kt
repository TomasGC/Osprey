package app.osprey.text

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageTest {

    @Test
    fun `each language has a tag and a fixed locale`() {
        assertEquals("en", Language.ENGLISH.tag)
        assertEquals(Locale.ENGLISH, Language.ENGLISH.locale)
        assertEquals("fr", Language.FRENCH.tag)
        assertEquals(Locale.FRANCE, Language.FRENCH.locale)
    }

    @Test
    fun `a saved tag gives its language, anything else gives none`() {
        assertEquals(Language.FRENCH, Language.fromTag("fr"))
        assertEquals(Language.ENGLISH, Language.fromTag("en"))
        assertNull(Language.fromTag("de"))
        assertNull(Language.fromTag(null))
    }

    @Test
    fun `the system language is used when it is English or French`() {
        assertEquals(Language.FRENCH, Language.fromSystem(Locale.FRANCE))
        assertEquals(Language.FRENCH, Language.fromSystem(Locale.CANADA_FRENCH))
        assertEquals(Language.ENGLISH, Language.fromSystem(Locale.US))
    }

    @Test
    fun `any other system language falls back to English`() {
        assertEquals(Language.ENGLISH, Language.fromSystem(Locale.GERMANY))
        assertEquals(Language.ENGLISH, Language.fromSystem(Locale.ROOT))
    }

    @Test
    fun `English counts only one as singular`() {
        assertTrue(Language.ENGLISH.isOne(1))
        assertFalse(Language.ENGLISH.isOne(0))
        assertFalse(Language.ENGLISH.isOne(2))
    }

    @Test
    fun `French counts zero and one as singular`() {
        assertTrue(Language.FRENCH.isOne(0))
        assertTrue(Language.FRENCH.isOne(1))
        assertFalse(Language.FRENCH.isOne(2))
    }
}
