package app.osprey.android.ui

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.osprey.actions.visual.VisualDupeMember
import app.osprey.android.AndroidAppState
import app.osprey.android.OpenPreview
import app.osprey.controllers.VisualDupeGroupUi
import app.osprey.controllers.t
import app.osprey.filesystem.FileHandle
import app.osprey.theme.OspreyButton

/**
 * The POC's Visual Dupes tab: scan, stats chips, a card grid per
 * group, and a fullscreen preview -- the one action that stays review-before-apply, never
 * auto-applied, since perceptual similarity can still be wrong.
 */
@Composable
fun VisualDupesScreen(state: AndroidAppState, yearDir: FileHandle) {
    val controller = state.visual
    val keepLabel = t("visual.keepThis")
    val groups = controller.groupsIn(yearDir)
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row {
            OspreyButton(onClick = { controller.onScan(yearDir, state.selectedYear) }, enabled = !controller.scanning) {
                Text(if (controller.scanning) t("visual.scanning") else t("ui.scan"))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (groups.isNotEmpty()) {
            VisualDupeStatsRow(groups)
            Spacer(Modifier.height(12.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(groups, key = { it.index }) { group ->
                VisualDupeGroupCard(state, yearDir, group) { member -> state.preview = preview(group, member,
                    keepLabel) }
            }
        }
    }
}

private fun preview(group: VisualDupeGroupUi, member: VisualDupeMember, checkLabel: String) = OpenPreview(
    handle = member.handle,
    name = member.name,
    checkLabel = checkLabel,
    isChecked = { group.keep[member.name] == true },
    setChecked = { group.keep[member.name] = it },
)
