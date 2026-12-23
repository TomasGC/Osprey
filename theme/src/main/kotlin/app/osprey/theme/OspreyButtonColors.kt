package app.osprey.theme

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** The fill of the two buttons that take files out of the library's way, told apart by whether it can be undone. */
object OspreyButtonColors {

    /** The everyday filled button: Material's, with the theme's disabled colours. */
    @Composable
    fun filled(): ButtonColors = ButtonDefaults.buttonColors(
        disabledContainerColor = OspreyDisabled.container(MaterialTheme.colorScheme),
        disabledContentColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    )

    /** The outlined button, with the theme's disabled colours. */
    @Composable
    fun outlined(): ButtonColors = ButtonDefaults.outlinedButtonColors(
        disabledContentColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    )

    /** The text button, with the theme's disabled colours. */
    @Composable
    fun text(): ButtonColors = ButtonDefaults.textButtonColors(
        disabledContentColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    )

    /** A button that cannot be undone: Delete. */
    @Composable
    fun permanent(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
        disabledContainerColor = OspreyDisabled.container(MaterialTheme.colorScheme),
        disabledContentColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    )

    /** A button that moves files to the Trash, where they can be restored: Move the others to the Trash. */
    @Composable
    fun reversible(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = extraColors.reversibleAction,
        contentColor = extraColors.onReversibleAction,
        disabledContainerColor = OspreyDisabled.container(MaterialTheme.colorScheme),
        disabledContentColor = OspreyDisabled.content(MaterialTheme.colorScheme),
    )
}
