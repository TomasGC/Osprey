package app.osprey.controllers

import app.osprey.actions.MissingTool

/** One action's scan outcome: the cached plan plus what the pane displays. */
data class ScanResult<Plan>(
    val plan: Plan,
    val summary: String,
    val lines: List<String>,
    val count: Int,
    val unreadable: List<String> = emptyList(),
    val missingTool: MissingTool? = null,
)
