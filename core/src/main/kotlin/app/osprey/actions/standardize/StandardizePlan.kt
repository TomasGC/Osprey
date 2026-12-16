package app.osprey.actions.standardize

import app.osprey.actions.MissingTool
import app.osprey.filesystem.FileEntry

/**
 * The result of [StandardizePlanner.plan]: nothing has moved yet.
 *
 * @property unreadable Files that could not be read; nothing is planned for them (#192).
 */
data class StandardizePlan(
    val renames: List<StandardizeRename>,
    val unfixable: List<FileEntry>,
    val unreadable: List<FileEntry> = emptyList(),
    val missingTool: MissingTool? = null,
)
