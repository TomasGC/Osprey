package app.osprey.actions.visual

import app.osprey.actions.trash.TrashAction
import app.osprey.actions.trash.TrashFolders
import app.osprey.actions.trash.TrashLocation
import app.osprey.actions.trash.freeTrashName
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.FileState
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.forEachUntilStopped
import app.osprey.jobs.tryFile
import app.osprey.text.Message

/**
 * Moves every member of [group] not in [keepNames] into [trash]'s VisualDupes folder --
 * [VisualDupePlanner] has no `apply()` on purpose (review-before-apply lives entirely in the
 * UI), so this is where "move unchecked" actually happens, matching the POC's `move_dups`.
 * A member whose file no longer exists in [yearDir], or is no longer the size the scan saw (another file may have
 * taken its name, #181), is skipped rather than failing the whole group; [savedSize] gives the size this app left a
 * file at when it saved a turn into it. A skipped member never stops the group, and one that cannot be moved is
 * recorded as failed while the others still move; a name collision in the trash gets a `__dupN` suffix, same as
 * Dedupe.
 */
@Suppress("LongParameterList") // One call carries the whole context a group card has; a holder would only rename it.
fun moveUncheckedToTrash(
    fs: FileSystemRepository,
    trash: TrashLocation,
    yearDir: FileHandle,
    group: List<VisualDupeMember>,
    keepNames: Set<String>,
    control: JobControl = NoJobControl,
    savedSize: (FileHandle) -> Long? = { null },
): MoveDupsResult {
    val extras = group.filterNot { it.name in keepNames }
    if (extras.isEmpty()) return MoveDupsResult(emptyList(), emptyList())

    val sizes = fs.list(yearDir).associate { it.name to it.sizeBytes }
    val trashed = TrashFolders(fs).open(trash, TrashAction.VISUAL_DUPES)
    val destination = trashed.handle
    val taken = trashed.names

    val moved = mutableListOf<String>()
    val skipped = mutableListOf<String>()
    val failed = mutableListOf<String>()
    control.forEachUntilStopped(extras, VisualDupeMember::name) { extra ->
        val reason = reasonToSkip(extra, sizes[extra.name], savedSize)
        if (reason != null) {
            skipped += extra.name
            control.record(FileRecord(extra.name, FileResult.Skipped, reason))
        } else {
            val targetName = freeTrashName(extra.name, taken)
            val where = "${TrashAction.VISUAL_DUPES.folderName}/$targetName"
            val done = Message.of("visual.moved", trash.year, where)
            val worked = control.tryFile(extra.name, done, FileState(extra.sizeBytes)) {
                fs.move(extra.handle, destination, targetName)
            }
            if (worked) {
                taken += targetName
                moved += extra.name
            } else {
                failed += extra.name
            }
        }
    }
    return MoveDupsResult(moved, skipped, failed)
}

/** Why [member] must stay, from the size its name has [now], or null when it is still the file that was scanned. */
private fun reasonToSkip(member: VisualDupeMember, now: Long?, savedSize: (FileHandle) -> Long?): Message? = when {
    now == null -> Message.of("visual.gone")
    !isSameFile(member.sizeBytes, now, savedSize(member.handle)) -> Message.of("visual.changed")
    else -> null
}
