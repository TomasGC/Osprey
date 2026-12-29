package app.osprey.actions.trash

import app.osprey.filesystem.FileAlreadyExistsException
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.forEachUntilStopped
import app.osprey.jobs.recordResult
import app.osprey.text.Message

/**
 * Puts Trash files back into `<library>/<year>/`. A file is moved, never copied, and a name that is
 * already taken is never overwritten: it becomes a [RestoreConflict] for the user to settle.
 */
class TrashRestorer(private val fs: FileSystemRepository) {

    /**
     * Splits [entries] into those whose name is free in the library and those that collide; changes nothing. Free
     * files that would share a name in one year get suffixed names, see [RestorePlan.renames].
     */
    fun plan(libraryRoot: FileHandle, entries: Collection<TrashEntry>): RestorePlan {
        val libraryNames = mutableMapOf<String, Map<String, FileEntry>>()
        val direct = mutableListOf<TrashEntry>()
        val conflicts = mutableListOf<RestoreConflict>()
        for (entry in entries) {
            val names = libraryNames.getOrPut(entry.year) { namesInYear(libraryRoot, entry.year) }
            val existing = names[entry.name]
                ?: names.values.firstOrNull { it.name.equals(entry.name, ignoreCase = true) }
            if (existing == null) direct += entry else conflicts += RestoreConflict(entry, existing)
        }
        return RestorePlan(direct, conflicts, restoreRenames(direct, libraryNames.mapValues { it.value.keys }))
    }

    /**
     * Restores the [RestorePlan.direct] files; the conflicts are left for [resolveAll]. [control] is asked
     * before each file. A file that cannot be moved stays in the Trash and is listed in the result.
     */
    fun restore(
        libraryRoot: FileHandle,
        plan: RestorePlan,
        control: JobControl = NoJobControl,
    ): TrashRestoreResult {
        val run = RestoreRun(fs, libraryRoot)
        val failures = mutableListOf<TrashFailure>()
        val touched = linkedSetOf<Pair<String, TrashAction>>()
        var restored = 0
        val finished = control.forEachUntilStopped(plan.direct, TrashEntry::label) { entry ->
            touched += entry.year to entry.action
            val name = plan.renames[entry.label] ?: entry.name
            val failure = attempt(entry.label) { run.moveBack(entry, name) }
            val done = if (name == entry.name) Message.of("trash.restored") else Message.of("trash.restoredAs", name)
            control.recordResult(entry.label, failure?.reason, done)
            if (failure == null) restored++ else failures += failure
        }
        val pruned = touched.sumOf { (year, action) -> run.locator.prune(year, action) }
        return TrashRestoreResult(restored, failures, pruned, cancelled = !finished)
    }

    /**
     * Settles [conflicts] as [choice], reading each folder once. [control] is asked before each file and told how it
     * went; a file that cannot be settled stays in the Trash and is listed in the result.
     */
    fun resolveAll(
        libraryRoot: FileHandle,
        conflicts: List<RestoreConflict>,
        choice: ConflictChoice,
        control: JobControl = NoJobControl,
    ): TrashResolveResult {
        val run = RestoreRun(fs, libraryRoot)
        val failures = mutableListOf<TrashFailure>()
        val touched = linkedSetOf<Pair<String, TrashAction>>()
        var settled = 0
        control.forEachUntilStopped(conflicts, { it.entry.label }) { conflict ->
            val entry = conflict.entry
            var done: Message = Message.Text("")
            val failure = attempt(entry.label) { done = run.settle(conflict, choice) }
            val moved = choice != ConflictChoice.LIBRARY_COPY
            if (failure == null) {
                settled++
                if (moved) touched += entry.year to entry.action
                control.record(FileRecord(entry.label, if (moved) FileResult.Done else FileResult.Skipped, done))
            } else {
                failures += failure
                control.record(FileRecord(entry.label, FileResult.Failed, failure.reason))
            }
        }
        val pruned = touched.sumOf { (year, action) -> run.locator.prune(year, action) }
        val notHandled = conflicts.size - settled - failures.size
        return TrashResolveResult(settled, failures, pruned, notHandled)
    }

    private fun namesInYear(libraryRoot: FileHandle, year: String): Map<String, FileEntry> {
        val folder = fs.list(libraryRoot).firstOrNull { it.isDirectory && it.name == year } ?: return emptyMap()
        return fs.list(folder.handle).associateBy { it.name }
    }
}
