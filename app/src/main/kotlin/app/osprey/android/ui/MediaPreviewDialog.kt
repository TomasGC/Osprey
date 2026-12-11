package app.osprey.android.ui

import androidx.compose.runtime.Composable
import app.osprey.filesystem.FileHandle
import app.osprey.media.MediaMetadataReader
import app.osprey.viewer.ViewTurns

/** [MediaPreview] over the whole window. However it is left, a turn that was not saved is dropped (#181). */
@Composable
fun MediaPreviewDialog(
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
    handle: FileHandle,
    name: String,
    checked: Boolean,
    checkLabel: String,
    onCheckedChange: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val leave = {
        viewTurns.leave(handle)
        onClose()
    }
    FullScreenDialog(onDismiss = leave) {
        MediaPreview(mediaMetadataReader, viewTurns, handle, name, checked, checkLabel, onCheckedChange, leave)
    }
}
