package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.controllers.ActionTab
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val SCAN_MS = 10_000L
private const val FIRST = "IMG_1.jpg"
private const val SECOND = "IMG_2.jpg"
private val ONE_PIXEL = PixelBuffer(1, 1, intArrayOf(0xFF336699.toInt()))

/** A file's preview from a Visual Dupes group, in the app drawn behind the system bars (#176), over the core fakes. */
@RunWith(AndroidJUnit4::class)
class VisualDupesPreviewInstrumentedTest {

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

    // Two files with the same picture make one group; the scan runs as the app runs it, from its Scan button.
    private fun openThePreview() {
        val year = fs.addFolder(library, "2019")
        listOf(FIRST, SECOND).forEach { reader.setFrame(fs.addFile(year, it, it.toByteArray()), ONE_PIXEL) }
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
        state.settingsState.showing = false
        state.selectedTab = ActionTab.VISUAL
        composeRule.drawBehindSystemBars()
        composeRule.setContent { OspreyApp(state) }
        composeRule.onNodeWithText("Scan").performClick()
        composeRule.waitUntil(timeoutMillis = SCAN_MS) { state.visual.groupsIn(year).isNotEmpty() }
        composeRule.waitForIdle()
        // In landscape the group sits below the fold, as it would for anyone: scroll to it first.
        composeRule.onNodeWithContentDescription(FIRST).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun member() =
        state.visual.groupsIn(state.yearHandle()!!).single().members.single { it.name == FIRST }.handle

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
        val member = member()
        composeRule.onNodeWithContentDescription("Rotate right").performClick()
        composeRule.onNode(isToggleable() and hasAnySibling(hasText("Keep this one"))).performClick()
        val kept = state.visual.groupsIn(state.yearHandle()!!).single().keep[FIRST]

        composeRule.recreateWith { OspreyApp(state) }

        composeRule.onNodeWithTag("viewer").assertExists()
        assertEquals(1, state.viewTurns.turnsOf(member))
        assertEquals(kept, state.visual.groupsIn(state.yearHandle()!!).single().keep[FIRST])
    }

    @Test
    fun thePreviewTakesTheFocusFromTheScreenBehind() {
        openThePreview()

        composeRule.assertNothingBehindKeepsTheFocus()
    }

    @Test
    fun leavingByCloseDropsATurnThatWasNotSaved() {
        openThePreview()
        composeRule.onNodeWithContentDescription("Rotate right").performClick()

        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        assertEquals(0, state.viewTurns.turnsOf(member()))
    }

    @Test
    fun leavingByBackDropsATurnThatWasNotSaved() {
        openThePreview()
        composeRule.onNodeWithContentDescription("Rotate right").performClick()

        composeRule.assertBackClosesThePreview()

        assertEquals(0, state.viewTurns.turnsOf(member()))
    }

    @Test
    fun thePreviewsTickIsTheGroupsKeep() {
        openThePreview()
        val tick = composeRule.onNode(isToggleable() and hasAnySibling(hasText("Keep this one")))
        val kept = { state.visual.groupsIn(state.yearHandle()!!).single().keep[FIRST] }
        val before = kept()

        tick.performClick()

        assertEquals(before != true, kept())
        if (before == true) tick.assertIsOff() else tick.assertIsOn()
    }

    @Test
    fun backClosesThePreviewAndStaysInTheApp() {
        openThePreview()

        composeRule.assertBackClosesThePreview()
    }
}
