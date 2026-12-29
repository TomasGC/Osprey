package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.navigation.MENU_LABEL
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.settings.YEAR_LOCKED_MESSAGE
import app.osprey.text.Language
import app.osprey.text.Message
import app.osprey.text.english
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT_MS = 10_000L

/** The drawer's year picker and the Flatten pane over the core fakes: a scan belongs to its year (#174). */
@RunWith(AndroidJUnit4::class)
class StaleScanInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fs = FakeFileSystemRepository()
    private val library = fs.addFolder(fs.root, "a")
    private val year2019 = fs.addFolder(library, "2019")
    private val trip = fs.addFolder(year2019, "trip")
    private val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
    private val release = CountDownLatch(1)

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private val state = AndroidAppState(fs, FakeMediaMetadataReader(), settings, jobs, { library }, {},
        systemLanguage = Language.ENGLISH)

    @After
    fun tearDown() {
        release.countDown()
    }

    private fun show() {
        fs.addFolder(library, "2020")
        fs.addFile(trip, "IMG_1.jpg", "x".toByteArray())
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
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

    private fun scanFlattenOn2019() {
        openMenu()
        click("Flatten")
        composeRule.runOnUiThread { state.selectedYear = "2019" }
        click("Scan")
        composeRule.waitUntil(WAIT_MS) {
            composeRule.onAllNodesWithText("count=1").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun pickingAnotherYearEmptiesThePaneAndGreysApply() {
        show()
        scanFlattenOn2019()
        composeRule.onNodeWithText("Apply").assertIsEnabled()

        openMenu()
        click("2019")
        click("2020")

        composeRule.onNodeWithText("count=1").assertDoesNotExist()
        composeRule.onNodeWithText("Apply").assertIsNotEnabled()
        assertEquals("the file did not move", listOf("IMG_1.jpg"), fs.list(trip).map { it.name })
    }

    @Test
    fun theItemsUnderTheYearPickerDoNotMoveWhenAJobStartsOrEnds() {
        show()
        openMenu()
        val free = composeRule.onNodeWithText("Dedupe").fetchSemanticsNode().positionInRoot

        jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertExists()
        val locked = composeRule.onNodeWithText("Dedupe").fetchSemanticsNode().positionInRoot

        assertEquals(free, locked)
    }

    @Test
    fun theYearCannotBePickedWhileAJobRunsAndThePickerSaysWhy() {
        show()
        openMenu()
        composeRule.onNodeWithText("2020").assertIsEnabled()
        composeRule.onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertDoesNotExist()

        jobs.enqueue(Message.Text("Probe")) {
            release.await(WAIT_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("2020").assertIsNotEnabled()
        composeRule.onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertExists()

        release.countDown()
        composeRule.waitUntil(WAIT_MS) { jobs.entries.value.all { it.state is JobState.Finished } }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("2020").assertIsEnabled()
        composeRule.onNodeWithText(YEAR_LOCKED_MESSAGE.english()).assertDoesNotExist()
    }
}
