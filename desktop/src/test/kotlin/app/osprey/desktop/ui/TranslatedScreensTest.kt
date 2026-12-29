package app.osprey.desktop.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import app.osprey.controllers.ActionTab
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.jobs.JobState
import app.osprey.text.Language
import app.osprey.text.Texts
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WAIT_MS = 15_000L

/**
 * Every screen of the desktop app, in the smallest window it can have and in each language, filled by real scans of
 * a small library: no text is cut off, and in French none is still English (#218). Applies what each action
 * planned, so the result lines show too.
 */
@OptIn(ExperimentalTestApi::class)
class TranslatedScreensTest : TimedTest() {

    private lateinit var library: Path

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-translated-screens")
        Files.createDirectories(library.resolve("2020"))
        val trip = Files.createDirectories(library.resolve("2019/trip"))
        Files.writeString(trip.resolve("IMG_1.jpg"), "same bytes")
        Files.writeString(trip.resolve("IMG_2.jpg"), "same bytes")
        Files.writeString(library.resolve("2019/IMG_20190504_120000.jpg"), "other bytes")
    }

    @After
    fun tearDown() {
        library.toFile().deleteRecursively()
    }

    private fun launch(language: Language) =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore()).also {
            it.settingsState.chooseOutput(library)
            it.settingsState.setLanguage(language)
            it.settingsState.close()
            it.selectedYear = "2019"
        }

    private fun ComposeUiTest.idle(state: AppState) = waitUntil("the jobs end", WAIT_MS) {
        state.jobs.entries.value.all { it.state is JobState.Finished }
    }.also { waitForIdle() }

    private fun ComposeUiTest.press(language: Language, key: String) {
        onNodeWithText(Texts.load(language).get(key)).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.applyIsEnabled(language: Language): Boolean = onAllNodes(
        hasText(Texts.load(language).get("ui.apply")).and(isEnabled()),
    ).fetchSemanticsNodes().isNotEmpty()

    private val smallest = Size(MINIMUM_WINDOW_SIZE.width.value, MINIMUM_WINDOW_SIZE.height.value)

    private fun checkAll(language: Language) = runSkikoComposeUiTest(size = smallest) {
        val state = launch(language)
        setContent { OspreyApp(state) }
        waitForIdle()
        ActionTab.entries.forEach { tab ->
            state.selectedTab = tab
            waitForIdle()
            val name = "${language.tag} ${tab.name} (empty)"
            assertNoTextIsCut(name)
            assertNoRawMessage(name)
            assertNothingLeftInEnglish(name, language)
            press(language, "ui.scan")
            idle(state)
            assertNoTextIsCut("${language.tag} ${tab.name} (scanned)")
            assertNoRawMessage("${language.tag} ${tab.name} (scanned)")
            assertNothingLeftInEnglish("${language.tag} ${tab.name} (scanned)", language)
            if (applyIsEnabled(language)) {
                press(language, "ui.apply")
                idle(state)
                assertNoTextIsCut("${language.tag} ${tab.name} (applied)")
                assertNoRawMessage("${language.tag} ${tab.name} (applied)")
                assertNothingLeftInEnglish("${language.tag} ${tab.name} (applied)", language)
            }
        }
        state.settingsState.showing = true
        waitForIdle()
        assertNoTextIsCut("${language.tag} Settings")
        assertNoRawMessage("${language.tag} Settings")
        assertNothingLeftInEnglish("${language.tag} Settings", language)
        state.settingsState.showing = false
        state.toggleHistory()
        waitForIdle()
        assertNoTextIsCut("${language.tag} History")
        assertNoRawMessage("${language.tag} History")
        assertNothingLeftInEnglish("${language.tag} History", language)
        state.toggleTrash()
        waitForIdle()
        assertNoTextIsCut("${language.tag} Trash")
        assertNoRawMessage("${language.tag} Trash")
        assertNothingLeftInEnglish("${language.tag} Trash", language)
        assertTrue(true)
    }

    @Test
    fun `every screen fits in English`() = checkAll(Language.ENGLISH)

    @Test
    fun `every screen fits in French and none is left in English`() = checkAll(Language.FRENCH)
}
