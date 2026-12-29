package app.osprey.android.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.actions.imageExtensions
import app.osprey.actions.splitStemAndSuffix
import app.osprey.android.filesystem.AndroidFileHandle
import app.osprey.controllers.LocalTexts
import app.osprey.controllers.t
import app.osprey.filesystem.FileHandle
import app.osprey.media.CARD_DECODE_MAX_SIDE
import app.osprey.media.MediaMetadataReader
import app.osprey.theme.OspreyIconButton
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyShapes
import app.osprey.theme.extraColors
import app.osprey.theme.focusRing
import app.osprey.viewer.ViewTurns

private const val THUMBNAIL_WIDTH_DP = 120
private const val DEGREES_PER_TURN = 90f

private const val UNCHECKED_TOGGLE_ALPHA = 0.5f
private val PLAY_ICON_SIZE = 32.dp
private val CHECK_ICON_SIZE = 16.dp

/**
 * One file as a card: thumbnail (a video opens in the system player), an optional [badge] chip while
 * [checked], a round toggle, name and size. Shared by Visual Dupes (checked = keep) and the Trash
 * (checked = selected). [showToggle] is off where a card only shows a file; [showCaption] is off where the caller
 * writes the name and size itself.
 */
@Composable
fun MediaCard(
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
    handle: FileHandle,
    name: String,
    sizeBytes: Long,
    checked: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    badge: String? = null,
    showToggle: Boolean = true,
    showCaption: Boolean = true,
) {
    val context = LocalContext.current
    val isImage = splitStemAndSuffix(name).second.lowercase() in imageExtensions
    val revision = viewTurns.revisions.collectAsState().value[handle] ?: 0
    val frame = rememberFrameState(handle, revision) { mediaMetadataReader.decodeFrame(handle, CARD_DECODE_MAX_SIDE) }
    val quarterTurns = viewTurns.turns.collectAsState().value[handle] ?: 0

    Column(
        modifier = Modifier
            .width(THUMBNAIL_WIDTH_DP.dp)
            .border(2.dp, if (checked) extraColors.success else Color.Transparent, OspreyShapes.thumbnail)
            .clip(OspreyShapes.thumbnail),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(extraColors.media)
                .focusRing(OspreyShapes.thumbnail)
                .clickable(enabled = isImage, onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            when (frame) {
                is FrameState.Ready -> Image(
                    frame.bitmap,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize().rotate(DEGREES_PER_TURN * quarterTurns),
                    contentScale = ContentScale.Crop,
                )
                FrameState.Unavailable -> if (isImage) PreviewUnavailable()
                FrameState.Loading -> Unit
            }
            if (!isImage) {
                OspreyIconButton(onClick = { openInSystemPlayer(context, handle) }) {
                    Icon(
                        OspreyIcons.play,
                        contentDescription = t("ui.play"),
                        tint = extraColors.onMedia,
                        modifier = Modifier.size(PLAY_ICON_SIZE),
                    )
                }
            }
            if (checked && badge != null) BadgeChip(badge)
            if (showToggle) CheckToggle(checked, onToggle)
        }
        if (showCaption) {
            Column(Modifier.padding(6.dp, 6.dp, 6.dp, 8.dp)) {
                Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    LocalTexts.current.formats.size(sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BoxScope.BadgeChip(text: String) {
    Surface(
        color = extraColors.success,
        shape = OspreyShapes.chip,
        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = extraColors.onSuccess,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun BoxScope.CheckToggle(checked: Boolean, onToggle: () -> Unit) {
    val selectLabel = t("ui.select")
    val selectedState = t("ui.selected")
    val notSelectedState = t("ui.notSelected")
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(if (checked) extraColors.success else extraColors.media.copy(alpha = UNCHECKED_TOGGLE_ALPHA))
            .focusRing(CircleShape)
            .clickable(onClick = onToggle)
            .semantics {
                contentDescription = selectLabel
                stateDescription = if (checked) selectedState else notSelectedState
            },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                OspreyIcons.check,
                contentDescription = null,
                tint = extraColors.onSuccess,
                modifier = Modifier.size(CHECK_ICON_SIZE),
            )
        }
    }
}

private fun openInSystemPlayer(context: android.content.Context, handle: FileHandle) {
    if (handle is AndroidFileHandle) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(handle.documentFile.uri, handle.documentFile.type ?: "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
    }
}
