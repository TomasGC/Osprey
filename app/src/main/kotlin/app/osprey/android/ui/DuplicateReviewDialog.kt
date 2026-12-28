package app.osprey.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.actions.reorg.DuplicateReview
import app.osprey.actions.reorg.DuplicateReviewView
import app.osprey.actions.reorg.DuplicateSide
import app.osprey.actions.reorg.DuplicateViewMode
import app.osprey.android.AndroidAppState
import app.osprey.controllers.t
import app.osprey.text.Message
import app.osprey.media.MediaMetadataReader
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyCheckbox
import app.osprey.theme.OspreyOutlinedButton
import app.osprey.viewer.ViewTurns

/**
 * The Reorg dialog (#91) over the whole screen while the review is open: Continue and Cancel go to the controller.
 */
@Composable
fun ReorgReviewHost(state: AndroidAppState) {
    val root = state.libraryRoot ?: return
    DuplicateReviewDialog(
        review = state.reorg.review,
        mediaMetadataReader = state.mediaMetadataReader,
        viewTurns = state.viewTurns,
        onContinue = { state.reorg.onContinue(root) },
        onCancel = { state.reorg.onCancel() },
    )
}

/**
 * Which files do you want to keep? (#91): the pairs of [review], a Move input file next to its identical library
 * file, each side ticked to keep. Draws nothing while the review is closed. It fills the screen; Back closes the
 * preview if one is open, else cancels. The list is lazy, and the Details view decodes nothing until a file name is
 * clicked.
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
    FullScreenDialog(onDismiss = onCancel) {
        // The dialog covers the whole window, system bars included: its content stays clear of them (#176).
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.safeDrawingPadding().padding(8.dp).testTag("review")) {
                ReviewTitle(view, review)
                Spacer(Modifier.height(4.dp))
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
    Column {
        Text(t("review.title"), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(t("review.view"), style = MaterialTheme.typography.bodyMedium)
            ModeButton(t("review.miniatures"), view.mode == DuplicateViewMode.MINIATURES) {
                review.setMode(DuplicateViewMode.MINIATURES)
            }
            ModeButton(t("review.details"), view.mode == DuplicateViewMode.DETAILS) {
                review.setMode(DuplicateViewMode.DETAILS)
            }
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
private fun RowScope.HeaderCell(text: Message, description: String, kept: Boolean, onToggle: () -> Unit) {
    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        OspreyCheckbox(
            checked = kept,
            onCheckedChange = { onToggle() },
            modifier = Modifier.semantics { contentDescription = description },
        )
        Text(t(text), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ReviewFooter(text: Message, onContinue: () -> Unit, onCancel: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(t(text), style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OspreyButton(onClick = onContinue) { Text(t("ui.continue")) }
            OspreyOutlinedButton(onClick = onCancel) { Text(t("ui.cancel")) }
        }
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
    MediaPreviewDialog(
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
