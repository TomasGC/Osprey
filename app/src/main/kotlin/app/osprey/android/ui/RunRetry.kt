package app.osprey.android.ui

import app.osprey.history.RunRecord
import app.osprey.text.Message

/**
 * What the History screen needs to offer Retry failed on a run's page (#83): whether [canRetry] the run, the
 * [question] to ask before an irreversible retry (null when none is needed) and what [onRetry] does.
 */
class RunRetry(
    val canRetry: (RunRecord) -> Boolean,
    val question: (RunRecord) -> Message?,
    val onRetry: (RunRecord) -> Unit,
)
