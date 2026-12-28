package app.osprey.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.actions.visual.VisualDupeMember
import app.osprey.android.AndroidAppState
import app.osprey.controllers.VisualDupeGroupUi
import app.osprey.controllers.t
import app.osprey.filesystem.FileHandle
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyButtonColors
import app.osprey.theme.OspreyShapes
import app.osprey.theme.extraColors

private const val DONE_ALPHA = 0.4f

/** One group: index badge, burst badge or plain count, status, Move unchecked, and the member grid. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualDupeGroupCard(
    state: AndroidAppState,
    yearDir: FileHandle,
    group: VisualDupeGroupUi,
    onPreview: (VisualDupeMember) -> Unit,
) {
    Surface(
        shape = OspreyShapes.card,
        color = if (group.isBurst) extraColors.burstContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (group.isBurst) extraColors.burstBorder else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth().alpha(if (group.done) DONE_ALPHA else 1f),
    ) {
        Column(Modifier.padding(14.dp)) {
            GroupHeader(state, yearDir, group)
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                group.members.forEach { member ->
                    MediaCard(
                        mediaMetadataReader = state.mediaMetadataReader,
                        viewTurns = state.viewTurns,
                        handle = member.handle,
                        name = member.name,
                        sizeBytes = member.sizeBytes,
                        checked = group.keep[member.name] == true,
                        badge = t("visual.keepBadge"),
                        onToggle = { group.keep[member.name] = group.keep[member.name] != true },
                        onOpen = { onPreview(member) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(state: AndroidAppState, yearDir: FileHandle, group: VisualDupeGroupUi) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IndexBadge(group.index)
            GroupBadge(group)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                t(group.status),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OspreyButton(
                onClick = { state.visual.moveUnchecked(yearDir, group) },
                enabled = !group.moving && !group.done,
                colors = OspreyButtonColors.reversible(),
            ) {
                Text(if (group.moving) t("ui.working") else t("visual.moveUnchecked"))
            }
        }
    }
}

@Composable
private fun GroupBadge(group: VisualDupeGroupUi) {
    if (group.isBurst) {
        val keptCount = group.members.count { group.keep[it.name] == true }
        Surface(color = extraColors.burstBadge, shape = OspreyShapes.chip) {
            Text(
                t("visual.burst", keptCount),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = extraColors.onBurstBadge,
            )
        }
    } else {
        Text(
            t("visual.nearIdentical", group.members.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun IndexBadge(index: Int) {
    Box(
        modifier = Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text("#$index", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}
