package app.osprey.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.actions.reorg.DuplicateReview
import app.osprey.actions.reorg.DuplicateReviewView
import app.osprey.actions.reorg.DuplicateSide
import app.osprey.actions.reorg.DuplicateViewMode
import app.osprey.controllers.t
import app.osprey.text.Message
import app.osprey.media.MediaMetadataReader
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyCheckbox
import app.osprey.theme.OspreyOutlinedButton
import app.osprey.viewer.ViewTurns

private const val DIALOG_SCRIM_ALPHA = 0.8f

private val DIALOG_MAX_WIDTH = 900.dp
private const val DIALOG_SHARE = 0.92f

/**
 * Which files do you want to keep? (#91): the pairs of [review], a Move input file next to its identical library
 * file, each side ticked to keep. Draws nothing while the review is closed. The list is lazy, and the Details view
 * decodes nothing until a file name is clicked.
 */
@Composable
fun DuplicateReviewDialog(
    review: DuplicateReview,
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
    onContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    val view = review.view.collectAsState().value ?: return
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = DIALOG_SCRIM_ALPHA)
    Box(
        modifier = Modifier.fillMaxSize().background(scrim).pointerInput(Unit) { detectTapGestures {} },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = DIALOG_MAX_WIDTH).fillMaxWidth(DIALOG_SHARE).fillMaxHeight(DIALOG_SHARE),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                ReviewTitle(view, review)
                Spacer(Modifier.height(8.dp))
                ColumnHeaders(view, review)
                ReviewList(view, review, mediaMetadataReader, viewTurns, Modifier.weight(1f))
                ReviewFooter(view.footer, onContinue, onCancel)
            }
        }
        view.previewing?.let { ReviewPreview(view, review, it, mediaMetadataReader, viewTurns) }
    }
}

@Composable
private fun ReviewTitle(view: DuplicateReviewView, review: DuplicateReview) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            t("review.title"),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Text(t("review.view"), style = MaterialTheme.typography.bodyMedium)
        ModeButton(t("review.miniatures"), view.mode == DuplicateViewMode.MINIATURES) {
            review.setMode(DuplicateViewMode.MINIATURES)
        }
        ModeButton(t("review.details"), view.mode == DuplicateViewMode.DETAILS) {
            review.setMode(DuplicateViewMode.DETAILS)
        }
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        OspreyButton(onClick = onClick) { Text(label) }
    } else {
        OspreyOutlinedButton(onClick = onClick) { Text(label) }
    }
}

@Composable
private fun ColumnHeaders(view: DuplicateReviewView, review: DuplicateReview) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell(view.inputHeader, t("review.keepAllInput"), view.inputColumnKept, review::toggleInputColumn)
        HeaderCell(view.libraryHeader, t("review.keepAllLibrary"), view.libraryColumnKept, review::toggleLibraryColumn)
    }
}

@Composable
private fun RowScope.HeaderCell(
    text: Message,
    description: String,
    kept: Boolean,
    onToggle: () -> Unit,
) {
    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        OspreyCheckbox(
            checked = kept,
            onCheckedChange = { onToggle() },
            modifier = Modifier.semantics { contentDescription = description },
        )
        Text(t(text), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ReviewFooter(text: Message, onContinue: () -> Unit, onCancel: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(t(text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        OspreyButton(onClick = onContinue) { Text(t("ui.continue")) }
        OspreyOutlinedButton(onClick = onCancel) { Text(t("ui.cancel")) }
    }
}

/** The zoomable preview of one file, over the dialog; its Keep box is that file's tick. */
@Composable
private fun ReviewPreview(
    view: DuplicateReviewView,
    review: DuplicateReview,
    side: DuplicateSide,
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
) {
    val index = view.rows.indexOfFirst { it.duplicate.input == side || it.duplicate.library == side }
    val row = view.rows[index]
    val isInput = row.duplicate.input == side
    MediaPreview(
        mediaMetadataReader = mediaMetadataReader,
        viewTurns = viewTurns,
        handle = side.handle,
        name = side.name,
        checked = if (isInput) row.keepInput else row.keepLibrary,
        checkLabel = t("ui.keep"),
        onCheckedChange = { if (isInput) review.toggleInput(index) else review.toggleLibrary(index) },
        onClose = { review.preview(null) },
    )
}
