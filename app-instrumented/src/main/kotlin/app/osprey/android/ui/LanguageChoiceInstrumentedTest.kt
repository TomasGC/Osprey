package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.ENGLISH
import app.osprey.text.Language
import app.osprey.text.Texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The language of the app on Android: the system's on a first run, a menu of flags in Settings, every text follows. */
@RunWith(AndroidJUnit4::class)
class LanguageChoiceInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val french = Texts.load(Language.FRENCH)
    private var saved = MediaSettings()

    private val store = object : SettingsStore {
        override fun load(): MediaSettings = saved

        override fun save(settings: MediaSettings) {
            saved = settings
        }

        override fun hasSavedSettings(): Boolean = true
    }

    private fun showSettings(): AndroidAppState {
        val fs = FakeFileSystemRepository()
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(fs, FakeMediaMetadataReader(), store, jobs, { null }, {},
            systemLanguage = Language.ENGLISH)
        state.settingsState.start()
        state.openLibrary(fs.root)
        state.settingsState.showing = true
        composeRule.setContent { OspreyApp(state) }
        composeRule.waitForIdle()
        return state
    }

    @Test
    fun aFirstRunTakesTheDeviceLanguageAndSavesIt() {
        showSettings()

        assertEquals(Language.ENGLISH, saved.language)
        composeRule.onNodeWithText(ENGLISH.get("settings.output")).assertExists()
    }

    @Test
    fun choosingFrenchInTheMenuSavesItAndEveryTextFollows() {
        val state = showSettings()

        composeRule.onNodeWithContentDescription("English").performClick()
        composeRule.onNodeWithContentDescription("Fran\u00e7ais").performClick()
        composeRule.waitForIdle()

        assertEquals(Language.FRENCH, state.settingsState.settings.language)
        assertEquals(Language.FRENCH, saved.language)
        composeRule.onNodeWithText(french.get("settings.output")).assertExists()
        composeRule.onNodeWithText(ENGLISH.get("settings.output")).assertDoesNotExist()
    }

    @Test
    fun aSavedFrenchIsKeptWhateverTheDeviceSays() {
        saved = MediaSettings().withLanguage(Language.FRENCH)

        showSettings()

        composeRule.onNodeWithText(french.get("settings.output")).assertExists()
    }
}
