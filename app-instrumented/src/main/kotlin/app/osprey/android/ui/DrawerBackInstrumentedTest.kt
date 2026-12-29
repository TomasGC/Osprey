package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunState
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import app.osprey.text.Message
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val MENU_ENTRY = SETTINGS_LABEL

/** Long enough for a loaded CI emulator to finish an activity; a passing run does not wait for it. */
private const val LEAVE_TIMEOUT_MS = 10_000L
private val T0: Instant = Instant.parse("2019-05-04T12:00:00Z")

/** The Back button around the menu, in the real app shell over the core fakes. */
@RunWith(AndroidJUnit4::class)
class DrawerBackInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val history = InMemoryJobHistoryStore()

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private fun appState(): AndroidAppState {
        val fs = FakeFileSystemRepository()
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(fs, FakeMediaMetadataReader(), settings, jobs, { null }, {}, history,
            systemLanguage = Language.ENGLISH)
        state.openLibrary(fs.root)
        return state
    }

    private fun show(state: AndroidAppState) {
        composeRule.setContent { OspreyApp(state) }
        composeRule.waitForIdle()
    }

    private fun openMenu() {
        composeRule.onNodeWithContentDescription(MENU_LABEL).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(MENU_ENTRY).assertIsDisplayed()
    }

    @Test
    fun backWithTheMenuOpenClosesTheMenuAndStaysInTheApp() {
        show(appState())
        openMenu()
        // Leaving through Back lands later (see below), so "stays" is checked before it: a handler takes Back.
        composeRule.runOnUiThread {
            val back = composeRule.activity.onBackPressedDispatcher
            assertTrue("Nothing takes Back with the menu open", back.hasEnabledCallbacks())
        }

        composeRule.pressSystemBack()

        assertFalse("Back left the app", composeRule.activity.isFinishing)
        composeRule.onNodeWithContentDescription(MENU_ENTRY).assertIsNotDisplayed()
    }

    @Test
    fun backWithTheMenuClosedStillLeavesTheApp() {
        show(appState())
        val activity = composeRule.activity

        composeRule.pressSystemBack()

        // Back on a task's root activity finishes it only when the system calls back, after onBackPressed has
        // returned. The activity is held from before Back: the rule's accessor fails once it is destroyed.
        composeRule.waitUntil("Back did not leave the app", LEAVE_TIMEOUT_MS) { activity.isFinishing }
    }

    @Test
    fun backLeavesTheAppOnceTheMenuHasBeenClosed() {
        show(appState())
        openMenu()
        composeRule.pressSystemBack()
        composeRule.onNodeWithContentDescription(MENU_ENTRY).assertIsNotDisplayed()
        val activity = composeRule.activity

        composeRule.pressSystemBack()

        composeRule.waitUntil("Back did not leave the app", LEAVE_TIMEOUT_MS) { activity.isFinishing }
    }

    @Test
    fun backClosesTheMenuBeforeTheRunOpenedBehindIt() {
        val id = history.begin(Message.Text("Rename"), T0)
        history.start(id, T0)
        history.finish(id, RunState.Done, Message.Text("Rename apply: 1 done"), T0.plusSeconds(4))
        val state = appState()
        state.toggleHistory()
        state.historyScreen.refresh()
        state.historyScreen.press(id)
        show(state)
        composeRule.onNodeWithText("Back").assertIsDisplayed()
        openMenu()

        composeRule.pressSystemBack()

        composeRule.onNodeWithContentDescription(MENU_ENTRY).assertIsNotDisplayed()
        composeRule.onNodeWithText("Back").assertIsDisplayed()
    }
}
