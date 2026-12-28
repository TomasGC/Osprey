package app.osprey.actions.visual

import app.osprey.actions.trash.TrashLocation
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.RetryPlanner
import app.osprey.jobs.JobControl
import app.osprey.text.Message

/**
 * Retries the files a Visual Dupes group move failed on (#83): the user had already unticked them, so each [failed]
 * name still in [yearDir] goes to the Trash again, with no new scan. A name no longer in the folder is reported as
 * skipped, and so is one whose file is no longer the size the run saw in [sizes]: another file may have taken its
 * name (#181). [savedSize] gives the size this app left a file at when it saved a turn into it; a name with no size
 * in [sizes] is moved as it always was.
 */
@Suppress("LongParameterList") // Same context as moveUncheckedToTrash, plus the sizes the run being retried saw.
fun retryVisualDupes(
    fs: FileSystemRepository,
    trash: TrashLocation,
    yearDir: FileHandle,
    failed: Set<String>,
    control: JobControl,
    sizes: Map<String, Long> = emptyMap(),
    savedSize: (FileHandle) -> Long? = { null },
): MoveDupsResult {
    val listed = fs.list(yearDir)
        .filter { !it.isDirectory && it.name in failed }
        .map { VisualDupeMember(it.handle, it.name, it.sizeBytes) }
    val (present, changed) = listed.partition { member ->
        val seen = sizes[member.name]
        seen == null || isSameFile(seen, member.sizeBytes, savedSize(member.handle))
    }
    val missing = RetryPlanner.missingRecords(failed, listed.map { it.name })
    val replaced = changed.map { FileRecord(it.name, FileResult.Skipped, Message.of("visual.changedSinceRun")) }
    (missing + replaced).forEach(control::record)
    val result = moveUncheckedToTrash(fs, trash, yearDir, present, emptySet(), control)
    return result.copy(skipped = result.skipped + missing.map { it.path } + replaced.map { it.path })
}
