package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.VisualDupeGroupUi
import app.osprey.controllers.LocalTexts
import app.osprey.controllers.t
import app.osprey.theme.OspreyShapes
import app.osprey.theme.extraColors


/** Groups / candidate-dupes / reclaimable-size chips, same shape as the POC's `.stat-chip` row. */
@Composable
fun VisualDupeStatsRow(groups: List<VisualDupeGroupUi>) {
    val extraCount = groups.sumOf { group -> group.members.count { group.keep[it.name] != true } }
    val reclaimBytes = groups.sumOf { group ->
        group.members.filter { group.keep[it.name] != true }.sumOf { it.sizeBytes }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StatChip(t("visual.stats.groups"), groups.size.toString())
        StatChip(t("visual.stats.candidates"), extraCount.toString())
        StatChip(t("visual.stats.reclaimable"), "~" + LocalTexts.current.formats.size(reclaimBytes),
            extraColors.success)
    }
}

@Composable
private fun StatChip(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Surface(shape = OspreyShapes.chip, tonalElevation = 1.dp) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
            )
            Text(label.uppercase(), style = MaterialTheme.typography.labelMedium)
        }
    }
}
