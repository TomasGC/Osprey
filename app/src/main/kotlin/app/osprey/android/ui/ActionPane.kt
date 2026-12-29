package app.osprey.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.ActionUiState
import app.osprey.controllers.t
import app.osprey.controllers.tLines
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyShapes

/**
 * The scan/apply layout shared by every simple-action screen, single-column for phone width:
 * a Scan/Apply button row, a summary line, an optional limitation banner (Dates, see
 * [applyBlockedReason]), and a scrollable log pane -- same contract as desktop's `ActionPane`
 * (#11), minus the sidebar it doesn't have room for.
 */
@Composable
fun ActionPane(
    state: ActionUiState,
    onScan: () -> Unit,
    onApply: () -> Unit,
    scanLabel: String = t("ui.scan"),
    applyBlockedReason: String? = null,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OspreyButton(onClick = onScan, enabled = !state.busy) {
                Text(scanLabel)
            }
            OspreyButton(
                onClick = onApply,
                enabled = state.applyEnabled && !state.busy && applyBlockedReason == null,
            ) {
                Text(if (state.busy) t("ui.working") else t("ui.apply"))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(t(state.summary) + t(state.appliedSuffix), style = MaterialTheme.typography.bodyMedium)
        if (applyBlockedReason != null) {
            Spacer(Modifier.height(8.dp))
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = OspreyShapes.chip) {
                Text(
                    applyBlockedReason,
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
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
