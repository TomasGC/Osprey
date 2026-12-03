package app.osprey.actions.trash

import app.osprey.filesystem.FileAlreadyExistsException
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.forEachUntilStopped
import app.osprey.jobs.recordResult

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
            val done = if (name == entry.name) "restored" else "restored as $name"
            control.recordResult(entry.label, failure?.reason, done)
            if (failure == null) restored++ else failures += failure
        }
        val pruned = touched.sumOf { (year, action) -> run.locator.prune(year, action) }
        return TrashRestoreResult(restored, failures, pruned, cancelled = !finished)
    }

    /** Settles every one of [conflicts] as [choice], reading each folder once; returns the failures. */
    fun resolveAll(
        libraryRoot: FileHandle,
        conflicts: List<RestoreConflict>,
        choice: ConflictChoice,
    ): List<TrashFailure> {
        val run = RestoreRun(fs, libraryRoot)
        val touched = linkedSetOf<Pair<String, TrashAction>>()
        val failures = conflicts.mapNotNull { conflict ->
            val entry = conflict.entry
            val failure = attempt(entry.label) {
                when (choice) {
                    ConflictChoice.LIBRARY_COPY -> Unit
                    ConflictChoice.BOTH -> run.keepBoth(entry)
                    ConflictChoice.TRASH_COPY -> run.keepTrashCopy(conflict)
                }
            }
            if (failure == null && choice != ConflictChoice.LIBRARY_COPY) touched += entry.year to entry.action
            failure
        }
        touched.forEach { (year, action) -> run.locator.prune(year, action) }
        return failures
    }

    private fun namesInYear(libraryRoot: FileHandle, year: String): Map<String, FileEntry> {
        val folder = fs.list(libraryRoot).firstOrNull { it.isDirectory && it.name == year } ?: return emptyMap()
        return fs.list(folder.handle).associateBy { it.name }
    }
}
