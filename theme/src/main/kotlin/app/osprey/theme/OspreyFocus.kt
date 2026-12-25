package app.osprey.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

internal val FOCUS_RING_WIDTH = 2.dp

/**
 * A ring around a control while it, or something inside it, has keyboard focus. Material's own focus layer is a few
 * percent of tint, which does not show where Tab went. Put it before `clickable`, which it observes. The colour is
 * the text colour: it stands out from the background and from a filled control alike.
 */
@Composable
fun Modifier.focusRing(shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(FOCUS_RING_WIDTH, MaterialTheme.colorScheme.onSurface, shape) else Modifier
    return onFocusChanged { focused = it.hasFocus }.then(ring)
}

// Material's own icon button, check box and switch, with the ring above.

/** An icon button with the app's focus ring. */
@Composable
fun OspreyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(
        disabledContentColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    ),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) = IconButton(
    onClick = onClick,
    modifier = modifier.focusRing(CircleShape),
    enabled = enabled,
    colors = colors,
    interactionSource = interactionSource,
    content = content,
)

/** A check box with the app's focus ring. */
@Composable
fun OspreyCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: CheckboxColors = CheckboxDefaults.colors(
        disabledCheckedColor = OspreyDisabled.content(MaterialTheme.colorScheme),
        disabledUncheckedColor = OspreyDisabled.content(MaterialTheme.colorScheme),
        disabledIndeterminateColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    ),
    interactionSource: MutableInteractionSource? = null,
) = Checkbox(
    checked = checked,
    onCheckedChange = onCheckedChange,
    modifier = modifier.focusRing(OspreyShapes.button),
    enabled = enabled,
    colors = colors,
    interactionSource = interactionSource,
)

/** A switch with the app's focus ring. */
@Composable
fun OspreySwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SwitchColors = OspreyDisabled.switchColors(),
    interactionSource: MutableInteractionSource? = null,
) = Switch(
    checked, onCheckedChange, modifier.focusRing(CircleShape), enabled = enabled, colors = colors,
    interactionSource = interactionSource,
)
