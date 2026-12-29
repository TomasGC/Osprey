package app.osprey.controllers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.osprey.text.Message

/** Observable state for one action's scan/apply pane. Progress and Stop belong to the job, not to the pane. */
class ActionUiState {
    var summary by mutableStateOf<Message>(Message.Text(""))
    var lines by mutableStateOf(emptyList<Message>())
    var applyEnabled by mutableStateOf(false)

    /** True while a job of this action is waiting or running: its buttons are off, a second one is not queued. */
    var busy by mutableStateOf(false)
    var appliedSuffix by mutableStateOf<Message>(Message.Text(""))

    /** Empties the pane: a scan of what is no longer selected shows nothing and cannot be applied (#174). */
    fun clear() {
        summary = Message.Text("")
        lines = emptyList()
        applyEnabled = false
        appliedSuffix = Message.Text("")
    }

    /** Marks the action busy before queueing a job of it; false, changing nothing, when it already is. */
    fun claim(): Boolean {
        if (busy) return false
        busy = true
        return true
    }
}
