package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.ActionTab
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    private val state = AndroidAppState(fs, reader, settings, jobs, { library }, {})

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
}
