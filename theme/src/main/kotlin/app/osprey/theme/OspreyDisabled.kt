package app.osprey.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The colours of a disabled control: Material's container tint, with the content at 60 percent instead of 38. Its own
 * 38 percent is 2.9:1 in dark mode and 2.3:1 in light mode, under the 3:1 the design asks of disabled controls; this
 * is 4.2:1 or more on every surface of both modes (computed in the design, measured by `DisabledContrastTest`).
 */
object OspreyDisabled {
    const val CONTAINER_ALPHA = 0.12f
    const val CONTENT_ALPHA = 0.6f

    fun container(scheme: ColorScheme): Color = scheme.onSurface.copy(alpha = CONTAINER_ALPHA)

    fun content(scheme: ColorScheme): Color = scheme.onSurface.copy(alpha = CONTENT_ALPHA)

    /** A switch whose disabled track and thumb keep the same contrast as a disabled button's label. */
    @Composable
    fun switchColors(): SwitchColors {
        val scheme = MaterialTheme.colorScheme
        return SwitchDefaults.colors(
            disabledCheckedTrackColor = content(scheme),
            disabledCheckedThumbColor = scheme.surface,
            disabledCheckedBorderColor = content(scheme),
            disabledUncheckedTrackColor = container(scheme),
            disabledUncheckedThumbColor = content(scheme),
            disabledUncheckedBorderColor = content(scheme),
        )
    }
}
