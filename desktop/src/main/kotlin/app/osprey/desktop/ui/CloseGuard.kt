package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.osprey.controllers.t
import app.osprey.jobs.JobQueue
import app.osprey.jobs.closeRisk
import app.osprey.theme.OspreyButton
import app.osprey.theme.OspreyOutlinedButton
import app.osprey.theme.OspreyTextButton
import kotlinx.coroutines.flow.first

/** Asked when the window is closed while a job that changes files is queued or running. */
@Composable
fun CloseGuard(jobs: JobQueue, onKeep: () -> Unit, onQuit: () -> Unit) {
    var stopping by remember { mutableStateOf(false) }
    LaunchedEffect(stopping) {
        if (stopping) {
            jobs.entries.value.forEach { jobs.stop(it.id) }
            jobs.entries.first { !closeRisk(it) }
            onQuit()
        } else {
            // The job ended on its own while the question was open: nothing is at risk, so the question goes away.
            jobs.entries.first { !closeRisk(it) }
            onKeep()
        }
    }
    AlertDialog(
        onDismissRequest = { if (!stopping) onKeep() },
        title = { Text(t("close.title")) },
        text = { Text(t(if (stopping) "close.stopping" else "close.risk")) },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OspreyButton(onClick = { stopping = true }, enabled = !stopping) { Text(t("close.stopAndQuit")) }
                OspreyOutlinedButton(onClick = onQuit) { Text(t("close.quitNow")) }
            }
        },
        dismissButton = { OspreyTextButton(onClick = onKeep, enabled = !stopping) { Text(t("close.keepRunning")) } },
    )
}
