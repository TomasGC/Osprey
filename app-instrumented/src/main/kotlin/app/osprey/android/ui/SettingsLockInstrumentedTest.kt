package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.SETTINGS_LOCKED_MESSAGE
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import app.osprey.text.Message
import app.osprey.text.english
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT_MS = 10_000L

/** The Settings screen and the Trash, in the real app shell over the core fakes, around a change of output (#172). */
@RunWith(AndroidJUnit4::class)
class SettingsLockInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fs = FakeFileSystemRepository()
    private val libraries = mapOf("a" to library("a"), "b" to library("b"))
    private val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
    private val release = CountDownLatch(1)

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private val state =
        AndroidAppState(fs, FakeMediaMetadataReader(), settings, jobs, { libraries[it.reference] }, {},
            systemLanguage = Language.ENGLISH)

    @After
    fun tearDown() {
        release.countDown()
    }

    private fun library(name: String): FileHandle {
        val library = fs.addFolder(fs.root, name)
        val dedupe = listOf("Trash", "2021", "Dedupe").fold(library) { at, child -> fs.addFolder(at, child) }
        fs.addFile(dedupe, "a.jpg", name.toByteArray())
        return library
    }

    private fun folder(name: String) = FolderSetting(name, FolderLocation.of("primary", name), name)

    private fun show() {
        state.settingsState.chooseOutput(folder("a"))
        state.settingsState.addInput(folder("input"))
        composeRule.setContent { OspreyApp(state) }
        composeRule.waitForIdle()
    }

    private fun openMenu() {
        composeRule.onNodeWithContentDescription(MENU_LABEL).performClick()
        composeRule.waitForIdle()
    }

    private fun click(text: String) {
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    /** Opens [label]'s screen from the menu: History, Settings and the Trash are icons a screen reader names. */
    private fun openFromMenu(label: String) {
        openMenu()
        composeRule.onNodeWithContentDescription(label).performClick()
        composeRule.waitForIdle()
    }

    private fun settingsControls() = listOf(
        composeRule.onNodeWithText("Change"),
        composeRule.onNodeWithText("Add folder"),
        composeRule.onNodeWithContentDescription("Remove folder"),
        composeRule.onNode(isToggleable()),
    )

    @Test
    fun noSettingCanBeChangedWhileAJobRunsAndAllCanOnceItIsOver() {
        show()
        openFromMenu(SETTINGS_LABEL)
        settingsControls().forEach { it.assertIsEnabled() }
        composeRule.onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertDoesNotExist()

        jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertExists()
        settingsControls().forEach { it.assertIsNotEnabled() }

        release.countDown()
        composeRule.waitUntil(WAIT_MS) { jobs.entries.value.all { it.state is JobState.Finished } }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(SETTINGS_LOCKED_MESSAGE.english()).assertDoesNotExist()
        settingsControls().forEach { it.assertIsEnabled() }
    }

    @Test
    fun aFileTickedInOneLibraryIsNotTickedInTheNext() {
        show()
        openFromMenu(TRASH_LABEL)
        click("Select all in this tab")
        composeRule.onNodeWithText("1 selected").assertExists()

        openFromMenu(SETTINGS_LABEL)
        composeRule.runOnUiThread { state.settingsState.chooseOutput(folder("b")) }
        composeRule.waitForIdle()
        openFromMenu(TRASH_LABEL)

        composeRule.onNodeWithText("Nothing selected").assertExists()
        composeRule.onNodeWithText("Delete").assertIsNotEnabled()
    }
}
