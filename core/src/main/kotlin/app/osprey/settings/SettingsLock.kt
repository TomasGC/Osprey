package app.osprey.settings

import app.osprey.jobs.JobEntry
import app.osprey.jobs.JobState

/** What the Settings screen says while [settingsLocked]. */
const val SETTINGS_LOCKED_MESSAGE = "Settings can't be changed: you've got jobs in progress or queued."

/**
 * Whether the settings must stay as they are: a job is waiting or running. Scans count too: their result belongs to
 * the folders they read. A job and its screen are tied to the output folder, and Reorg reads the inputs when its job
 * runs, not when it is asked for (#172).
 */
fun settingsLocked(jobs: List<JobEntry>): Boolean = jobs.any { it.state !is JobState.Finished }
