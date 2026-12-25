package app.osprey.desktop.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WIDTH = 800f
private const val HEIGHT = 600f
private val TEXT_SCALES = listOf(1f, 1.5f, 2f)
private const val ROW_TOLERANCE_PX = 4f

/** The accessibility rules of the design on the four screens of the desktop app, at the window's smallest size. */
@OptIn(ExperimentalTestApi::class)
class AccessibilityTest : TimedTest() {

    private lateinit var library: Path

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-a11y-test")
    }

    @After
    fun tearDown() {
        library.toFile().deleteRecursively()
    }

    private val screens: Map<String, (AppState) -> Unit> = mapOf(
        "actions" to {},
        "history" to { it.toggleHistory() },
        "trash" to { it.toggleTrash() },
        "settings" to { it.settingsState.showing = true },
    )

    private fun state() = AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
        .also { it.openLibrary(library) }

    /** Opens [screen] at [scale] times the text size and hands the test the rendered screen. */
    private fun onScreen(screen: String, scale: Float, check: SkikoComposeUiTest.() -> Unit) {
        runSkikoComposeUiTest(size = Size(WIDTH, HEIGHT), density = Density(density = 1f, fontScale = scale)) {
            val state = state()
            screens.getValue(screen)(state)
            setContent { OspreyApp(state) }
            waitForIdle()
            check()
        }
    }

    private fun SkikoComposeUiTest.controls(): List<SemanticsNode> =
        onAllNodes(hasClickAction()).fetchSemanticsNodes().filterNot { it.boundsInRoot.isEmpty }

    private fun SemanticsNode.name(): String {
        val described = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        val written = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        return (described + written).joinToString(" ").trim()
    }

    @Test
    fun `every control has a name`() {
        for ((screen, _) in screens) {
            onScreen(screen, scale = 1f) {
                val nameless = controls().filter { it.name().isEmpty() }
                val at = nameless.map { it.boundsInRoot }
                assertTrue("$screen: controls without a name at $at", nameless.isEmpty())
            }
        }
    }

    @Test
    fun `the controls come in reading order`() {
        for ((screen, _) in screens) {
            onScreen(screen, scale = 1f) {
                val misplaced = controls().zipWithNext().filter { (a, b) ->
                    val below = b.boundsInRoot.top >= a.boundsInRoot.top - ROW_TOLERANCE_PX
                    val beside = b.boundsInRoot.left >= a.boundsInRoot.right - ROW_TOLERANCE_PX
                    !(below || beside)
                }.map { (a, b) -> "${a.name()} ${a.boundsInRoot} then ${b.name()} ${b.boundsInRoot}" }
                assertTrue("$screen: out of reading order: $misplaced", misplaced.isEmpty())
            }
        }
    }

    @Test
    fun `the text size setting is applied in these tests`() {
        val widths = TEXT_SCALES.map { scale ->
            var width = 0
            onScreen("actions", scale) {
                width = onAllNodes(androidx.compose.ui.test.hasText("Scan")).fetchSemanticsNodes().first().size.width
            }
            width
        }
        assertTrue("text widths at $TEXT_SCALES: $widths", widths.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `no text is cut off at 150 and 200 percent text size`() {
        for (scale in TEXT_SCALES) {
            for ((screen, _) in screens) {
                onScreen(screen, scale) {
                    val cut = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))
                        .fetchSemanticsNodes().mapNotNull { node ->
                            val results = mutableListOf<TextLayoutResult>()
                            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                            val overflow = results.any { r ->
                                r.didOverflowHeight || (0 until r.lineCount).any(r::isLineEllipsized)
                            }
                            node.name().takeIf { overflow }
                        }
                    assertTrue("$screen at x$scale: cut off: $cut", cut.isEmpty())
                }
            }
        }
    }
}
