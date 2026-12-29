package app.osprey.controllers

import app.osprey.actions.MissingTool
import app.osprey.text.Message

/** One action's scan outcome: the cached plan plus what the pane displays. */
data class ScanResult<Plan>(
    val plan: Plan,
    val summary: Message,
    val lines: List<Message>,
    val count: Int,
    val unreadable: List<String> = emptyList(),
    val missingTool: MissingTool? = null,
)
