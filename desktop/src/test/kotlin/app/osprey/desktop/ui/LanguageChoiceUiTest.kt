package app.osprey.desktop.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.text.ENGLISH
import app.osprey.text.Language
import app.osprey.text.Texts
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The two flags of Settings: each names its language, marks the one in use, and changes every text at once. */
@OptIn(ExperimentalTestApi::class)
class LanguageChoiceUiTest : TimedTest() {

    private val french = Texts.load(Language.FRENCH)
    private lateinit var library: Path

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-language-choice-ui")
    }

    @After
    fun tearDown() {
        library.toFile().deleteRecursively()
    }

    private fun launch(system: Language = Language.ENGLISH) = AppState(
        DesktopFileSystemRepository(),
        DesktopMediaMetadataReader(),
        FakeSettingsStore(),
        systemLanguage = system,
    ).also {
        it.settingsState.chooseOutput(library)
        it.settingsState.showing = true
    }

    @Test
    fun `Settings has one flag per language, named in its own language, the one in use selected`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }

        onNodeWithContentDescription("English").assertIsSelected()
        onNodeWithContentDescription("Fran\u00e7ais").assertExists()
    }

    @Test
    fun `choosing the French flag saves French and every text follows`() = runComposeUiTest {
        val state = launch()
        setContent { OspreyApp(state) }

        onNodeWithContentDescription("Fran\u00e7ais").performClick()
        waitForIdle()

        assertEquals(Language.FRENCH, state.settingsState.settings.language)
        onNodeWithContentDescription("Fran\u00e7ais").assertIsSelected()
        onNodeWithText(french.get("ui.settings")).assertExists()
        onNodeWithText(ENGLISH.get("ui.settings")).assertDoesNotExist()
        onNodeWithText(french.get("settings.output")).assertExists()
    }

    @Test
    fun `a French system starts in French and the language is saved at once`() = runComposeUiTest {
        val state = launch(system = Language.fromSystem(Locale.FRANCE))
        state.settingsState.start()
        state.settingsState.showing = true
        setContent { OspreyApp(state) }

        onNodeWithText(french.get("settings.output")).assertExists()
        assertEquals(Language.FRENCH, state.settingsState.settings.language)
    }
}
