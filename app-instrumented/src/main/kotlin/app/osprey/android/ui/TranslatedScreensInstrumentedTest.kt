package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.controllers.ActionTab
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import app.osprey.text.Texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT_MS = 15_000L

/**
 * Every screen of the Android app in each language, filled by real scans of a small library: no text is cut off, and
 * in French none is still English (#218). Applies what each action planned, so the result lines show too.
 */
@RunWith(AndroidJUnit4::class)
class TranslatedScreensInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private fun launch(language: Language): AndroidAppState {
        val fs = FakeFileSystemRepository()
        val library = fs.addFolder(fs.root, "a")
        fs.addFolder(library, "2020")
        val trip = fs.addFolder(fs.addFolder(library, "2019"), "trip")
        fs.addFile(trip, "IMG_1.jpg", "same bytes".toByteArray())
        fs.addFile(trip, "IMG_2.jpg", "same bytes".toByteArray())
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(
            fs, FakeMediaMetadataReader(), settings, jobs, { library }, {}, systemLanguage = Language.ENGLISH,
        )
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
        state.settingsState.setLanguage(language)
        state.settingsState.showing = false
        composeRule.setContent { OspreyApp(state) }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { state.selectedYear = "2019" }
        return state
    }

    private fun idle(state: AndroidAppState) {
        composeRule.waitUntil(WAIT_MS) { state.jobs.entries.value.all { it.state is JobState.Finished } }
        composeRule.waitForIdle()
    }

    private fun press(texts: Texts, key: String) {
        composeRule.onNodeWithText(texts.get(key)).performClick()
        composeRule.waitForIdle()
    }

    private fun check(screen: String, language: Language) {
        composeRule.assertNoTextIsCut(screen)
        composeRule.assertNoRawMessage(screen)
        composeRule.assertNothingLeftInEnglish(screen, language)
    }

    private fun checkAll(language: Language) {
        val texts = Texts.load(language)
        val state = launch(language)
        ActionTab.entries.forEach { tab ->
            composeRule.runOnUiThread { state.selectedTab = tab }
            composeRule.waitForIdle()
            check("${language.tag} ${tab.name} (empty)", language)
            press(texts, "ui.scan")
            idle(state)
            check("${language.tag} ${tab.name} (scanned)", language)
            val apply = composeRule.onAllNodes(hasText(texts.get("ui.apply")).and(isEnabled()))
            if (apply.fetchSemanticsNodes().isNotEmpty()) {
                press(texts, "ui.apply")
                idle(state)
                check("${language.tag} ${tab.name} (applied)", language)
            }
        }
        composeRule.runOnUiThread { state.settingsState.showing = true }
        composeRule.waitForIdle()
        check("${language.tag} Settings", language)
        composeRule.runOnUiThread { state.settingsState.showing = false }
        composeRule.runOnUiThread { state.toggleHistory() }
        composeRule.waitForIdle()
        check("${language.tag} History", language)
        composeRule.runOnUiThread { state.toggleTrash() }
        composeRule.waitForIdle()
        check("${language.tag} Trash", language)
        composeRule.onNodeWithContentDescription(texts.get("ui.menu")).performClick()
        composeRule.waitForIdle()
        check("${language.tag} Menu", language)
    }

    @Test
    fun everyScreenFitsInEnglish() = checkAll(Language.ENGLISH)

    @Test
    fun everyScreenFitsInFrenchAndNoneIsLeftInEnglish() = checkAll(Language.FRENCH)
}
