package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.osprey.actions.visual.VisualDupeMember
import app.osprey.controllers.VisualDupeGroupUi
import app.osprey.controllers.t
import app.osprey.desktop.AppState
import app.osprey.filesystem.FileHandle
import app.osprey.theme.OspreyButton

/**
 * The POC's Visual Dupes tab: scan, stats chips, a card grid per
 * group, and a fullscreen preview -- the one action that stays review-before-apply, never
 * auto-applied, since perceptual similarity can still be wrong.
 */
@Composable
fun VisualDupesScreen(state: AppState, yearDir: FileHandle) {
    val controller = state.visual
    val groups = controller.groupsIn(yearDir)
    var preview by remember { mutableStateOf<Pair<VisualDupeGroupUi, VisualDupeMember>?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Row {
            OspreyButton(onClick = { controller.onScan(yearDir, state.selectedYear) }, enabled = !controller.scanning) {
                Text(if (controller.scanning) t("visual.scanning") else t("ui.scan"))
            }
        }
        Spacer(Modifier.height(14.dp))
        if (groups.isNotEmpty()) {
            VisualDupeStatsRow(groups)
            Spacer(Modifier.height(14.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            items(groups, key = { it.index }) { group ->
                VisualDupeGroupCard(state, yearDir, group, onPreview = { member -> preview = group to member })
            }
        }
    }

    preview?.let { (group, member) ->
        MediaPreview(
            mediaMetadataReader = state.mediaMetadataReader,
            viewTurns = state.viewTurns,
            handle = member.handle,
            name = member.name,
            checked = group.keep[member.name] == true,
            checkLabel = t("visual.keepThis"),
            onCheckedChange = { group.keep[member.name] = it },
            onClose = { preview = null },
        )
    }
}
