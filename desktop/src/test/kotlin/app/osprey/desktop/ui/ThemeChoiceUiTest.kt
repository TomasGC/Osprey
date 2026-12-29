package app.osprey.desktop.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.settings.ThemeChoice
import app.osprey.text.english
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WIDTH = 800f
private const val HEIGHT = 600f
private const val PROBE_INSET = 20
private const val DARK_BELOW = 0.1f
private const val LIGHT_ABOVE = 0.5f

/** The Appearance choice of the Settings screen: System, Light or Dark, saved at once and worn by the whole app. */
@OptIn(ExperimentalTestApi::class)
class ThemeChoiceUiTest : TimedTest() {

    private lateinit var library: Path

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-theme-choice-ui")
    }

    @After
    fun tearDown() {
        library.toFile().deleteRecursively()
    }

    private fun launch() =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore()).also {
            it.settingsState.chooseOutput(library)
            it.settingsState.showing = true
        }

    @Test
    fun `Settings offers System, Light and Dark and starts on System`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }

        ThemeChoice.entries.forEach { onNodeWithText(it.title.english()).assertExists() }
        onNodeWithText(ThemeChoice.SYSTEM.title.english()).assertIsSelected()
    }

    @Test
    fun `choosing Dark saves it and marks it selected`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }

        onNodeWithText(ThemeChoice.DARK.title.english()).performClick()
        waitForIdle()

        assertEquals(ThemeChoice.DARK, state.settingsState.settings.theme)
        onNodeWithText(ThemeChoice.DARK.title.english()).assertIsSelected()
    }

    private fun luminanceWith(choice: ThemeChoice): Float {
        var luminance = -1f
        runSkikoComposeUiTest(size = Size(WIDTH, HEIGHT)) {
            val state = launch()
            state.settingsState.setTheme(choice)
            setContent { OspreyApp(state) }
            waitForIdle()
            val pixels = captureToImage().toPixelMap()
            luminance = pixels[WIDTH.toInt() - PROBE_INSET, HEIGHT.toInt() / 2].luminance()
        }
        return luminance
    }

    @Test
    fun `the chosen colours are worn whatever the device says`() {
        assertTrue(luminanceWith(ThemeChoice.DARK) < DARK_BELOW)
        assertTrue(luminanceWith(ThemeChoice.LIGHT) > LIGHT_ABOVE)
    }
}
