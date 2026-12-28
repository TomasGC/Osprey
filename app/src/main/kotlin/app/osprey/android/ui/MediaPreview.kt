package app.osprey.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.osprey.controllers.t
import app.osprey.filesystem.FileHandle
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PhotoSize
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyCheckbox
import app.osprey.theme.OspreyIcons
import app.osprey.theme.extraColors
import app.osprey.viewer.DetailTile
import app.osprey.viewer.FIT_ZOOM
import app.osprey.viewer.ViewTransform
import app.osprey.viewer.ViewTurns
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SCRIM_ALPHA = 0.9f

/**
 * A phone heap cannot hold a 40 MP photo twice (pixels, then bitmap): the lightbox decodes the whole photo at screen
 * size (#49) and the zoomed part of it, at real pixels, in tiles (#60).
 */
private const val PREVIEW_DECODE_MAX_SIDE = 2048

private val SIDE_PANEL_WIDTH = 300.dp

/**
 * The width of what sits beside the photo, or beside the Trash cards, in a window wider than tall: never more than half
 * of it, as in split screen.
 */
internal fun sidePanelWidth(window: Dp): Dp = SIDE_PANEL_WIDTH.coerceAtMost(window / 2)

private const val DEGREES_PER_TURN = 90f
private val SAVING_SPINNER_SIZE = 18.dp
private val SAVING_SPINNER_STROKE = 2.dp
private const val PERCENT = 100

/** The size a reader reported for a photo, or none: told apart from "not read yet", which is no holder at all. */
private class PhotoDimensions(val size: PhotoSize?)

/**
 * Fullscreen image preview with its own checkbox ([checkLabel]), kept in sync with the grid. The controls are below
 * the photo, or beside it when the screen is wider than tall (#181), and clear of the system bars. It can be pinched,
 * dragged, double-tapped and turned (#51); a turn is only in memory ([viewTurns]) until Save turn writes it into a
 * JPEG or PNG file (#61, #70).
 * The whole photo is decoded at [PREVIEW_DECODE_MAX_SIDE]; zoomed in, the part in view is decoded again at its real
 * pixels, tile by tile, over that base (#60). A tap beside the photo closes it: there is no Escape key on a phone.
 * [MediaPreviewDialog] shows it over the app.
 */
@Composable
fun MediaPreview(
    mediaMetadataReader: MediaMetadataReader,
    viewTurns: ViewTurns,
    handle: FileHandle,
    name: String,
    checked: Boolean,
    checkLabel: String,
    onCheckedChange: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val revision = viewTurns.revisions.collectAsState().value[handle] ?: 0
    val pending = viewTurns.turns.collectAsState().value[handle] ?: 0
    val frame = rememberFrameState(handle, revision) {
        mediaMetadataReader.decodeFrame(handle, PREVIEW_DECODE_MAX_SIDE)
    }
    var dimensions by remember(handle, revision) { mutableStateOf<PhotoDimensions?>(null) }
    LaunchedEffect(handle, revision) {
        dimensions = PhotoDimensions(withContext(Dispatchers.IO) { mediaMetadataReader.imageSize(handle) })
    }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var stored by remember(handle, revision) { mutableStateOf<ViewTransform?>(null) }
    val bitmap = (frame as? FrameState.Ready)?.bitmap
    // The photo's own size, not the base picture's: zoom and tiles are measured on the full photo. A reader that
    // cannot tell it leaves the base picture's size, and no detail.
    val photo = bitmap?.let { base -> dimensions?.let { it.size ?: PhotoSize(base.width, base.height) } }
    // Read when used, not when the screen was last composed: a swipe can deliver several pointer events between two
    // compositions, and each pan must add to the one before it (otherwise only the last step of the swipe counts).
    fun currentTransform() = photo?.let { transformFor(it, viewSize, stored, pending) }
    val transform = currentTransform()
    val tiles = rememberDetailTiles(mediaMetadataReader, handle, revision, transform, PREVIEW_DECODE_MAX_SIDE)
    val save = rememberTurnSaveControls(viewTurns, handle, name, pending)

    val viewer: @Composable (Modifier) -> Unit = { modifier ->
        Box(
            modifier = modifier
                .clipToBounds()
                .onSizeChanged { viewSize = it }
                .viewerGestures({ currentTransform() }, { stored = it }, onClose)
                .testTag("viewer"),
            contentAlignment = Alignment.Center,
        ) {
            when (frame) {
                is FrameState.Ready -> photo?.let { Photo(frame.bitmap, it, name, transform, tiles) }
                FrameState.Unavailable -> PreviewUnavailable(extraColors.onMedia)
                FrameState.Loading -> Unit
            }
        }
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        ViewerControls(
            modifier = modifier,
            zoom = transform?.zoom ?: FIT_ZOOM,
            onTurn = { quarters ->
                viewTurns.turn(handle, quarters)
                stored = if (quarters > 0) currentTransform()?.rotateRight() else currentTransform()?.rotateLeft()
            },
            save = save,
            checked = checked,
            checkLabel = checkLabel,
            onCheckedChange = onCheckedChange,
            name = name,
            onClose = onClose,
        )
    }

    PreviewLayout(viewer, controls)
}

/** [viewer] with [controls] below it, or beside it when there is more width than height, clear of the system bars. */
@Composable
private fun PreviewLayout(viewer: @Composable (Modifier) -> Unit, controls: @Composable (Modifier) -> Unit) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(scrim).safeDrawingPadding()) {
        if (maxWidth > maxHeight) {
            Row {
                viewer(Modifier.weight(1f).fillMaxHeight())
                val panel = Modifier.width(sidePanelWidth(this@BoxWithConstraints.maxWidth))
                controls(panel.verticalScroll(rememberScrollState()))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                viewer(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth())
            }
        }
    }
}

/** Double tap, pinch (around the fingers' centre) and drag change the transform via [update]; a tap beside closes. */
private fun Modifier.viewerGestures(
    current: () -> ViewTransform?,
    update: (ViewTransform?) -> Unit,
    onClose: () -> Unit,
): Modifier = this
    .pointerInput(Unit) {
        detectTapGestures(
            onDoubleTap = { update(current()?.doubleTap(it.x, it.y)) },
            onTap = { if (current()?.covers(it.x, it.y) != true) onClose() },
        )
    }
    .pointerInput(Unit) {
        detectTransformGestures { centroid, pan, zoom, _ ->
            update(current()?.zoomAt(centroid.x, centroid.y, zoom)?.panBy(pan.x, pan.y))
        }
    }

@Composable
private fun ViewerControls(
    modifier: Modifier,
    zoom: Float,
    onTurn: (Int) -> Unit,
    save: TurnSaveControls,
    checked: Boolean,
    checkLabel: String,
    onCheckedChange: (Boolean) -> Unit,
    name: String,
    onClose: () -> Unit,
) {
    val rotateLeftLabel = t("preview.rotateLeft")
    val rotateRightLabel = t("preview.rotateRight")
    val saveTurnLabel = t("preview.saveTurn")
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FlowRow(modifier = Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
            OspreyButton(
                onClick = { onTurn(-1) },
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.semantics { contentDescription = rotateLeftLabel },
            ) { Icon(OspreyIcons.rotateLeft, contentDescription = null) }
            Spacer(Modifier.width(8.dp))
            OspreyButton(
                onClick = { onTurn(1) },
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.semantics { contentDescription = rotateRightLabel },
            ) { Icon(OspreyIcons.rotateRight, contentDescription = null) }
            Spacer(Modifier.width(12.dp))
            Text("${(zoom * PERCENT).roundToInt()}%", color = extraColors.onMedia)
            Spacer(Modifier.weight(1f))
            OspreyButton(onClick = onClose) { Text(t("ui.close")) }
        }
        save.note?.let { Text(t(it), color = extraColors.onMedia) }
        FlowRow(modifier = Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OspreyCheckbox(checked = checked, onCheckedChange = onCheckedChange)
                Text(checkLabel, color = extraColors.onMedia)
            }
            Spacer(Modifier.weight(1f))
            if (save.saving) {
                SavingIndicator()
                Spacer(Modifier.width(8.dp))
            }
            OspreyButton(
                onClick = save.onSave,
                enabled = save.canSave,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.semantics { contentDescription = saveTurnLabel },
            ) { Text(t("preview.saveTurn")) }
        }
        Text(name, color = extraColors.mutedOnMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Shown beside Save turn while the file is written (#74): a big PNG takes seconds, a grey button looks stuck. */
@Composable
private fun SavingIndicator() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(SAVING_SPINNER_SIZE),
            strokeWidth = SAVING_SPINNER_STROKE,
            color = extraColors.onMedia,
        )
        Spacer(Modifier.width(6.dp))
        Text(t("turn.saving"), color = extraColors.onMedia)
    }
}

/** The transform to show [photo] with: the stored one resized to the view, or a fresh one at fit and [turns]. */
private fun transformFor(photo: PhotoSize, viewSize: IntSize, stored: ViewTransform?, turns: Int): ViewTransform? {
    if (viewSize == IntSize.Zero) return null
    val width = viewSize.width.toFloat()
    val height = viewSize.height.toFloat()
    return stored?.resizedTo(width, height)
        ?: ViewTransform(width, height, photo.width.toFloat(), photo.height.toFloat(), quarterTurns = turns)
}

/**
 * The photo at the transform's zoom, pan and turn: the base picture and the [tiles] laid out at the full photo's fit,
 * then scaled and moved together by the layer.
 */
@Composable
private fun Photo(
    bitmap: ImageBitmap,
    photo: PhotoSize,
    name: String,
    transform: ViewTransform?,
    tiles: Map<DetailTile, ImageBitmap>,
) {
    Box(
        modifier = Modifier.fillMaxSize().graphicsLayer {
            if (transform != null) {
                val ownFit = min(size.width / photo.width, size.height / photo.height)
                scaleX = transform.scale / ownFit
                scaleY = scaleX
                rotationZ = DEGREES_PER_TURN * transform.quarterTurns
                translationX = transform.panX
                translationY = transform.panY
            }
        },
    ) {
        Image(bitmap, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        DetailTilesCanvas(photo, tiles)
    }
}
