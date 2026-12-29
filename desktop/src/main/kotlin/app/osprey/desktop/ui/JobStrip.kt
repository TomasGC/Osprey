package app.osprey.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.osprey.controllers.t
import app.osprey.jobs.JOB_STRIP_TAG
import app.osprey.jobs.JobEntry
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.jobs.jobBody
import app.osprey.jobs.jobTitle
import app.osprey.theme.OspreyOutlinedButton
import app.osprey.theme.OspreyTextButton

/** The job strip's scrollbar, shown when its rows do not fit its share of the window (#175). */
internal const val JOB_STRIP_SCROLLBAR_TAG = "job-strip-scrollbar"

/**
 * Every job that is waiting, running or just over, one row each, with Stop on the ones that can still stop. It is never
 * taller than [maxHeight] and scrolls past it, with a scrollbar, so it cannot push the sidebar's bottom or the screen
 * above it out of the window; a job that starts running is scrolled into view (#175).
 */
@Composable
fun JobStrip(jobs: JobQueue, maxHeight: Dp) {
    val entries by jobs.entries.collectAsState()
    if (entries.isEmpty()) return
    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth().testTag(JOB_STRIP_TAG)) {
        ScrollingWithBar(
            JOB_STRIP_SCROLLBAR_TAG,
            modifier = Modifier.heightIn(max = maxHeight),
            contentModifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            arrangement = Arrangement.spacedBy(8.dp),
        ) {
            entries.forEach { entry ->
                JobRow(entry, onStop = { jobs.stop(entry.id) }, onDismiss = { jobs.dismiss(entry.id) })
            }
        }
    }
}

@Composable
private fun JobRow(entry: JobEntry, onStop: () -> Unit, onDismiss: () -> Unit) {
    val state = entry.state
    val inView = remember { BringIntoViewRequester() }
    if (state is JobState.Running) LaunchedEffect(entry.id) { inView.bringIntoView() }
    Row(
        modifier = Modifier.bringIntoViewRequester(inView),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(t(jobTitle(entry, waiting = 0)), style = MaterialTheme.typography.bodyMedium)
            Text(t(jobBody(state)), style = MaterialTheme.typography.bodySmall)
            if (state is JobState.Running) {
                val progress = state.progress
                if (progress == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (state is JobState.Finished) {
            OspreyTextButton(onClick = onDismiss) { Text(t("ui.dismiss")) }
        } else {
            OspreyOutlinedButton(
                onClick = onStop, enabled = !(state is JobState.Running && state.stopping),
            ) {
                Text(t("ui.stop"))
            }
        }
    }
}
