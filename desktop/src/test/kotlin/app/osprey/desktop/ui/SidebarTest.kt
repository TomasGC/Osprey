package app.osprey.desktop.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.DpRect
import app.osprey.controllers.ActionTab
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.navigation.HISTORY_ICON
import app.osprey.navigation.HISTORY_LABEL
import app.osprey.navigation.SETTINGS_ICON
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_ICON
import app.osprey.navigation.TRASH_LABEL
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val TOOLTIP_WAIT_MS = 2_000L
private val ENTRIES = listOf(HISTORY_ICON to HISTORY_LABEL, SETTINGS_ICON to SETTINGS_LABEL, TRASH_ICON to TRASH_LABEL)

/**
 * The sidebar's History, Settings and Trash: icons only, one row under the actions, each opening its screen and closing
 * it on a second click; hovering one shows its name (#79, #175).
 */
@OptIn(ExperimentalTestApi::class)
class SidebarTest : TimedTest() {

    private lateinit var library: Path

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-sidebar-test")
    }

    @After
    fun tearDown() {
        library.toFile().deleteRecursively()
    }

    private fun state() = AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
        .also { it.openLibrary(library) }

    private fun ComposeUiTest.clickTwice(label: String, isOpen: () -> Boolean) {
        onNodeWithContentDescription(label).performClick()
        waitForIdle()
        assertTrue("$label opens its screen", isOpen())
        onNodeWithContentDescription(label).performClick()
        waitForIdle()
        assertFalse("$label closes its screen", isOpen())
    }

    private fun ComposeUiTest.bounds(label: String): DpRect = onNodeWithContentDescription(label).getBoundsInRoot()

    @Test
    fun `the History icon opens the History and a second click closes it`() = runComposeUiTest {
        val state = state()
        setContent { Sidebar(state) }

        clickTwice(HISTORY_LABEL) { state.showsHistory }
    }

    @Test
    fun `the Settings icon opens the Settings and a second click closes it`() = runComposeUiTest {
        val state = state()
        setContent { Sidebar(state) }

        clickTwice(SETTINGS_LABEL) { state.settingsState.showing }
    }

    @Test
    fun `the Trash icon opens the Trash and a second click closes it`() = runComposeUiTest {
        val state = state()
        setContent { Sidebar(state) }

        clickTwice(TRASH_LABEL) { state.showsTrash }
    }

    @Test
    fun `the Settings icon closes the other screens`() = runComposeUiTest {
        val state = state()
        state.toggleHistory()
        setContent { Sidebar(state) }

        onNodeWithContentDescription(SETTINGS_LABEL).performClick()
        waitForIdle()

        assertTrue(state.settingsState.showing)
        assertFalse(state.showsHistory)
    }

    @Test
    fun `a screen reader hears only the name of History, Settings and Trash, never the icon or a visible word`() =
        runComposeUiTest {
            setContent { Sidebar(state()) }

            ENTRIES.forEach { (icon, label) ->
                onNodeWithContentDescription(label)
                    .assert(hasContentDescriptionExactly(label))
                    .assert(hasText(icon, substring = true).not())
                onNodeWithText(icon, substring = true).assertDoesNotExist()
                onNodeWithText(label).assertDoesNotExist()
            }
        }

    @Test
    fun `the open sidebar puts History, Settings and Trash on one row, in that order`() = runComposeUiTest {
        setContent { Sidebar(state()) }

        val (history, settings, trash) = listOf(HISTORY_LABEL, SETTINGS_LABEL, TRASH_LABEL).map { bounds(it) }
        assertEquals(history.top, settings.top)
        assertEquals(settings.top, trash.top)
        assertTrue(history.right <= settings.left && settings.right <= trash.left)
    }

    @Test
    fun `the collapsed sidebar stacks History, Settings and Trash, in that order`() = runComposeUiTest {
        val state = state()
        state.sidebarCollapsed = true
        setContent { Sidebar(state) }

        val (history, settings, trash) = listOf(HISTORY_LABEL, SETTINGS_LABEL, TRASH_LABEL).map { bounds(it) }
        assertEquals(history.left, settings.left)
        assertEquals(settings.left, trash.left)
        assertTrue(history.bottom <= settings.top && settings.bottom <= trash.top)
    }

    @Test
    fun `hovering each icon shows its name`() = runComposeUiTest {
        setContent { Sidebar(state()) }

        listOf(HISTORY_LABEL, SETTINGS_LABEL, TRASH_LABEL).forEach { label ->
            onNodeWithContentDescription(label).performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(TOOLTIP_WAIT_MS)
            waitForIdle()

            onNodeWithText(label).assertExists()
        }
    }

    private fun stateWithoutLibrary() =
        AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())

    @Test
    fun `without an output folder the sidebar offers only Settings`() = runComposeUiTest {
        setContent { Sidebar(stateWithoutLibrary()) }

        onNodeWithContentDescription(SETTINGS_LABEL).assertExists()
        ActionTab.entries.forEach { onNodeWithText(it.label).assertDoesNotExist() }
        onNodeWithContentDescription(HISTORY_LABEL).assertDoesNotExist()
        onNodeWithContentDescription(TRASH_LABEL).assertDoesNotExist()
    }

    @Test
    fun `once an output folder is set the actions, History and Trash appear`() = runComposeUiTest {
        val state = stateWithoutLibrary()
        setContent { Sidebar(state) }
        state.openLibrary(library)
        waitForIdle()

        ActionTab.entries.forEach { onNodeWithText(it.label).assertExists() }
        onNodeWithContentDescription(HISTORY_LABEL).assertExists()
        onNodeWithContentDescription(TRASH_LABEL).assertExists()
    }
}
