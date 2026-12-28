package app.osprey.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private const val FLAG_WIDTH = 640f
private const val FLAG_HEIGHT = 480f
private val FLAG_DISPLAY_WIDTH = 32.dp
private val FLAG_DISPLAY_HEIGHT = 24.dp

/**
 * The flags of the languages the apps are written in, as vectors.
 *
 * The drawings are the 4:3 `gb` and `fr` flags of the flag-icons set, https://github.com/lipis/flag-icons,
 * MIT License, Copyright (c) 2013 Panayiotis Lipiridis (the licence text is in `theme/LICENSE-flag-icons`).
 */
object OspreyFlags {
    val english = flag(
        "English",
        FlagPath("#012169", "M0 0h640v480H0z"),
        FlagPath("#ffffff", "M0 0h80l560 420v60h-80L0 60Zm560 0h80v60L80 480H0v-60Z"),
        FlagPath(
            "#c8102e",
            "M373.3 240 640 440v40L320 240ZM320 280 53.3 480H0l320-240ZM0 0l320 240h-53.3L0 40Z" +
                "m586.7 0H640L320 240v-40Z",
        ),
        FlagPath("#ffffff", "M240 0v480h160V0zM0 160v160h640V160z"),
        FlagPath("#c8102e", "M272 0v480h96V0zM0 192v96h640v-96z"),
    )

    val french = flag(
        "Fran\u00e7ais",
        FlagPath("#002654", "M0 0h640v480H0z"),
        FlagPath("#ffffff", "M213.3 0H640v480H213.3z"),
        FlagPath("#ce1126", "M426.7 0H640v480H426.7z"),
    )

    private class FlagPath(val colour: String, val data: String)

    private fun flag(name: String, vararg paths: FlagPath): ImageVector =
        ImageVector.Builder(name, FLAG_DISPLAY_WIDTH, FLAG_DISPLAY_HEIGHT, FLAG_WIDTH, FLAG_HEIGHT).apply {
            paths.forEach {
                addPath(
                    PathParser().parsePathString(it.data).toNodes(),
                    fill = SolidColor(Color(it.colour.removePrefix("#").toLong(HEX_RADIX) or OPAQUE)),
                )
            }
        }.build()

    private const val HEX_RADIX = 16
    private const val OPAQUE = 0xFF000000L
}
