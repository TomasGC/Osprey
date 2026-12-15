package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.controllers.ActionTab
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.navigation.HISTORY_ICON
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.SETTINGS_ICON
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_ICON
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val SHORT_SCREEN_DP = 500

/** [content] on a screen at most [SHORT_SCREEN_DP] tall, whatever the device has. */
@Composable
private fun ShortScreen(content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val capped = constraints.copy(maxHeight = minOf(constraints.maxHeight, SHORT_SCREEN_DP.dp.roundToPx()))
        val placeables = measurables.map { it.measure(capped) }
        layout(placeables.maxOf { it.width }, placeables.maxOf { it.height }) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}

/**
 * The drawer (#79) on a screen shorter than its content: a library and a year make it taller than a phone, and every
 * item, History included, must still be reachable. History, Settings and the Trash are icons only, one row, named for a
 * screen reader (#175). The real drawer, a real app state over the core fakes.
 */
@RunWith(AndroidJUnit4::class)
class DrawerInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private fun showDrawer(
        withLibrary: Boolean = true,
        onOpenSettings: () -> Unit = {},
        onOpenTrash: () -> Unit = {},
        onOpenHistory: () -> Unit = {},
    ) {
        val fs = FakeFileSystemRepository()
        fs.addFolder(fs.root, "2021")
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(fs, FakeMediaMetadataReader(), settings, jobs, { null }, {})
        if (withLibrary) state.openLibrary(fs.root)
        composeRule.setContent {
            ShortScreen {
                DrawerContent(
                    state,
                    onOpenSettings = onOpenSettings,
                    onOpenTrash = onOpenTrash,
                    onOpenHistory = onOpenHistory,
                    onTabSelected = {},
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun historyCanBeScrolledToWhenTheDrawerIsShorterThanItsContent() {
        showDrawer()

        composeRule.onNodeWithContentDescription(HISTORY_LABEL).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun eachIconOpensItsScreenAfterScrollingToIt() {
        val opened = mutableListOf<String>()
        showDrawer(
            onOpenSettings = { opened += SETTINGS_LABEL },
            onOpenTrash = { opened += TRASH_LABEL },
            onOpenHistory = { opened += HISTORY_LABEL },
        )

        listOf(HISTORY_LABEL, SETTINGS_LABEL, TRASH_LABEL).forEach {
            composeRule.onNodeWithContentDescription(it).performScrollTo().performClick()
            composeRule.waitForIdle()
        }

        assertEquals(listOf(HISTORY_LABEL, SETTINGS_LABEL, TRASH_LABEL), opened)
    }

    @Test
    fun aScreenReaderHearsOnlyTheNameOfHistorySettingsAndTrashNeverTheIconOrAVisibleWord() {
        showDrawer()

        listOf(HISTORY_ICON to HISTORY_LABEL, SETTINGS_ICON to SETTINGS_LABEL, TRASH_ICON to TRASH_LABEL)
            .forEach { (icon, label) ->
                composeRule.onNodeWithContentDescription(label)
                    .assert(hasContentDescriptionExactly(label))
                    .assert(hasText(icon, substring = true).not())
                composeRule.onNodeWithText(icon, substring = true).assertDoesNotExist()
                composeRule.onNodeWithText(label, substring = true).assertDoesNotExist()
            }
    }

    @Test
    fun historySettingsAndTrashSitOnOneRowInThatOrder() {
        showDrawer()

        val (history, settings, trash) = listOf(HISTORY_LABEL, SETTINGS_LABEL, TRASH_LABEL)
            .map { composeRule.onNodeWithContentDescription(it).getBoundsInRoot() }
        assertEquals(history.top, settings.top)
        assertEquals(settings.top, trash.top)
        assertTrue(history.right <= settings.left && settings.right <= trash.left)
    }

    @Test
    fun withoutAnOutputFolderTheDrawerOffersOnlySettings() {
        showDrawer(withLibrary = false)

        composeRule.onNodeWithContentDescription(SETTINGS_LABEL).assertExists()
        ActionTab.entries.forEach { composeRule.onNodeWithText(it.label).assertDoesNotExist() }
        composeRule.onNodeWithContentDescription(TRASH_LABEL).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(HISTORY_LABEL).assertDoesNotExist()
    }

    @Test
    fun withAnOutputFolderTheDrawerOffersTheActionsTrashAndHistory() {
        showDrawer()

        composeRule.onNodeWithContentDescription(SETTINGS_LABEL).assertExists()
        composeRule.onNodeWithContentDescription(TRASH_LABEL).assertExists()
        composeRule.onNodeWithContentDescription(HISTORY_LABEL).assertExists()
        ActionTab.entries.forEach { composeRule.onNodeWithText(it.label).assertExists() }
    }
}
