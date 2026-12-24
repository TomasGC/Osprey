package app.osprey.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import app.osprey.filesystem.FileHandle
import app.osprey.media.PixelBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What decoding a photo has produced so far: nothing yet, a picture, or nothing to show. */
sealed interface FrameState {
    data object Loading : FrameState

    class Ready(val bitmap: ImageBitmap) : FrameState

    data object Unavailable : FrameState
}

const val PREVIEW_UNAVAILABLE = "Preview unavailable"

/**
 * Decodes with [decode] off the UI thread whenever [handle] or its [revision] (a saved turn, #61) changes: Loading,
 * then the picture or Unavailable.
 */
@Composable
fun rememberFrameState(handle: FileHandle, revision: Int, decode: () -> PixelBuffer?): FrameState {
    var state by remember(handle, revision) { mutableStateOf<FrameState>(FrameState.Loading) }
    LaunchedEffect(handle, revision) {
        state = withContext(Dispatchers.IO) { decode()?.toImageBitmap() }
            ?.let { FrameState.Ready(it) } ?: FrameState.Unavailable
    }
    return state
}

/** Said where a picture would be when the photo cannot be decoded (a damaged file, a format this phone lacks). */
@Composable
fun PreviewUnavailable(color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(PREVIEW_UNAVAILABLE, color = color, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
}
