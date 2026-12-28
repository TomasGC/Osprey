package app.osprey.settings

import app.osprey.jobs.JobEntry
import app.osprey.jobs.JobState
import app.osprey.text.Message

/** What the Settings screen says while [settingsLocked]. */
val SETTINGS_LOCKED_MESSAGE: Message = Message.of("settings.locked")

/** What the year label says while [settingsLocked]: the same rule as the settings, for the year (#174). */
val YEAR_LOCKED_MESSAGE: Message = Message.of("settings.yearLocked")

/**
 * Whether the settings must stay as they are: a job is waiting or running. Scans count too: their result belongs to
 * the folders they read. A job and its screen are tied to the output folder, and Reorg reads the inputs when its job
 * runs, not when it is asked for (#172).
 */
fun settingsLocked(jobs: List<JobEntry>): Boolean = jobs.any { it.state !is JobState.Finished }
