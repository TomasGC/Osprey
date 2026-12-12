package app.osprey.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * [content] over the whole window, system bars included, in a window of its own (#181): it takes the focus, the touches
 * and Back, so nothing behind it can be reached. [content] keeps itself clear of the system bars.
 */
@Composable
fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        // Only Back closes it: a window that does not cover some strip of the screen must not close on a tap there.
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
        content = content,
    )
}
