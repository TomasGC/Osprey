package app.osprey.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/** The border a button wears: its own, or a ring in the text colour while it has keyboard focus. */
@Composable
private fun withFocusRing(border: BorderStroke?, source: MutableInteractionSource): BorderStroke? {
    val focused by source.collectIsFocusedAsState()
    return if (focused) BorderStroke(FOCUS_RING_WIDTH, MaterialTheme.colorScheme.onSurface) else border
}

// Material's buttons are pills and the theme has no slot for that shape, so the app's three buttons are these thin
// wrappers: the same parameters as Material's, with the theme's corner as the default.

/** A filled button with the app's corners. */
@Composable
fun OspreyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = OspreyShapes.button,
    colors: ButtonColors = OspreyButtonColors.filled(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    Button(
        onClick, modifier, enabled, shape, colors, elevation, withFocusRing(border, source), contentPadding, source,
        content,
    )
}

/** An outlined button with the app's corners. */
@Composable
fun OspreyOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = OspreyShapes.button,
    colors: ButtonColors = OspreyButtonColors.outlined(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    OutlinedButton(
        onClick, modifier, enabled, shape, colors, elevation, withFocusRing(border, source), contentPadding, source,
        content,
    )
}

/** A text button with the app's corners. */
@Composable
fun OspreyTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = OspreyShapes.button,
    colors: ButtonColors = OspreyButtonColors.text(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    TextButton(
        onClick, modifier, enabled, shape, colors, elevation, withFocusRing(border, source), contentPadding, source,
        content,
    )
}
