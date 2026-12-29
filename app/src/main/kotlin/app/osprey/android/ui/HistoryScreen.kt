package app.osprey.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.LocalTexts
import app.osprey.controllers.t
import app.osprey.text.Message
import app.osprey.history.FileRecord
import app.osprey.history.HistoryController
import app.osprey.history.HistoryView
import app.osprey.history.RetryPlanner
import app.osprey.history.RunRecord
import app.osprey.history.RunSection
import app.osprey.history.UNDO_WINDOW_MS
import app.osprey.history.fileChangeLines
import app.osprey.history.fileLine
import app.osprey.history.runCounts
import app.osprey.history.runDurationText
import app.osprey.history.runFileGroups
import app.osprey.history.runSubtitle
import app.osprey.history.runWhenText
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyButtonColors
import app.osprey.theme.OspreyCheckbox
import app.osprey.theme.OspreyShapes
import app.osprey.theme.OspreyTextButton
import app.osprey.theme.focusRing
import java.time.ZoneId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The History screen (#79, #110): runs by state, a run's page, and the clear button, which removes the checked runs or
 * else the successful ones. A removal shows a notice with Undo and the store forgets the runs when it ends.
 */
@Composable
fun HistoryScreen(
    controller: HistoryController,
    zone: ZoneId = ZoneId.systemDefault(),
    retry: RunRetry? = null,
) {
    val view by controller.view.collectAsState()
    LaunchedEffect(controller) { controller.follow() }
    LaunchedEffect(view.removalId) {
        if (view.removed > 0) {
            delay(UNDO_WINDOW_MS)
            controller.commit()
        }
    }
    DisposableEffect(controller) { onDispose { controller.commit() } }

    val run = view.selected
    BackHandler(enabled = run != null || view.selecting, onBack = controller::back)
    Box(modifier = Modifier.fillMaxSize()) {
        if (run != null) {
            RunPage(run, zone, retry, onBack = controller::back)
        } else {
            HistoryList(view, zone, controller)
        }
        view.removedText?.let {
            val position = Modifier.align(Alignment.BottomCenter).padding(16.dp)
            RemovalNotice(it, controller::undo, controller::commit, position)
        }
    }
}

@Composable
private fun HistoryList(view: HistoryView, zone: ZoneId, controller: HistoryController) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("ui.history"), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.weight(1f))
            OspreyButton(onClick = controller::clear, enabled = view.clearEnabled) { Text(t(view.clearLabel)) }
        }
        Spacer(Modifier.height(12.dp))
        if (view.isEmpty) {
            Text(t("history.empty"))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                view.sections.forEach { section ->
                    item(key = "title-${section.state}") {
                        Text(
                            "${t(section.title)} (${section.runs.size})",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(section.runs, key = { it.id }) { run -> SwipeableRun(run, view, zone, controller) }
                }
            }
        }
    }
}

/** A run that can be swiped to the right to remove it; a queued or running run cannot. */
@Composable
private fun SwipeableRun(run: RunRecord, view: HistoryView, zone: ZoneId, controller: HistoryController) {
    if (run.state.isActive) {
        RunRow(run, view, zone, controller)
        return
    }
    val swipe = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = swipe,
        onDismiss = {
            if (it == SwipeToDismissBoxValue.StartToEnd) {
                controller.remove(setOf(run.id))
                // The box stays dismissed until told otherwise: an Undo brings the run back with this state saved,
                // and it would be dismissed again at once.
                scope.launch(start = CoroutineStart.UNDISPATCHED) { swipe.snapTo(SwipeToDismissBoxValue.Settled) }
            }
        },
        enableDismissFromEndToStart = false,
        // Drawn only during a swipe: at rest it showed at the card's corners and behind its checkbox.
        backgroundContent = {
            if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error, CardDefaults.shape))
            }
        },
    ) { RunRow(run, view, zone, controller) }
}

/** A run: its card, with a checkbox in front of it while some run is checked. */
@Composable
private fun RunRow(run: RunRecord, view: HistoryView, zone: ZoneId, controller: HistoryController) {
    val selectLabel = t("history.select", t(run.action))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (view.selecting && !run.state.isActive) {
            OspreyCheckbox(
                checked = run.id in view.checked,
                onCheckedChange = { controller.longPress(run.id) },
                modifier = Modifier.semantics { contentDescription = selectLabel },
            )
        } else if (view.selecting) {
            Spacer(Modifier.width(48.dp))
        }
        RunCard(
            run, zone, Modifier.weight(1f),
            onPress = { controller.press(run.id) },
            onLongPress = { controller.longPress(run.id) },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RunCard(run: RunRecord, zone: ZoneId, modifier: Modifier, onPress: () -> Unit, onLongPress: () -> Unit) {
    val texts = LocalTexts.current
    val press = Modifier.focusRing(OspreyShapes.card).combinedClickable(onClick = onPress, onLongClick = onLongPress)
    Card(modifier = modifier.fillMaxWidth().then(press)) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Column(modifier = Modifier.padding(12.dp)) {
            Row {
                Text(t(run.action), fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(runWhenText(run, zone, texts), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Text(runSubtitle(run, texts), style = MaterialTheme.typography.bodyMedium, color = muted)
            Text(runCounts(run, texts), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}

/** What a removal says, with the way back (Undo); a swipe in either direction makes the removal final at once. */
@Composable
private fun RemovalNotice(text: Message, onUndo: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    val swipe = rememberSwipeToDismissBoxState()
    val onNotice = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)
    SwipeToDismissBox(state = swipe, onDismiss = { onDismiss() }, modifier = modifier, backgroundContent = {}) {
        Surface(
            shape = OspreyShapes.card,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        ) {
            val inset = Modifier.padding(start = 16.dp, end = 4.dp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = inset) {
                Text(t(text), modifier = Modifier.weight(1f))
                OspreyTextButton(onClick = onUndo, colors = onNotice) { Text(t("ui.undo")) }
            }
        }
    }
}

/** A run's page: what it did, its log, and every file with what changed. A long run scrolls, it never truncates. */
@Composable
private fun RunPage(run: RunRecord, zone: ZoneId, retry: RunRetry?, onBack: () -> Unit) {
    val texts = LocalTexts.current
    val whenLine = listOfNotNull(runWhenText(run, zone, texts), runDurationText(run, texts)?.let { t("history.took",
        it) })
        .joinToString(" · ")
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { OspreyTextButton(onClick = onBack) { Text(t("ui.back")) } }
        item { Text(t(run.action), style = MaterialTheme.typography.headlineSmall) }
        item { Text(t(RunSection(run.state, listOf(run)).title), style = MaterialTheme.typography.bodyMedium) }
        item { Text(runSubtitle(run, texts)) }
        item { Text(whenLine, style = MaterialTheme.typography.bodySmall) }
        item { Text(runCounts(run, texts), style = MaterialTheme.typography.bodySmall) }
        if (retry?.canRetry(run) == true) item { RetryButton(run, retry, onBack) }
        if (run.log.isNotEmpty()) {
            item { Text(t("ui.log"), fontWeight = FontWeight.Bold) }
            items(run.log) { Text(t(it), style = MaterialTheme.typography.bodySmall) }
        }
        runFileGroups(run).forEach { group ->
            item(key = "group-${group.result}") { Text(t(group.title), fontWeight = FontWeight.Bold) }
            items(group.files) { FileEntry(it, zone) }
        }
    }
}

/**
 * Retry failed (#83): starts a run of the same action on the files [run] failed on, then goes back to the list, where
 * that run shows. A retry that cannot be undone asks first, with the question [retry] gives.
 */
@Composable
private fun RetryButton(run: RunRecord, retry: RunRetry, onDone: () -> Unit) {
    var asking by remember { mutableStateOf<Message?>(null) }
    val start = {
        retry.onRetry(run)
        onDone()
    }
    OspreyButton(
        onClick = { retry.question(run)?.let { asking = it } ?: start() },
    ) {
        Text(t(RetryPlanner.retryLabel(run)))
    }
    asking?.let { question ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(t("ui.deleteForGood")) },
            text = { Text(t(question)) },
            confirmButton = {
                OspreyButton(
                    onClick = {
                        asking = null
                        start()
                    },
                    colors = OspreyButtonColors.permanent(),
                ) { Text(t("ui.delete")) }
            },
            dismissButton = { OspreyTextButton(onClick = { asking = null }) { Text(t("ui.cancel")) } },
        )
    }
}

@Composable
private fun FileEntry(record: FileRecord, zone: ZoneId) {
    val texts = LocalTexts.current
    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Text(fileLine(record, texts), style = MaterialTheme.typography.bodyMedium)
        fileChangeLines(record, zone, texts).forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp))
        }
    }
}
