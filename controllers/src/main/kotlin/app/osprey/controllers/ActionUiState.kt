package app.osprey.controllers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Observable state for one action's scan/apply pane. Progress and Stop belong to the job, not to the pane. */
class ActionUiState {
    var summary by mutableStateOf("")
    var lines by mutableStateOf(emptyList<String>())
    var applyEnabled by mutableStateOf(false)

    /** True while a job of this action is waiting or running: its buttons are off, a second one is not queued. */
    var busy by mutableStateOf(false)
    var appliedSuffix by mutableStateOf("")

    /** Empties the pane: a scan of what is no longer selected shows nothing and cannot be applied (#174). */
    fun clear() {
        summary = ""
        lines = emptyList()
        applyEnabled = false
        appliedSuffix = ""
    }

    /** Marks the action busy before queueing a job of it; false, changing nothing, when it already is. */
    fun claim(): Boolean {
        if (busy) return false
        busy = true
        return true
    }
}
