package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.settings.ThemeChoice
import app.osprey.text.Language
import app.osprey.text.english
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Appearance choice of the Settings screen on Android: System, Light or Dark, saved at once. */
@RunWith(AndroidJUnit4::class)
class ThemeChoiceInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
        state.openLibrary(fs.root)
        state.settingsState.showing = true
        composeRule.setContent { OspreyApp(state) }
        composeRule.waitForIdle()
        return state
    }

    @Test
    fun settingsStartsOnTheSystemChoice() {
        showSettings()

        ThemeChoice.entries.forEach { composeRule.onNodeWithText(it.title.english()).performScrollTo() }
        composeRule.onNodeWithText(ThemeChoice.SYSTEM.title.english()).assertIsSelected()
    }

    @Test
    fun choosingDarkIsSavedAtOnceAndMarkedSelected() {
        val state = showSettings()

        composeRule.onNodeWithText(ThemeChoice.DARK.title.english()).performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(ThemeChoice.DARK.title.english()).assertIsSelected()
        assertEquals(ThemeChoice.DARK, state.settingsState.settings.theme)
        assertEquals(ThemeChoice.DARK, saved.theme)
    }
}
