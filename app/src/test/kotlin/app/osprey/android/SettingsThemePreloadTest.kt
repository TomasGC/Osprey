package app.osprey.android

import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The saved theme is known before the first frame, so a chosen Dark never opens in light colours. */
class SettingsThemePreloadTest {

    private val saved = MediaSettings(
        output = FolderSetting("tree:Pictures", FolderLocation.of("primary", "Pictures"), "Pictures"),
        theme = ThemeChoice.DARK,
    )
    private val store = MemorySettingsStore().also { it.stored = saved }
    private val state = SettingsState(store, locked = { false }, onChanged = {}, onOutputChosen = {}, releaseGrant = {})

    @Test
    fun `before start the theme is the system's`() {
        assertEquals(ThemeChoice.SYSTEM, state.settings.theme)
    }

    @Test
    fun `preloading takes the saved theme and nothing else`() {
        state.preloadTheme()

        assertEquals(ThemeChoice.DARK, state.settings.theme)
        assertNull(state.settings.output)
    }

    @Test
    fun `start still loads everything, theme included`() {
        state.preloadTheme()
        state.start()

        assertEquals(saved, state.settings)
    }
}
