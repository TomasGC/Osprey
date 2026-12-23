package app.osprey.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** The corners of both apps. Values: wiki page UI Design, Shape, type, size. */
object OspreyShapes {
    val button = RoundedCornerShape(6.dp)
    val chip = RoundedCornerShape(10.dp)
    val thumbnail = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(20.dp)
    val dialog = RoundedCornerShape(20.dp)

    /** What a Material component with no shape of its own takes: a card, a chip, a dialog. */
    val scale: Shapes = Shapes(small = chip, medium = card, large = thumbnail, extraLarge = dialog)
}
