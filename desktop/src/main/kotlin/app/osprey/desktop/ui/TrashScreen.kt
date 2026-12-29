package app.osprey.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.actions.trash.TrashEntry
import app.osprey.controllers.TrashController
import app.osprey.controllers.t
import app.osprey.controllers.tLines
import app.osprey.desktop.AppState
import app.osprey.filesystem.FileHandle
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyButtonColors
import app.osprey.theme.OspreyCheckbox
import app.osprey.theme.OspreyIcons
import app.osprey.theme.OspreyShapes
import app.osprey.theme.focusRing

/**
 * The Trash (#41): year tabs, action sub-tabs, the files of the open tab as cards to tick, and one
 * Delete and one Restore for the whole selection. Nothing is deleted before the question is answered.
 */
@Composable
fun TrashScreen(state: AppState, root: FileHandle) {
    val controller = state.trash
    var preview by remember { mutableStateOf<TrashEntry?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        TrashHeader(controller, onDelete = controller::requestDelete) { controller.restore(root) }
        Spacer(Modifier.height(12.dp))
        if (controller.contents.entries.isEmpty()) {
            Text(t("trash.empty"))
        } else {
            TrashTabs(controller)
            Spacer(Modifier.height(10.dp))
            TrashGrid(state, controller, onOpen = { preview = it })
        }
        if (controller.report.isNotEmpty()) {
            Text(
                tLines(controller.report),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }

    TrashDialogs(state, root, controller)
    preview?.let { entry ->
        MediaPreview(
            mediaMetadataReader = state.mediaMetadataReader,
            viewTurns = state.viewTurns,
            handle = entry.handle,
            name = entry.name,
            checked = entry in controller.selection,
            checkLabel = t("ui.select"),
            onCheckedChange = { controller.toggle(entry) },
            onClose = { preview = null },
        )
    }
}

@Composable
private fun TrashHeader(controller: TrashController, onDelete: () -> Unit, onRestore: () -> Unit) {
    val selected = controller.selection.labels.size
    val idle = !controller.state.busy
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("ui.trash"), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.weight(1f))
        Text(
            if (selected == 0) t("trash.nothingSelected") else t("trash.selected", selected),
            style = MaterialTheme.typography.bodyMedium,
        )
        OspreyButton(onClick = onRestore, enabled = selected > 0 && idle) { Text(t("ui.restore")) }
        OspreyButton(
            onClick = onDelete,
            enabled = selected > 0 && idle,
            colors = OspreyButtonColors.permanent(),
        ) {
            Icon(OspreyIcons.trash, contentDescription = null)
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(t("ui.delete"))
        }
    }
}

@Composable
private fun TrashTabs(controller: TrashController) {
    val years = controller.contents.years
    val year = controller.year ?: return
    SecondaryScrollableTabRow(
        selectedTabIndex = years.indexOf(year).coerceAtLeast(0),
        contentColor = MaterialTheme.colorScheme.primary,
        edgePadding = 0.dp,
    ) {
        years.forEach { candidate ->
            val count = controller.contents.entries.count { it.year == candidate }
            Tab(
                modifier = Modifier.focusRing(OspreyShapes.chip),
                selected = candidate == year,
                onClick = { controller.selectYear(candidate) },
                text = { Text("$candidate ($count)") },
            )
        }
    }
    val actions = controller.contents.actions(year)
    SecondaryTabRow(
        selectedTabIndex = actions.indexOf(controller.action).coerceAtLeast(0),
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        actions.forEach { candidate ->
            Tab(
                modifier = Modifier.focusRing(OspreyShapes.chip),
                selected = candidate == controller.action,
                onClick = { controller.action = candidate },
                text = { Text("${candidate.folderName} (${controller.contents.entries(year, candidate).size})") },
            )
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 6.dp).focusRing(OspreyShapes.chip).clickable(onClick = controller::toggleTab),
    ) {
        OspreyCheckbox(checked = controller.tabFullySelected, onCheckedChange = { controller.toggleTab() })
        Text(t("trash.selectAll"))
    }
}

@Composable
private fun TrashGrid(state: AppState, controller: TrashController, onOpen: (TrashEntry) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(controller.currentTab, key = { it.label }) { entry ->
            MediaCard(
                mediaMetadataReader = state.mediaMetadataReader,
                viewTurns = state.viewTurns,
                handle = entry.handle,
                name = entry.name,
                sizeBytes = entry.sizeBytes,
                checked = entry in controller.selection,
                onToggle = { controller.toggle(entry) },
                onOpen = { onOpen(entry) },
            )
        }
    }
}
