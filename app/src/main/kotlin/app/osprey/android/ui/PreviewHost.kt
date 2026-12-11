package app.osprey.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import app.osprey.android.AndroidAppState

/**
 * The preview a screen asked for, over the whole window (#181): title bar and job strip are under it, and it stays
 * open when the activity is made again. Back closes it.
 */
@Composable
fun PreviewHost(state: AndroidAppState) {
    val preview = state.preview ?: return
    val close = { state.preview = null }
    BackHandler(onBack = close)
    MediaPreview(
        mediaMetadataReader = state.mediaMetadataReader,
        viewTurns = state.viewTurns,
        handle = preview.handle,
        name = preview.name,
        checked = preview.isChecked(),
        checkLabel = preview.checkLabel,
        onCheckedChange = preview.setChecked,
        onClose = close,
    )
}
