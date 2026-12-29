package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.android.AndroidAppState
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val TEXT_SCALES = listOf(1f, 1.3f, 2f)
private const val ROW_TOLERANCE_PX = 4f

/** The accessibility rules of the design on the Android screens, with the text at the largest system size. */
@RunWith(AndroidJUnit4::class)
class AccessibilityInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val settings = object : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    /** A rule takes its content once per test, so each screen is swapped in through this state. */
    private class Shown(val state: AndroidAppState, val fontScale: Float)

    private var shown by mutableStateOf<Shown?>(null)
    private var contentSet = false

    private val screens: Map<String, (AndroidAppState) -> Unit> = mapOf(
        "actions" to {},
        "history" to { it.toggleHistory() },
        "trash" to { it.toggleTrash() },
        "settings" to { it.settingsState.showing = true },
    )

    private fun show(screen: String, fontScale: Float) {
        val fs = FakeFileSystemRepository()
        fs.addFolder(fs.root, "2021")
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(fs, FakeMediaMetadataReader(), settings, jobs, { null }, {},
            systemLanguage = Language.ENGLISH)
        state.openLibrary(fs.root)
        screens.getValue(screen)(state)
        shown = Shown(state, fontScale)
        if (!contentSet) {
            contentSet = true
            composeRule.setContent {
                val current = shown ?: return@setContent
                val density = LocalDensity.current
                key(current) {
                    CompositionLocalProvider(LocalDensity provides Density(density.density, current.fontScale)) {
                        OspreyApp(current.state)
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** The controls on screen: the closed drawer sits left of it and is not read. */
    private fun controls(): List<SemanticsNode> =
        composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .filterNot { it.boundsInRoot.isEmpty || it.boundsInRoot.right <= 0f }

    /** Where a screen reader puts the node: the traversal index of its nearest group that sets one, else 0. */
    private fun SemanticsNode.readingRank(): Float =
        generateSequence(this) { it.parent }
            .firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.TraversalIndex) } ?: 0f

    private fun SemanticsNode.name(): String {
        val described = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        val written = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        return (described + written).joinToString(" ").trim()
    }

    @Test
    fun everyControlHasAName() {
        for (screen in screens.keys) {
            show(screen, fontScale = 1f)
            val nameless = controls().filter { it.name().isEmpty() }.map { it.boundsInRoot }
            assertTrue("$screen: controls without a name at $nameless", nameless.isEmpty())
        }
    }

    @Test
    fun theControlsComeInReadingOrder() {
        for (screen in screens.keys) {
            show(screen, fontScale = 1f)
            val misplaced = controls().sortedBy { it.readingRank() }.zipWithNext().filter { (a, b) ->
                val below = b.boundsInRoot.top >= a.boundsInRoot.top - ROW_TOLERANCE_PX
                val beside = b.boundsInRoot.left >= a.boundsInRoot.right - ROW_TOLERANCE_PX
                !(below || beside)
            }.map { (a, b) -> "${a.name()} then ${b.name()}" }
            assertTrue("$screen: out of reading order: $misplaced", misplaced.isEmpty())
        }
    }

    @Test
    fun noTextIsCutOffAtTheLargestSystemTextSize() {
        for (screen in screens.keys) {
            for (scale in TEXT_SCALES) {
                show(screen, scale)
                val cut = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))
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

    @Test
    fun theTextSizeSettingIsAppliedInTheseTests() {
        val widths = TEXT_SCALES.map { scale ->
            show("actions", scale)
            composeRule.onAllNodes(androidx.compose.ui.test.hasText("Scan")).fetchSemanticsNodes().first().size.width
        }
        assertTrue("text widths at $TEXT_SCALES: $widths", widths.zipWithNext().all { (a, b) -> b > a })
    }
}
