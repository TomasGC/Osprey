package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.ActionUiState
import app.osprey.controllers.t
import app.osprey.controllers.tLines
import app.osprey.theme.OspreyButton

/**
 * The scan/apply layout shared by all five simple-action tabs: a Scan button, an Apply button
 * (disabled until a scan produced a non-empty plan), a summary line, and a scrollable log pane
 * -- same shape as the POC's `.scan-row` + `pre.loglines`.
 */
@Composable
fun ActionPane(
    state: ActionUiState,
    onScan: () -> Unit,
    onApply: () -> Unit,
    scanLabel: String = t("ui.scan"),
) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OspreyButton(onClick = onScan, enabled = !state.busy) {
                Text(scanLabel)
            }
            OspreyButton(onClick = onApply, enabled = state.applyEnabled && !state.busy) {
                Text(if (state.busy) t("ui.working") else t("ui.apply"))
            }
            Text(t(state.summary) + t(state.appliedSuffix), style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(modifier = Modifier.height(14.dp))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            tonalElevation = 1.dp,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp)) {
                Text(
                    tLines(state.lines),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
