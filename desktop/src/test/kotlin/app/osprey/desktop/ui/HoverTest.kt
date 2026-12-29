package app.osprey.desktop.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import app.osprey.desktop.AppState
import app.osprey.desktop.FakeSettingsStore
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import java.nio.file.Files
import java.nio.file.Path
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.osprey.theme.OspreyShapes
import app.osprey.theme.OspreyTheme
import app.osprey.theme.focusRing
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val WIDTH = 900f
private const val HEIGHT = 640f

/** Every control on the desktop screens looks different under the mouse (#217: hover on all controls). */
@OptIn(ExperimentalTestApi::class)
class HoverTest : TimedTest() {

    private lateinit var library: Path

    @Before
    fun setUp() {
        library = Files.createTempDirectory("osprey-hover-test")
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

    private fun SkikoComposeUiTest.pixels(index: Int): List<Int> {
        val node = onAllNodes(hasClickAction())[index]
        val image = node.captureToImage().toAwtImage()
        return (0 until image.width).flatMap { x -> (0 until image.height).map { y -> image.getRGB(x, y) } }
    }

    @Test
    fun `every control changes under the mouse`() {
        val unchanged = mutableListOf<String>()
        for ((name, open) in screens) {
            runSkikoComposeUiTest(size = Size(WIDTH, HEIGHT)) {
                val state = AppState(DesktopFileSystemRepository(), DesktopMediaMetadataReader(), FakeSettingsStore())
                    .also { it.openLibrary(library) }
                open(state)
                setContent { OspreyApp(state) }
                waitForIdle()
                val count = onAllNodes(hasClickAction()).fetchSemanticsNodes().size
                var hovering = false
                for (i in 0 until count) {
                    val node = onAllNodes(hasClickAction())[i]
                    val shape = node.fetchSemanticsNode()
                    if (shape.boundsInRoot.isEmpty || SemanticsProperties.Disabled in shape.config) continue
                    if (hovering) onRoot().performMouseInput { exit() }
                    hovering = false
                    waitForIdle()
                    val before = pixels(i)
                    onAllNodes(hasClickAction())[i].performMouseInput { moveTo(center) }
                    hovering = true
                    waitForIdle()
                    if (before == pixels(i)) {
                        val config = shape.config
                        unchanged += "$name #$i ${config.getOrNull(SemanticsProperties.Text)} " +
                            "${config.getOrNull(SemanticsProperties.ContentDescription)}"
                    }
                }
            }
        }
        assertTrue("no change under the mouse: $unchanged", unchanged.isEmpty())
    }

    /** The rows and thumbnails that only exist with content, built the way the screens build them. */
    @Test
    fun `a clickable card, thumbnail, toggle and link change under the mouse`() = runSkikoComposeUiTest(
        size = Size(WIDTH, HEIGHT),
    ) {
        setContent {
            OspreyTheme(dark = false) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Card(Modifier.size(200.dp, 60.dp).focusRing(OspreyShapes.card).clickable {}) { Text("card") }
                    Box(Modifier.size(80.dp).background(Color.Gray).focusRing(OspreyShapes.thumbnail).clickable {})
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(Color.Gray).focusRing(CircleShape)
                            .clickable {},
                    )
                    Text("link", Modifier.focusRing(OspreyShapes.chip).clickable {})
                }
            }
        }
        waitForIdle()
        val unchanged = mutableListOf<Int>()
        val count = onAllNodes(hasClickAction()).fetchSemanticsNodes().size
        for (i in 0 until count) {
            val before = pixels(i)
            onAllNodes(hasClickAction())[i].performMouseInput { moveTo(center) }
            waitForIdle()
            if (before == pixels(i)) unchanged += i
            onRoot().performMouseInput { exit() }
            waitForIdle()
        }
        assertTrue("no change under the mouse: $unchanged of $count", unchanged.isEmpty())
    }
}
