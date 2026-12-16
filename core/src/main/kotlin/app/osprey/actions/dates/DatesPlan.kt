package app.osprey.actions.dates

import app.osprey.actions.MissingTool
import app.osprey.filesystem.FileEntry

/**
 * The result of [DatesPlanner.plan]. Nothing on disk changes here — applying a resolved date to
 * the real filesystem is `:desktop`/`:android`'s job, via their real `FileSystemRepository`.
 *
 * @property unreadable Files that could not be read; nothing is planned for them (#192).
 */
data class DatesPlan(
    val fixes: List<DatesFix>,
    val unfixable: List<FileEntry>,
    val unreadable: List<FileEntry> = emptyList(),
    val missingTool: MissingTool? = null,
)
