package app.osprey.desktop

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.ui.OspreyApp
import app.osprey.desktop.ui.openFromSidebar
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

private const val OUTPUT_TITLE = "Choose the output media folder"
private const val INPUT_TITLE = "Choose a folder with photos and videos"

/**
 * The desktop app end to end through its real folder dialog (#172, #188): the real buttons open the system's dialog,
 * which [FolderDialogAnswer] fills in or cancels. It drives the Windows one, so it is skipped elsewhere.
 */
@OptIn(ExperimentalTestApi::class)
class FolderPickerEndToEndTest : TimedTest() {

    private lateinit var root: Path
    private val first get() = root.resolve("first")
    private val second get() = root.resolve("Photos été 2021")
    private val input get() = root.resolve("input")

    @Before
    fun setUp() {
        assumeTrue("the test drives the Windows folder dialog", System.getProperty("os.name").startsWith("Windows"))
        root = Files.createTempDirectory("osprey-e2e-picker").toRealPath()
        listOf(first, second).forEach { library ->
            val trash = Files.createDirectories(library.resolve("Trash/2021/Dedupe"))
            Files.writeString(trash.resolve("a.jpg"), library.fileName.toString())
        }
        Files.createDirectories(input)
        val config = JSONObject().put("output_path", first.toString()).put("input_folders", JSONArray())
        Files.writeString(root.resolve("config.json"), config.toString())
        System.setProperty("osprey.config.path", root.resolve("config.json").toString())
    }

    @After
    fun tearDown() {
        System.clearProperty("osprey.config.path")
        if (::root.isInitialized) root.toFile().deleteRecursively()
    }

    private fun ComposeUiTest.launch(): AppState {
        val state = desktopAppState()
        state.start()
        setContent { OspreyApp(state) }
        return state
    }

    private fun ComposeUiTest.click(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pick(button: String, choice: DialogChoice): String {
        val answer = FolderDialogAnswer(choice)
        click(button)
        return answer.title()
    }

    @Test
    fun `Change takes the folder chosen in the dialog, and the Trash forgets what was ticked`() = runComposeUiTest {
        val state = launch()
        openFromSidebar(TRASH_LABEL)
        click("Select all in this tab")
        onNodeWithText("1 selected").assertExists()
        openFromSidebar(SETTINGS_LABEL)

        val title = pick("Change", DialogChoice.Choose(second))
        openFromSidebar(TRASH_LABEL)

        assertEquals(OUTPUT_TITLE, title)
        assertEquals(second, state.libraryPath)
        onNodeWithText("Nothing selected").assertExists()
        onNodeWithText("🗑 Delete").assertIsNotEnabled()
    }

    @Test
    fun `cancelling the dialog keeps the folder and the ticks`() = runComposeUiTest {
        val state = launch()
        openFromSidebar(TRASH_LABEL)
        click("Select all in this tab")
        openFromSidebar(SETTINGS_LABEL)

        pick("Change", DialogChoice.Cancel)
        openFromSidebar(TRASH_LABEL)

        assertEquals(first, state.libraryPath)
        onNodeWithText("1 selected").assertExists()
    }

    @Test
    fun `Change opens at the current folder, so a name typed alone is found there`() = runComposeUiTest {
        val state = launch()
        openFromSidebar(SETTINGS_LABEL)

        pick("Change", DialogChoice.Choose(Paths.get("Trash")))

        assertEquals(first.resolve("Trash"), state.libraryPath)
    }

    @Test
    fun `Add folder adds the folder chosen in the dialog`() = runComposeUiTest {
        val state = launch()
        openFromSidebar(SETTINGS_LABEL)

        val title = pick("Add folder", DialogChoice.Choose(input))

        assertEquals(INPUT_TITLE, title)
        assertEquals(listOf(input.toString()), state.settingsState.settings.inputs.map { it.folder.reference })
        onNodeWithText(input.toString()).assertExists()
    }
}
