package app.osprey.android

import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.text.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The language is saved from the first run and can change at any time, a running job included. */
class SettingsLanguageTest {

    private val pictures = FolderSetting("tree:Pictures", FolderLocation.of("primary", "Pictures"), "Pictures")
    private val store = MemorySettingsStore()

    private fun state(system: Language, locked: Boolean = false) = SettingsState(
        store,
        locked = { locked },
        onChanged = {},
        onOutputChosen = {},
        releaseGrant = {},
        systemLanguage = system,
    )

    @Test
    fun `before start the language is the system's`() {
        assertEquals(Language.FRENCH, state(Language.FRENCH).language)
    }

    @Test
    fun `a first run takes the system language and saves it at once`() {
        val state = state(Language.FRENCH)

        state.start()

        assertEquals(Language.FRENCH, state.language)
        assertEquals(Language.FRENCH, store.stored.language)
        assertTrue(state.showing)
    }

    @Test
    fun `the saved language wins over the system's`() {
        store.stored = MediaSettings(output = pictures, language = Language.ENGLISH)
        val state = state(Language.FRENCH)

        state.start()

        assertEquals(Language.ENGLISH, state.language)
        assertEquals(Language.ENGLISH, store.stored.language)
    }

    @Test
    fun `choosing a language is saved at once, also while a job runs, and keeps the folders`() {
        store.stored = MediaSettings(output = pictures, language = Language.ENGLISH)
        val state = state(Language.ENGLISH, locked = true)
        state.start()

        state.setLanguage(Language.FRENCH)

        assertEquals(Language.FRENCH, state.language)
        assertEquals(MediaSettings(output = pictures, language = Language.FRENCH), store.stored)
    }
}
