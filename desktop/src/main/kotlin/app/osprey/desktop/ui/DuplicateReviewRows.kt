package app.osprey.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.LocalTexts
import app.osprey.controllers.t
import app.osprey.actions.reorg.DuplicateReview
import app.osprey.actions.reorg.DuplicateReviewView
import app.osprey.actions.reorg.DuplicateRow
import app.osprey.actions.reorg.DuplicateSide
import app.osprey.actions.reorg.DuplicateViewMode
import app.osprey.media.MediaMetadataReader
import app.osprey.theme.OspreyCheckbox
import app.osprey.theme.OspreyShapes
import app.osprey.theme.focusRing
import app.osprey.viewer.ViewTurns


@Composable
internal fun ReviewList(
    view: DuplicateReviewView,
    review: DuplicateReview,
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
    modifier: Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(view.rows) { index, row ->
            if (view.mode == DuplicateViewMode.MINIATURES) {
                MiniatureRow(index, row, review, mediaMetadataReader, viewTurns)
            } else {
                DetailsRow(index, row, review)
            }
        }
    }
}

@Composable
private fun MiniatureRow(
    index: Int,
    row: DuplicateRow,
    review: DuplicateReview,
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
) {
    Column {
        Text(
            row.duplicate.input.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            val input = row.duplicate.input
            val library = row.duplicate.library
            MiniatureCell(input, row.keepInput, { review.toggleInput(index) }, review, mediaMetadataReader, viewTurns)
            MiniatureCell(
                library, row.keepLibrary, { review.toggleLibrary(index) }, review, mediaMetadataReader, viewTurns,
            )
        }
    }
}

@Composable
private fun RowScope.MiniatureCell(
    side: DuplicateSide,
    kept: Boolean,
    onToggle: () -> Unit,
    review: DuplicateReview,
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
) {
    val openLabel = t("review.open", side.label)
    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) {
        KeepBox(side, kept, onToggle)
        Column {
            Box(modifier = Modifier.semantics { contentDescription = openLabel }) {
                MediaCard(
                    mediaMetadataReader, viewTurns, side.handle, side.name, side.sizeBytes,
                    checked = false, onToggle = {}, onOpen = { review.preview(side) },
                    showToggle = false, showCaption = false,
                )
            }
            Text(
                describe(side),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailsRow(index: Int, row: DuplicateRow, review: DuplicateReview) {
    Row(modifier = Modifier.fillMaxWidth()) {
        DetailsCell(row.duplicate.input, row.keepInput, { review.toggleInput(index) }, review)
        DetailsCell(row.duplicate.library, row.keepLibrary, { review.toggleLibrary(index) }, review)
    }
}

@Composable
private fun RowScope.DetailsCell(
    side: DuplicateSide,
    kept: Boolean,
    onToggle: () -> Unit,
    review: DuplicateReview,
) {
    val openLabel = t("review.open", side.label)
    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        KeepBox(side, kept, onToggle)
        Column {
            Text(
                side.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = TextDecoration.Underline,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .focusRing(OspreyShapes.chip)
                    .clickable { review.preview(side) }
                    .semantics { contentDescription = openLabel },
            )
            Text(
                describe(side),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun KeepBox(side: DuplicateSide, kept: Boolean, onToggle: () -> Unit) {
    val keepLabel = t("review.keepSide", side.label)
    OspreyCheckbox(
        checked = kept,
        onCheckedChange = { onToggle() },
        modifier = Modifier.semantics { contentDescription = keepLabel },
    )
}

@Composable
private fun describe(side: DuplicateSide): String {
    val formats = LocalTexts.current.formats
    return "${side.date?.let(formats::dateTime) ?: t("review.noDate")}  ${formats.size(side.sizeBytes)}"
}
