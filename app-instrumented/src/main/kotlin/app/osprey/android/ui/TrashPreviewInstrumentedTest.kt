package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TRASHED = "IMG_1.jpg"
private const val SWIPE_ABOVE_BOTTOM = 400
private const val SWIPE_STEPS = 20
private val NARROW_WIDTH = 380.dp
private val NARROW_HEIGHT = 360.dp
private val ONE_PIXEL = PixelBuffer(1, 1, intArrayOf(0xFF336699.toInt()))

/** A file's preview from the Trash, in the app drawn behind the system bars (#176), over the core fakes. */
@RunWith(AndroidJUnit4::class)
class TrashPreviewInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fs = FakeFileSystemRepository()
    private val library = fs.addFolder(fs.root, "a")
    private val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private val reader = FakeMediaMetadataReader()
    private val state = AndroidAppState(fs, reader, settings, jobs, { library }, {}, systemLanguage = Language.ENGLISH)

    private fun fillTheTrash() {
        val dedupe = fs.addFolder(fs.addFolder(fs.addFolder(library, "Trash"), "2019"), "Dedupe")
        reader.setFrame(fs.addFile(dedupe, TRASHED, "x".toByteArray()), ONE_PIXEL)
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
    }

    private fun openThePreview() {
        fillTheTrash()
        composeRule.drawBehindSystemBars()
        composeRule.setContent { OspreyApp(state) }
        composeRule.runOnUiThread { state.toggleTrash() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(TRASHED).performClick()
        composeRule.waitForIdle()
    }

    private fun assertPreviewClear() = composeRule.assertClearOfSystemBars(
        top = composeRule.onNodeWithTag("viewer"),
        bottom = composeRule.onNodeWithContentDescription("Save turn"),
    )

    @Test
    fun thePreviewsPhotoAndControlsStayClearOfTheSystemBars() {
        openThePreview()

        assertPreviewClear()
    }

    @Test
    fun inLandscapeThePreviewsPhotoAndControlsStayClearOfTheSystemBars() = inLandscape {
        openThePreview()

        assertPreviewClear()
    }

    @Test
    fun inLandscapeThePhotoGetsMostOfTheHeight() = inLandscape {
        openThePreview()
        addFinishedJobs(jobs)

        composeRule.assertPhotoGetsMostOfTheHeight()
    }

    @Test
    fun inPortraitTheControlsStayBelowThePhoto() {
        openThePreview()
        addFinishedJobs(jobs)

        composeRule.assertControlsBelowThePhoto()
    }

    @Test
    fun thePreviewIsStillOpenAfterTheActivityIsMadeAgain() {
        openThePreview()

        composeRule.recreateWith { OspreyApp(state) }

        composeRule.onNodeWithTag("viewer").assertExists()
    }

    @Test
    fun backClosesThePreviewAndStaysInTheApp() {
        openThePreview()

        composeRule.assertBackClosesThePreview()
    }

    @Test
    fun inLandscapeAFileCanBeReachedAndActedOnWhileTheJobStripShows() = inLandscape {
        openThePreview()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.onAllNodesWithTag("viewer").assertCountEquals(0)
        addFinishedJobs(jobs)
        composeRule.waitForIdle()

        listOf("Restore", "Delete").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithContentDescription(TRASHED).assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("viewer").assertIsDisplayed()
    }

    @Test
    fun inANarrowWindowWiderThanTallTheFilesKeepTheirRoom() {
        fillTheTrash()
        composeRule.setContent { InWindow(NARROW_WIDTH, NARROW_HEIGHT) { TrashScreen(state, library) } }
        composeRule.runOnUiThread { state.toggleTrash() }
        composeRule.waitForIdle()

        val least = with(composeRule.density) { NARROW_WIDTH.roundToPx() / 4 }
        val width = composeRule.onNodeWithContentDescription(TRASHED).fetchSemanticsNode().size.width
        assertTrue("a file is $width px wide, it should be at least $least", width >= least)
    }

    @Test
    fun thePreviewsTickIsTheTrashSelection() {
        openThePreview()

        composeRule.onNode(isToggleable() and hasAnySibling(hasText("Select"))).assertIsOff().performClick()
            .assertIsOn()

        assertEquals(1, state.trash.selection.labels.size)
    }

    @Test
    fun aSwipeOverTheControlsDoesNotOpenTheDrawer() {
        openThePreview()

        composeRule.assertNothingBehindKeepsTheFocus()
        val y = device().displayHeight - SWIPE_ABOVE_BOTTOM
        device().swipe(1, y, device().displayWidth - 1, y, SWIPE_STEPS)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Visual Dupes").assertIsNotDisplayed()
    }

    // The job strip is under the controls: a tap on their empty part must not reach it.
    @Test
    fun aTapOnAnEmptyPartOfThePreviewDoesNotReachTheScreenBehind() {
        openThePreview()
        addFinishedJobs(jobs)
        composeRule.waitForIdle()
        val behind = composeRule.onAllNodesWithText("Dismiss")[1].onScreen()
        composeRule.assertNothingBehindKeepsTheFocus()

        device().click(behind.centerX(), behind.centerY())
        composeRule.waitForIdle()

        assertEquals(2, jobs.entries.value.size)
    }
}
