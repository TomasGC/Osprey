package app.osprey.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The corners of the wiki page UI Design: buttons 6 dp, chips 10, thumbnails 12, cards and dialogs 20. */
class ThemeShapesTest : TimedTest() {

    private val density = Density(1f)
    private val canvas = Size(400f, 400f)

    private fun radius(shape: CornerBasedShape) = shape.topStart.toPx(canvas, density)

    @Test
    fun `the shapes have the designed corner radii`() {
        assertEquals(
            listOf(6.dp, 10.dp, 12.dp, 20.dp, 20.dp).map { it.value },
            listOf(
                OspreyShapes.button, OspreyShapes.chip, OspreyShapes.thumbnail, OspreyShapes.card, OspreyShapes.dialog,
            ).map(::radius),
        )
    }

    @Test
    fun `the material components take the cards and dialogs corners`() {
        val s = OspreyShapes.scale
        assertEquals(
            listOf(radius(OspreyShapes.chip), radius(OspreyShapes.card), radius(OspreyShapes.dialog)),
            listOf(radius(s.small), radius(s.medium), radius(s.extraLarge)),
        )
    }
}
